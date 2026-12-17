package com.matoon.eternity.guide;

import com.matoon.eternity.guide.Guide.Block;
import com.matoon.eternity.guide.Guide.Page;
import com.matoon.eternity.guide.Guide.Span;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The guide as one HTML file, to keep and open in any browser, dressed like the in-game guide:
 * the game's chunky dark menus over the mod's night sky. Every page is in it, with the same
 * category buttons, page tiles, links, search, spoilers and folding details, and a picture of
 * each page's being or item where one is to be had. Nothing is fetched from anywhere.
 * <p>
 * Run by the build ({@code gradlew guideHtml}) with the resources folder and where to write
 * it, taking its pictures from {@code assets/eternity/guide/art/}; and by the in-game guide's
 * Save button, which photographs the models fresh.
 */
public final class GuideHtml {

    /** Names an item for the HTML, or null if it doesn't know it. */
    public interface Names {
        String name(String itemId);
    }

    /** A picture (a data URI) for a page id, or for {@code cat:<category>}; null if there is none. */
    public interface Art {
        String art(String key);
    }

    private final Guide guide;
    private final Guide.Source source;
    private final Names names;
    private final Art art;
    private final Map<String, String> icons = new HashMap<>();
    private final StringBuilder out = new StringBuilder(1 << 21);
    private String logo;

    private GuideHtml(Guide guide, Guide.Source source, Names names, Art art) {
        this.guide = guide;
        this.source = source;
        this.names = names;
        this.art = art;
    }

    public static String render(Guide guide, Guide.Source source, Names names, Art art) {
        GuideHtml h = new GuideHtml(guide, source, names, art);
        h.document();
        return h.out.toString();
    }

    /** The build's entry: {@code GuideHtml <resources dir> <output file>}. */
    public static void main(String[] args) throws IOException {
        File res = new File(args[0]);
        Guide.Source source = path -> {
            File f = new File(res, path);
            return f.isFile() ? new FileInputStream(f) : null;
        };
        Guide guide = Guide.load(source);
        Properties lang = new Properties();
        File langFile = new File(res, "assets/eternity/lang/en_us.lang");
        if (langFile.isFile()) {
            try (InputStream in = new FileInputStream(langFile)) {
                lang.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            }
        }
        Names names = id -> {
            String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
            String mod = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
            for (String key : new String[]{"item." + mod + "." + path + ".name", "item." + path + ".name", "tile." + mod + "." + path + ".name",
                    "tile." + path + ".name"}) {
                if (lang.getProperty(key) != null) {
                    return lang.getProperty(key);
                }
            }
            return null;
        };
        GuideHtml reader = new GuideHtml(guide, source, names, null);
        Art art = key -> reader.image(Guide.ROOT + "art/" + artFile(key));
        File target = new File(args[1]);
        if (target.getParentFile() != null) {
            target.getParentFile().mkdirs();
        }
        try (Writer w = new OutputStreamWriter(Files.newOutputStream(target.toPath()), StandardCharsets.UTF_8)) {
            w.write(render(guide, source, names, art));
        }
        for (String p : guide.problems) {
            System.out.println("guide: " + p);
        }
        System.out.println("guide: " + guide.pages.size() + " pages written to " + target.getPath());
    }

    /** The file a picture is kept in under guide/art: the page id, or cat_ and the category, made safe. */
    public static String artFile(String key) {
        return key.toLowerCase().replace("cat:", "cat_").replaceAll("[^a-z0-9._-]+", "_") + ".png";
    }

    // ---- The document ----

    private String home() {
        return guide.page("home") != null ? "home" : guide.pages.isEmpty() ? "" : guide.pages.keySet().iterator().next();
    }

    private void document() {
        logo = image("assets/eternity/textures/gui/guide_logo.png");
        out.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>Eternity: The Guide (1.12.2)</title>\n<style>\n").append(CSS).append("</style>\n</head>\n<body>\n");
        out.append("<div class=\"sky\"></div>\n");
        out.append("<header class=\"top\"><button class=\"btn menu\" aria-label=\"Contents\" onclick=\"document.body.classList.toggle('nav-open')\">&#9776;</button>")
                .append("<button class=\"btn sq\" title=\"Back\" onclick=\"history.back()\">&lt;</button>")
                .append("<button class=\"btn sq\" title=\"Forward\" onclick=\"history.forward()\">&gt;</button>")
                .append("<a class=\"btn\" href=\"#").append(attr(home())).append("\">Home</a>")
                .append("<a class=\"brand\" href=\"#").append(attr(home())).append("\">");
        if (logo != null) {
            out.append("<img src=\"").append(logo).append("\" alt=\"Marvel Eternity\">");
        } else {
            out.append("<span class=\"word\">ETERNITY</span>");
        }
        out.append("<span class=\"sub\">GUIDE</span></a>");
        if (!guide.edition.isEmpty()) {
            out.append("<span class=\"well edition\" title=\"This guide is written for ").append(attr(guide.edition)).append("\">").append(esc(shortEdition())).append("</span>");
        }
        out.append("")
                .append("<div class=\"search\"><input id=\"q\" type=\"search\" placeholder=\"Search\" autocomplete=\"off\" title=\"Search the guide (press /)\"></div></header>\n");

        out.append("<nav class=\"side\" id=\"nav\">");
        for (String top : guide.tops()) {
            out.append("<div class=\"cat\" data-cat=\"").append(attr(top)).append("\"><a class=\"btn catbtn\" href=\"#cat:").append(attr(top)).append("\">");
            picture("cat:" + top, categoryIcon(top), "ic");
            out.append("<span>").append(esc(top)).append("</span><i class=\"chev\"></i></a><ul class=\"well\">");
            for (Page p : guide.in(top)) {
                navPage(p);
            }
            for (String g : guide.groups(top)) {
                out.append("<li class=\"grp\" data-cat=\"").append(attr(g)).append("\"><a class=\"glink\" href=\"#cat:").append(attr(g)).append("\"><i class=\"chev\"></i>")
                        .append(esc(Guide.leaf(g))).append("</a><ul>");
                for (Page p : guide.in(g)) {
                    navPage(p);
                }
                out.append("</ul></li>");
            }
            out.append("</ul></div>");
        }
        out.append("</nav>\n<main id=\"main\">\n<section id=\"results\" class=\"page\" hidden></section>\n");
        for (Page p : guide.pages.values()) {
            page(p);
        }
        for (String c : guide.tops()) {
            category(c);
            for (String g : guide.groups(c)) {
                category(g);
            }
        }
        out.append("<article class=\"page\" id=\"page-404\" hidden><div class=\"banner\"><div class=\"btext\"><h1>Not found</h1>")
                .append("<p class=\"summary\">There is no page by that name. Try the search.</p></div></div></article>\n");
        if (!guide.edition.isEmpty()) {
            out.append("<p class=\"foot\">The Eternity Guide, for ").append(esc(guide.edition)).append(".</p>\n");
        }
        out.append("</main>\n<script>\nconst PAGES=");
        index();
        out.append(";\nconst HOME=\"").append(home()).append("\";\n").append(JS).append("</script>\n</body>\n</html>\n");
    }

