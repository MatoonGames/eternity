package com.matoon.eternity.client.gui;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.guide.Guide;
import com.matoon.eternity.guide.Guide.Block;
import com.matoon.eternity.guide.Guide.Page;
import com.matoon.eternity.guide.Guide.Span;
import com.matoon.eternity.guide.GuideHtml;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.IResource;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The guide, read in game (/eternity guide), dressed like the game's own menus: chunky panels
 * edged in black, buttons with a lip that press down, the game's lettering at its own size, and
 * the mod's night sky behind it all. A bar along the top (back, forward, home, search, save,
 * close), the categories down the side as buttons, and on the right either a category's pages
 * as tiles, each with its being or its item turning in 3D, or a page itself: its picture
 * turning in a starlit banner, then its text, tables, folding details, commands to copy or put
 * in the chat, and spoilers scrambled until you click them. It remembers where you were, what
 * you opened and what you chose to see until the game closes. Save writes the whole guide out
 * as one HTML file, with photographs of the models, and opens it in your browser.
 */
@SideOnly(Side.CLIENT)
public class GuiGuide extends GuiScreen {

    // The palette: the game's dark menus, tinted toward the mod's night, with its gold and violet.
    private static final int BLACK = 0x000000, WINDOW = 0x2B2C38, HEADER = 0x1B1C26, NAV = 0x22232E, WELL = 0x17181F;
    private static final int BTN = 0x484B60, BTN_HOVER = 0x585C76, BTN_TOP = 0x6A6E88, BTN_LIP = 0x23253A;
    private static final int ACC = 0x5B4FD0, ACC_HOVER = 0x6C61E2, ACC_TOP = 0x958CF5, ACC_LIP = 0x2B226E;
    private static final int GOLD = 0xD9A93E, GOLD_HOVER = 0xE8BC55, GOLD_TOP = 0xFFE08A, GOLD_LIP = 0x6E4F12;
    private static final int TEXT = 0xE9E9F0, MUTED = 0xA4A6BA, DIM = 0x6E7088, WHITE = 0xFFFFFF;
    private static final int LINK = 0xFFCF5A, LINK_HOVER = 0xFFF0B0, BROKEN = 0xFF6060, CODE = 0x9FE3FF, HEAD = 0xFFD36A;
    private static final int NOTE = 0x7FA8FF, TIP = 0x76E08E, WARN = 0xFF7A5A;
    private static final int ROW_A = 0x22232D, ROW_B = 0x272834, LINE = 0x3A3C4E;
    private static final int STYLE_NORMAL = 0, STYLE_ACCENT = 1, STYLE_GOLD = 2;

    private static final ResourceLocation LOGO = new ResourceLocation(Eternity.MODID, "textures/gui/guide_logo.png");
    private static final float LOGO_ASPECT = 333F / 1200F;
    private static final int TOP = 26, LH = 11;

    // What it remembers between openings.
    private static Guide guide;
    private static String loadError;
    private static final List<String> history = new ArrayList<>();
    private static int at = -1;
    private static final Set<String> revealedPages = new HashSet<>(), open = new HashSet<>(), shown = new HashSet<>(), expanded = new HashSet<>();
    private static final Map<String, Integer> scrolls = new HashMap<>();
    private static final Map<String, ItemStack> stacks = new HashMap<>();
    private static String lastSearch = "";

    // This opening.
    private int ticks, pageTicks;
    private long tickedAt = System.nanoTime();
    private int x0, y0, x1, y1, navW, cx0, cy0, cx1, cy1, colX, colW;
    private float scroll, scrollTo, navScroll;
    private int contentH, navH;
    private final List<El> els = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>(), chrome = new ArrayList<>();
    private int groups;
    private boolean dirty = true;
    private String laidFor = "";
    private GuiTextField search;
    private String status = "";
    private int statusTicks;
    private boolean dragging;
    private Hit hover;
    private int hoverOy;
    private float partial;

    /** Opens the guide: on a page if one is named, else where it was left, else at home. */
    public static void open(String id) {
        if ("save".equals(id)) {
            // /eternity guide save: write the file without reading it here first.
            GuiGuide gui = new GuiGuide();
            Minecraft mc = Minecraft.getMinecraft();
            mc.displayGuiScreen(gui);
            if (guide() != null) {
                gui.export();
            }
            return;
        }
        Guide g = guide();
        String target = id == null || id.isEmpty() ? null : id;
        if (target != null && g != null && target.startsWith("cat:")) {
            // A category, named loosely: matched without regard to case.
            String want = target.substring(4).trim();
            target = null;
            for (String c : g.categories) {
                if (c.equalsIgnoreCase(want)) {
                    target = "cat:" + c;
                }
            }
        } else if (target != null && g != null && g.page(target) == null) {
            // A loose name: the best search hit for it.
            List<Page> found = g.search(target.replace('.', ' ').replace('_', ' '));
            target = found.isEmpty() ? null : found.get(0).id;
        }
        if (target == null && at < 0) {
            target = "home";
        }
        if (target != null && (at < 0 || !target.equals(history.get(at)))) {
            push(target);
        }
        Minecraft.getMinecraft().displayGuiScreen(new GuiGuide());
    }

    private static Guide guide() {
        if (guide == null && loadError == null) {
            try {
                guide = Guide.load(GuiGuide::resource);
                for (String p : guide.problems) {
                    Eternity.LOG.warn("Guide: {}", p);
                }
            } catch (Exception e) {
                loadError = e.toString();
                Eternity.LOG.error("Could not read the guide", e);
            }
        }
        return guide;
    }

    /** A file among the game's resources (resource packs and every mod's assets), by its path from the jar root. */
    private static InputStream resource(String path) throws IOException {
        if (path.startsWith("assets/")) {
            String rest = path.substring(7);
            int slash = rest.indexOf('/');
            if (slash > 0) {
                try {
                    IResource r = Minecraft.getMinecraft().getResourceManager().getResource(new ResourceLocation(rest.substring(0, slash), rest.substring(slash + 1)));
                    return r.getInputStream();
                } catch (IOException | RuntimeException ignored) {
                    // Not there; try the class path.
                }
            }
        }
        return GuiGuide.class.getClassLoader().getResourceAsStream(path);
    }

    private static void push(String id) {
        while (history.size() > at + 1) {
            history.remove(history.size() - 1);
        }
        history.add(id);
        at = history.size() - 1;
    }

    // ---- Screen ----

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int margin = width > 500 ? 10 : 4;
        int w = Math.min(width - margin * 2, 900), h = Math.min(height - margin * 2, 560);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        x1 = x0 + w;
        y1 = y0 + h;
        navW = Math.max(104, Math.min(140, w / 4));
        cx0 = x0 + navW + 1;
        cy0 = y0 + TOP;
        cx1 = x1 - 1;
        cy1 = y1 - 1;
        int sw = Math.max(80, Math.min(150, w / 4));
        search = new GuiTextField(0, fontRenderer, x1 - 66 - sw + 14, y0 + 9, sw - 18, 10);
        search.setEnableBackgroundDrawing(false);
        search.setMaxStringLength(60);
        search.setText(lastSearch);
        search.setTextColor(WHITE);
        colX = cx0 + 10;
        colW = cx1 - cx0 - 20 - 8;
        dirty = true;
        if (guide() != null) {
            reveal();
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        lastSearch = search.getText();
        remember();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }

    @Override
    public void updateScreen() {
        ticks++;
        tickedAt = System.nanoTime();
        pageTicks++;
        search.updateCursorCounter();
        GuideModels.tick();
        if (statusTicks > 0) {
            statusTicks--;
        }
    }

    private String current() {
        return at >= 0 && at < history.size() ? history.get(at) : "home";
    }

    private String query() {
        return search == null ? "" : search.getText().trim();
    }

    private void go(String id) {
        if (guide == null || id == null) {
            return;
        }
        if (!query().isEmpty()) {
            search.setText("");
            search.setFocused(false);
        }
        if (id.equals(current())) {
            dirty = true;
            return;
        }
        if (!id.startsWith("cat:") && guide.page(id) == null) {
            say("There is no page called " + id + ".");
            return;
        }
        remember();
        push(id);
        arrive();
    }

    private void back() {
        if (at > 0) {
            remember();
            at--;
            arrive();
            click();
        }
    }

    private void forward() {
        if (at + 1 < history.size()) {
            remember();
            at++;
            arrive();
            click();
        }
    }

    /** Opens the side's tree down to wherever you now are. */
    private void reveal() {
        String c = currentCategory();
        if (c.isEmpty()) {
            return;
        }
        // One category open at a time, so the side stays short.
        expanded.removeIf(e -> !e.contains(" / ") && !e.equals(Guide.top(c)));
        expanded.add(Guide.top(c));
        if (!Guide.top(c).equals(c)) {
            expanded.add(c);
        }
    }

    private void remember() {
        scrolls.put(current(), (int) scrollTo);
    }

    private void arrive() {
        dirty = true;
        reveal();
        pageTicks = 0;
        Integer s = scrolls.get(current());
        scroll = scrollTo = s == null ? 0 : s;
    }

    private void click() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    private void say(String s) {
        status = s;
        statusTicks = 90;
    }

    /** The edition, short: "Eternity 2.0.0 for Minecraft 1.12.2 (Forge)" reads "MC 1.12.2 · 2.0.0". */
    private static String edition() {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Eternity ([0-9.]+) for Minecraft ([0-9.]+)").matcher(guide.edition);
        return m.find() ? "MC " + m.group(2) + " · v" + m.group(1) : guide.edition;
    }

    /** The category the open page belongs to, for lighting its button. */
    private String currentCategory() {
        String c = current();
        if (c.startsWith("cat:")) {
            return c.substring(4);
        }
        Page p = guide == null ? null : guide.page(c);
        return p == null ? "" : p.category;
    }

