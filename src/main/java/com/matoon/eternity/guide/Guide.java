package com.matoon.eternity.guide;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The guide, read from its pages (docs/GUIDE_FORMAT.md): every page with its blocks and their
 * inline spans, ready for either reader to lay out. Plain Java, with nothing of Minecraft in
 * it, so the build can export the HTML file without starting the game.
 */
public final class Guide {

    public static final String ROOT = "assets/eternity/guide/";

    /** Opens a file under the mod's resources (a path like {@code assets/eternity/guide/index.txt}), or null. */
    public interface Source {
        InputStream open(String path) throws IOException;
    }

    public final Map<String, Page> pages = new LinkedHashMap<>();
    /** Categories in the order their first page was read. */
    public final List<String> categories = new ArrayList<>();
    public final List<String> problems = new ArrayList<>();
    /** Which game and mod version the guide is written for, from index.txt. */
    public String edition = "";
    /** A picture for each category (an item id), from index.txt. */
    public final Map<String, String> categoryIcons = new LinkedHashMap<>();

    public static Guide load(Source source) throws IOException {
        Guide guide = new Guide();
        for (String file : lines(source, ROOT + "index.txt")) {
            file = file.trim();
            if (file.isEmpty() || file.startsWith("#")) {
                continue;
            }
            if (file.startsWith("edition:")) {
                guide.edition = file.substring(8).trim();
                continue;
            }
            if (file.startsWith("category:")) {
                // Fixes where a category sits in the sidebar, before any page names it, and its picture.
                String[] parts = file.substring(9).split("\\|");
                guide.categories.add(parts[0].trim());
                if (parts.length > 1) {
                    guide.categoryIcons.put(parts[0].trim(), parts[1].trim());
                }
                continue;
            }
            List<String> lines = lines(source, ROOT + file);
            if (lines.isEmpty()) {
                guide.problems.add(file + ": missing or empty");
            }
            guide.read(file, lines);
        }
        guide.finish();
        return guide;
    }