    private void navPage(Page p) {
        out.append("<li><a href=\"#").append(attr(p.id)).append("\" data-id=\"").append(attr(p.id)).append("\">").append(esc(p.title))
                .append(p.spoiler ? "<i class=\"sp-dot\" title=\"Story spoilers\"></i>" : "").append("</a></li>");
    }

    private void page(Page p) {
        out.append("<article class=\"page\" id=\"page-").append(attr(p.id)).append("\" data-cat=\"").append(attr(p.category)).append("\"")
                .append(p.spoiler ? " data-spoiler" : "").append(" hidden>\n");
        if (p.id.equals(home())) {
            out.append("<div class=\"banner hero\">");
            if (logo != null) {
                out.append("<img src=\"").append(logo).append("\" alt=\"Marvel Eternity\">");
            }
            if (!guide.edition.isEmpty()) {
                out.append("<span class=\"hero-ed\">For ").append(esc(guide.edition)).append("</span>");
            }
            out.append("</div>\n<h1 class=\"home-title\">").append(esc(p.title)).append("</h1>");
            if (!p.summary.isEmpty()) {
                out.append("<p class=\"summary home-sum\">").append(esc(p.summary)).append("</p>\n");
            }
        } else {
            out.append("<div class=\"banner\"><div class=\"btext\"><a class=\"btn small\" href=\"#cat:").append(attr(p.category)).append("\">&lt; ")
                    .append(esc(p.category)).append("</a><h1>").append(esc(p.title)).append("</h1>");
            if (!p.summary.isEmpty()) {
                out.append("<p class=\"summary\">").append(esc(p.summary)).append("</p>");
            }
            out.append("</div>");
            if (picture(p.id, p.icon, "bpic" + (p.spoiler ? " veil" : ""))) {
                out.append("<div class=\"plinth\"></div>");
            }
            out.append("</div>\n");
        }
        if (p.spoiler) {
            out.append("<div class=\"well gate\">");
            String eye = icon("minecraft:ender_eye");
            if (!eye.isEmpty()) {
                out.append("<img class=\"gate-eye\" src=\"").append(eye).append("\" alt=\"\">");
            }
            out.append("<h2>Story spoilers ahead</h2>")
                    .append("<p>This page walks through the story. Read it once you have played that far, or if you don't mind knowing.</p>")
                    .append("<button class=\"btn gold\" onclick=\"reveal(this)\">Show the page</button></div>\n<div class=\"body spoiled\">");
        } else {
            out.append("<div class=\"body\">");
        }
        blocks(p, p.blocks);
        out.append("</div>\n");
        // The pages either side of it in its category.
        List<Page> in = guide.in(p.category);
        int at = in.indexOf(p);
        out.append("<footer class=\"pager\">");
        if (at > 0) {
            out.append("<a class=\"btn prev\" href=\"#").append(attr(in.get(at - 1).id)).append("\"><small>&lt; Previous</small>").append(esc(in.get(at - 1).title)).append("</a>");
        } else {
            out.append("<span></span>");
        }
        if (at >= 0 && at + 1 < in.size()) {
            out.append("<a class=\"btn next\" href=\"#").append(attr(in.get(at + 1).id)).append("\"><small>Next &gt;</small>").append(esc(in.get(at + 1).title)).append("</a>");
        }
        out.append("</footer>\n</article>\n");
    }

    /** A category's own page: its name over the stars, then its pages as tiles, and each of its groups the same way. */
    private void category(String c) {
        List<Page> all = guide.under(c);
        out.append("<article class=\"page\" id=\"page-cat:").append(attr(c)).append("\" data-cat=\"").append(attr(c)).append("\" hidden>\n")
                .append("<div class=\"banner short\"><div class=\"btext\">");
        if (c.contains(" / ")) {
            String parent = c.substring(0, c.lastIndexOf(" / "));
            out.append("<a class=\"btn small\" href=\"#cat:").append(attr(parent)).append("\">&lt; ").append(esc(parent)).append("</a>");
        }
        out.append("<h1>").append(esc(Guide.leaf(c))).append("</h1><p class=\"summary\">").append(all.size())
                .append(all.size() == 1 ? " page" : " pages").append("</p></div>");
        picture("cat:" + c, categoryIcon(c), "bpic small");
        out.append("</div>\n");
        tiles(c, guide.in(c));
        for (String g : guide.groups(c)) {
            out.append("<h2><a class=\"ghead\" href=\"#cat:").append(attr(g)).append("\">").append(esc(Guide.leaf(g))).append(" &gt;</a></h2>\n");
            tiles(g, guide.in(g));
        }
        out.append("</article>\n");
    }

