package com.matoon.eternity.client.gui;

import com.matoon.eternity.entity.EntitySynthezoid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderEntity;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The look the synthezoid screens share (the Regeneration Cradle's, the Synthezoid Terminal's, the link's window, the
 * power menu): dark glass cut at its corners, a hairline of the screen's light round it, brackets at its corners and a
 * ruler along its foot, motes drifting up it; sections recessed into it, titled; sockets with ticks at their corners
 * that glow when something is in them; cut-cornered buttons; segmented gauges; traces of light running between things.
 * Writing is full size; three-quarter size only for the smallest annotations.
 * <p>
 * Drawing: the fills go into a buffer of our own and are drawn together, as one, when anything else needs the screen
 * (writing, an item, a glow of another kind, a change of matrix or clip) or at {@link #end}; between {@link #begin} and
 * {@link #end} that is all the batching there is, outside them each fill is drawn at once. Soft glows are batched the
 * same way, additively, in their own run.
 */
@SideOnly(Side.CLIENT)
final class SynthUi {

    static final int INK = 0xFF05080B, WHITE = 0xFFF2FBFF, GREY = 0xFF4A5560;
    static final int SECTION_TOP = 18;

    /** Each body's (then each stone's, then the Solar Gem's) main light, as 1.20's {@code SynthFx} palettes have it. */
    private static final int[] PALETTE = {0xFFFFCC4C, 0xFFCCE5FF, 0xFFFF3814, 0xFF40A8FF, 0xFFFF8C1A, 0xFFF2262E, 0xFF33F273, 0xFFBF40FF,
            0xFFFFD926, 0xFFFFB829};

    private static final BufferBuilder BUF = new BufferBuilder(262144);
    private static final WorldVertexBufferUploader UPLOADER = new WorldVertexBufferUploader();
    private static final int NONE = 0, FILLS = 1, GLOWS = 2;
    private static int mode = NONE, depth;

    private SynthUi() {
    }

    static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    static FontRenderer font() {
        return Minecraft.getMinecraft().fontRenderer;
    }

    /** A synthezoid's light by palette index ({@code EntitySynthezoid#palette}). */
    static int palette(int index) {
        return PALETTE[MathHelper.clamp(index, 0, PALETTE.length - 1)];
    }

    static int variantColour(EntitySynthezoid.Variant variant) {
        return palette(variant.ordinal());
    }

    // ------------------------------------------------------------------ batching

    /** Fills from here to {@link #end} are drawn together. Nests. */
    static void begin() {
        depth++;
    }

    static void end() {
        depth = Math.max(0, depth - 1);
        if (depth == 0) {
            flush();
        }
    }

    /** Draws what is waiting. */
    static void flush() {
        if (mode == NONE) {
            return;
        }
        BUF.finishDrawing();
        UPLOADER.draw(BUF);
        if (mode == GLOWS) {
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        } else {
            GlStateManager.enableTexture2D();
        }
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mode = NONE;
    }

    private static BufferBuilder buffer(int want) {
        if (mode != want) {
            flush();
            GlStateManager.enableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.color(1F, 1F, 1F, 1F);
            if (want == FILLS) {
                GlStateManager.disableTexture2D();
                GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                GlStateManager.shadeModel(GL11.GL_SMOOTH);
                BUF.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            } else {
                GlStateManager.enableTexture2D();
                mc().getTextureManager().bindTexture(EternityTabArt.glow());
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                BUF.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            }
            mode = want;
        }
        return BUF;
    }

    private static void after() {
        if (depth == 0) {
            flush();
        }
    }

    // ------------------------------------------------------------------ fills

    static void fill(int x1, int y1, int x2, int y2, int colour) {
        gradient(x1, y1, x2, y2, colour, colour);
    }

    static void fill(float x1, float y1, float x2, float y2, int colour) {
        quad(x1, y1, x2, y2, colour, colour);
        after();
    }

    /** A rect, its colour running from {@code top} to {@code bottom}. */
    static void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        quad(x1, y1, x2, y2, top, bottom);
        after();
    }

    private static void quad(float x1, float y1, float x2, float y2, int top, int bottom) {
        if (x1 == x2 || y1 == y2 || (top >>> 24) == 0 && (bottom >>> 24) == 0) {
            return;
        }
        float l = Math.min(x1, x2), r = Math.max(x1, x2), t = Math.min(y1, y2), b = Math.max(y1, y2);
        BufferBuilder buf = buffer(FILLS);
        int ta = top >>> 24, tr = top >> 16 & 255, tg = top >> 8 & 255, tb = top & 255;
        int ba = bottom >>> 24, br = bottom >> 16 & 255, bg = bottom >> 8 & 255, bb = bottom & 255;
        buf.pos(r, t, 0D).color(tr, tg, tb, ta).endVertex();
        buf.pos(l, t, 0D).color(tr, tg, tb, ta).endVertex();
        buf.pos(l, b, 0D).color(br, bg, bb, ba).endVertex();
        buf.pos(r, b, 0D).color(br, bg, bb, ba).endVertex();
    }

    /** A soft glow of a colour, added onto what is under it. */
    static void glow(float cx, float cy, float radius, int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 0.5F) {
            return;
        }
        BufferBuilder buf = buffer(GLOWS);
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, a = (int) (Math.min(1F, alpha) * 255F);
        float x0 = cx - radius, y0 = cy - radius, x1 = cx + radius, y1 = cy + radius;
        buf.pos(x0, y1, 0D).tex(0D, 1D).color(r, g, b, a).endVertex();
        buf.pos(x1, y1, 0D).tex(1D, 1D).color(r, g, b, a).endVertex();
        buf.pos(x1, y0, 0D).tex(1D, 0D).color(r, g, b, a).endVertex();
        buf.pos(x0, y0, 0D).tex(0D, 0D).color(r, g, b, a).endVertex();
        after();
    }

    // ------------------------------------------------------------------ matrix, clip

    static void push() {
        flush();
        GlStateManager.pushMatrix();
    }

    static void pop() {
        flush();
        GlStateManager.popMatrix();
    }

    static void translate(float x, float y, float z) {
        flush();
        GlStateManager.translate(x, y, z);
    }

    static void scale(float x, float y) {
        flush();
        GlStateManager.scale(x, y, 1F);
    }

    /** Clips what follows to a box in GUI pixels (untransformed). */
    static void scissor(int x1, int y1, int x2, int y2) {
        flush();
        Minecraft mc = mc();
        int f = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x1 * f, mc.displayHeight - y2 * f, Math.max(0, x2 - x1) * f, Math.max(0, y2 - y1) * f);
    }

    static void noScissor() {
        flush();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    // ------------------------------------------------------------------ items, bodies

    static void item(ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        flush();
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        mc().getRenderItem().renderItemAndEffectIntoGUI(stack, x, y);
        mc().getRenderItem().renderItemOverlayIntoGUI(font(), stack, x, y, null);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
    }

    /** An item drawn as a picture of what goes somewhere, without its glint or count. */
    static void fakeItem(ItemStack stack, int x, int y) {
        flush();
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        mc().getRenderItem().renderItemIntoGUI(stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
    }

    /**
     * A body standing at {@code (x, y)}, turned toward the pointer (relative offsets, as vanilla's inventory passes
     * them). Returns false if nothing could draw it (no renderer for it yet).
     */
    static boolean body(EntityLivingBase entity, int x, int y, int scale, float lookX, float lookY) {
        Render<?> render = mc().getRenderManager().getEntityRenderObject(entity);
        if (render == null || render instanceof RenderEntity) {
            return false;
        }
        flush();
        GlStateManager.enableDepth();
        GlStateManager.color(1F, 1F, 1F, 1F);
        try {
            GuiInventory.drawEntityOnScreen(x, y, scale, lookX, lookY, entity);
        } catch (RuntimeException ignored) {
            // A model not ready this frame.
        }
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.enableTexture2D();
        return true;
    }

    // ------------------------------------------------------------------ shapes

    /**
     * A box with its top-left and bottom-right corners cut {@code a} pixels in and the other two {@code b}, its colour
     * running from {@code top} to {@code bottom}.
     */
    static void cut(int x, int y, int w, int h, int a, int b, int top, int bottom) {
        begin();
        for (int i = 0; i < h; i++) {
            int l = Math.max(0, Math.max(a - i, b - (h - 1 - i))), r = Math.max(0, Math.max(b - i, a - (h - 1 - i)));
            fill(x + l, y + i, x + w - r, y + i + 1, h <= 1 ? top : mix(top, bottom, i / (float) (h - 1)));
        }
        end();
    }

    /** The edge of such a box, a pixel wide. */
    static void edge(int x, int y, int w, int h, int a, int b, int colour) {
        begin();
        for (int i = 0; i < h; i++) {
            int l = x + Math.max(0, Math.max(a - i, b - (h - 1 - i))), r = x + w - Math.max(0, Math.max(b - i, a - (h - 1 - i)));
            if (i == 0 || i == h - 1) {
                fill(l, y + i, r, y + i + 1, colour);
            } else {
                fill(l, y + i, l + 1, y + i + 1, colour);
                fill(r - 1, y + i, r, y + i + 1, colour);
            }
        }
        end();
    }

    /** A filled diamond. */
    static void diamond(int cx, int cy, int r, int colour) {
        begin();
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            fill(cx - half, cy + i, cx + half + 1, cy + i + 1, colour);
        }
        end();
    }

    /** An ellipse of light, drawn as a ring of points. */
    static void ellipse(int cx, int cy, int rx, int ry, int colour) {
        begin();
        int steps = Math.max(8, rx * 4);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2D * i / steps;
            int px = cx + (int) Math.round(Math.cos(a) * rx), py = cy + (int) Math.round(Math.sin(a) * ry);
            fill(px, py, px + 1, py + 1, colour);
        }
        end();
    }

    /** Brackets round a box, at its four corners, {@code arm} pixels long. */
    static void brackets(int x, int y, int w, int h, int arm, int colour) {
        begin();
        fill(x, y, x + arm, y + 1, colour);
        fill(x, y, x + 1, y + arm, colour);
        fill(x + w - arm, y, x + w, y + 1, colour);
        fill(x + w - 1, y, x + w, y + arm, colour);
        fill(x, y + h - 1, x + arm, y + h, colour);
        fill(x, y + h - arm, x + 1, y + h, colour);
        fill(x + w - arm, y + h - 1, x + w, y + h, colour);
        fill(x + w - 1, y + h - arm, x + w, y + h, colour);
        end();
    }

    /** A box's outline, a pixel wide. */
    static void outline(int x, int y, int w, int h, int colour) {
        begin();
        fill(x, y, x + w, y + 1, colour);
        fill(x, y + h - 1, x + w, y + h, colour);
        fill(x, y + 1, x + 1, y + h - 1, colour);
        fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
        end();
    }

    // ------------------------------------------------------------------ the window

    /**
     * The whole window: its shadow, its glowing rim, the glass, motes drifting up it, the brackets and the ruler, and a
     * header {@code header} pixels tall with the title in it.
     */
    static void window(int x, int y, int w, int h, int header, String title, int accent, float time) {
        FontRenderer font = font();
        begin();
        cut(x - 4, y - 4, w + 8, h + 8, 15, 7, 0x48000000, 0x48000000);
        edge(x - 1, y - 1, w + 2, h + 2, 12, 5, alpha(accent, 0.55F));
        cut(x, y, w, h, 11, 4, mix(0xFF111921, accent, 0.05F), 0xFF080C10);
        edge(x + 3, y + 3, w - 6, h - 6, 8, 2, alpha(accent, 0.1F));
        // Motes of its light drifting up the glass, as in the power menu and the link's window.
        float secs = now();
        int body = h - header - 8;
        for (int i = 0; i < 22; i++) {
            float a = hash(i * 3 + 21), b = hash(i * 3 + 22), c = hash(i * 3 + 23);
            float mx = x + 8 + a * (w - 16) + MathHelper.sin(secs * 0.6F + i) * 5F;
            float my = y + header + body - (secs * (3F + b * 7F) + c * body) % body;
            glow(mx, my, 2.5F + c * 2.5F, accent & 0xFFFFFF, 0.06F + 0.14F * (0.5F + 0.5F * MathHelper.sin(secs * 1.7F + i * 1.3F)));
        }
        // The header: a band of light fading down, the title by a diamond, a rule under it brightest under the title.
        gradient(x + 8, y + 1, x + w - 3, y + header, alpha(accent, 0.13F), alpha(accent, 0.02F));
        diamond(x + 15, y + header / 2, 3, alpha(accent, 0.9F));
        diamond(x + 15, y + header / 2, 1, WHITE);
        fill(x + 6, y + header, x + w - 6, y + header + 1, alpha(accent, 0.22F));
        float pulse = 0.6F + 0.4F * MathHelper.sin(time * 0.1F);
        fill(x + 10, y + header, x + 26 + font.getStringWidth(title), y + header + 1, alpha(accent, 0.85F * pulse));
        // The corners: brackets where the cuts are small, a bright line along the big cuts.
        int c = alpha(accent, 0.85F);
        fill(x + w - 14, y + 3, x + w - 6, y + 4, c);
        fill(x + w - 4, y + 7, x + w - 3, y + 15, c);
        fill(x + 3, y + h - 15, x + 4, y + h - 7, c);
        fill(x + 6, y + h - 4, x + 14, y + h - 3, c);
        for (int i = 2; i < 9; i++) {
            fill(x + 11 - i, y + i, x + 12 - i, y + i + 1, alpha(accent, 0.9F));
            fill(x + w - 12 + i, y + h - 1 - i, x + w - 11 + i, y + h - i, alpha(accent, 0.9F));
        }
        // The ruler along the foot.
        for (int rx = x + 20, i = 0; rx < x + w - 20; rx += 4, i++) {
            int tall = i % 8 == 0 ? 3 : i % 2 == 0 ? 2 : 1;
            fill(rx, y + h - 2 - tall, rx + 1, y + h - 2, alpha(accent, i % 8 == 0 ? 0.35F : 0.15F));
        }
        text(title, x + 23, y + (header - 8) / 2, lighten(accent, 0.45F));
        end();
    }

    /**
     * A section recessed into the window, its title along its top over a rule, and an optional tag at its right; what
     * goes in it starts {@link #SECTION_TOP} pixels down.
     */
    static void section(int x, int y, int w, int h, String title, int accent, @Nullable String tag, int tagColour) {
        FontRenderer font = font();
        begin();
        cut(x, y, w, h, 5, 0, 0xFF070A0D, 0xFF0A0F13);
        edge(x, y, w, h, 5, 0, alpha(accent, 0.2F));
        int tw = font.getStringWidth(title);
        fill(x + 6, y + 14, x + w - 6, y + 15, alpha(accent, 0.12F));
        fill(x + 6, y + 14, x + 8 + tw, y + 15, alpha(accent, 0.7F));
        fill(x + w - 8, y + 13, x + w - 6, y + 16, alpha(accent, 0.6F));
        text(title, x + 7, y + 4, alpha(lighten(accent, 0.2F), 0.85F));
        if (tag != null) {
            int pw = font.getStringWidth(tag) + 8;
            pill(x + w - 7 - pw, y + 2, tag, tagColour);
        }
        end();
    }

    /** A tag in a cut-cornered pill, eleven pixels tall; returns how wide it is. */
    static int pill(int x, int y, String text, int colour) {
        int w = font().getStringWidth(text) + 8;
        cut(x, y, w, 11, 3, 0, alpha(colour, 0.2F), alpha(colour, 0.08F));
        edge(x, y, w, 11, 3, 0, alpha(colour, 0.75F));
        text(text, x + 4, y + 2, colour);
        return w;
    }

    /**
     * A socket for a slot, 18 pixels, at its top-left corner: ticks at its corners, a faint picture of what goes in it
     * while it is empty, and a glow round it, breathing, when something is in it.
     */
    static void socket(int x, int y, int accent, @Nullable ItemStack ghost, boolean filled, float time) {
        begin();
        if (filled) {
            float breathe = 0.5F + 0.5F * MathHelper.sin(time * 0.12F + x * 0.1F);
            for (int r = 3; r >= 1; r--) {
                edge(x - r, y - r, 18 + 2 * r, 18 + 2 * r, 0, 0, alpha(accent, (0.05F + 0.06F * breathe) * (4 - r)));
            }
        }
        fill(x, y, x + 18, y + 18, 0xFF020304);
        edge(x, y, 18, 18, 0, 0, alpha(accent, filled ? 0.75F : 0.3F));
        fill(x + 1, y + 1, x + 17, y + 3, 0x50000000);
        fill(x + 1, y + 1, x + 17, y + 17, alpha(accent, filled ? 0.08F : 0.04F));
        int t = alpha(accent, filled ? 0.9F : 0.5F);
        for (int[] c : new int[][]{{x - 3, y - 3, 1, 1}, {x + 20, y - 3, -1, 1}, {x - 3, y + 20, 1, -1}, {x + 20, y + 20, -1, -1}}) {
            fill(Math.min(c[0], c[0] + c[2] * 3), c[1], Math.max(c[0], c[0] + c[2] * 3) + 1, c[1] + 1, t);
            fill(c[0], Math.min(c[1], c[1] + c[3] * 3), c[0] + 1, Math.max(c[1], c[1] + c[3] * 3) + 1, t);
        }
        if (ghost != null && !ghost.isEmpty()) {
            fakeItem(ghost, x + 1, y + 1);
            push();
            translate(0F, 0F, 200F);
            fill(x + 1, y + 1, x + 17, y + 17, 0xB8020304);
            pop();
        }
        end();
    }

    /** A plain socket, for the inventory: a dark hole with a faint edge. */
    static void hole(int x, int y, int accent) {
        fill(x, y, x + 18, y + 18, 0xFF030507);
        edge(x, y, 18, 18, 0, 0, alpha(accent, 0.16F));
        fill(x + 1, y + 1, x + 17, y + 2, 0x50000000);
    }

    /** A button, cut at its corners: lit in the accent when it can be pressed, brighter under the mouse; grey when not. */
    static void button(int x, int y, int w, int h, String label, int accent, boolean enabled, boolean over, float time) {
        if (enabled) {
            float glow = over ? 1F : 0.75F + 0.1F * MathHelper.sin(time * 0.15F);
            cut(x, y, w, h, 4, 0, mix(0xFF0B1116, accent, over ? 0.5F : 0.3F), mix(0xFF0B1116, accent, over ? 0.22F : 0.1F));
            edge(x, y, w, h, 4, 0, alpha(accent, glow));
            fill(x + 5, y + 1, x + w - 1, y + 2, 0x30FFFFFF);
        } else {
            cut(x, y, w, h, 4, 0, 0xFF14181C, 0xFF0D1013);
            edge(x, y, w, h, 4, 0, 0xFF262D33);
        }
        text(label, x + (w - font().getStringWidth(label)) / 2, y + (h - 7) / 2, enabled ? WHITE : GREY);
    }

    /** A gauge in {@code segments} segments, lit as far as {@code share}, the last lit one partly. */
    static void gauge(int x, int y, int w, int h, float share, int segments, int lit, int unlit) {
        begin();
        float f = MathHelper.clamp(share, 0F, 1F) * segments;
        for (int i = 0; i < segments; i++) {
            int sx = x + i * w / segments, ex = x + (i + 1) * w / segments - 1;
            fill(sx, y, ex, y + h, unlit);
            float part = MathHelper.clamp(f - i, 0F, 1F);
            if (part > 0F) {
                fill(sx, y, sx + Math.max(1, (int) ((ex - sx) * part)), y + h, lit);
            }
        }
        end();
    }

    /**
     * A trace of light between two points, across, then down, then across again; when lit a pulse runs along it, from
     * the first point to the second.
     */
    static void trace(int x0, int y0, int x1, int y1, int accent, boolean lit, float time) {
        begin();
        int xm = (x0 + x1) / 2;
        int colour = alpha(accent, lit ? 0.55F : 0.15F);
        fill(Math.min(x0, xm), y0, Math.max(x0, xm) + 1, y0 + 1, colour);
        fill(xm, Math.min(y0, y1), xm + 1, Math.max(y0, y1) + 1, colour);
        fill(Math.min(xm, x1), y1, Math.max(xm, x1) + 1, y1 + 1, colour);
        fill(x0 - 1, y0 - 1, x0 + 2, y0 + 2, colour);
        fill(x1 - 1, y1 - 1, x1 + 2, y1 + 2, colour);
        if (lit) {
            int a = Math.abs(xm - x0), b = Math.abs(y1 - y0), c = Math.abs(x1 - xm), length = Math.max(1, a + b + c);
            for (int k = 0; k < 2; k++) {
                float at = ((time * 0.035F + k * 0.5F) % 1F) * length;
                int px, py;
                if (at < a) {
                    px = x0 + (int) Math.signum(xm - x0) * (int) at;
                    py = y0;
                } else if (at < a + b) {
                    px = xm;
                    py = y0 + (int) Math.signum(y1 - y0) * (int) (at - a);
                } else {
                    px = xm + (int) Math.signum(x1 - xm) * (int) (at - a - b);
                    py = y1;
                }
                fill(px - 1, py - 1, px + 2, py + 2, alpha(accent, 0.35F));
                fill(px, py, px + 1, py + 1, WHITE);
            }
        }
        end();
    }

    // ------------------------------------------------------------------ paths (the power menu's lines of light)

    static float length(int[][] path) {
        float length = 0F;
        for (int i = 1; i < path.length; i++) {
            length += Math.abs(path[i][0] - path[i - 1][0]) + Math.abs(path[i][1] - path[i - 1][1]);
        }
        return length;
    }

    static int[] point(int[][] path, float distance) {
        for (int i = 1; i < path.length; i++) {
            int[] a = path[i - 1], b = path[i];
            float segment = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]);
            if (distance <= segment || i == path.length - 1) {
                float f = segment == 0F ? 0F : MathHelper.clamp(distance / segment, 0F, 1F);
                return new int[]{Math.round(a[0] + (b[0] - a[0]) * f), Math.round(a[1] + (b[1] - a[1]) * f)};
            }
            distance -= segment;
        }
        return path[path.length - 1];
    }

    /** The stretch of a path from one distance along it to another, so many pixels thick. */
    static void line(int[][] path, float from, float to, int colour, int thickness) {
        int lo = -(thickness / 2), hi = lo + thickness;
        float start = 0F;
        begin();
        for (int i = 1; i < path.length && start < to; i++) {
            int[] a = path[i - 1], b = path[i];
            float segment = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]);
            float s = Math.max(from, start), e = Math.min(to, start + segment);
            if (e > s && segment > 0F) {
                int[] p = point(new int[][]{a, b}, s - start), q = point(new int[][]{a, b}, e - start);
                if (a[1] == b[1]) {
                    fill(Math.min(p[0], q[0]) + lo, p[1] + lo, Math.max(p[0], q[0]) + hi, p[1] + hi, colour);
                } else {
                    fill(p[0] + lo, Math.min(p[1], q[1]) + lo, p[0] + hi, Math.max(p[1], q[1]) + hi, colour);
                }
            }
            start += segment;
        }
        end();
    }

    // ------------------------------------------------------------------ writing

    static void text(String text, int x, int y, int colour) {
        draw(text, x, y, colour, false);
    }

    static void shadow(String text, int x, int y, int colour) {
        draw(text, x, y, colour, true);
    }

    private static void draw(String text, float x, float y, int colour, boolean shadow) {
        // The font draws anything under 4 alpha opaque: nearly clear is not drawn at all.
        if (text.isEmpty() || (colour >>> 24) < 5) {
            return;
        }
        flush();
        GlStateManager.enableBlend();
        GlStateManager.enableTexture2D();
        font().drawString(text, x, y, colour, shadow);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    static void centred(String text, int cx, int y, int colour) {
        text(text, cx - font().getStringWidth(text) / 2, y, colour);
    }

    /** Writing at three quarters size, for the smallest annotations. */
    static void small(String text, int x, int y, int colour) {
        if (text.isEmpty() || (colour >>> 24) < 5) {
            return;
        }
        push();
        GlStateManager.translate(x, y, 0F);
        GlStateManager.scale(0.75F, 0.75F, 1F);
        draw(text, 0F, 0F, colour, false);
        pop();
    }

    static int width(String text) {
        return font().getStringWidth(text);
    }

    static int smallWidth(String text) {
        return (int) Math.ceil(font().getStringWidth(text) * 0.75F);
    }

    /** Text cut to a width, with an ellipsis. */
    static String fit(String text, int width) {
        FontRenderer font = font();
        if (font.getStringWidth(text) <= width) {
            return text;
        }
        return font.trimStringToWidth(text, Math.max(0, width - font.getStringWidth("..."))) + "...";
    }

    /** A tooltip; each line after the first wrapped at {@code wrap} pixels (the first at twice that). */
    static void tooltip(List<String> lines, int mouseX, int mouseY, int wrap) {
        if (lines.isEmpty()) {
            return;
        }
        flush();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String colour = line.startsWith("§") && line.length() > 1 ? line.substring(0, 2) : "";
            for (String part : font().listFormattedStringToWidth(line, i == 0 ? wrap * 2 : wrap)) {
                out.add(part.startsWith("§") ? part : colour + part);
            }
        }
        ScaledResolution res = new ScaledResolution(mc());
        GuiUtils.drawHoveringText(out, mouseX, mouseY, res.getScaledWidth(), res.getScaledHeight(), -1, font());
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
    }

    /** The chat colour nearest an RGB, for tooltips (1.12's can't take any colour). */
    static TextFormatting nearest(int rgb) {
        TextFormatting best = TextFormatting.WHITE;
        long bestD = Long.MAX_VALUE;
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        for (TextFormatting f : TextFormatting.values()) {
            if (!f.isColor()) {
                continue;
            }
            int c = font().getColorCode(f.toString().charAt(1));
            long dr = r - (c >> 16 & 255), dg = g - (c >> 8 & 255), db = b - (c & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = f;
            }
        }
        return best;
    }

    /** A line of tooltip in (about) a colour. */
    static String coloured(int rgb, String text) {
        return nearest(rgb) + text;
    }

    // ------------------------------------------------------------------ time and easing

    /** Seconds, kept small enough for a float to stay smooth. */
    static float now() {
        return (Minecraft.getSystemTime() % 3_600_000L) / 1000F;
    }

    /** A number from 0 to 1 for a seed, the same every time. */
    static float hash(int seed) {
        int h = seed * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h >>> 8) / (float) (1 << 24);
    }

    static float easeOutCubic(float t) {
        float u = 1F - t;
        return 1F - u * u * u;
    }

    static float easeOutBack(float t) {
        float c1 = 1.70158F, c3 = c1 + 1F, u = t - 1F;
        return 1F + c3 * u * u * u + c1 * u * u;
    }

    // ------------------------------------------------------------------ colour

    static int alpha(int colour, float a) {
        return (int) (MathHelper.clamp(a, 0F, 1F) * ((colour >>> 24) & 255)) << 24 | colour & 0xFFFFFF;
    }

    static int mix(int from, int to, float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        int a = (int) lerp(t, from >>> 24, to >>> 24), r = (int) lerp(t, from >> 16 & 255, to >> 16 & 255);
        int gr = (int) lerp(t, from >> 8 & 255, to >> 8 & 255), b = (int) lerp(t, from & 255, to & 255);
        return a << 24 | r << 16 | gr << 8 | b;
    }

    static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    static int lighten(int colour, float by) {
        return mix(colour, colour | 0xFFFFFF, by);
    }

    static int darken(int colour, float by) {
        return mix(colour, colour & 0xFF000000, by);
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static boolean inside(double mx, double my, int[] b) {
        return inside(mx, my, b[0], b[1], b[2], b[3]);
    }

    static void click(float pitch) {
        mc().getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(
                net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    static void sound(net.minecraft.util.SoundEvent sound, float pitch) {
        mc().getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(sound, pitch));
    }
}