    // ---- Drawing primitives ----

    private static void fill(float ax, float ay, float bx, float by, int rgb, float a) {
        SpeakerPanel.rect(ax, ay, bx, by, rgb, a, rgb, a);
    }

    private static void fill(float ax, float ay, float bx, float by, int rgb) {
        fill(ax, ay, bx, by, rgb, 1F);
    }

    private static void outline(float ax, float ay, float bx, float by, int rgb) {
        fill(ax, ay, bx, ay + 1, rgb);
        fill(ax, by - 1, bx, by, rgb);
        fill(ax, ay, ax + 1, by, rgb);
        fill(bx - 1, ay, bx, by, rgb);
    }

    /**
     * A button in the game's manner: edged in black, a light line along its top, and a darker
     * lip under its face that it sinks into when pressed (or chosen).
     */
    private static void button(float ax, float ay, float bx, float by, int style, boolean hot, boolean down) {
        int face = style == STYLE_ACCENT ? (hot ? ACC_HOVER : ACC) : style == STYLE_GOLD ? (hot ? GOLD_HOVER : GOLD) : (hot ? BTN_HOVER : BTN);
        int top = style == STYLE_ACCENT ? ACC_TOP : style == STYLE_GOLD ? GOLD_TOP : BTN_TOP;
        int lip = style == STYLE_ACCENT ? ACC_LIP : style == STYLE_GOLD ? GOLD_LIP : BTN_LIP;
        if (down) {
            fill(ax, ay + 2, bx, by, BLACK);
            fill(ax + 1, ay + 3, bx - 1, by - 1, face);
            fill(ax + 1, ay + 3, bx - 1, ay + 4, top, 0.5F);
        } else {
            fill(ax, ay, bx, by, BLACK);
            fill(ax + 1, by - 3, bx - 1, by - 1, lip);
            fill(ax + 1, ay + 1, bx - 1, by - 3, face);
            fill(ax + 1, ay + 1, bx - 1, ay + 2, top);
        }
    }

    /** A sunken well: black edged, a shadow along its top. */
    private static void well(float ax, float ay, float bx, float by, int rgb) {
        fill(ax, ay, bx, by, BLACK);
        fill(ax + 1, ay + 1, bx - 1, by - 1, rgb);
        fill(ax + 1, ay + 1, bx - 1, ay + 2, 0x000000, 0.45F);
    }

    /** The mod's night, as the creative tab paints it: drifting nebulae and twinkling stars, a little darker towards the bottom. */
    private void stars(float ax, float ay, float bx, float by, int seed, float a) {
        CosmicSky.draw(ax, ay, bx, by, seed, a, 1F);
        SpeakerPanel.rect(ax, ay, bx, by, 0x000000, 0F, 0x05020C, 0.35F * a);
    }

    private void text(String s, float x, float y, int rgb, boolean shadow) {
        if (s.isEmpty()) {
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        if (shadow) {
            fontRenderer.drawStringWithShadow(s, Math.round(x), Math.round(y), rgb | 0xFF000000);
        } else {
            fontRenderer.drawString(s, Math.round(x), Math.round(y), rgb | 0xFF000000, false);
        }
        GlStateManager.disableTexture2D();
    }

    private void text2(String s, float x, float y, int rgb) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.pushMatrix();
        GlStateManager.translate(Math.round(x), Math.round(y), 0F);
        GlStateManager.scale(2F, 2F, 1F);
        fontRenderer.drawStringWithShadow(s, 0, 0, rgb | 0xFF000000);
        GlStateManager.popMatrix();
        GlStateManager.disableTexture2D();
    }

    private void flatItem(ItemStack st, float x, float y) {
        if (st.isEmpty()) {
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        try {
            itemRender.renderItemAndEffectIntoGUI(st, Math.round(x), Math.round(y));
        } catch (RuntimeException ignored) {
            // A modded item that won't draw here.
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableDepth();
        begin2d();
    }

    private void logo(float x, float y, float w, float h) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        mc.getTextureManager().bindTexture(LOGO);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0F);
        GlStateManager.scale(w / 256F, h / 256F, 1F);
        Gui.drawModalRectWithCustomSizedTexture(0, 0, 0, 0, 256, 256, 256, 256);
        GlStateManager.popMatrix();
        GlStateManager.disableTexture2D();
    }