    private void tiles(String c, List<Page> in) {
        if (in.isEmpty()) {
            return;
        }
        out.append("<div class=\"tiles\">");
        for (Page p : in) {
            out.append("<a class=\"btn tile\" href=\"#").append(attr(p.id)).append("\" title=\"").append(attr(p.summary)).append("\"><span class=\"tsky\">");
            if (p.spoiler) {
                out.append("<span class=\"veiled\">???</span>");
            } else if (!picture(p.id, p.icon.isEmpty() ? categoryIcon(c) : p.icon, "tpic")) {
                picture("cat:" + c, categoryIcon(c), "tpic");
            }
            out.append(p.spoiler ? "<i class=\"sp-dot\"></i>" : "").append("</span><span class=\"tname\">").append(esc(p.title)).append("</span></a>");
        }
        out.append("</div>\n");
    }

    /** "Eternity 2.3.0 for Minecraft 1.12.2 (Forge)" as "MC 1.12.2 \u00b7 v2.3.0". */
    private String shortEdition() {
        Matcher m = Pattern.compile("Eternity ([0-9.]+) for Minecraft ([0-9.]+)").matcher(guide.edition);
        return m.find() ? "MC " + m.group(2) + " \u00b7 v" + m.group(1) : guide.edition;
    }

    private String categoryIcon(String c) {
        String i = guide.categoryIcons.get(c);
        if (i != null) {
            return i;
        }
        for (Page p : guide.in(c)) {
            if (!p.icon.isEmpty()) {
                return p.icon;
            }
        }
        return "minecraft:book";
    }

    private void blocks(Page p, List<Block> blocks) {
        for (Block b : blocks) {
            switch (b.kind) {
                case HEADING:
                    out.append(b.level == 1 ? "<h2>" : "<h3>");
                    spans(b.title);
                    out.append(b.level == 1 ? "</h2>\n" : "</h3>\n");
                    break;
                case PARAGRAPH:
                    out.append("<p>");
                    spans(b.texts.get(0));
                    out.append("</p>\n");
                    break;
                case BULLETS:
                case NUMBERED:
                    list(b);
                    break;
                case CALLOUT: {
                    String kind = b.callout;
                    out.append("<aside class=\"well callout ").append(kind).append("\">");
                    String ic = icon(kind.equals("warning") ? "minecraft:tnt" : kind.equals("tip") ? "minecraft:torch" : "minecraft:book");
                    if (!ic.isEmpty()) {
                        out.append("<img class=\"cic\" src=\"").append(ic).append("\" alt=\"\">");
                    }
                    out.append("<div><b class=\"label\">").append(kind.equals("warning") ? "Warning" : kind.equals("tip") ? "Tip" : "Note").append("</b>");
                    for (List<Span> t : b.texts) {
                        out.append("<p>");
                        spans(t);
                        out.append("</p>");
                    }
                    out.append("</div></aside>\n");
                    break;
                }
                case TABLE:
                    out.append("<div class=\"table\"><table>");
                    // A header row with nothing in it is left out.
                    boolean blank = true;
                    for (List<Span> cell : b.rows.get(0)) {
                        for (Span s : cell) {
                            blank &= s.text.trim().isEmpty() && s.link == null;
                        }
                    }
                    for (int r = blank ? 1 : 0; r < b.rows.size(); r++) {
                        out.append("<tr>");
                        for (List<Span> cell : b.rows.get(r)) {
                            out.append(r == 0 ? "<th>" : "<td>");
                            spans(cell);
                            out.append(r == 0 ? "</th>" : "</td>");
                        }
                        out.append("</tr>");
                    }
                    out.append("</table></div>\n");
                    break;
                case DETAILS:
                    out.append("<details class=\"more\"><summary class=\"btn\">");
                    spans(b.title);
                    out.append("</summary><div class=\"well more-body\">\n");
                    blocks(p, b.children);
                    out.append("</div></details>\n");
                    break;
                case COMMAND: {
                    String cmd = b.code.startsWith("/") ? b.code.substring(1) : b.code;
                    out.append("<div class=\"well cmd\"><span class=\"slash\">/</span><code>").append(esc(cmd))
                            .append("</code><button class=\"btn small\" onclick=\"copy(this)\" data-cmd=\"").append(attr(b.code)).append("\">Copy</button></div>\n");
                    break;
                }
                case SEE:
                    out.append("<div class=\"see\"><span class=\"see-label\">See also</span><div class=\"chips\">");
                    for (String id : b.ids) {
                        Page t = guide.page(id);
                        if (t != null) {
                            out.append("<a class=\"btn chip\" href=\"#").append(attr(id)).append("\" title=\"").append(attr(t.summary)).append("\">");
                            String ic = icon(t.icon.isEmpty() ? categoryIcon(t.category) : t.icon);
                            if (!ic.isEmpty()) {
                                out.append("<img src=\"").append(ic).append("\" alt=\"\">");
                            }
                            out.append(esc(t.title)).append("</a>");
                        }
                    }
                    out.append("</div></div>\n");
                    break;
                case ITEMS:
                    out.append("<div class=\"items\">");
                    for (String id : b.ids) {
                        out.append("<span class=\"item\" title=\"").append(attr(id)).append("\"><span class=\"slot\">");
                        String ic = icon(id);
                        if (!ic.isEmpty()) {
                            out.append("<img src=\"").append(ic).append("\" alt=\"\">");
                        }
                        String name = names != null ? names.name(id) : null;
                        out.append("</span><b>").append(esc(name != null ? name : pretty(id))).append("</b></span>");
                    }
                    out.append("</div>\n");
                    break;
                case CATEGORIES:
                    out.append("<div class=\"tiles cats\">");
                    for (String c : guide.tops()) {
                        List<Page> in = guide.under(c);
                        if (c.equals(Guide.top(p.category))) {
                            continue;
                        }
                        out.append("<a class=\"btn tile\" href=\"#cat:").append(attr(c)).append("\"><span class=\"tsky\">");
                        picture("cat:" + c, categoryIcon(c), "tpic");
                        out.append("</span><span class=\"tname\">").append(esc(c)).append("<small>").append(in.size()).append(in.size() == 1 ? " page" : " pages")
                                .append("</small></span></a>");
                    }
                    out.append("</div>\n");
                    break;
                default:
                    break;
            }
        }
    }