    private static List<String> lines(Source source, String path) throws IOException {
        List<String> out = new ArrayList<>();
        InputStream in = source.open(path);
        if (in == null) {
            return out;
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                out.add(s.replace("\t", "    "));
            }
        }
        if (!out.isEmpty() && out.get(0).startsWith("﻿")) {
            out.set(0, out.get(0).substring(1));
        }
        return out;
    }

    public Page page(String id) {
        return id == null ? null : pages.get(id);
    }

    /** Pages of a category, in their order. */
    public List<Page> in(String category) {
        List<Page> out = new ArrayList<>();
        for (Page p : pages.values()) {
            if (p.category.equals(category)) {
                out.add(p);
            }
        }
        return out;
    }

    /** A category's path splits on " / ": "The Story / Book I" is a group inside "The Story". This is the top. */
    public static String top(String category) {
        int at = category.indexOf(" / ");
        return at < 0 ? category : category.substring(0, at);
    }

    /** The last part of a category's path, as it reads inside its parent. */
    public static String leaf(String category) {
        int at = category.lastIndexOf(" / ");
        return at < 0 ? category : category.substring(at + 3);
    }

    /** The categories at the top of the tree, in order, that have pages somewhere under them. */
    public List<String> tops() {
        List<String> out = new ArrayList<>();
        for (String c : categories) {
            String t = top(c);
            if (!out.contains(t) && !under(t).isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    /** The groups directly inside a category, in order, that have pages. */
    public List<String> groups(String category) {
        List<String> out = new ArrayList<>();
        String prefix = category + " / ";
        for (String c : categories) {
            if (c.startsWith(prefix) && !c.substring(prefix.length()).contains(" / ") && !in(c).isEmpty()) {
                out.add(c);
            }
        }
        return out;
    }

    /** Every page in a category or any group inside it. */
    public List<Page> under(String category) {
        List<Page> out = new ArrayList<>();
        for (Page p : pages.values()) {
            if (p.category.equals(category) || p.category.startsWith(category + " / ")) {
                out.add(p);
            }
        }
        return out;
    }

    /** Pages matching a search, best first: the title counts most, then tags, the summary, the text. */
    public List<Page> search(String query) {
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<Page> hits = new ArrayList<>();
        Map<Page, Integer> score = new LinkedHashMap<>();
        for (Page p : pages.values()) {
            int s = 0;
            boolean all = true;
            for (String w : words) {
                if (w.isEmpty()) {
                    continue;
                }
                int ws = 0;
                String title = p.title.toLowerCase(Locale.ROOT);
                if (title.startsWith(w)) {
                    ws += 40;
                } else if (title.contains(w)) {
                    ws += 25;
                }
                if (p.tags.toLowerCase(Locale.ROOT).contains(w)) {
                    ws += 15;
                }
                if (p.summary.toLowerCase(Locale.ROOT).contains(w)) {
                    ws += 10;
                }
                String text = p.plain;
                int n = 0;
                for (int i = text.indexOf(w); i >= 0 && n < 8; i = text.indexOf(w, i + w.length())) {
                    n++;
                }
                ws += n;
                if (ws == 0) {
                    all = false;
                }
                s += ws;
            }
            if (all && s > 0) {
                score.put(p, s);
                hits.add(p);
            }
        }
        hits.sort((a, b) -> score.get(b) - score.get(a));
        return hits;
    }

    // ---- Reading ----

    private void read(String file, List<String> lines) {
        Page page = null;
        boolean header = false;
        List<String> body = new ArrayList<>();
        for (int i = 0; i <= lines.size(); i++) {
            String line = i < lines.size() ? lines.get(i) : null;
            if (line == null || line.startsWith("=== page:")) {
                if (page != null) {
                    page.blocks.addAll(parseBlocks(body, page));
                    add(file, page);
                }
                if (line == null) {
                    break;
                }
                page = new Page(line.substring("=== page:".length()).trim());
                header = true;
                body.clear();
                continue;
            }
            if (page == null) {
                continue;
            }
            if (header) {
                if (line.trim().equals("---")) {
                    header = false;
                    continue;
                }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    page.set(line.substring(0, colon).trim().toLowerCase(Locale.ROOT), line.substring(colon + 1).trim());
                }
                continue;
            }
            body.add(line);
        }
    }

    private void add(String file, Page page) {
        if (page.title.isEmpty()) {
            problems.add(file + ": page " + page.id + " has no title");
            page.title = page.id;
        }
        if (page.category.isEmpty()) {
            problems.add(file + ": page " + page.id + " has no category");
            page.category = "Other";
        }
        if (pages.containsKey(page.id)) {
            problems.add(file + ": page " + page.id + " is defined twice; the later one wins");
        }
        page.file = file;
        pages.put(page.id, page);
        if (!categories.contains(page.category)) {
            categories.add(page.category);
        }
    }

    private void finish() {
        // Keep each category together, in its own order; categories in the order they came.
        List<Page> all = new ArrayList<>(pages.values());
        List<Page> sorted = new ArrayList<>();
        for (String c : categories) {
            List<Page> in = new ArrayList<>();
            for (Page p : all) {
                if (p.category.equals(c)) {
                    in.add(p);
                }
            }
            in.sort((a, b) -> a.order - b.order);
            sorted.addAll(in);
        }
        pages.clear();
        for (Page p : sorted) {
            pages.put(p.id, p);
        }
        for (Page p : pages.values()) {
            StringBuilder sb = new StringBuilder();
            plain(p.blocks, sb);
            p.plain = sb.toString().toLowerCase(Locale.ROOT);
            for (String target : p.links) {
                if (!pages.containsKey(target)) {
                    problems.add(p.file + ": page " + p.id + " links to missing page " + target);
                }
            }
        }
    }

    private static void plain(List<Block> blocks, StringBuilder sb) {
        for (Block b : blocks) {
            if (b.title != null) {
                spans(b.title, sb);
            }
            for (List<Span> t : b.texts) {
                spans(t, sb);
            }
            for (List<List<Span>> row : b.rows) {
                for (List<Span> cell : row) {
                    spans(cell, sb);
                }
            }
            if (b.code != null) {
                sb.append(b.code).append(' ');
            }
            plain(b.children, sb);
        }
    }

    private static void spans(List<Span> spans, StringBuilder sb) {
        for (Span s : spans) {
            sb.append(s.text);
        }
        sb.append(' ');
    }

    // ---- Blocks ----

    private static List<Block> parseBlocks(List<String> lines, Page page) {
        List<List<Block>> stack = new ArrayList<>();
        stack.add(new ArrayList<>());
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            String t = line.trim();
            List<Block> out = stack.get(stack.size() - 1);
            if (t.isEmpty()) {
                i++;
                continue;
            }
            if (t.equals("+++")) {
                if (stack.size() > 1) {
                    stack.remove(stack.size() - 1);
                }
                i++;
                continue;
            }
            if (t.startsWith("+++ ")) {
                Block b = new Block(Kind.DETAILS);
                b.title = inline(t.substring(4).trim(), page);
                b.index = page.detailCount++;
                out.add(b);
                stack.add(b.children);
                i++;
                continue;
            }
            if (t.startsWith("#")) {
                int level = 0;
                while (level < t.length() && t.charAt(level) == '#') {
                    level++;
                }
                Block b = new Block(Kind.HEADING);
                b.level = Math.min(level, 3);
                b.title = inline(t.substring(level).trim(), page);
                out.add(b);
                i++;
                continue;
            }
            if (t.startsWith("@cmd ")) {
                Block b = new Block(Kind.COMMAND);
                b.code = t.substring(5).trim();
                out.add(b);
                i++;
                continue;
            }
            if (t.startsWith("@see ") || t.startsWith("@items ")) {
                boolean see = t.startsWith("@see ");
                Block b = new Block(see ? Kind.SEE : Kind.ITEMS);
                for (String id : t.substring(see ? 5 : 7).split(",")) {
                    if (!id.trim().isEmpty()) {
                        b.ids.add(id.trim());
                        if (see) {
                            page.links.add(id.trim());
                        }
                    }
                }
                out.add(b);
                i++;
                continue;
            }
            if (t.equals("@categories")) {
                out.add(new Block(Kind.CATEGORIES));
                i++;
                continue;
            }
            String callout = calloutPrefix(t);
            if (callout != null) {
                Block b = new Block(Kind.CALLOUT);
                b.callout = callout.equals(">") ? "note" : callout.equals("!>") ? "warning" : "tip";
                StringBuilder sb = new StringBuilder();
                while (i < lines.size() && callout.equals(calloutPrefix(lines.get(i).trim()))) {
                    String part = lines.get(i).trim().substring(callout.length()).trim();
                    if (part.isEmpty()) {
                        flushText(b, sb, page);
                    } else {
                        sb.append(sb.length() > 0 ? " " : "").append(part);
                    }
                    i++;
                }
                flushText(b, sb, page);
                out.add(b);
                continue;
            }
            if (t.startsWith("|")) {
                Block b = new Block(Kind.TABLE);
                while (i < lines.size() && lines.get(i).trim().startsWith("|")) {
                    List<String> cells = splitRow(lines.get(i).trim());
                    if (!isSeparator(cells)) {
                        List<List<Span>> row = new ArrayList<>();
                        for (String c : cells) {
                            row.add(inline(c.trim(), page));
                        }
                        b.rows.add(row);
                    }
                    i++;
                }
                out.add(b);
                continue;
            }
            if (isBullet(t) || isNumbered(t)) {
                boolean numbered = isNumbered(t);
                Block b = new Block(numbered ? Kind.NUMBERED : Kind.BULLETS);
                while (i < lines.size()) {
                    String l = lines.get(i);
                    String lt = l.trim();
                    if (lt.isEmpty()) {
                        // A blank line ends the list unless the list goes straight on after it.
                        if (i + 1 < lines.size() && (numbered ? isNumbered(lines.get(i + 1).trim()) : isBullet(lines.get(i + 1).trim()))) {
                            i++;
                            continue;
                        }
                        break;
                    }
                    if (numbered ? isNumbered(lt) : isBullet(lt)) {
                        int indent = l.length() - l.replaceAll("^\\s+", "").length();
                        String text = numbered ? lt.substring(lt.indexOf('.') + 1).trim() : lt.substring(2).trim();
                        b.texts.add(inline(text, page));
                        b.depths.add(indent >= 2 ? 1 : 0);
                        b.raw.add(text);
                    } else if (!b.raw.isEmpty() && (Character.isWhitespace(l.charAt(0)) || !isBlockStart(lt))) {
                        // A wrapped line carries on the item above it.
                        int last = b.raw.size() - 1;
                        b.raw.set(last, b.raw.get(last) + " " + lt);
                        b.texts.set(last, inline(b.raw.get(last), page));
                    } else {
                        break;
                    }
                    i++;
                }
                out.add(b);
                continue;
            }
            // A paragraph: lines up to the next blank line or the next block of another kind.
            StringBuilder sb = new StringBuilder();
            while (i < lines.size()) {
                String lt = lines.get(i).trim();
                if (lt.isEmpty() || (sb.length() > 0 && isBlockStart(lt))) {
                    break;
                }
                sb.append(sb.length() > 0 ? " " : "").append(lt);
                i++;
            }
            Block b = new Block(Kind.PARAGRAPH);
            b.texts.add(inline(sb.toString(), page));
            out.add(b);
        }
        return stack.get(0);
    }

    private static void flushText(Block b, StringBuilder sb, Page page) {
        if (sb.length() > 0) {
            b.texts.add(inline(sb.toString(), page));
            sb.setLength(0);
        }
    }

    private static String calloutPrefix(String t) {
        if (t.startsWith("!>")) {
            return "!>";
        }
        if (t.startsWith("?>")) {
            return "?>";
        }
        return t.startsWith(">") ? ">" : null;
    }

    private static boolean isBullet(String t) {
        return t.startsWith("- ") || t.startsWith("* ") && !t.startsWith("**");
    }

    private static boolean isNumbered(String t) {
        int d = 0;
        while (d < t.length() && Character.isDigit(t.charAt(d))) {
            d++;
        }
        return d > 0 && d < 4 && t.length() > d + 1 && t.charAt(d) == '.' && t.charAt(d + 1) == ' ';
    }

    private static boolean isBlockStart(String t) {
        return t.startsWith("#") || t.startsWith("|") || t.startsWith("+++") || t.startsWith("@") || calloutPrefix(t) != null
                || isBullet(t) || isNumbered(t);
    }

    /** A table row's cells: split on single bars, but not inside a link or on a spoiler's double bar. */
    private static List<String> splitRow(String row) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int link = 0;
        for (int i = 0; i < row.length(); i++) {
            char c = row.charAt(i);
            if (c == '\\' && i + 1 < row.length()) {
                cell.append(c).append(row.charAt(++i));
            } else if (row.startsWith("[[", i)) {
                link++;
                cell.append("[[");
                i++;
            } else if (row.startsWith("]]", i) && link > 0) {
                link--;
                cell.append("]]");
                i++;
            } else if (row.startsWith("||", i) && link == 0 && i > 0 && i + 2 < row.length()) {
                cell.append("||");
                i++;
            } else if (c == '|' && link == 0) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        // The bars at either end open and close the row, they are not cells.
        if (!cells.isEmpty() && cells.get(0).trim().isEmpty()) {
            cells.remove(0);
        }
        if (!cells.isEmpty() && cells.get(cells.size() - 1).trim().isEmpty()) {
            cells.remove(cells.size() - 1);
        }
        return cells;
    }

    private static boolean isSeparator(List<String> cells) {
        if (cells.isEmpty()) {
            return true;
        }
        for (String c : cells) {
            if (!c.trim().matches(":?-{2,}:?")) {
                return false;
            }
        }
        return true;
    }

    // ---- Inline ----

    /** A run of text written the same way. */
    public static final class Span {
        public final String text;
        public final boolean bold, italic, code;
        /** The page it links to, or null. */
        public final String link;
        /** Which of the page's spoilers it is part of, or -1. */
        public final int spoiler;

        Span(String text, boolean bold, boolean italic, boolean code, String link, int spoiler) {
            this.text = text;
            this.bold = bold;
            this.italic = italic;
            this.code = code;
            this.link = link;
            this.spoiler = spoiler;
        }
    }

    static List<Span> inline(String s, Page page) {
        List<Span> out = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        boolean bold = false, italic = false;
        int spoiler = -1;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                buf.append(s.charAt(i + 1));
                i += 2;
                continue;
            }
            if (s.startsWith("||", i)) {
                emit(out, buf, bold, italic, false, null, spoiler);
                spoiler = spoiler < 0 ? page.spoilerCount++ : -1;
                i += 2;
                continue;
            }
            if (s.startsWith("[[", i)) {
                int end = s.indexOf("]]", i + 2);
                if (end > 0) {
                    emit(out, buf, bold, italic, false, null, spoiler);
                    String inner = s.substring(i + 2, end);
                    int bar = inner.indexOf('|');
                    String target = (bar >= 0 ? inner.substring(0, bar) : inner).trim();
                    String label = bar >= 0 ? inner.substring(bar + 1).trim() : "";
                    page.links.add(target);
                    // An empty label is filled with the target's title once every page is read (see title()).
                    out.add(new Span(label, bold, italic, false, target, spoiler));
                    i = end + 2;
                    continue;
                }
            }
            if (c == '`') {
                int end = s.indexOf('`', i + 1);
                if (end > 0) {
                    emit(out, buf, bold, italic, false, null, spoiler);
                    out.add(new Span(s.substring(i + 1, end), bold, italic, true, null, spoiler));
                    i = end + 1;
                    continue;
                }
            }
            if (s.startsWith("**", i) && (bold ? i > 0 && s.charAt(i - 1) != ' ' : i + 2 < s.length() && s.charAt(i + 2) != ' ')) {
                emit(out, buf, bold, italic, false, null, spoiler);
                bold = !bold;
                i += 2;
                continue;
            }
            if (c == '*' && (italic ? i > 0 && s.charAt(i - 1) != ' ' : i + 1 < s.length() && s.charAt(i + 1) != ' ')
                    && !(i > 0 && Character.isLetterOrDigit(s.charAt(i - 1)) && !italic)) {
                emit(out, buf, bold, italic, false, null, spoiler);
                italic = !italic;
                i++;
                continue;
            }
            buf.append(c);
            i++;
        }
        emit(out, buf, bold, italic, false, null, spoiler);
        return out;
    }

    private static void emit(List<Span> out, StringBuilder buf, boolean bold, boolean italic, boolean code, String link, int spoiler) {
        if (buf.length() > 0) {
            out.add(new Span(buf.toString(), bold, italic, code, link, spoiler));
            buf.setLength(0);
        }
    }

    /** Plain text as a span, for writing that is not from a page. */
    public static Span plainSpan(String text) {
        return new Span(text, false, false, false, null, -1);
    }

    /** The same span, made bold. */
    public static Span boldSpan(Span s) {
        return new Span(s.text, true, s.italic, s.code, s.link, s.spoiler);
    }

    /** What a link reads as: its own label, or else the title of the page it goes to. */
    public String label(Span s) {
        if (s.link == null || !s.text.isEmpty()) {
            return s.text;
        }
        Page p = pages.get(s.link);
        return p != null ? p.title : s.link;
    }

    // ---- The model ----

    public enum Kind { HEADING, PARAGRAPH, BULLETS, NUMBERED, CALLOUT, TABLE, DETAILS, COMMAND, SEE, ITEMS, CATEGORIES }

    public static final class Block {
        public final Kind kind;
        public int level;
        /** A heading's text, or a detail block's title. */
        public List<Span> title;
        /** A paragraph (one), a callout's paragraphs, or list items. */
        public final List<List<Span>> texts = new ArrayList<>();
        /** For list items: 0, or 1 when nested. */
        public final List<Integer> depths = new ArrayList<>();
        final List<String> raw = new ArrayList<>();
        public final List<List<List<Span>>> rows = new ArrayList<>();
        public final List<Block> children = new ArrayList<>();
        public final List<String> ids = new ArrayList<>();
        public String callout, code;
        /** A detail block's number in its page, for remembering which are open. */
        public int index;

        Block(Kind kind) {
            this.kind = kind;
        }
    }

    public static final class Page {
        public final String id;
        public String title = "", category = "", icon = "", summary = "", tags = "", file = "";
        /** What to show turning in 3D: an entity id with setters after it ({@code eternity:norse setLook=9}); else the icon is shown. */
        public String model = "";
        public int order = 100;
        public boolean spoiler;
        public final List<Block> blocks = new ArrayList<>();
        final List<String> links = new ArrayList<>();
        public String plain = "";
        int spoilerCount, detailCount;

        Page(String id) {
            this.id = id;
        }

        void set(String key, String value) {
            switch (key) {
                case "title": title = value; break;
                case "category": category = value; break;
                case "icon": icon = value; break;
                case "model": model = value; break;
                case "summary": summary = value; break;
                case "tags": tags = value; break;
                case "order":
                    try {
                        order = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {
                    }
                    break;
                case "spoiler": spoiler = value.equalsIgnoreCase("true"); break;
                default: break;
            }
        }

        public List<String> links() {
            return Collections.unmodifiableList(links);
        }
    }
}