    private static void begin2d() {
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private void scissor(int ax, int ay, int bx, int by) {
        int f = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(ax * f, mc.displayHeight - by * f, Math.max(0, (bx - ax) * f), Math.max(0, (by - ay) * f));
    }

    private static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /** Clears depth in a box (the scissor bounds the clear), so a 3D model draws clean there. */
    private void clearDepth(float ax, float ay, float bx, float by, int clipY0, int clipY1) {
        int top = Math.max(clipY0, (int) ay), bottom = Math.min(clipY1, (int) Math.ceil(by));
        if (bottom <= top) {
            return;
        }
        scissor((int) ax, top, (int) Math.ceil(bx), bottom);
        GlStateManager.depthMask(true);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    static ItemStack stack(String id) {
        if (id == null || id.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return stacks.computeIfAbsent(id, k -> {
            Item item = Item.getByNameOrId(k);
            if (item == null) {
                net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromName(k);
                if (b != null && b != net.minecraft.init.Blocks.AIR) {
                    item = Item.getItemFromBlock(b);
                }
            }
            return item == null || item == net.minecraft.init.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        });
    }

    // ---- The frame ----

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // The game is paused under the guide in single player, and a paused game hands every frame the same partial tick:
        // time the frames from our own ticks so the models still turn smoothly.
        partial = Math.min(1F, (System.nanoTime() - tickedAt) / 5.0E7F);
        guide();
        String key = current() + "|" + query() + "|" + colW;
        if (dirty || !key.equals(laidFor)) {
            laidFor = key;
            layout();
        }
        scroll += (scrollTo - scroll) * 0.5F;
        if (Math.abs(scrollTo - scroll) < 0.5F) {
            scroll = scrollTo;
        }

        begin2d();
        fill(0, 0, width, height, 0x000000, 0.6F);
        // The window, its top bar and its side.
        // The mod's own frame round the window: black, then a line of old gold with a diamond at each corner.
        fill(x0 - 4, y0 - 4, x1 + 4, y1 + 4, BLACK);
        SpeakerPanel.border(x0 - 3, y0 - 3, x1 + 3, y1 + 3, StoryJournal.ACCENT, 0.9F);
        fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, BLACK);
        fill(x0, y0, x1, y1, WINDOW);
        fill(x0, y0, x1, y0 + TOP - 1, HEADER);
        fill(x0, y0 + TOP - 1, x1, y0 + TOP, BLACK);
        fill(x0, y0 + TOP, x0 + navW, y1, NAV);
        fill(x0 + navW, y0 + TOP, x0 + navW + 1, y1, BLACK);
        fill(x0 - 2, y1 + 4, x1 + 6, y1 + 7, 0x000000, 0.4F);

        motes(x0 - 3, y0 - 3, x1 + 2, y1 + 2);
        float pulse = 0.5F + 0.5F * (float) Math.sin((ticks + partial) * 0.09F);
        for (int[] c : new int[][]{{x0 - 3, y0 - 3}, {x1 + 3, y0 - 3}, {x0 - 3, y1 + 3}, {x1 + 3, y1 + 3}}) {
            SpeakerPanel.diamond(c[0], c[1], 5F, BLACK, 1F);
            SpeakerPanel.diamond(c[0], c[1], 3.5F, StoryJournal.ACCENT, 1F);
            // A violet gem set in the gold, breathing.
            SpeakerPanel.diamond(c[0], c[1], 2F, 0x5A1E9A, 1F);
            SpeakerPanel.diamond(c[0], c[1], 1.2F, 0xD9A8FF, 0.35F + 0.65F * pulse);
        }
        chrome.clear();
        drawTopBar(mouseX, mouseY);
        drawNav(mouseX, mouseY);
        drawContent(mouseX, mouseY);
        drawToast();
        drawTooltip(mouseX, mouseY);
        GlStateManager.enableTexture2D();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /** Two motes of light chasing each other round the gold line of the frame, each with a fading tail, as round the creative tab. */
    private void motes(float ax, float ay, float bx, float by) {
        float w = bx - ax, h = by - ay, total = 2 * (w + h);
        float lead = (float) ((System.currentTimeMillis() % 14000L) / 14000D);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        for (int m = 0; m < 2; m++) {
            float head = (lead + m * 0.5F) % 1F * total;
            for (int i = 0; i < 70; i++) {
                float d = head - i, a = i == 0 ? 1F : (1F - i / 70F) * (1F - i / 70F) * 0.7F;
                d = (d % total + total) % total;
                float px, py;
                if (d < w) {
                    px = ax + d;
                    py = ay;
                } else if (d < w + h) {
                    px = bx;
                    py = ay + d - w;
                } else if (d < 2 * w + h) {
                    px = bx - (d - w - h);
                    py = by;
                } else {
                    px = ax;
                    py = by - (d - 2 * w - h);
                }
                fill((int) px, (int) py, (int) px + 1, (int) py + 1, 0xFFF0C0, a);
                if (i == 0) {
                    fill((int) px - 1, (int) py - 1, (int) px + 2, (int) py + 2, 0xFFE7A8, 0.45F);
                }
            }
        }
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    private boolean over(int mx, int my, float ax, float ay, float bx, float by) {
        return mx >= ax && mx < bx && my >= ay && my < by;
    }

    /** A button on the frame, with a label, an action and a hint. */
    private void frameButton(String label, int bx, int by, int bw, int bh, int style, int mx, int my, boolean enabled, Runnable action, String tip) {
        boolean hot = enabled && over(mx, my, bx, by, bx + bw, by + bh);
        boolean down = hot && Mouse.isButtonDown(0);
        if (enabled) {
            button(bx, by, bx + bw, by + bh, style, hot, down);
        } else {
            fill(bx, by, bx + bw, by + bh, BLACK);
            fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0x33354A);
        }
        int ty = by + (bh - 3 - 8) / 2 + (down ? 2 : 0);
        text(label, bx + (bw - fontRenderer.getStringWidth(label)) / 2F, ty, enabled ? WHITE : DIM, enabled);
        if (enabled) {
            chrome.add(new Hit(bx, by, bx + bw, by + bh, -1, action, tip));
        }
    }

    private void drawTopBar(int mx, int my) {
        int by = y0 + 4;
        frameButton("<", x0 + 4, by, 18, 18, STYLE_NORMAL, mx, my, at > 0, this::back, "Back");
        frameButton(">", x0 + 24, by, 18, 18, STYLE_NORMAL, mx, my, at + 1 < history.size(), this::forward, "Forward");
        frameButton("Home", x0 + 44, by, 36, 18, STYLE_NORMAL, mx, my, !"home".equals(current()), () -> go("home"), "The front page");
        int lh = 16, lw = (int) (lh / LOGO_ASPECT);
        int lx = x0 + 88;
        int searchLeft = search.x - 22;
        String version = guide != null && !guide.edition.isEmpty() ? edition() : "";
        if (lx + lw + 50 < searchLeft) {
            logo(lx, by + 1, lw, lh);
            text("GUIDE", lx + lw + 6, by + 5, HEAD, true);
            int vx = lx + lw + 12 + fontRenderer.getStringWidth("GUIDE");
            int vw = fontRenderer.getStringWidth(version) + 8;
            if (!version.isEmpty() && vx + vw < searchLeft) {
                // A tag for the edition, so it is plain which game this is written for.
                well(vx, by + 2, vx + vw, by + 16, WELL);
                text(version, vx + 4, by + 5, MUTED, false);
                chrome.add(new Hit(vx, by + 2, vx + vw, by + 16, -1, null, "This guide is written for " + guide.edition));
            }
        } else if (lx + 40 < searchLeft) {
            text("GUIDE", lx, by + 5, HEAD, true);
        }
        // The search field, sunk into the bar, with a little lens.
        int sx0 = search.x - 18, sx1 = search.x + search.width + 4;
        well(sx0, by, sx1, by + 18, WELL);
        if (search.isFocused()) {
            outline(sx0, by, sx1, by + 18, 0xFFFFFF);
        }
        fill(sx0 + 5, by + 4, sx0 + 10, by + 5, MUTED);
        fill(sx0 + 5, by + 10, sx0 + 10, by + 11, MUTED);
        fill(sx0 + 4, by + 5, sx0 + 5, by + 10, MUTED);
        fill(sx0 + 10, by + 5, sx0 + 11, by + 10, MUTED);
        fill(sx0 + 10, by + 11, sx0 + 12, by + 13, MUTED);
        fill(sx0 + 12, by + 13, sx0 + 14, by + 15, MUTED);
        GlStateManager.enableTexture2D();
        if (search.getText().isEmpty() && !search.isFocused()) {
            text("Search", search.x, search.y, DIM, false);
            GlStateManager.enableTexture2D();
        }
        search.drawTextBox();
        begin2d();
        chrome.add(new Hit(sx0, by, sx1, by + 18, -1, () -> search.setFocused(true), "Search the guide (Ctrl+F, or just type)"));
        frameButton("Save", x1 - 62, by, 36, 18, STYLE_ACCENT, mx, my, guide != null, this::export,
                "Save the whole guide as one HTML file and open it in your browser");
        frameButton("x", x1 - 22, by, 18, 18, STYLE_NORMAL, mx, my, true, () -> mc.displayGuiScreen(null), "Close (Esc)");
    }

    /**
     * The contents down the side: a button for each category, and under the open one its pages
     * and its groups (each a little dropdown of its own), packed close in a sunk well.
     */
    private void drawNav(int mx, int my) {
        int nx0 = x0 + 4, nx1 = x0 + navW - 4, ny0 = y0 + TOP + 1, ny1 = y1 - 1;
        if (guide == null) {
            return;
        }
        scissor(x0, ny0, x0 + navW, ny1);
        float y = ny0 + 4 - Math.round(navScroll);
        String chosen = currentCategory(), here = current();
        boolean searching = !query().isEmpty();
        List<float[]> icons = new ArrayList<>();
        List<String> iconIds = new ArrayList<>();
        for (String top : guide.tops()) {
            boolean on = !searching && Guide.top(chosen).equals(top);
            boolean isOpen = expanded.contains(top);
            boolean hot = over(mx, my, nx0, y, nx1, y + 19) && my >= ny0 && my < ny1;
            boolean down = on || hot && Mouse.isButtonDown(0);
            button(nx0, y, nx1, y + 19, on ? STYLE_ACCENT : STYLE_NORMAL, hot, down);
            int dy = down ? 2 : 0;
            icons.add(new float[]{nx0 + 2, y + 1 + dy});
            iconIds.add(icon(top));
            text(fontRenderer.trimStringToWidth(top, nx1 - nx0 - 32), nx0 + 21, y + 5 + dy, WHITE, true);
            chevron(nx1 - 10, y + 6 + dy, isOpen, WHITE);
            if (y + 19 > ny0 && y < ny1) {
                chrome.add(new Hit(nx0, Math.max(ny0, y), nx1, Math.min(ny1, y + 19), -1, () -> {
                    click();
                    if (expanded.contains(top) && Guide.top(currentCategory()).equals(top)) {
                        expanded.remove(top);
                    } else {
                        expanded.removeIf(e -> !e.contains(" / "));
                        expanded.add(top);
                        go("cat:" + top);
                    }
                }, null));
            }
            y += 20;
            if (!isOpen) {
                y += 1;
                continue;
            }
            // What is inside it: its own pages, then its groups.
            int n = guide.in(top).size();
            for (String g : guide.groups(top)) {
                n += 1 + (expanded.contains(g) ? guide.in(g).size() : 0);
            }
            well(nx0 + 2, y - 1, nx1 - 2, y + n * 11 + 4, 0x191A22);
            y += 2;
            for (Page p : guide.in(top)) {
                y = navRow(p.title, p.id, nx0 + 6, nx1, y, mx, my, ny0, ny1, p.id.equals(here), p.spoiler, false, false, null);
            }
            for (String g : guide.groups(top)) {
                boolean gOpen = expanded.contains(g);
                y = navRow(Guide.leaf(g), "cat:" + g, nx0 + 6, nx1, y, mx, my, ny0, ny1, here.equals("cat:" + g), false, true, gOpen, g);
                if (gOpen) {
                    for (Page p : guide.in(g)) {
                        y = navRow(p.title, p.id, nx0 + 14, nx1, y, mx, my, ny0, ny1, p.id.equals(here), p.spoiler, false, false, null);
                    }
                }
            }
            y += 6;
        }
        navH = (int) (y + navScroll - ny0) + 2;
        clearDepth(x0, ny0, x0 + navW, ny1, ny0, ny1);
        scissor(x0, ny0, x0 + navW, ny1);
        for (int i = 0; i < icons.size(); i++) {
            flatItem(stack(iconIds.get(i)), icons.get(i)[0], icons.get(i)[1]);
        }
        endScissor();
        int view = ny1 - ny0;
        navScroll = Math.max(0, Math.min(navScroll, Math.max(0, navH - view)));
    }

    /** One line in the side's tree: a page, or a group with its own little arrow. Returns the y under it. */
    private float navRow(String label, String target, float x, float x1, float y, int mx, int my, int clip0, int clip1, boolean on, boolean spoiler,
                         boolean group, boolean groupOpen, String groupName) {
        boolean hot = over(mx, my, x - 4, y, x1 - 2, y + 11) && my >= clip0 && my < clip1;
        if (on) {
            fill(x - 3, y, x1 - 3, y + 11, ACC, 0.55F);
            fill(x - 3, y, x - 1, y + 11, HEAD);
        } else if (hot) {
            fill(x - 3, y, x1 - 3, y + 11, 0xFFFFFF, 0.08F);
        }
        int room = (int) (x1 - x - (spoiler || group ? 14 : 6));
        if (group) {
            chevron(x, y + 3, groupOpen, HEAD);
            text(fontRenderer.trimStringToWidth(label, room - 8), x + 9, y + 2, HEAD, true);
        } else {
            text(fontRenderer.trimStringToWidth(label, room), x, y + 2, on || hot ? WHITE : 0xC6C8DA, false);
        }
        if (spoiler) {
            fill(x1 - 9, y + 4, x1 - 6, y + 7, WARN);
        }
        if (y + 11 > clip0 && y < clip1) {
            chrome.add(new Hit(x - 4, Math.max(clip0, y), x1 - 2, Math.min(clip1, y + 11), -1, () -> {
                click();
                if (group) {
                    if (expanded.contains(groupName) && current().equals(target)) {
                        expanded.remove(groupName);
                    } else {
                        expanded.add(groupName);
                        go(target);
                    }
                } else {
                    go(target);
                }
            }, null));
        }
        return y + 11;
    }

    /** A little arrow: pointing right when shut, down when open. */
    private static void chevron(float x, float y, boolean open, int rgb) {
        for (int i = 0; i < 4; i++) {
            if (open) {
                fill(x + i, y + i, x + 7 - i, y + i + 1, rgb);
            } else {
                fill(x + i, y - 1 + i, x + i + 1, y + 6 - i, rgb);
            }
        }
    }

    private String icon(String category) {
        String i = guide.categoryIcons.get(category);
        if (i != null) {
            return i;
        }
        for (Page p : guide.in(category)) {
            if (!p.icon.isEmpty()) {
                return p.icon;
            }
        }
        return "minecraft:book";
    }

    private void drawContent(int mx, int my) {
        int view = cy1 - cy0;
        int max = Math.max(0, contentH - view + 10);
        scrollTo = Math.max(0, Math.min(scrollTo, max));
        scroll = Math.max(0, Math.min(scroll, max));
        int oy = cy0 + 10 - Math.round(scroll);
        boolean inside = over(mx, my, cx0, cy0, cx1, cy1);
        Hit hot = null;
        if (inside) {
            for (Hit h : hits) {
                if (over(mx, my, h.x0, h.y0 + oy, h.x1, h.y1 + oy)) {
                    hot = h;
                }
            }
        }
        boolean mouseDown = Mouse.isButtonDown(0);
        scissor(cx0, cy0, cx1, cy1);
        for (El e : els) {
            float ey0 = e.y + oy, ey1 = e.y1 + oy;
            if (ey1 < cy0 || ey0 > cy1) {
                continue;
            }
            boolean lit = hot != null && e.group >= 0 && e.group == hot.group;
            switch (e.kind) {
                case El.FILL:
                    fill(e.x, ey0, e.x1, ey1, lit && e.hover >= 0 ? e.hover : e.color, e.alpha);
                    break;
                case El.OUTLINE:
                    outline(e.x, ey0, e.x1, ey1, lit && e.hover >= 0 ? e.hover : e.color);
                    break;
                case El.BUTTON:
                    button(e.x, ey0, e.x1, ey1, e.style, lit, e.down || lit && mouseDown);
                    break;
                case El.WELL:
                    well(e.x, ey0, e.x1, ey1, e.color);
                    break;
                case El.STARS:
                    stars(e.x, ey0, e.x1, ey1, e.seed, 1F);
                    break;
                case El.GALAXY:
                    CosmicSky.galaxy(e.gx, e.gy + ey0 - e.y, e.w, e.seed, e.alpha, e.x, ey0, e.x1, ey1);
                    break;
                case El.TEXT: {
                    int c = lit && e.hover >= 0 ? e.hover : e.color;
                    float dy = e.sinks && lit && mouseDown ? 2 : 0;
                    if (e.big) {
                        text2(e.text, e.x, ey0 + dy, c);
                    } else {
                        text(e.text, e.x, ey0 + dy, c, e.shadow);
                    }
                    if (lit && e.underline) {
                        fill(e.x, ey0 + 9, e.x + e.w, ey0 + 10, c);
                    }
                    break;
                }
                case El.ITEM:
                    clearDepth(e.x, ey0, e.x1, ey1, cy0, cy1);
                    scissor(cx0, cy0, cx1, cy1);
                    flatItem(e.stack, e.x, ey0 + (e.sinks && lit && mouseDown ? 2 : 0));
                    break;
                case El.MODEL: {
                    clearDepth(e.x, ey0, e.x1, ey1, cy0, cy1);
                    scissor((int) e.x, Math.max(cy0, (int) ey0), (int) Math.ceil(e.x1), Math.min(cy1, (int) Math.ceil(ey1)));
                    // At rest it sways, turned a little toward you; under the mouse it turns right round.
                    float t = ticks + partial;
                    float sway = (float) Math.sin(t * 0.025F + e.seed) * 30F;
                    float turn = lit ? (t - e.hoverStart) * 6F : 0F;
                    if (!lit) {
                        e.hoverStart = t;
                    }
                    net.minecraft.entity.Entity ent = GuideModels.entity(e.text);
                    if (ent == null || !GuideModels.drawEntity(ent, e.x, ey0, e.x1, ey1, 25F + sway + turn, partial)) {
                        GuideModels.drawItem(e.stack, e.x, ey0, e.x1, ey1, 20F + sway + turn);
                    }
                    begin2d();
                    scissor(cx0, cy0, cx1, cy1);
                    break;
                }
                case El.LOGO:
                    logo(e.x, ey0, e.x1 - e.x, e.y1 - e.y);
                    break;
                default:
                    break;
            }
        }
        endScissor();
        hover = hot != null && (hot.action != null || hot.tip != null) ? hot : null;
        hoverOy = oy;
        // The scroll bar: a sunk track and a button for a thumb.
        if (contentH > view) {
            int tx0 = cx1 - 8, tx1 = cx1 - 2;
            well(tx0, cy0 + 2, tx1, cy1 - 2, WELL);
            int track = view - 4;
            int bar = Math.max(18, (int) (track * (float) view / (contentH + 10)));
            int top = cy0 + 2 + (int) ((track - bar) * scroll / Math.max(1, max));
            button(tx0, top, tx1, top + bar, STYLE_NORMAL, dragging || over(mx, my, tx0, cy0, tx1, cy1), false);
        }
    }

    private void drawToast() {
        if (statusTicks <= 0 || status.isEmpty()) {
            return;
        }
        int w = Math.min(fontRenderer.getStringWidth(status) + 16, cx1 - cx0 - 20);
        int tx = cx0 + (cx1 - cx0 - w) / 2, ty = y0 + TOP + 6;
        float slide = Math.min(1F, (90 - statusTicks + partial) / 4F);
        ty -= (int) ((1F - slide) * 10);
        fill(tx, ty, tx + w, ty + 20, BLACK);
        fill(tx + 1, ty + 1, tx + w - 1, ty + 19, HEADER);
        fill(tx + 1, ty + 1, tx + 3, ty + 19, HEAD);
        text(fontRenderer.trimStringToWidth(status, w - 14), tx + 9, ty + 6, WHITE, true);
    }

    /** A tooltip in the same dress as the rest: a dark box edged in black. */
    private void drawTooltip(int mx, int my) {
        String tip = null;
        for (Hit h : chrome) {
            if (h.tip != null && over(mx, my, h.x0, h.y0, h.x1, h.y1)) {
                tip = h.tip;
            }
        }
        if (tip == null && hover != null) {
            tip = hover.tip;
        }
        if (tip == null || tip.isEmpty()) {
            return;
        }
        List<String> lines = new ArrayList<>();
        for (String part : tip.split("\n")) {
            lines.addAll(fontRenderer.listFormattedStringToWidth(part, 180));
        }
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, fontRenderer.getStringWidth(l));
        }
        int h = lines.size() * 10 + 6;
        int tx = mx + 10, ty = my + 4;
        if (tx + w + 10 > width) {
            tx = mx - w - 14;
        }
        if (ty + h > height) {
            ty = height - h - 2;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0F, 0F, 500F);
        fill(tx, ty, tx + w + 10, ty + h, BLACK);
        fill(tx + 1, ty + 1, tx + w + 9, ty + h - 1, 0x16171F, 0.97F);
        for (int i = 0; i < lines.size(); i++) {
            text(lines.get(i), tx + 5, ty + 4 + i * 10, i == 0 ? WHITE : MUTED, i == 0);
        }
        GlStateManager.popMatrix();
    }