    private void list(Block b) {
        String tag = b.kind == Guide.Kind.NUMBERED ? "ol" : "ul";
        int depth = 0;
        out.append('<').append(tag).append('>');
        for (int i = 0; i < b.texts.size(); i++) {
            int d = b.depths.get(i);
            if (d > depth) {
                out.append("<ul>");
            } else if (d < depth) {
                out.append("</li></ul></li>");
            } else if (i > 0) {
                out.append("</li>");
            }
            depth = d;
            out.append("<li>");
            spans(b.texts.get(i));
        }
        out.append(depth > 0 ? "</li></ul></li>" : "</li>").append("</").append(tag).append(">\n");
    }

    private void spans(List<Span> spans) {
        int spoiler = -1;
        for (Span s : spans) {
            if (s.spoiler != spoiler) {
                if (spoiler >= 0) {
                    out.append("</span>");
                }
                if (s.spoiler >= 0) {
                    out.append("<span class=\"spoiler\" title=\"Story spoiler: click to show\" onclick=\"this.classList.add('shown')\">");
                }
                spoiler = s.spoiler;
            }
            String text = esc(guide.label(s));
            if (s.code) {
                text = "<code>" + text + "</code>";
            }
            if (s.italic) {
                text = "<em>" + text + "</em>";
            }
            if (s.bold) {
                text = "<strong>" + text + "</strong>";
            }
            if (s.link != null) {
                Page t = guide.page(s.link);
                text = t != null ? "<a href=\"#" + attr(s.link) + "\" title=\"" + attr(t.summary) + "\">" + text + "</a>" : "<span class=\"broken\">" + text + "</span>";
            }
            out.append(text);
        }
        if (spoiler >= 0) {
            out.append("</span>");
        }
    }

    /** The search index: every page's title, category, summary and words, and its little picture. */
    private void index() {
        out.append('[');
        boolean first = true;
        for (Page p : guide.pages.values()) {
            out.append(first ? "" : ",").append("\n{id:").append(js(p.id)).append(",t:").append(js(p.title)).append(",c:").append(js(p.category))
                    .append(",s:").append(js(p.summary)).append(",g:").append(js(p.tags.toLowerCase())).append(",x:").append(js(p.plain))
                    .append(",i:").append(js(icon(p.icon.isEmpty() ? categoryIcon(p.category) : p.icon))).append(",sp:").append(p.spoiler ? 1 : 0).append('}');
            first = false;
        }
        out.append(']');
    }

    // ---- Pictures ----

    /** A page's (or category's) picture: its photograph if there is one, else its item, large. Returns whether one was written. */
    private boolean picture(String key, String itemId, String cls) {
        String uri = art != null ? art.art(key) : null;
        boolean photo = uri != null;
        if (uri == null) {
            uri = icon(itemId);
        }
        if (uri == null || uri.isEmpty()) {
            return false;
        }
        out.append("<img class=\"").append(cls).append(photo ? " photo" : " flat").append("\" src=\"").append(uri).append("\" alt=\"\">");
        return true;
    }

    /** An item's flat picture as a data URI, or "" if none can be found among the resources. */
    private String icon(String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        return icons.computeIfAbsent(id, this::findIcon);
    }

    private static final Pattern LAYER = Pattern.compile("\"layer0\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PARENT = Pattern.compile("\"parent\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TEXTURE = Pattern.compile("\"[a-z0-9_]+\"\\s*:\\s*\"([a-z0-9_]+:[^\"#]+)\"");

    private String findIcon(String id) {
        String mod = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String model = text("assets/" + mod + "/models/item/" + path + ".json");
        String tex = null;
        if (model != null) {
            Matcher m = LAYER.matcher(model);
            if (m.find()) {
                tex = m.group(1);
            } else {
                Matcher pm = PARENT.matcher(model);
                if (pm.find() && !pm.group(1).contains("item/")) {
                    String parent = pm.group(1);
                    String pmod = parent.contains(":") ? parent.substring(0, parent.indexOf(':')) : "minecraft";
                    String block = text("assets/" + pmod + "/models/" + parent.substring(parent.indexOf(':') + 1) + ".json");
                    Matcher tm = block != null ? TEXTURE.matcher(block) : null;
                    if (tm != null && tm.find()) {
                        tex = tm.group(1);
                    }
                }
            }
        }
        String[] tries = tex != null
                ? new String[]{"assets/" + (tex.contains(":") ? tex.substring(0, tex.indexOf(':')) : "minecraft") + "/textures/" + tex.substring(tex.indexOf(':') + 1) + ".png"}
                : new String[]{"assets/" + mod + "/textures/items/" + path + ".png", "assets/" + mod + "/textures/blocks/" + path + ".png"};
        for (String t : tries) {
            String uri = image(t);
            if (uri != null) {
                return uri;
            }
        }
        return "";
    }

    private String image(String path) {
        byte[] bytes = bytes(path);
        return bytes == null ? null : "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
    }

    private String text(String path) {
        byte[] bytes = bytes(path);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    private byte[] bytes(String path) {
        try (InputStream in = source.open(path)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                b.write(buf, 0, n);
            }
            return b.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    // ---- Escaping ----

    private static String pretty(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (!w.isEmpty()) {
                sb.append(sb.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return sb.toString();
    }

    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '&': sb.append("&amp;"); break;
                case '"': sb.append("&quot;"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String attr(String s) {
        return esc(s);
    }

    private static String js(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c == '<') {
                sb.append("\\u003c");
            } else if (c < 0x20) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    // ---- The look, and the little it does ----

    private static final String CSS = ""
            + ":root{--black:#000;--win:#2b2c38;--head:#1b1c26;--nav:#22232e;--well:#17181f;--btn:#484b60;--btnh:#585c76;--btnt:#6a6e88;--btnl:#23253a;"
            + "--acc:#5b4fd0;--acch:#6c61e2;--acct:#958cf5;--accl:#2b226e;--gold:#d9a93e;--goldh:#e8bc55;--goldt:#ffe08a;--goldl:#6e4f12;"
            + "--text:#e9e9f0;--muted:#a4a6ba;--link:#ffcf5a;--code:#9fe3ff;--headc:#ffd36a;--note:#7fa8ff;--tip:#76e08e;--warn:#ff7a5a;--navw:250px}\n"
            + "*{box-sizing:border-box}html{scroll-padding-top:80px}\n"
            + "body{margin:0;background:#07081a;color:var(--text);font:16px/1.6 'Segoe UI',system-ui,-apple-system,Roboto,sans-serif}\n"
            + ".sky,.banner,.tsky{background-color:#0b0e2a;background-image:"
            + "radial-gradient(1px 1px at 12% 22%,#fff 99%,transparent),radial-gradient(1px 1px at 71% 13%,#e8f0ff 99%,transparent),"
            + "radial-gradient(1px 1px at 38% 78%,#cdb8ff 99%,transparent),radial-gradient(2px 2px at 86% 64%,#ffe7a8 99%,transparent),"
            + "radial-gradient(1px 1px at 55% 41%,#fff 99%,transparent),radial-gradient(1px 1px at 23% 58%,#e8f0ff 99%,transparent),"
            + "radial-gradient(1px 1px at 93% 31%,#fff 99%,transparent),radial-gradient(1px 1px at 5% 90%,#cdb8ff 99%,transparent),"
            + "linear-gradient(#0b0e2a,#1a0f38);background-size:140px 140px,170px 170px,120px 120px,230px 230px,90px 90px,150px 150px,190px 190px,110px 110px,100% 100%}\n"
            + ".sky{position:fixed;inset:0;z-index:-1;opacity:.6}\n"
            + "a{color:var(--link);text-decoration:none}a:hover{text-decoration:underline}\n"
            // Buttons: black edge, a light top line, a dark lip that they sink into.
            + ".btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;color:#fff;font:600 14px/1 inherit;text-decoration:none!important;cursor:pointer;"
            + "background:var(--btn);border:2px solid #000;box-shadow:inset 0 2px var(--btnt),inset 0 -4px var(--btnl);padding:8px 12px 11px;"
            + "text-shadow:1px 1px 0 #000;position:relative;top:0;user-select:none}\n"
            + ".btn:hover{background:var(--btnh)}.btn:active,.btn.on{top:2px;box-shadow:inset 0 2px #ffffff22;padding-bottom:7px;margin-bottom:4px}\n"
            + ".btn.acc,.btn.on{background:var(--acc);box-shadow:inset 0 2px var(--acct),inset 0 -4px var(--accl)}.btn.on{box-shadow:inset 0 2px #ffffff33}\n"
            + ".btn.gold{background:var(--gold);color:#2a1a00;text-shadow:none;box-shadow:inset 0 2px var(--goldt),inset 0 -4px var(--goldl)}.btn.gold:hover{background:var(--goldh)}\n"
            + ".btn.small{font-size:13px;padding:6px 10px 9px}.btn.sq{width:36px;padding-left:0;padding-right:0}\n"
            + ".well{background:var(--well);border:2px solid #000;box-shadow:inset 0 3px #00000070}\n"
            // The frame.
            + ".top{position:fixed;inset:0 0 auto 0;height:60px;display:flex;align-items:center;gap:6px;padding:0 12px;z-index:20;background:var(--head);border-bottom:2px solid #000}\n"
            + ".brand{display:flex;align-items:center;gap:10px;margin-left:10px}.brand:hover{text-decoration:none}.brand img{height:34px}\n"
            + ".brand .word{font:900 22px/1 Georgia,serif;letter-spacing:.2em;color:#cfe0ff}.brand .sub{font:800 15px/1 inherit;color:var(--headc);text-shadow:2px 2px 0 #000;letter-spacing:.1em}\n"
            + ".menu{display:none}\n"
            + ".search{margin-left:auto;width:min(360px,40vw)}.search input{width:100%;padding:9px 12px 9px 34px;color:#fff;font:inherit;outline:none;"
            + "background:var(--well) no-repeat 10px 50%/14px url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 7 7' shape-rendering='crispEdges'%3E"
            + "%3Cpath fill='%23a4a6ba' d='M1 0h3v1H1zM0 1h1v3H0zM4 1h1v3H4zM1 4h3v1H1zM5 5h1v1H5zM6 6h1v1H6z'/%3E%3C/svg%3E\");"
            + "border:2px solid #000;box-shadow:inset 0 3px #00000070}.search input:focus{border-color:#fff}\n"
            + ".side{position:fixed;top:60px;bottom:0;left:0;width:var(--navw);overflow:auto;padding:10px 10px 40px;background:var(--nav);border-right:2px solid #000}\n"
            + ".edition{margin-left:12px;padding:3px 8px;font-size:12.5px;color:var(--muted)}.hero{flex-direction:column;gap:6px}"
            + ".hero-ed{color:#c9cbe0;text-shadow:1px 1px 0 #000;font-size:14px}.foot{color:var(--muted);text-align:center;font-size:13px;margin-top:20px}\n"
            + ".chev{margin-left:auto;width:7px;height:7px;border:solid currentColor;border-width:0 2px 2px 0;transform:rotate(-45deg);flex:none}"
            + ".cat.on>.catbtn .chev,.grp.on>.glink .chev{transform:rotate(45deg)}\n"
            + ".glink{display:flex;align-items:center;gap:6px;padding:3px 8px;color:var(--headc)!important;font-weight:700;font-size:13.5px;text-shadow:1px 1px 0 #000}"
            + ".glink .chev{margin-left:0;width:6px;height:6px}.grp>ul{display:none;list-style:none;padding:0 0 0 12px;margin:0}.grp.on>ul{display:block}\n"
            + ".ghead{color:var(--headc)}\n"
            + ".catbtn{width:100%;justify-content:flex-start;margin:0 0 4px;font-size:14px;padding:5px 10px 8px}.catbtn .ic{width:24px;height:24px;object-fit:contain}.catbtn .ic.flat{image-rendering:pixelated;width:16px;height:16px;margin:4px}\n"
            + ".cat>ul{display:none;list-style:none;margin:0 2px 8px;padding:4px 4px}\n"
            + ".cat.on ul{display:block}.cat.on .catbtn{background:var(--acc);top:2px;box-shadow:inset 0 2px #ffffff33;padding-bottom:7px;margin-bottom:10px}\n"
            + ".cat li a{display:flex;align-items:center;padding:2px 8px;color:#d0d2e2;font-size:13.5px;line-height:1.35}.cat li a:hover{background:#ffffff0c;text-decoration:none;color:#fff}\n"
            + ".cat li a.on{color:#fff;background:#00000040;box-shadow:inset 3px 0 var(--headc)}\n"
            + ".sp-dot{display:inline-block;width:7px;height:7px;background:var(--warn);border:1px solid #000;margin-left:auto}\n"
            + "main{margin-left:var(--navw);padding:76px clamp(14px,3vw,36px) 60px;max-width:calc(var(--navw) + 1000px)}\n"
            + ".page{background:var(--win);border:2px solid #000;padding:14px;box-shadow:0 4px 0 #00000066}\n"
            // Banners: the page's name over the stars, its picture turning on the right.
            + ".banner{position:relative;display:flex;align-items:center;gap:20px;min-height:150px;border:2px solid #000;padding:16px 20px;margin-bottom:18px;overflow:hidden}\n"
            + ".banner.short{min-height:100px}.banner.hero{justify-content:center;min-height:200px}.banner.hero img{width:min(620px,92%)}\n"
            + ".btext{flex:1;min-width:0}.btext .btn{margin-bottom:12px}\n"
            + "h1{font:800 clamp(28px,3.6vw,42px)/1.1 inherit;margin:0;color:#fff;text-shadow:3px 3px 0 #000}\n"
            + ".summary{margin:10px 0 0;color:#c9cbe0;font-size:17px;text-shadow:1px 1px 0 #000}.home-title{margin:6px 0 4px}.home-sum{margin-bottom:10px}\n"
            + ".bpic{width:150px;height:150px;object-fit:contain;flex:none;animation:bob 6s ease-in-out infinite;filter:drop-shadow(0 6px 0 #00000055)}\n"
            + ".bpic.small{width:80px;height:80px}.bpic.flat{image-rendering:pixelated;width:96px;height:96px}.bpic.veil{display:none}.page.revealed .bpic.veil{display:block}\n"
            + ".plinth{position:absolute;right:46px;bottom:14px;width:100px;height:8px;background:#00000055}\n"
            + "@keyframes bob{50%{transform:translateY(-6px)}}\n"
            + "h2{font:800 23px/1.25 inherit;margin:34px 0 10px;color:var(--headc);text-shadow:2px 2px 0 #000;padding-bottom:6px;border-bottom:2px solid #3a3c4e;box-shadow:0 2px #000}\n"
            + "h3{font-size:17px;margin:24px 0 6px;color:#fff;text-shadow:1px 1px 0 #000}\n"
            + ".body{max-width:880px}p{margin:0 0 12px}ul,ol{margin:0 0 14px;padding-left:24px}li{margin:4px 0}\n"
            + "ul>li::marker{content:'\\25A0  ';color:var(--headc);font-size:11px}ol>li::marker{color:var(--headc);font-weight:800}\n"
            + "strong{color:#fff}code{font:14px/1.4 Consolas,'Cascadia Mono',monospace;color:var(--code);background:#0e0f15;border:1px solid #000;padding:1px 5px}\n"
            + ".callout{display:flex;gap:12px;align-items:flex-start;margin:16px 0;padding:12px 14px 2px;border-left:6px solid}\n"
            + ".cic{width:24px;height:24px;image-rendering:pixelated;margin-top:2px}.callout .label{display:block;margin-bottom:4px;text-shadow:1px 1px 0 #000}\n"
            + ".callout.note{border-left-color:var(--note)}.callout.note .label{color:var(--note)}.callout.tip{border-left-color:var(--tip)}.callout.tip .label{color:var(--tip)}\n"
            + ".callout.warning{border-left-color:var(--warn)}.callout.warning .label{color:var(--warn)}\n"
            + ".table{overflow-x:auto;margin:14px 0 20px;border:2px solid #000}\n"
            + "table{border-collapse:collapse;width:100%;font-size:15px}th{text-align:left;background:var(--btn);color:#fff;text-shadow:1px 1px 0 #000;box-shadow:inset 0 2px var(--btnt);white-space:nowrap}\n"
            + "th,td{padding:8px 12px;border:1px solid #000;vertical-align:top}tr:nth-child(odd) td{background:#272834}tr:nth-child(even) td{background:#22232d}\n"
            + ".more{margin:10px 0}.more>summary{display:flex;justify-content:space-between;width:100%;list-style:none;font-size:15px}.more>summary::-webkit-details-marker{display:none}\n"
            + ".more>summary::after{content:'';width:10px;height:10px;border:solid #fff;border-width:0 3px 3px 0;transform:rotate(45deg) translate(-3px,-3px);flex:none}\n"
            + ".more[open]>summary{top:2px;box-shadow:inset 0 2px #ffffff22;padding-bottom:7px;margin-bottom:4px}.more[open]>summary::after{transform:rotate(-135deg) translate(-2px,-2px)}\n"
            + ".more-body{margin:-2px 3px 0;padding:12px 16px 4px}\n"
            + ".cmd{display:flex;align-items:center;gap:8px;margin:10px 0;padding:6px 6px 6px 12px;background:#0e0f15}\n"
            + ".cmd .slash{color:var(--headc);font:700 15px Consolas,monospace}.cmd code{background:none;border:0;padding:0;flex:1;overflow-x:auto;white-space:nowrap}\n"
            + ".see{margin-top:34px;padding-top:14px;border-top:2px solid #3a3c4e;box-shadow:inset 0 2px #000}.see-label{display:block;color:var(--muted);margin-bottom:8px}\n"
            + ".chips{display:flex;flex-wrap:wrap;gap:6px}.chip img{width:16px;height:16px;image-rendering:pixelated}\n"
            + ".broken{color:#ff6060}\n"
            + ".items{display:flex;flex-wrap:wrap;gap:10px 18px;margin:12px 0 18px}.item{display:flex;align-items:center;gap:10px;font-size:15px}\n"
            + ".slot{width:40px;height:40px;display:grid;place-items:center;background:#3a3b4a;border:2px solid #000;box-shadow:inset 2px 2px #1a1b24,inset -2px -2px #55576b}\n"
            + ".slot img{width:32px;height:32px;image-rendering:pixelated}\n"
            // Tiles: a page or category, its picture over the stars, its name under it.
            + ".tiles{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:10px;margin:6px 0 16px}\n"
            + ".tile{display:flex;flex-direction:column;align-items:stretch;padding:6px 6px 9px;gap:6px;text-align:center}.tile:active{padding-bottom:5px}\n"
            + ".tsky{position:relative;height:130px;border:2px solid #000;display:grid;place-items:center}.tpic{max-width:86%;max-height:118px;object-fit:contain;transition:transform .2s}\n"
            + ".tpic.flat{image-rendering:pixelated;width:64px;height:64px}.tile:hover .tpic{transform:scale(1.08) rotate(-3deg)}\n"
            + ".tsky .sp-dot{position:absolute;top:6px;right:6px}.veiled{font:900 30px monospace;color:#ff9a7a;letter-spacing:4px;text-shadow:2px 2px 0 #000;animation:flick .25s steps(2) infinite}\n"
            + "@keyframes flick{50%{letter-spacing:7px;opacity:.75}}\n"
            + ".tname{min-height:36px;display:grid;place-items:center;line-height:1.25;font-size:14px}.tname small{display:block;color:#b8bace;font-weight:400;margin-top:3px}\n"
            + ".cats .tsky{height:110px}\n"
            // Spoilers: scrambled until clicked.
            + ".spoiler{background:#101118;color:transparent;border:1px solid #000;cursor:pointer;background-image:repeating-linear-gradient(90deg,#3a3c55 0 3px,transparent 3px 5px,#2a2c40 5px 7px,transparent 7px 9px);"
            + "background-size:100% 6px;background-repeat:repeat-x;background-position:0 55%}.spoiler *{color:transparent!important;background:none!important;border-color:transparent!important}\n"
            + ".spoiler:hover{background-color:#262842}.spoiler.shown{background:#ffffff0a;color:inherit;cursor:auto;border-color:transparent}.spoiler.shown *{color:revert!important}\n"
            + ".gate{text-align:center;padding:26px 20px 28px;margin:0 0 20px}.gate-eye{width:56px;height:56px;image-rendering:pixelated;animation:bob 3s ease-in-out infinite}\n"
            + ".gate h2{border:0;box-shadow:none;margin:8px 0}.gate p{color:var(--muted);max-width:520px;margin:0 auto 16px}\n"
            + ".spoiled{display:none}.page.revealed .spoiled{display:block}.page.revealed .gate{display:none}\n"
            + ".pager{display:flex;justify-content:space-between;gap:12px;margin-top:36px}.pager .btn{flex:0 1 48%;flex-direction:column;align-items:flex-start;gap:4px;padding:10px 14px 13px}\n"
            + ".pager small{color:#c0c2d6;font-weight:400}.pager .next{align-items:flex-end;margin-left:auto}\n"
            + ".result{display:flex;width:100%;justify-content:flex-start;gap:12px;margin:0 0 6px;text-align:left}.result img{width:24px;height:24px;image-rendering:pixelated}\n"
            + ".result span{display:flex;flex-direction:column;gap:3px}.result small{color:#c0c2d6;font-weight:400}.result:first-of-type{background:var(--acc);box-shadow:inset 0 2px var(--acct),inset 0 -4px var(--accl)}\n"
            + ".rhead{color:var(--headc);text-shadow:2px 2px 0 #000;font-weight:800;margin:4px 0 12px}\n"
            + "@media (max-width:900px){.menu{display:inline-flex}.side{transform:translateX(-100%);transition:transform .2s;z-index:15}"
            + "body.nav-open .side{transform:none}main{margin-left:0}.brand img{height:24px}.bpic{width:96px;height:96px}}\n"
            + "@media print{.top,.side,.pager,.gate,.cmd button,.sky{display:none!important}main{margin:0;padding:0}.page{display:block!important;page-break-after:always}"
            + ".spoiled{display:block!important}}\n";

    private static final String JS = ""
            + "const $=s=>document.querySelector(s);\n"
            + "const seen=JSON.parse(localStorage.getItem('eternity-guide-revealed')||'[]');\n"
            + "function esc(s){return s.replace(/[&<>\"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;'}[c]));}\n"
            + "function show(){let id=decodeURIComponent(location.hash.slice(1))||HOME;let el=document.getElementById('page-'+id);if(!el)el=$('#page-404');\n"
            + " document.querySelectorAll('.page').forEach(p=>p.hidden=p!==el);if(seen.includes(id))el.classList.add('revealed');\n"
            + " const cat=el.dataset.cat||'';const top=cat.split(' / ')[0];document.querySelectorAll('.cat').forEach(c=>c.classList.toggle('on',c.dataset.cat===top));\n"
            + " document.querySelectorAll('.grp').forEach(g=>g.classList.toggle('on',cat===g.dataset.cat||cat.startsWith(g.dataset.cat+' / ')));\n"
            + " document.querySelectorAll('.cat li a').forEach(a=>a.classList.toggle('on',a.dataset.id===id));\n"
            + " const p=PAGES.find(p=>p.id===id);document.title=(p?p.t:id.startsWith('cat:')?id.slice(4):'')+(p||id.startsWith('cat:')?' · ':'')+'Eternity: The Guide';\n"
            + " document.body.classList.remove('nav-open');q.value='';window.scrollTo(0,0);}\n"
            + "function reveal(b){const el=b.closest('.page');el.classList.add('revealed');const id=el.id.slice(5);if(!seen.includes(id)){seen.push(id);localStorage.setItem('eternity-guide-revealed',JSON.stringify(seen));}}\n"
            + "function copy(b){const t=b.dataset.cmd;(navigator.clipboard?navigator.clipboard.writeText(t):Promise.reject()).catch(()=>{const a=document.createElement('textarea');a.value=t;document.body.appendChild(a);a.select();document.execCommand('copy');a.remove();});"
            + "b.textContent='Copied';setTimeout(()=>b.textContent='Copy',1200);}\n"
            + "function score(p,ws){let s=0;for(const w of ws){let v=0;const t=p.t.toLowerCase();if(t.startsWith(w))v+=40;else if(t.includes(w))v+=25;if(p.g.includes(w))v+=15;"
            + "if(p.s.toLowerCase().includes(w))v+=10;let i=p.x.indexOf(w),n=0;while(i>=0&&n<8){n++;i=p.x.indexOf(w,i+w.length);}v+=n;if(!v)return 0;s+=v;}return s;}\n"
            + "const q=$('#q'),R=$('#results');\n"
            + "function search(){const v=q.value.trim().toLowerCase();if(!v){R.hidden=true;show();return;}const ws=v.split(/\\s+/);\n"
            + " const hits=PAGES.map(p=>[score(p,ws),p]).filter(h=>h[0]>0).sort((a,b)=>b[0]-a[0]).slice(0,60);\n"
            + " document.querySelectorAll('.page').forEach(p=>p.hidden=p!==R);\n"
            + " R.innerHTML='<div class=\"rhead\">'+(hits.length?hits.length+(hits.length==1?' page matches':' pages match'):'Nothing matches')+' \"'+esc(q.value.trim())+'\"</div>'"
            + "+hits.map(h=>'<a class=\"btn result\" href=\"#'+h[1].id+'\">'+(h[1].i?'<img src=\"'+h[1].i+'\" alt=\"\">':'')+'<span><b>'+esc(h[1].t)+'</b><small>'+esc(h[1].c)+'  -  '+esc(h[1].s)+'</small></span></a>').join('');R.hidden=false;}\n"
            + "q.addEventListener('input',search);\n"
            + "q.addEventListener('keydown',e=>{if(e.key==='Enter'){const t=R.querySelector('a');if(t){location.hash=t.getAttribute('href');q.blur();}}else if(e.key==='Escape'){q.value='';search();q.blur();}});\n"
            + "document.addEventListener('keydown',e=>{if(e.key==='/'&&document.activeElement!==q){e.preventDefault();q.focus();}});\n"
            + "window.addEventListener('hashchange',show);show();\n";
}