    // ---- What gets laid out ----

    /** Something drawn on the page, in page space (y from the page top). */
    private static final class El {
        static final int TEXT = 0, FILL = 1, OUTLINE = 2, BUTTON = 3, WELL = 4, STARS = 5, ITEM = 6, MODEL = 7, LOGO = 8, GALAXY = 9;
        final int kind;
        float x, y, x1, y1, w, alpha = 1F, hoverStart, gx, gy;
        int color, hover = -1, group = -1, style, seed;
        String text = "";
        boolean underline, shadow, big, down, sinks;
        ItemStack stack = ItemStack.EMPTY;

        El(int kind) {
            this.kind = kind;
        }
    }

    /** Somewhere to click (page space for the page, screen space for the frame). */
    private static final class Hit {
        final float x0, y0, x1, y1;
        final int group;
        final Runnable action;
        final String tip;

        Hit(float x0, float y0, float x1, float y1, int group, Runnable action, String tip) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.group = group;
            this.action = action;
            this.tip = tip;
        }
    }

    private El el(int kind, float ax, float ay, float bx, float by) {
        El e = new El(kind);
        e.x = ax;
        e.y = ay;
        e.x1 = bx;
        e.y1 = by;
        els.add(e);
        return e;
    }

    private El fillEl(float ax, float ay, float bx, float by, int rgb) {
        El e = el(El.FILL, ax, ay, bx, by);
        e.color = rgb;
        return e;
    }

    private El label(String s, float x, float y, int rgb, boolean shadow) {
        El e = el(El.TEXT, x, y, x + fontRenderer.getStringWidth(s), y + 9);
        e.text = s;
        e.color = rgb;
        e.shadow = shadow;
        e.w = e.x1 - x;
        return e;
    }

    private El big(String s, float x, float y, int rgb) {
        El e = el(El.TEXT, x, y, x + fontRenderer.getStringWidth(s) * 2, y + 18);
        e.text = s;
        e.color = rgb;
        e.big = true;
        return e;
    }

    private El buttonEl(float ax, float ay, float bx, float by, int style, int group) {
        El e = el(El.BUTTON, ax, ay, bx, by);
        e.style = style;
        e.group = group;
        return e;
    }

    private El model(String spec, ItemStack item, float ax, float ay, float bx, float by, int group, int seed) {
        El e = el(El.MODEL, ax, ay, bx, by);
        e.text = spec == null ? "" : spec;
        e.stack = item;
        e.group = group;
        e.seed = seed;
        return e;
    }

    private void hit(float ax, float ay, float bx, float by, int group, Runnable action, String tip) {
        hits.add(new Hit(ax, ay, bx, by, group, action, tip));
    }

    /** A turning galaxy, {@code size} across, centred on (cx, cy), shown only inside the box (ax, ay)-(bx, by). */
    private El galaxyEl(float cx, float cy, float size, int seed, float alpha, float ax, float ay, float bx, float by) {
        El e = el(El.GALAXY, ax, ay, bx, by);
        e.gx = cx;
        e.gy = cy;
        e.w = size;
        e.seed = seed;
        e.alpha = alpha;
        return e;
    }

    /** Moves the element just laid to before the mark: for backgrounds sized by what is laid on them. */
    private El under(int mark, El e) {
        els.remove(els.size() - 1);
        els.add(mark, e);
        return e;
    }

    // ---- Laying out ----

    private void layout() {
        els.clear();
        hits.clear();
        groups = 0;
        dirty = false;
        float x = colX, w = colW, y = 0;
        if (guide == null) {
            flow(plain(loadError == null ? "Reading the guide..." : "The guide could not be read. " + loadError), x, y, w, WARN, -1, false, null);
            contentH = 40;
            return;
        }
        String q = query();
        String c = current();
        if (!q.isEmpty()) {
            y = results(q, x, y, w);
        } else if (c.startsWith("cat:")) {
            y = category(c.substring(4), x, y, w);
        } else {
            Page p = guide.page(c);
            if (p == null) {
                y = flow(plain("This page could not be found."), x, y, w, MUTED, -1, false, null);
            } else {
                y = page(p, x, y, w);
            }
        }
        contentH = (int) y + 10;
    }

    /** Whether a page's picture may be shown: not for story pages you haven't chosen to read. */
    private boolean veiled(Page p) {
        return p.spoiler && !revealedPages.contains(p.id);
    }

    private float page(Page p, float x, float y, float w) {
        if (p.id.equals("home")) {
            y = homeBanner(x, y, w);
        } else {
            y = banner(p, x, y, w);
        }
        if (veiled(p)) {
            y = gate(p, x, y, w);
        } else {
            y = blocks(p, p.blocks, x, Math.min(w, 640), y);
        }
        return pager(p, x, y + 8, w);
    }

    /** The front page's banner: the logo over the stars. */
    private float homeBanner(float x, float y, float w) {
        float h = Math.max(80, Math.min(130, w * 0.28F));
        el(El.STARS, x, y, x + w, y + h).seed = 11;
        // Two galaxies in the dark either side of the logo.
        galaxyEl(x + w * 0.11F, y + h * 0.55F, h * 1.5F, 2, 0.85F, x, y, x + w, y + h);
        galaxyEl(x + w * 0.89F, y + h * 0.4F, h * 1.2F, 3, 0.7F, x, y, x + w, y + h);
        el(El.OUTLINE, x, y, x + w, y + h).color = BLACK;
        float lw = Math.min(w - 20, (h - 16) / LOGO_ASPECT), lh = lw * LOGO_ASPECT;
        el(El.LOGO, x + (w - lw) / 2, y + (h - lh) / 2 - 4, x + (w - lw) / 2 + lw, y + (h - lh) / 2 + lh - 4);
        if (!guide.edition.isEmpty()) {
            String ed = "For " + guide.edition;
            label(ed, x + (w - fontRenderer.getStringWidth(ed)) / 2, y + h - 13, 0xC9CBE0, true);
        }
        return y + h + 10;
    }

    /** A page's banner: where it sits, its name large, what it is, and its picture turning on the right. */
    private float banner(Page p, float x, float y, float w) {
        float top = y;
        int mark = els.size();
        boolean picture = !veiled(p) && (!p.model.isEmpty() || !stack(p.icon).isEmpty());
        float pic = picture ? Math.min(140, w * 0.3F) : 0;
        float tw = w - pic - 20;
        // Back to the category, as a small button.
        String crumb = "< " + p.category;
        int g = groups++;
        float cw = fontRenderer.getStringWidth(crumb) + 12;
        buttonEl(x + 8, y + 7, x + 8 + cw, y + 23, STYLE_NORMAL, g);
        El t = label(crumb, x + 14, y + 11, WHITE, true);
        t.group = g;
        t.sinks = true;
        hit(x + 8, y + 7, x + 8 + cw, y + 23, g, () -> go("cat:" + p.category), "All of " + p.category);
        y += 30;
        // The title, two lines at most, at twice the size.
        List<String> lines = fontRenderer.listFormattedStringToWidth(p.title, (int) (tw / 2));
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            big(lines.get(i), x + 10, y, WHITE);
            y += 20;
        }
        if (!p.summary.isEmpty()) {
            y = flow(plain(p.summary), x + 10, y + 2, tw, 0xC9CBE0, -1, false, null);
        }
        float h = Math.max(y + 8 - top, pic + 16);
        under(mark, el(El.STARS, x, top, x + w, top + h)).seed = p.id.hashCode();
        if (picture) {
            // Off the picture's shoulder, where it isn't hidden behind it.
            El gal = galaxyEl(x + w - pic - 8 + pic * 0.05F, top + h * 0.42F, pic * 1.4F, p.id.hashCode(), 0.85F, x, top, x + w, top + h);
            els.remove(els.size() - 1);
            els.add(mark + 1, gal);
        }
        el(El.OUTLINE, x, top, x + w, top + h).color = BLACK;
        if (picture) {
            // A shadow for it to stand on.
            float px0 = x + w - pic - 8, py1 = top + h - 6;
            fillEl(px0 + 12, py1 - 3, px0 + pic - 12, py1, 0x000000).alpha = 0.35F;
            model(p.model, stack(p.icon), px0, top + 6, px0 + pic, py1 - 2, -1, p.id.hashCode());
        }
        return top + h + 10;
    }

    private float gate(Page p, float x, float y, float w) {
        float top = y;
        int mark = els.size();
        float gw = Math.min(w, 300), gx = x + (w - gw) / 2;
        model("", stack("minecraft:ender_eye"), gx + gw / 2 - 20, y + 8, gx + gw / 2 + 20, y + 48, -1, 3);
        y += 52;
        String head = "Story spoilers ahead";
        label(head, gx + (gw - fontRenderer.getStringWidth(head)) / 2, y, HEAD, true);
        y += 14;
        y = centred("This page walks through the story. Read it once you have played that far, or if you don't mind knowing.", gx + 10, y, gw - 20, MUTED);
        y += 6;
        String b = "Show the page";
        float bw = fontRenderer.getStringWidth(b) + 24, bx = gx + (gw - bw) / 2;
        int g = groups++;
        buttonEl(bx, y, bx + bw, y + 20, STYLE_GOLD, g);
        El t = label(b, bx + 12, y + 5, 0x2A1A00, false);
        t.group = g;
        t.sinks = true;
        hit(bx, y, bx + bw, y + 20, g, () -> {
            click();
            revealedPages.add(p.id);
            dirty = true;
        }, null);
        y += 30;
        El well = el(El.WELL, x, top, x + w, y);
        well.color = WELL;
        under(mark, well);
        return y + 8;
    }

    private float centred(String s, float x, float y, float w, int colour) {
        for (String line : fontRenderer.listFormattedStringToWidth(s, (int) w)) {
            label(line, x + (w - fontRenderer.getStringWidth(line)) / 2, y, colour, false);
            y += LH;
        }
        return y;
    }

    /** A category: its pages as tiles, each with its picture, then each of its groups the same way under a heading. */
    private float category(String c, float x, float y, float w) {
        List<Page> in = guide.in(c);
        List<Page> all = guide.under(c);
        float top = y;
        int mark = els.size();
        float ty = y + 10;
        if (!Guide.top(c).equals(c)) {
            // A group: a way back up to what it is part of.
            String parent = c.substring(0, c.lastIndexOf(" / "));
            String crumb = "< " + parent;
            int g = groups++;
            float cw = fontRenderer.getStringWidth(crumb) + 12;
            buttonEl(x + 8, y + 7, x + 8 + cw, y + 23, STYLE_NORMAL, g);
            El t = label(crumb, x + 14, y + 11, WHITE, true);
            t.group = g;
            t.sinks = true;
            hit(x + 8, y + 7, x + 8 + cw, y + 23, g, () -> go("cat:" + parent), null);
            ty = y + 30;
        }
        big(fontRenderer.trimStringToWidth(Guide.leaf(c), (int) ((w - 70) / 2)), x + 10, ty, WHITE);
        label(all.size() + (all.size() == 1 ? " page" : " pages"), x + 10, ty + 22, 0xC9CBE0, false);
        float h = ty + 40 - top;
        under(mark, el(El.STARS, x, top, x + w, top + h)).seed = c.hashCode();
        galaxyEl(x + w - 80, top + h / 2, Math.min(170, h * 2.6F), c.hashCode(), 0.85F, x, top, x + w, top + h);
        el(El.OUTLINE, x, top, x + w, top + h).color = BLACK;
        model("", stack(icon(c)), x + w - 56, top + 6, x + w - 10, top + h - 6, -1, c.hashCode());
        y += h + 10;
        y = tiles(in, x, y, w);
        for (String g : guide.groups(c)) {
            y += 4;
            int gg = groups++;
            El head = label(Guide.leaf(g) + "  >", x, y, HEAD, true);
            head.group = gg;
            head.hover = LINK_HOVER;
            head.underline = true;
            hit(x, y - 1, x + head.w, y + 10, gg, () -> go("cat:" + g), "All of " + Guide.leaf(g));
            fillEl(x, y + 11, x + w, y + 12, LINE);
            fillEl(x, y + 12, x + w, y + 13, BLACK).alpha = 0.6F;
            y = tiles(guide.in(g), x, y + 18, w);
        }
        return y;
    }

    private float tiles(List<Page> pages, float x, float y, float w) {
        int cols = Math.max(2, (int) ((w + 6) / 96));
        float gap = 6, tw = (float) Math.floor((w - gap * (cols - 1)) / cols), th = (float) Math.floor(tw * 0.72F) + 30;
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            float tx = x + (i % cols) * (tw + gap), ty = y + (i / cols) * (th + gap);
            tile(p, tx, ty, tx + tw, ty + th, i);
        }
        int rows = (pages.size() + cols - 1) / cols;
        return y + rows * (th + gap) + 4;
    }

    private void tile(Page p, float ax, float ay, float bx, float by, int seed) {
        int g = groups++;
        buttonEl(ax, ay, bx, by, STYLE_NORMAL, g);
        float wy1 = by - 26;
        el(El.STARS, ax + 3, ay + 3, bx - 3, wy1).seed = p.id.hashCode();
        el(El.OUTLINE, ax + 3, ay + 3, bx - 3, wy1).color = BLACK;
        if (veiled(p)) {
            String q = "§k???";
            label(q, (ax + bx) / 2 - fontRenderer.getStringWidth(q) / 2F, (ay + wy1) / 2 - 4, 0xFF9A7A, true);
        } else {
            model(p.model, stack(p.icon.isEmpty() ? icon(p.category) : p.icon), ax + 4, ay + 4, bx - 4, wy1 - 1, g, seed);
        }
        List<String> lines = fontRenderer.listFormattedStringToWidth(p.title, (int) (bx - ax - 8));
        float ly = lines.size() > 1 ? wy1 + 2 : wy1 + 7;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            String s = i == 1 && lines.size() > 2 ? fontRenderer.trimStringToWidth(lines.get(1), (int) (bx - ax - 14)) + ".." : lines.get(i);
            El t = label(s, (ax + bx) / 2 - fontRenderer.getStringWidth(s) / 2F, ly + i * 10, WHITE, true);
            t.group = g;
            t.sinks = true;
        }
        if (p.spoiler) {
            fillEl(bx - 9, ay + 6, bx - 5, ay + 10, BLACK);
            fillEl(bx - 8, ay + 7, bx - 6, ay + 9, WARN);
        }
        String id = p.id;
        hit(ax, ay, bx, by, g, () -> {
            click();
            go(id);
        }, p.title + "\n" + p.summary + (p.spoiler ? "\n§cStory spoilers" : ""));
    }

    /** What the search found: a row for each, best first. */
    private float results(String q, float x, float y, float w) {
        List<Page> found = guide.search(q);
        label(found.isEmpty() ? "Nothing matches \"" + q + "\"." : found.size() + (found.size() == 1 ? " page matches " : " pages match ") + "\"" + q + "\"",
                x, y + 2, HEAD, true);
        y += 16;
        for (int i = 0; i < found.size() && i < 60; i++) {
            Page p = found.get(i);
            int g = groups++;
            float rh = 30;
            buttonEl(x, y, x + w, y + rh, i == 0 ? STYLE_ACCENT : STYLE_NORMAL, g);
            El ic = el(El.ITEM, x + 6, y + 5, x + 22, y + 21);
            ic.stack = stack(p.icon.isEmpty() ? icon(p.category) : p.icon);
            ic.group = g;
            ic.sinks = true;
            El t = label(fontRenderer.trimStringToWidth(p.title, (int) w - 40), x + 28, y + 5, WHITE, true);
            t.group = g;
            t.sinks = true;
            El s = label(fontRenderer.trimStringToWidth(p.category + "  -  " + p.summary, (int) w - 40), x + 28, y + 16, 0xC0C2D6, false);
            s.group = g;
            s.sinks = true;
            String id = p.id;
            hit(x, y, x + w, y + rh, g, () -> {
                click();
                go(id);
            }, null);
            y += rh + 3;
        }
        return y;
    }

    private float pager(Page p, float x, float y, float w) {
        List<Page> in = guide.in(p.category);
        int i = in.indexOf(p);
        Page prev = i > 0 ? in.get(i - 1) : null, next = i >= 0 && i + 1 < in.size() ? in.get(i + 1) : null;
        if (prev == null && next == null) {
            return y;
        }
        float bw = (float) Math.floor((w - 6) / 2);
        if (prev != null) {
            pagerButton(prev, x, y, bw, "< Previous", false);
        }
        if (next != null) {
            pagerButton(next, x + w - bw, y, bw, "Next >", true);
        }
        return y + 34;
    }

    private void pagerButton(Page t, float x, float y, float w, String what, boolean right) {
        int g = groups++;
        buttonEl(x, y, x + w, y + 30, STYLE_NORMAL, g);
        String title = fontRenderer.trimStringToWidth(t.title, (int) w - 14);
        El a = label(what, right ? x + w - 7 - fontRenderer.getStringWidth(what) : x + 7, y + 5, 0xC0C2D6, false);
        a.group = g;
        a.sinks = true;
        El b = label(title, right ? x + w - 7 - fontRenderer.getStringWidth(title) : x + 7, y + 16, WHITE, true);
        b.group = g;
        b.sinks = true;
        String id = t.id;
        hit(x, y, x + w, y + 30, g, () -> {
            click();
            go(id);
        }, t.summary);
    }

    private float blocks(Page p, List<Block> blocks, float x, float w, float y) {
        for (Block b : blocks) {
            switch (b.kind) {
                case HEADING:
                    if (b.level == 1) {
                        y += 8;
                        y = flow(b.title, x, y, w, HEAD, -1, true, p);
                        fillEl(x, y, x + w, y + 1, LINE);
                        fillEl(x, y + 1, x + w, y + 2, BLACK).alpha = 0.6F;
                        y += 7;
                    } else {
                        y += 4;
                        y = flow(bold(b.title), x, y, w, WHITE, -1, true, p) + 3;
                    }
                    break;
                case PARAGRAPH:
                    y = flow(b.texts.get(0), x, y, w, TEXT, -1, false, p) + 5;
                    break;
                case BULLETS:
                case NUMBERED: {
                    int n = 0;
                    for (int i = 0; i < b.texts.size(); i++) {
                        int depth = b.depths.get(i);
                        float ix = x + depth * 10;
                        if (b.kind == Guide.Kind.NUMBERED && depth == 0) {
                            n++;
                            String num = n + ".";
                            label(num, ix + 9 - fontRenderer.getStringWidth(num), y, HEAD, true);
                        } else {
                            fillEl(ix + 2, y + 2, ix + 6, y + 6, BLACK);
                            fillEl(ix + 3, y + 3, ix + 5, y + 5, depth == 0 ? HEAD : MUTED);
                        }
                        y = flow(b.texts.get(i), ix + 12, y, w - (ix + 12 - x), TEXT, -1, false, p) + 2;
                    }
                    y += 3;
                    break;
                }
                case CALLOUT:
                    y = callout(p, b, x, y, w);
                    break;
                case TABLE:
                    y = table(p, b, x, y, w) + 7;
                    break;
                case DETAILS:
                    y = details(p, b, x, y, w);
                    break;
                case COMMAND:
                    y = command(b.code, x, y, w);
                    break;
                case SEE:
                    y = see(b, x, y, w);
                    break;
                case ITEMS:
                    y = items(b, x, y, w);
                    break;
                case CATEGORIES:
                    y = categoryTiles(p, colX, y, colW);
                    break;
                default:
                    break;
            }
        }
        return y;
    }

    private float callout(Page p, Block b, float x, float y, float w) {
        int colour = b.callout.equals("warning") ? WARN : b.callout.equals("tip") ? TIP : NOTE;
        String what = b.callout.equals("warning") ? "Warning" : b.callout.equals("tip") ? "Tip" : "Note";
        String pic = b.callout.equals("warning") ? "minecraft:tnt" : b.callout.equals("tip") ? "minecraft:torch" : "minecraft:book";
        int mark = els.size();
        float top = y;
        El ic = el(El.ITEM, x + 7, y + 5, x + 23, y + 21);
        ic.stack = stack(pic);
        label(what, x + 28, y + 6, colour, true);
        y += 18;
        for (List<Span> t : b.texts) {
            y = flow(t, x + 28, y, w - 34, TEXT, -1, false, p) + 2;
        }
        y = Math.max(y + 3, top + 28);
        El well = el(El.WELL, x, top, x + w, y);
        well.color = 0x1D1E28;
        under(mark, well);
        fillEl(x + 1, top + 1, x + 3, y - 1, colour);
        return y + 7;
    }

    private float details(Page p, Block b, float x, float y, float w) {
        String key = p.id + "#d" + b.index;
        boolean isOpen = open.contains(key);
        int g = groups++;
        float top = y;
        int mark = els.size();
        float hy = flow(bold(b.title), x + 8, y + 5, w - 30, WHITE, g, true, p);
        for (int i = mark; i < els.size(); i++) {
            els.get(i).sinks = true;
            if (isOpen) {
                els.get(i).y += 2;
                els.get(i).y1 += 2;
            }
        }
        float rowB = Math.max(hy + 4, y + 20);
        El btn = new El(El.BUTTON);
        btn.x = x;
        btn.y = top;
        btn.x1 = x + w;
        btn.y1 = rowB;
        btn.group = g;
        btn.down = isOpen;
        els.add(mark, btn);
        // The chevron: pointing down while shut, up once open.
        float chx = x + w - 14, chy = top + (rowB - top) / 2 - 3 + (isOpen ? 2 : 0);
        for (int r = 0; r < 4; r++) {
            int row = isOpen ? 3 - r : r;
            El c = fillEl(chx + r, chy + row, chx + 7 - r, chy + row + 1, WHITE);
            c.group = g;
            c.sinks = true;
        }
        hit(x, top, x + w, rowB, g, () -> {
            if (!open.remove(key)) {
                open.add(key);
            }
            click();
            dirty = true;
        }, isOpen ? null : "Click to open");
        y = rowB;
        if (isOpen) {
            int inner = els.size();
            float wellTop = y;
            y = blocks(p, b.children, x + 8, w - 16, y + 7);
            El well = el(El.WELL, x + 2, wellTop, x + w - 2, y + 2);
            well.color = 0x1D1E28;
            under(inner, well);
            y += 2;
        }
        return y + 5;
    }

    private float command(String cmd, float x, float y, float w) {
        float top = y;
        int mark = els.size();
        float bw = 34;
        float ty = flow(plain(cmd.startsWith("/") ? cmd.substring(1) : cmd), x + 14, y + 7, w - 22 - bw * 2 - 6, CODE, -1, false, null);
        label("/", x + 7, y + 7, HEAD, false);
        float bottom = Math.max(ty + 5, y + 23);
        El well = el(El.WELL, x, top, x + w, bottom);
        well.color = 0x0E0F15;
        under(mark, well);
        smallButton("Copy", x + w - bw * 2 - 6, top + 3, bw, STYLE_NORMAL, () -> {
            setClipboardString(cmd);
            say("Copied " + cmd);
        }, "Copy the command");
        smallButton("Chat", x + w - bw - 3, top + 3, bw, STYLE_ACCENT, () -> mc.displayGuiScreen(new GuiChat(cmd)),
                "Put the command in the chat box, ready to run");
        return bottom + 6;
    }

    private void smallButton(String s, float bx, float by, float bw, int style, Runnable action, String tip) {
        int g = groups++;
        buttonEl(bx, by, bx + bw, by + 17, style, g);
        El t = label(s, bx + (bw - fontRenderer.getStringWidth(s)) / 2, by + 3, WHITE, true);
        t.group = g;
        t.sinks = true;
        hit(bx, by, bx + bw, by + 17, g, () -> {
            click();
            action.run();
        }, tip);
    }

    private float see(Block b, float x, float y, float w) {
        y += 8;
        fillEl(x, y, x + w, y + 1, LINE);
        fillEl(x, y + 1, x + w, y + 2, BLACK).alpha = 0.6F;
        y += 8;
        label("See also", x, y, MUTED, false);
        y += 12;
        float cx = x, cy = y;
        for (String id : b.ids) {
            Page t = guide.page(id);
            if (t == null) {
                continue;
            }
            ItemStack st = stack(t.icon.isEmpty() ? icon(t.category) : t.icon);
            float cw = fontRenderer.getStringWidth(t.title) + 30;
            if (cx + cw > x + w && cx > x) {
                cx = x;
                cy += 25;
            }
            int g = groups++;
            buttonEl(cx, cy, cx + cw, cy + 22, STYLE_NORMAL, g);
            El ic = el(El.ITEM, cx + 4, cy + 2, cx + 20, cy + 18);
            ic.stack = st;
            ic.group = g;
            ic.sinks = true;
            El e = label(t.title, cx + 23, cy + 6, WHITE, true);
            e.group = g;
            e.sinks = true;
            hit(cx, cy, cx + cw, cy + 22, g, () -> {
                click();
                go(id);
            }, t.summary);
            cx += cw + 4;
        }
        return cy + 28;
    }

    /** Items as they sit in a slot, with their names. */
    private float items(Block b, float x, float y, float w) {
        float cx = x, cy = y;
        for (String id : b.ids) {
            ItemStack st = stack(id);
            String name = st.isEmpty() ? id : st.getDisplayName();
            float cw = fontRenderer.getStringWidth(name) + 32;
            if (cx + cw > x + w && cx > x) {
                cx = x;
                cy += 26;
            }
            El slot = el(El.WELL, cx, cy, cx + 22, cy + 22);
            slot.color = 0x3A3B4A;
            El ic = el(El.ITEM, cx + 3, cy + 3, cx + 19, cy + 19);
            ic.stack = st;
            label(name, cx + 26, cy + 7, WHITE, true);
            hit(cx, cy, cx + cw, cy + 22, -1, null, name + "\n" + id);
            cx += cw + 8;
        }
        return cy + 30;
    }

    private float categoryTiles(Page p, float x, float y, float w) {
        List<String> cats = new ArrayList<>();
        for (String c : guide.tops()) {
            if (!c.equals(Guide.top(p.category))) {
                cats.add(c);
            }
        }
        int cols = Math.max(2, (int) ((w + 6) / 110));
        float gap = 6, tw = (float) Math.floor((w - gap * (cols - 1)) / cols), th = (float) Math.floor(tw * 0.62F) + 30;
        for (int i = 0; i < cats.size(); i++) {
            String c = cats.get(i);
            float tx = x + (i % cols) * (tw + gap), ty = y + (i / cols) * (th + gap);
            int g = groups++;
            buttonEl(tx, ty, tx + tw, ty + th, STYLE_NORMAL, g);
            float wy1 = ty + th - 26;
            el(El.STARS, tx + 3, ty + 3, tx + tw - 3, wy1).seed = c.hashCode();
            el(El.OUTLINE, tx + 3, ty + 3, tx + tw - 3, wy1).color = BLACK;
            model("", stack(icon(c)), tx + 4, ty + 4, tx + tw - 4, wy1 - 1, g, i);
            String name = fontRenderer.trimStringToWidth(c, (int) tw - 8);
            El t = label(name, tx + tw / 2 - fontRenderer.getStringWidth(name) / 2F, wy1 + 3, WHITE, true);
            t.group = g;
            t.sinks = true;
            int n = guide.under(c).size();
            String count = n + (n == 1 ? " page" : " pages");
            El s = label(count, tx + tw / 2 - fontRenderer.getStringWidth(count) / 2F, wy1 + 13, 0xB8BACE, false);
            s.group = g;
            s.sinks = true;
            hit(tx, ty, tx + tw, ty + th, g, () -> {
                click();
                go("cat:" + c);
            }, null);
        }
        int rows = (cats.size() + cols - 1) / cols;
        return y + rows * (th + gap) + 6;
    }

    private float table(Page p, Block b, float x, float y, float w) {
        int cols = 0;
        for (List<List<Span>> r : b.rows) {
            cols = Math.max(cols, r.size());
        }
        if (cols == 0) {
            return y;
        }
        float[] natural = new float[cols], least = new float[cols];
        for (List<List<Span>> r : b.rows) {
            for (int c = 0; c < r.size(); c++) {
                float total = 0, longest = 0;
                for (Span s : r.get(c)) {
                    String t = guide.label(s);
                    String fmt = s.bold || r == b.rows.get(0) ? "§l" : "";
                    total += fontRenderer.getStringWidth(fmt + t);
                    for (String word : t.split(" ")) {
                        longest = Math.max(longest, fontRenderer.getStringWidth(fmt + word));
                    }
                }
                natural[c] = Math.max(natural[c], total + 12);
                least[c] = Math.max(least[c], Math.min(longest + 12, 96));
            }
        }
        float sumN = 0, sumL = 0;
        for (int c = 0; c < cols; c++) {
            least[c] = Math.max(least[c], 28);
            natural[c] = Math.max(natural[c], least[c]);
            sumN += natural[c];
            sumL += least[c];
        }
        float[] widths = new float[cols];
        for (int c = 0; c < cols; c++) {
            if (sumN <= w) {
                widths[c] = natural[c] + (w - sumN) * natural[c] / sumN;
            } else if (sumL <= w) {
                widths[c] = least[c] + (natural[c] - least[c]) * (w - sumL) / (sumN - sumL);
            } else {
                widths[c] = least[c] * w / sumL;
            }
            widths[c] = (float) Math.floor(widths[c]);
        }
        float top = y;
        // A header row with nothing in it is left out.
        int first = empty(b.rows.get(0)) ? 1 : 0;
        for (int r = first; r < b.rows.size(); r++) {
            List<List<Span>> row = b.rows.get(r);
            boolean head = r == 0;
            int mark = els.size();
            float rowTop = y, bottom = y;
            float cx = x;
            for (int c = 0; c < cols; c++) {
                if (c < row.size()) {
                    List<Span> cell = head ? bold(row.get(c)) : row.get(c);
                    bottom = Math.max(bottom, flow(cell, cx + 6, y + 5, widths[c] - 12, head ? WHITE : TEXT, -1, head, p));
                }
                cx += widths[c];
            }
            bottom += 3;
            under(mark, fillEl(x, rowTop, x + w, bottom, head ? BTN : r % 2 == 0 ? ROW_B : ROW_A));
            if (head) {
                fillEl(x, rowTop, x + w, rowTop + 1, BTN_TOP);
            }
            fillEl(x, bottom, x + w, bottom + 1, BLACK);
            y = bottom + 1;
        }
        // The lines between the columns.
        float cx = x;
        for (int c = 0; c < cols - 1; c++) {
            cx += widths[c];
            fillEl(cx - 1, top, cx, y, BLACK).alpha = 0.7F;
        }
        el(El.OUTLINE, x - 1, top - 1, x + w + 1, y).color = BLACK;
        return y;
    }

    private static boolean empty(List<List<Span>> row) {
        for (List<Span> cell : row) {
            for (Span s : cell) {
                if (!s.text.trim().isEmpty() || s.link != null) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- Text ----

    private static List<Span> plain(String s) {
        List<Span> out = new ArrayList<>();
        out.add(Guide.plainSpan(s));
        return out;
    }

    private static List<Span> bold(List<Span> in) {
        List<Span> out = new ArrayList<>();
        for (Span s : in) {
            out.add(Guide.boldSpan(s));
        }
        return out;
    }

    /**
     * Lays text into the width, word by word, and returns the y under its last line. A link
     * lights up as one and goes where it says; a spoiler stays scrambled in its dark box until
     * it is clicked.
     */
    private float flow(List<Span> spans, float x, float y, float w, int base, int group, boolean shadow, Page p) {
        float cx = x, cy = y;
        Map<Integer, Integer> spoilerGroups = new HashMap<>();
        for (Span s : spans) {
            String text = guide.label(s);
            if (text.isEmpty()) {
                continue;
            }
            boolean hidden = s.spoiler >= 0 && p != null && !shown.contains(p.id + "#s" + s.spoiler);
            String fmt = (s.bold ? "§l" : "") + (s.italic ? "§o" : "") + (hidden ? "§k" : "");
            boolean real = s.link != null && guide.page(s.link) != null;
            int colour = hidden ? 0x8A8CA6 : s.link != null ? (real ? LINK : BROKEN) : s.code ? CODE : base;
            int g = group;
            if (hidden) {
                g = spoilerGroups.computeIfAbsent(s.spoiler, k -> groups++);
            } else if (real) {
                g = groups++;
            }
            for (String tok : tokens(text)) {
                String word = tok.endsWith(" ") ? tok.substring(0, tok.length() - 1) : tok;
                float ww = fontRenderer.getStringWidth(fmt + word);
                float tw = fontRenderer.getStringWidth(fmt + tok);
                if (cx + ww > x + w && cx > x) {
                    cx = x;
                    cy += LH;
                    if (word.isEmpty()) {
                        continue;
                    }
                }
                // A word longer than the whole line is cut where it must be.
                while (ww > w && word.length() > 1) {
                    String part = fontRenderer.trimStringToWidth(fmt + word, (int) (x + w - cx));
                    part = part.substring(Math.min(part.length(), fmt.length()));
                    if (part.isEmpty()) {
                        part = word.substring(0, 1);
                    }
                    piece(fmt + part, cx, cy, fontRenderer.getStringWidth(fmt + part), colour, s, hidden, real, g, shadow, p);
                    word = word.substring(part.length());
                    tok = word + (tok.endsWith(" ") ? " " : "");
                    cx = x;
                    cy += LH;
                    ww = fontRenderer.getStringWidth(fmt + word);
                    tw = fontRenderer.getStringWidth(fmt + tok);
                }
                piece(fmt + word, cx, cy, ww, colour, s, hidden, real, g, shadow, p);
                cx += tw;
            }
        }
        return cy + LH;
    }

    private void piece(String s, float x, float y, float w, int colour, Span span, boolean hidden, boolean real, int g, boolean shadow, Page p) {
        if (w <= 0) {
            return;
        }
        if (hidden) {
            El box = fillEl(x - 1, y - 1, x + w + 2, y + 9, 0x101118);
            box.group = g;
            box.hover = 0x262842;
            El t = label(s, x, y, colour, false);
            t.group = g;
            t.hover = 0xC8CAE8;
            String key = p.id + "#s" + span.spoiler;
            hit(x - 1, y - 1, x + w + 2, y + 9, g, () -> {
                shown.add(key);
                dirty = true;
            }, "Story spoiler: click to show");
            return;
        }
        if (span.code) {
            fillEl(x - 1, y - 1, x + w + 1, y + 9, 0x0E0F15).alpha = 0.85F;
        }
        El e = label(s, x, y, colour, shadow || real);
        e.w = w;
        if (real) {
            e.group = g;
            e.hover = LINK_HOVER;
            e.underline = true;
            String target = span.link;
            Page t = guide.page(target);
            hit(x, y - 1, x + w, y + 10, g, () -> {
                click();
                go(target);
            }, t.title + (t.summary.isEmpty() ? "" : "\n" + t.summary));
        } else if (g >= 0) {
            e.group = g;
            e.hover = WHITE;
        }
    }

    /** Words, each with the space after it. */
    private static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == ' ') {
                out.add(s.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < s.length()) {
            out.add(s.substring(start));
        }
        return out;
    }

    // ---- Input ----

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (button == 3) {
            back();
            return;
        }
        if (button == 4) {
            forward();
            return;
        }
        search.mouseClicked(mouseX, mouseY, button);
        if (button != 0) {
            return;
        }
        for (Hit h : chrome) {
            if (h.action != null && over(mouseX, mouseY, h.x0, h.y0, h.x1, h.y1)) {
                h.action.run();
                return;
            }
        }
        if (over(mouseX, mouseY, cx1 - 9, cy0, cx1, cy1) && contentH > cy1 - cy0) {
            dragging = true;
            dragTo(mouseY);
            return;
        }
        if (over(mouseX, mouseY, cx0, cy0, cx1, cy1)) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (h.action != null && over(mouseX, mouseY, h.x0, h.y0 + hoverOy, h.x1, h.y1 + hoverOy)) {
                    h.action.run();
                    return;
                }
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        if (dragging) {
            dragTo(mouseY);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        dragging = false;
    }

    private void dragTo(int my) {
        int view = cy1 - cy0;
        float f = (my - cy0) / (float) view;
        scrollTo = scroll = Math.max(0, f * (contentH + 10) - view / 2F);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int step = wheel > 0 ? -1 : 1;
            if (mx < x0 + navW) {
                navScroll += step * 24;
            } else {
                scrollTo += step * 33;
            }
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        boolean ctrl = isCtrlKeyDown(), alt = Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
        if (key == Keyboard.KEY_ESCAPE) {
            if (!search.getText().isEmpty()) {
                search.setText("");
                search.setFocused(false);
                return;
            }
            if (search.isFocused()) {
                search.setFocused(false);
                return;
            }
            mc.displayGuiScreen(null);
            return;
        }
        if (ctrl && key == Keyboard.KEY_F) {
            search.setFocused(true);
            search.setCursorPositionEnd();
            search.setSelectionPos(0);
            return;
        }
        if (alt && key == Keyboard.KEY_LEFT) {
            back();
            return;
        }
        if (alt && key == Keyboard.KEY_RIGHT) {
            forward();
            return;
        }
        if (key == Keyboard.KEY_F5) {
            // Read the pages again: for whoever is writing them.
            guide = null;
            loadError = null;
            stacks.clear();
            guide();
            dirty = true;
            say(guide == null ? "The guide could not be read." : "Reloaded: " + guide.pages.size() + " pages" + (guide.problems.isEmpty() ? "" : ", "
                    + guide.problems.size() + " problems (see the log)"));
            return;
        }
        if (search.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                List<Page> found = guide == null ? new ArrayList<>() : guide.search(search.getText());
                if (!found.isEmpty()) {
                    go(found.get(0).id);
                }
                return;
            }
            String before = search.getText();
            search.textboxKeyTyped(c, key);
            if (!before.equals(search.getText())) {
                scroll = scrollTo = 0;
            }
            return;
        }
        if (key == Keyboard.KEY_BACK) {
            back();
            return;
        }
        if (key == Keyboard.KEY_HOME) {
            scrollTo = 0;
            return;
        }
        if (key == Keyboard.KEY_END) {
            scrollTo = contentH;
            return;
        }
        if (key == Keyboard.KEY_DOWN || key == Keyboard.KEY_UP) {
            scrollTo += key == Keyboard.KEY_DOWN ? 22 : -22;
            return;
        }
        if (key == Keyboard.KEY_NEXT || key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_SPACE) {
            scrollTo += (key == Keyboard.KEY_PRIOR ? -1 : 1) * (cy1 - cy0 - 30);
            return;
        }
        // Typing anything else starts a search.
        if (Character.isLetterOrDigit(c) && !ctrl) {
            search.setFocused(true);
            search.setText("");
            search.textboxKeyTyped(c, key);
            scroll = scrollTo = 0;
        }
    }

    // ---- Saving the guide as a file ----

    private void export() {
        if (guide == null) {
            return;
        }
        try {
            // Photographs of every page's model (or its item), and each category's item, for the file's banners and tiles.
            Map<String, String> art = new HashMap<>();
            for (Page p : guide.pages.values()) {
                String uri = GuideModels.photograph(p.model, stack(p.icon), 192);
                if (uri != null) {
                    art.put(p.id, uri);
                }
            }
            for (String c : guide.categories) {
                String uri = GuideModels.photograph("", stack(icon(c)), 128);
                if (uri != null) {
                    art.put("cat:" + c, uri);
                }
            }
            if (Boolean.TRUE.equals(net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment"))) {
                // In the dev workspace: keep the photographs as files too, for the build's copy of the guide (guide/art).
                File dir = new File(mc.gameDir, "guide-art");
                dir.mkdirs();
                for (Map.Entry<String, String> e : art.entrySet()) {
                    Files.write(new File(dir, GuideHtml.artFile(e.getKey())).toPath(),
                            java.util.Base64.getDecoder().decode(e.getValue().substring(e.getValue().indexOf(',') + 1)));
                }
            }
            String html = GuideHtml.render(guide, GuiGuide::resource, id -> {
                ItemStack st = stack(id);
                return st.isEmpty() ? null : st.getDisplayName();
            }, art::get);
            File file = new File(mc.gameDir, "eternity-guide.html");
            try (Writer w = new OutputStreamWriter(Files.newOutputStream(file.toPath()), StandardCharsets.UTF_8)) {
                w.write(html);
            }
            say("Saved eternity-guide.html in your game folder. Opening it...");
            try {
                org.lwjgl.Sys.openURL(file.toURI().toString());
            } catch (Throwable t) {
                say("Saved to " + file.getAbsolutePath());
            }
        } catch (Exception e) {
            Eternity.LOG.error("Could not save the guide", e);
            say("Could not save the guide: " + e.getMessage());
        }
    }
}
