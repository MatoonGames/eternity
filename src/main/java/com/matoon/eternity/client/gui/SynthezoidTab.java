package com.matoon.eternity.client.gui;

import com.matoon.eternity.client.render.ProjectionSkins;
import com.matoon.eternity.client.render.RenderSynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthSelf;
import com.matoon.eternity.network.MsgSynthSelfAct;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import lucraft.mods.lucraftcore.superpowers.abilities.Ability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.matoon.eternity.client.gui.SynthUi.*;

/**
 * The power menu of someone living in a synthezoid (opened by its menu ability, {@link SynthSelf#receive}), laid out as
 * the Infinity Stones' tab is: a rail of pages down the left, a header over the chosen one with its name, and the page
 * itself, popping in piece by piece as it is chosen, in the light of the stone in their brow, motes of it drifting up
 * behind. Detail lives in tooltips, not on the page.
 * <ul>
 * <li><b>Status</b>: the body itself, turning to follow the pointer; which body it is, its integrity, energy, power level and the
 * stone it carries.</li>
 * <li><b>Abilities</b>: its powers as nodes on a line of light, lit as they are ready, each one's state under it.</li>
 * <li><b>Power</b>: what keeps it running ({@link SynthEnergy}): its core (the brow socket: the stone in it, limitless, or
 * its own reserve, a ring of light), what it holds and draws and how long that lasts, its four cell bays with energy
 * running from them to the core, and the cells and stones they carry, any of which goes in with a click.</li>
 * <li><b>Identity</b>: the name they go by and the face their projection wears, put on and dropped; whether their
 * armour shows on the body, and on the projection.</li>
 * </ul>
 * In 1.20 this was a tab in Palladium's powers screen; here it is a screen of its own, the same window.
 */
@SideOnly(Side.CLIENT)
public class SynthezoidTab extends GuiScreen {

    /** The window and its inside, as Palladium's powers screen had them. */
    private static final int WW = 252, WH = 196, IX = 9, IY = 18, W = 234, H = 169;
    private static final int RAIL_W = 30, HEADER_H = 26, NODE = 26;
    /** Where the power page's cell bays sit, from the top of the page. */
    private static final int BAY_Y = 92;
    /** The page's own area, under the header and beside the rail, from the inside's corner. */
    private static final int PX = RAIL_W + 1, PY = HEADER_H, PW = W - RAIL_W - 1, PH = H - HEADER_H;
    /** Its powers, by their ability keys, which name their lang keys and icons too. */
    private static final String[] ABILITIES = {"synth_beam", "synth_projection", "synth_phase", "synth_density", "synth_flight", "synth_vibranium"};
    private static final ResourceLocation CAPACITOR = new ResourceLocation("lucraftcore", "hv_capacitor");

    private enum Page {
        STATUS("STATUS"),
        ABILITIES("ABILITIES"),
        POWER("POWER"),
        IDENTITY("IDENTITY");

        final String title;

        Page(String title) {
            this.title = title;
        }
    }

    /** The page last open, kept for the next time the screen opens. */
    private static Page remembered = Page.STATUS;

    private GuiTextField nameBox, faceBox;
    private String shownName, shownFace;
    private Page page = remembered;
    private float shownAt = -10F;
    private long lastFrame;
    private float dt;
    private final Map<String, Float> hover = new HashMap<>();
    /** Where the inside was last drawn, for the clicks. */
    private int ox, oy;
    /** What the pointer is over, said in the tooltip. */
    private final List<String> tip = new ArrayList<>();
    /** The carried cells and stones shown on the power page, by inventory slot, and where. */
    private final List<int[]> carried = new ArrayList<>();
    /** The energy shown, easing to the server's. */
    private float shownShare = -1F;

    public SynthezoidTab() {
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        ox = (width - WW) / 2 + IX;
        oy = (height - WH) / 2 + IY;
        if (nameBox == null) {
            nameBox = box(SynthPlayer.NAME_LENGTH);
            nameBox.setText(SynthSelf.name);
            faceBox = box(16);
            faceBox.setValidator(s -> s != null && s.matches("[A-Za-z0-9_]*"));
            faceBox.setText(SynthSelf.projectAs);
            shownName = SynthSelf.name;
            shownFace = SynthSelf.projectAs;
        }
        if (shownAt < -5F) {
            shownAt = now();
        }
    }

    private GuiTextField box(int length) {
        GuiTextField box = new GuiTextField(0, fontRenderer, 0, 0, 84, 10);
        box.setEnableBackgroundDrawing(false);
        box.setMaxStringLength(length);
        box.setTextColor(0xF2FBFF);
        return box;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        // Out of the body (died, left it): nothing to show.
        if (mc.player == null || SynthSelf.body() == null) {
            mc.displayGuiScreen(null);
            return;
        }
        nameBox.updateCursorCounter();
        faceBox.updateCursorCounter();
    }

    // ------------------------------------------------------------------ the inside

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        tip.clear();
        carried.clear();
        EntityPlayer player = mc.player;
        EntitySynthezoid body = SynthSelf.body();
        int x = ox, y = oy;
        begin();
        drawWindow(x - IX, y - IY, body);
        if (player == null || body == null) {
            fill(x, y, x + W, y + H, 0xFF080C10);
            end();
            return;
        }
        long millis = Minecraft.getSystemTime();
        dt = lastFrame == 0L ? 0F : MathHelper.clamp((millis - lastFrame) / 1000F, 0F, 0.1F);
        lastFrame = millis;
        follow();
        float t = now();
        float share = SynthSelf.share();
        shownShare = shownShare < 0F ? share : shownShare + (share - shownShare) * Math.min(1F, dt * 6F);
        int accent = accent(body);

        // Dark glass in the stone's tint, a page dimmer than the rail; motes drifting up the page.
        gradient(x, y, x + W, y + H, mix(0xFF111921, accent, 0.08F), 0xFF06090C);
        scissor(x + PX, y + PY, x + W, y + H);
        motes(x + PX, y + PY, PW, PH, t, accent);
        noScissor();
        rail(player, body, x, y, mouseX, mouseY, t, accent);
        header(x + PX, y, t, accent);

        int px = x + PX, py = y + PY;
        switch (page) {
            case STATUS:
                status(player, body, px, py, mouseX, mouseY, t, accent);
                break;
            case ABILITIES:
                abilities(player, px, py, mouseX, mouseY, t, accent);
                break;
            case POWER:
                power(player, body, px, py, mouseX, mouseY, t, accent);
                break;
            case IDENTITY:
                identity(player, body, px, py, mouseX, mouseY, t, accent);
                break;
            default:
                break;
        }
        end();
        if (!tip.isEmpty()) {
            tooltip(tip, mouseX, mouseY, 180);
        }
    }

    /** What the server says, unless they are typing over it. */
    private void follow() {
        if (!nameBox.isFocused() && !SynthSelf.name.equals(shownName)) {
            nameBox.setText(SynthSelf.name);
        }
        shownName = SynthSelf.name;
        if (!faceBox.isFocused() && !SynthSelf.projectAs.equals(shownFace)) {
            faceBox.setText(SynthSelf.projectAs);
        }
        shownFace = SynthSelf.projectAs;
    }

    /** How far into its popping in a piece of the page is, 0 to 1: the {@code i}th comes a moment after the one before. */
    private float reveal(int i, float t) {
        return MathHelper.clamp((t - shownAt - i * 0.05F) / 0.3F, 0F, 1F);
    }

    /** Eases a hover glow toward on or off, by key. */
    private float hovered(String key, boolean over) {
        float h = hover.containsKey(key) ? hover.get(key) : 0F;
        h += ((over ? 1F : 0F) - h) * Math.min(1F, dt * 14F);
        hover.put(key, h);
        return h;
    }

    /** Motes of the stone's light drifting up. */
    private static void motes(int x, int y, int w, int h, float t, int accent) {
        int rgb = accent & 0xFFFFFF;
        for (int i = 0; i < 18; i++) {
            float a = hash(i * 3 + 7), b = hash(i * 3 + 8), c = hash(i * 3 + 9);
            float speed = 3F + b * 7F;
            float mx = x + a * w + MathHelper.sin(t * 0.6F + i) * 5F;
            float my = y + h + 6F - (t * speed + c * (h + 12F)) % (h + 12F);
            glow(mx, my, 2.5F + c * 2.5F, rgb, 0.08F + 0.16F * (0.5F + 0.5F * MathHelper.sin(t * 1.7F + i * 1.3F)));
        }
    }

    // ------------------------------------------------------------------ the window

    /**
     * The window round it, as the tab's was in place of Palladium's grey one: dark glass, a hairline of the stone's light
     * round it, brackets at its corners; for a title, the name they go by.
     */
    private void drawWindow(int x, int y, @Nullable EntitySynthezoid body) {
        int ix = x + IX, iy = y + IY;
        int accent = body == null ? 0xFFFFC830 : accent(body);
        float time = mc.player == null ? 0F : mc.player.ticksExisted + mc.getRenderPartialTicks();
        begin();
        cut(x - 3, y - 3, WW + 6, WH + 6, 0, 0, 0x50000000, 0x50000000);
        int top = mix(0xFA111921, accent, 0.06F), bottom = 0xFA080C10;
        gradient(x, y, x + WW, iy, top, top);
        gradient(x, iy, ix, iy + H, top, bottom);
        gradient(ix + W, iy, x + WW, iy + H, top, bottom);
        gradient(x, iy + H, x + WW, y + WH, bottom, bottom);
        edge(x, y, WW, WH, 0, 0, alpha(accent, 0.55F));
        edge(ix - 1, iy - 1, W + 2, H + 2, 0, 0, alpha(accent, 0.3F));
        brackets(x + 2, y + 2, WW - 4, WH - 4, 6, alpha(accent, 0.9F));
        float pulse = 0.6F + 0.4F * MathHelper.sin(time * 0.1F);
        diamond(x + 10, y + 9, 3, alpha(accent, 0.9F));
        diamond(x + 10, y + 9, 1, WHITE);
        String name = (SynthSelf.name.isEmpty() ? body == null ? "SYNTHEZOID" : body.getVariant().title : SynthSelf.name).toUpperCase(Locale.ROOT);
        text(fit(name, 150), x + 17, y + 5, lighten(accent, 0.45F));
        fill(x + 6, iy - 3, x + 22 + Math.min(150, width(name)), iy - 2, alpha(accent, 0.85F * pulse));
        end();
    }

    // ------------------------------------------------------------------ the rail and the header

    /** The pages, down the left: each glowing when chosen, swelling under the pointer, with a mark of its state under it. */
    private void rail(EntityPlayer player, EntitySynthezoid body, int x, int y, int mouseX, int mouseY, float t, int accent) {
        fill(x, y, x + RAIL_W, y + H, 0xB00A0E12);
        fill(x + RAIL_W, y, x + RAIL_W + 1, y + H, alpha(accent, 0.55F));
        int rgb = accent & 0xFFFFFF;
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            Page p = pages[i];
            int sy = y + 4 + i * 30, cx = x + RAIL_W / 2, cy = sy + 11;
            boolean chosen = p == page;
            boolean over = mouseX >= x && mouseX < x + RAIL_W && mouseY >= sy && mouseY < sy + 28;
            float h = hovered("rail/" + p, over || chosen);
            if (over) {
                tip.add(coloured(lighten(accent, 0.4F) & 0xFFFFFF, TextFormatting.BOLD + capital(p.title)));
            }
            if (chosen) {
                glow(cx, cy, 15F + 2F * MathHelper.sin(t * 2.4F), rgb, 0.5F);
                fill(x, sy, x + 2, sy + 22, accent);
            } else if (over) {
                glow(cx, cy, 13F, rgb, 0.28F);
            }
            push();
            GlStateManager.translate(cx, cy + (chosen ? MathHelper.sin(t * 2F) * 0.8F : 0F), 0F);
            float scale = 0.85F + 0.25F * h;
            GlStateManager.scale(scale, scale, 1F);
            railIcon(p, player, body, accent, t, chosen);
            pop();
            // Under each, what it says at a glance.
            int bx = x + 5, bw = RAIL_W - 10, by = sy + 21;
            switch (p) {
                case STATUS: {
                    float hp = MathHelper.clamp(player.getHealth() / Math.max(1F, player.getMaxHealth()), 0F, 1F);
                    fill(bx, by, bx + bw, by + 2, 0xFF161C22);
                    fill(bx, by, bx + Math.round(bw * hp), by + 2, healthColour(hp));
                    break;
                }
                case POWER: {
                    boolean low = !SynthSelf.limitless() && (SynthSelf.failing > 0 || shownShare < 0.2F);
                    int c = low ? ((t * 3F) % 1F < 0.5F ? 0xFFFF4A4A : 0xFF6A1A1A) : chosen ? accent : alpha(accent, 0.7F);
                    fill(bx, by, bx + bw, by + 2, 0xFF161C22);
                    fill(bx, by, bx + Math.round(bw * shownShare), by + 2, c);
                    break;
                }
                case IDENTITY:
                    if (SynthSelf.projecting) {
                        diamond(cx, by + 1, 2, 0xFFCFF4FF);
                    }
                    break;
                default:
                    break;
            }
        }
    }

    private void railIcon(Page p, EntityPlayer player, EntitySynthezoid body, int accent, float t, boolean chosen) {
        switch (p) {
            case STATUS: {
                // The gem in its brow.
                float breathe = 0.5F + 0.5F * MathHelper.sin(t * 2F);
                diamond(0, 0, 7, 0xFF080B0F);
                diamond(0, 0, 6, darken(accent, 0.4F));
                diamond(0, 0, 4, mix(accent, 0xFFFFFFFF, chosen ? 0.2F * breathe : 0F));
                diamond(0, 0, 1, 0xE0FFFFFF);
                break;
            }
            case ABILITIES:
                icon(icon("synth_beam"), -8, -8);
                break;
            case POWER:
                item(powerIcon(player), -8, -8);
                break;
            case IDENTITY:
                face(RenderSynthezoid.skinOf(body, player), -6, -6, 12);
                break;
            default:
                break;
        }
    }

    /** The power page's mark: the stone in their brow, the first cell set in them, or a capacitor. */
    private static ItemStack powerIcon(EntityPlayer player) {
        ItemStack stone = SynthPlayer.stoneStack(player);
        if (!stone.isEmpty()) {
            return stone;
        }
        for (ItemStack cell : SynthSelf.cells) {
            if (!cell.isEmpty()) {
                return cell;
            }
        }
        Item capacitor = ForgeRegistries.ITEMS.getValue(CAPACITOR);
        return capacitor == null ? ItemStack.EMPTY : new ItemStack(capacitor);
    }

    /** The page's name. */
    private void header(int x, int y, float t, int accent) {
        int rgb = accent & 0xFFFFFF;
        gradient(x, y, x + PW, y + HEADER_H, 0x60000000 | rgb, 0x08000000 | rgb);
        fill(x, y + HEADER_H - 1, x + PW, y + HEADER_H, 0x80000000 | rgb);
        int slide = Math.round((1F - easeOutCubic(reveal(0, t))) * 6F);
        shadow(TextFormatting.BOLD + page.title, x + 6 - slide, y + 9, lighten(accent, 0.35F));
    }

    // ------------------------------------------------------------------ status

    private void status(EntityPlayer player, EntitySynthezoid body, int x, int y, int mouseX, int mouseY, float t, int accent) {
        // The body, in a lit alcove, turning to follow the pointer.
        int ax = x + 6, ay = y + 6, aw = 70, ah = PH - 12;
        float a0 = reveal(0, t);
        cut(ax, ay, aw, ah, 4, 4, 0xFF05080B, mix(0xFF080C10, accent, 0.1F));
        edge(ax, ay, aw, ah, 4, 4, alpha(accent, 0.35F * a0));
        brackets(ax + 2, ay + 2, aw - 4, ah - 4, 5, alpha(accent, 0.8F * a0));
        int feet = ay + ah - 12, cx = ax + aw / 2;
        glow(cx, feet, 26F, accent & 0xFFFFFF, 0.35F * a0);
        fill(cx - 20, feet, cx + 21, feet + 1, alpha(accent, 0.5F * a0));
        if (a0 > 0.05F) {
            int scale = Math.max(1, Math.round(44F * easeOutBack(a0)));
            scissor(ax + 1, ay + 1, ax + aw - 1, ay + ah - 1);
            body(body, cx, feet, scale, cx - mouseX, feet - 70 - mouseY);
            noScissor();
        }
        int scan = ay + 3 + (int) ((t * 22F) % (ah - 6));
        push();
        translate(0F, 0F, 150F);
        fill(ax + 2, scan, ax + aw - 2, scan + 1, alpha(accent, 0.18F));
        pop();

        // Beside it: what body it is (the window's title is the name they go by).
        int rx = x + 84, rw = PW - 90;
        fade(body.getVariant().title, rx, y + 12, lighten(accent, 0.45F), reveal(1, t), true);

        float max = Math.max(1F, player.getMaxHealth()), hp = MathHelper.clamp(player.getHealth() / max, 0F, 1F);
        readout(rx, y + 34, rw, "INTEGRITY", Math.round(player.getHealth()) + " / " + Math.round(max), hp, healthColour(hp), reveal(2, t), t);
        boolean low = !SynthSelf.limitless() && (SynthSelf.failing > 0 || shownShare < 0.2F);
        String energy = SynthSelf.limitless() ? "∞" : Math.round(shownShare * 100F) + "%";
        readout(rx, y + 56, rw, SynthSelf.failing > 0 ? "POWER FAILURE" : "ENERGY", energy, shownShare,
                low ? 0xFFFF5A4A : accent, reveal(3, t), t);
        if (inside(mouseX, mouseY, rx, y + 56, rw, 16)) {
            tip.add(coloured(accent & 0xFFFFFF, "Energy"));
            tip.add(TextFormatting.GRAY + (SynthSelf.limitless() ? (SynthSelf.stone.equals("SOLAR") ? "Limitless, from the Solar Gem." : "Limitless, from the stone.")
                    : rf(SynthSelf.stored) + " of " + rf(SynthSelf.capacity) + " RF"));
        }

        // Its power level, in ten pips.
        float a4 = reveal(4, t);
        int level = body.solar() ? Math.min(10, powerLevel(body, null) + 3) : powerLevel(body, body.stone());
        fadeSmall("POWER LEVEL", rx, y + 80, lighten(accent, 0.3F), a4);
        for (int i = 0; i < 10; i++) {
            float pip = MathHelper.clamp(a4 * 10F - i, 0F, 1F);
            boolean lit = i < level;
            int c = lit ? mix(accent, 0xFFFFFFFF, i == level - 1 ? 0.3F + 0.3F * MathHelper.sin(t * 4F) : 0F) : 0xFF1A2026;
            int px = rx + i * 10, ph = Math.round(7 * pip);
            if (ph > 0) {
                fill(px, y + 96 - ph, px + 8, y + 96, alpha(c, pip));
            }
        }
        fade(String.valueOf(level), rx + 104, y + 89, WHITE, a4, true);

        // The stone it carries.
        float a5 = reveal(5, t);
        EnumInfinityStone stone = body.stone();
        boolean solar = body.solar(), set = stone != null || solar;
        int stoneColour = solar ? 0xFF000000 | EntitySynthezoid.SOLAR_COLOUR : stone == null ? GREY : 0xFF000000 | EntitySynthezoid.colour(stone);
        int sy = y + 106;
        cut(rx, sy, rw, 24, 3, 3, alpha(mix(0xFF0B1116, stoneColour, 0.12F), a5), alpha(0xFF080C10, a5));
        edge(rx, sy, rw, 24, 3, 3, alpha(stoneColour, 0.45F * a5));
        if (set) {
            glow(rx + 12, sy + 12, 13F + MathHelper.sin(t * 2.2F), stoneColour & 0xFFFFFF, 0.45F * a5);
            item(SynthPlayer.stoneStack(player), rx + 4, sy + 4);
        } else {
            diamond(rx + 12, sy + 12, 4, alpha(0xFF2A3036, a5));
        }
        fade(solar ? "Solar Gem" : stone == null ? "No stone" : stoneTitle(stone), rx + 24, sy + 8, !set ? GREY : lighten(stoneColour, 0.3F), a5, false);
        if (inside(mouseX, mouseY, rx, sy, rw, 24)) {
            tip.add(TextFormatting.GRAY + (!set ? "Set a stone or the Solar Gem in your brow (on the Power page) for limitless power." : "Limitless power."));
        }
    }

    /** A labelled gauge with its value on the right, fading in. */
    private static void readout(int x, int y, int w, String label, String value, float share, int colour, float a, float t) {
        if (a <= 0.02F) {
            return;
        }
        int slide = Math.round((1F - easeOutCubic(a)) * 6F);
        small(label, x + slide, y, alpha(lighten(colour, 0.25F), a));
        small(value, x + w - smallWidth(value), y, alpha(WHITE, a));
        cut(x - 1, y + 6, w + 2, 7, 2, 0, alpha(0xFF030507, a), alpha(0xFF06090C, a));
        int fill = Math.round((w - 2) * MathHelper.clamp(share, 0F, 1F) * easeOutCubic(a));
        gauge(x + 1, y + 7, w - 2, 5, fill / (float) Math.max(1, w - 2), 20, colour, 0xFF161C22);
        if (fill > 2) {
            int run = x + 1 + Math.round((t * 30F) % fill);
            fill(run, y + 7, Math.min(x + 1 + fill, run + 3), y + 8, 0x90FFFFFF);
        }
    }

    // ------------------------------------------------------------------ abilities

    private void abilities(EntityPlayer player, int x, int y, int mouseX, int mouseY, float t, int accent) {
        int rgb = accent & 0xFFFFFF;
        int count = ABILITIES.length, step = Math.min(46, (PW - 24) / (count - 1)), start = x + (PW - (count - 1) * step) / 2;
        int cy = y + 44;
        boolean powered = SynthSelf.failing <= 0;
        // The line they sit on, drawn out from the left; light runs along it while it has power.
        float drawn = easeOutCubic(reveal(0, t));
        int[][] spine = {{x + 10, cy}, {x + PW - 10, cy}};
        float len = length(spine) * drawn;
        line(spine, 0F, len, 0xFF06090C, 3);
        line(spine, 0F, len, alpha(accent, powered ? 0.6F : 0.2F), 1);
        if (powered) {
            for (int k = 0; k < 3; k++) {
                float head = (t * 50F + k * 70F) % (len + 30F) - 10F;
                for (int s = 0; s < 5; s++) {
                    float d = head - s * 3F;
                    if (d >= 0F && d <= len) {
                        int[] p = point(spine, d);
                        glow(p[0], p[1], 4F - s * 0.5F, rgb, 0.55F * (1F - s / 5F));
                    }
                }
            }
        }
        for (int i = 0; i < count; i++) {
            String id = ABILITIES[i];
            float a = reveal(i + 1, t);
            if (a <= 0F) {
                continue;
            }
            int nx = start + i * step;
            boolean over = inside(mouseX, mouseY, nx - NODE / 2, cy - NODE / 2, NODE, NODE);
            float h = hovered("ability/" + id, over);
            String[] state = state(player, id);
            int stateColour = (int) Long.parseLong(state[1], 16);
            boolean active = "FIRING".equals(state[0]) || "ON".equals(state[0]) || "AIRBORNE".equals(state[0]) || "PHASED".equals(state[0])
                    || "DENSE".equals(state[0]);
            boolean offline = "OFFLINE".equals(state[0]) || state[0].startsWith("NEED");
            float phase = hash(id.hashCode()) * (float) (Math.PI * 2D);
            if (!offline) {
                glow(nx, cy, 20F + 2F * MathHelper.sin(t * 2.2F + phase), active ? 0xFFFFFF : rgb, (active ? 0.45F : 0.28F) + 0.1F * MathHelper.sin(t * 2.2F + phase));
            }
            if (h > 0.01F) {
                glow(nx, cy, 22F, 0xFFFFFF, 0.22F * h);
            }
            push();
            GlStateManager.translate(nx, cy, 0F);
            float scale = easeOutBack(a) * (1F + 0.12F * h);
            GlStateManager.scale(scale, scale, 1F);
            GlStateManager.translate(-NODE / 2F, -NODE / 2F, 0F);
            node(offline ? 0xFF3A4048 : active ? lighten(accent, 0.4F) : accent, !offline);
            icon(icon(id), 5, 5);
            if (offline) {
                translate(0F, 0F, 200F);
                fill(3, 3, NODE - 3, NODE - 3, 0x99000000);
            }
            pop();
            // Its name, and its state, under it.
            String title = I18n.format("eternity.abilities." + id + ".name");
            int tw = Math.min(step - 2, smallWidth(title));
            String shown = smallWidth(title) > step - 2 ? fit(title, (int) ((step - 2) / 0.75F)) : title;
            fadeSmall(shown, nx - tw / 2, cy + 18, WHITE, a);
            int sw = smallWidth(state[0]);
            fadeSmall(state[0], nx - sw / 2, cy + 27, stateColour, a);
            float cooling = cooling(player, id);
            if (cooling > 0F) {
                fill(nx - 10, cy + 35, nx - 10 + Math.round(20F * (1F - cooling)), cy + 36, alpha(accent, 0.8F));
            }
            if (over) {
                tip.add(coloured(rgb, title));
                tip.add(TextFormatting.GRAY + I18n.format("eternity.abilities." + id + ".desc"));
                String cost = cost(id);
                if (!cost.isEmpty()) {
                    tip.add(TextFormatting.GOLD + cost);
                }
            }
        }
    }

    /** What an ability draws on its power. */
    private static String cost(String id) {
        boolean limitless = SynthSelf.limitless();
        switch (id) {
            case "synth_beam":
                return limitless ? (SynthSelf.stone.equals("SOLAR") ? "Power: limitless, from the Solar Gem" : "Power: limitless, from the stone")
                        : "Power: " + rf(SynthEnergy.BEAM_START) + " RF to light, " + rf(SynthEnergy.BEAM * 20L) + " RF/s held";
            case "synth_flight":
                return limitless ? "" : "Power: " + rf(SynthEnergy.FLIGHT * 20L) + " RF/s aloft, more boosting";
            case "synth_vibranium":
                return limitless ? "" : "Power: " + rf(SynthEnergy.MELEE) + " RF a blow";
            case "synth_projection":
                return limitless ? "" : "Power: " + rf(SynthEnergy.PROJECTION * 20L) + " RF/s worn";
            case "synth_phase":
                return limitless ? "" : "Power: " + rf(SynthEnergy.SHIFT) + " RF to shift, " + rf(SynthEnergy.PHASE * 20L) + " RF/s held";
            case "synth_density":
                return limitless ? "" : "Power: " + rf(SynthEnergy.SHIFT) + " RF to shift, " + rf(SynthEnergy.DENSE * 20L) + " RF/s held";
            default:
                return "";
        }
    }

    /** A node's frame: dark, its edge lit, a light along its top. In its own pixels, NODE square. */
    private static void node(int border, boolean lit) {
        fill(0, 0, NODE, NODE, lit ? mix(0xE8000000, border, 0.18F) | 0xE8000000 : 0xE8121016);
        outline(0, 0, NODE, NODE, border);
        fill(2, 1, NODE - 2, 2, lit ? 0x50FFFFFF : 0x18FFFFFF);
        outline(1, 1, NODE - 2, NODE - 2, 0x40000000);
    }

    // ------------------------------------------------------------------ power

    private void power(EntityPlayer player, EntitySynthezoid body, int x, int y, int mouseX, int mouseY, float t, int accent) {
        int rgb = accent & 0xFFFFFF;
        boolean stone = SynthSelf.limitless(), failing = SynthSelf.failing > 0;
        int coreX = x + 46, coreY = y + 40;
        int[] bays = new int[SynthEnergy.CELLS];
        int bayY = y + BAY_Y;
        for (int i = 0; i < bays.length; i++) {
            bays[i] = x + 10 + i * 34;
        }

        // Energy running between the bays and the core: in from the cells, out to them from a stone, charging.
        float lines = easeOutCubic(reveal(1, t));
        for (int i = 0; i < bays.length; i++) {
            ItemStack cell = SynthSelf.cells[i];
            int bx = bays[i] + NODE / 2;
            int[][] path = {{bx, bayY}, {bx, bayY - 8}, {coreX, bayY - 8}, {coreX, coreY + 26}};
            float len = length(path), drawn = len * lines;
            int[] c = charge(cell);
            boolean live = !cell.isEmpty() && (stone ? c[0] < c[1] : c[0] > 0);
            line(path, 0F, drawn, 0xFF06090C, 3);
            line(path, 0F, drawn, cell.isEmpty() ? 0xFF1C232A : alpha(accent, live ? 0.6F : 0.3F), 1);
            if (live && drawn >= len) {
                float head = (t * 40F + i * 13F) % (len + 20F);
                for (int s = 0; s < 5; s++) {
                    float d = head - s * 3F;
                    if (d >= 0F && d <= len) {
                        int[] p = point(path, stone ? len - d : d);
                        glow(p[0], p[1], 4F - s * 0.5F, rgb, 0.6F * (1F - s / 5F));
                        if (s == 0) {
                            fill(p[0], p[1], p[0] + 1, p[1] + 1, WHITE);
                        }
                    }
                }
            }
        }

        // The core, the brow socket: the stone in it, or a ring of its reserve.
        float a0 = reveal(0, t);
        float pop = easeOutBack(a0);
        boolean overCore = inside(mouseX, mouseY, coreX - 26, coreY - 26, 52, 52);
        float hc = hovered("core", overCore && !SynthSelf.brow.isEmpty());
        int ringColour = failing ? ((t * 3F) % 1F < 0.5F ? 0xFFFF4A4A : 0xFF5A1414) : accent;
        glow(coreX, coreY, (stone ? 36F : 30F) * pop + 2F * MathHelper.sin(t * 2F), failing ? 0xFF3030 : rgb, stone ? 0.5F : 0.3F);
        if (hc > 0.01F) {
            glow(coreX, coreY, 30F, 0xFFFFFF, 0.2F * hc);
        }
        int dots = 40;
        float shown = stone ? 1F : shownShare;
        float halfPi = (float) (Math.PI / 2D), twoPi = (float) (Math.PI * 2D);
        begin();
        for (int i = 0; i < dots; i++) {
            float ang = -halfPi + i / (float) dots * twoPi;
            float r = 23F * pop;
            int dx = Math.round(coreX + MathHelper.cos(ang) * r), dy = Math.round(coreY + MathHelper.sin(ang) * r);
            boolean lit = i < Math.round(shown * dots * MathHelper.clamp(a0 * 1.5F, 0F, 1F));
            fill(dx - 1, dy - 1, dx + 1, dy + 1, lit ? ringColour : 0xFF1A2026);
        }
        end();
        if (stone) {
            // Light wheeling round the stone.
            for (int k = 0; k < 3; k++) {
                float ang = t * 1.6F + k * twoPi / 3F;
                glow(coreX + MathHelper.cos(ang) * 23F * pop, coreY + MathHelper.sin(ang) * 23F * pop, 6F, 0xFFFFFF, 0.6F);
            }
            push();
            GlStateManager.translate(coreX, coreY + MathHelper.sin(t * 2F), 0F);
            float s = 1.6F * pop;
            GlStateManager.scale(s, s, 1F);
            item(SynthPlayer.stoneStack(player), -8, -8);
            pop();
        } else if (a0 > 0.3F) {
            String pct = Math.round(shownShare * 100F) + "%";
            shadow(pct, coreX - width(pct) / 2, coreY - 6, failing ? ringColour : WHITE);
            if (failing) {
                small("FAILING", coreX - smallWidth("FAILING") / 2, coreY + 5, ringColour);
            }
        }
        if (overCore) {
            if (stone) {
                tip.add(coloured(rgb, body.solar() ? "Solar Gem" : stoneTitle(body.stone())));
                tip.add(TextFormatting.GRAY + "Limitless. It charges your cells.");
                tip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + (SynthSelf.brow.isEmpty() ? "Worn on your head" : "Click to take it out of your brow"));
            } else {
                tip.add(coloured(rgb, "Core"));
                tip.add(TextFormatting.GRAY + "Reserve: " + rf(SynthSelf.reserve) + " / " + rf(SynthEnergy.RESERVE) + " RF");
                tip.add(TextFormatting.GRAY + "Cells: " + rf(Math.max(0L, SynthSelf.stored - SynthSelf.reserve)) + " RF");
                tip.add(TextFormatting.DARK_GRAY + "Shuts down " + SynthEnergy.GRACE / 20 + "s after running dry.");
                tip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + "Brow socket empty: click a carried stone or the Solar Gem to set it.");
            }
        }

        // What it holds, draws, and how long that lasts.
        int rx = x + 104, rw = PW - 110;
        stat(rx, y + 8, rw, "STORED", stone ? "∞" : rf(SynthSelf.stored) + " RF", WHITE, reveal(3, t));
        stat(rx, y + 26, rw, "DRAW", "-" + rf(SynthSelf.rate) + " RF/t", SynthSelf.rate > SynthEnergy.UPKEEP * 3 ? 0xFFFFC060 : WHITE, reveal(4, t));
        stat(rx, y + 44, rw, "LASTS", stone ? "forever" : runtime(), failing ? 0xFFFF4A4A : WHITE, reveal(5, t));

        // The cell bays.
        for (int i = 0; i < bays.length; i++) {
            float a = reveal(6 + i, t);
            if (a <= 0F) {
                continue;
            }
            ItemStack cell = SynthSelf.cells[i];
            int bx = bays[i];
            boolean over = inside(mouseX, mouseY, bx, bayY, NODE, NODE);
            float h = hovered("bay/" + i, over);
            int[] e = charge(cell);
            float full = e[1] <= 0 ? 0F : e[0] / (float) e[1];
            if (!cell.isEmpty()) {
                glow(bx + NODE / 2F, bayY + NODE / 2F, 18F, rgb, 0.15F + 0.25F * full);
            }
            if (h > 0.01F) {
                glow(bx + NODE / 2F, bayY + NODE / 2F, 20F, 0xFFFFFF, 0.2F * h);
            }
            push();
            GlStateManager.translate(bx + NODE / 2F, bayY + NODE / 2F, 0F);
            float scale = easeOutBack(a) * (1F + 0.1F * h);
            GlStateManager.scale(scale, scale, 1F);
            GlStateManager.translate(-NODE / 2F, -NODE / 2F, 0F);
            if (cell.isEmpty()) {
                begin();
                fill(0, 0, NODE, NODE, 0xC0080B0F);
                int c = alpha(accent, over ? 0.6F : 0.25F);
                for (int d = 0; d < NODE; d += 4) {
                    fill(d, 0, d + 2, 1, c);
                    fill(d, NODE - 1, d + 2, NODE, c);
                    fill(0, d, 1, d + 2, c);
                    fill(NODE - 1, d, NODE, d + 2, c);
                }
                fill(NODE / 2 - 3, NODE / 2, NODE / 2 + 4, NODE / 2 + 1, alpha(accent, over ? 0.8F : 0.3F));
                fill(NODE / 2, NODE / 2 - 3, NODE / 2 + 1, NODE / 2 + 4, alpha(accent, over ? 0.8F : 0.3F));
                end();
            } else {
                node(mix(0xFF3A4048, accent, 0.3F + 0.7F * full), true);
                item(cell, 5, 5);
            }
            pop();
            // Its charge, under it.
            fill(bx, bayY + NODE + 2, bx + NODE, bayY + NODE + 4, 0xFF161C22);
            if (!cell.isEmpty()) {
                fill(bx, bayY + NODE + 2, bx + Math.round(NODE * full), bayY + NODE + 4, full < 0.15F ? 0xFFFF5A4A : accent);
            }
            if (over) {
                if (cell.isEmpty()) {
                    tip.add(coloured(rgb, "Empty cell bay"));
                    tip.add(TextFormatting.GRAY + "Click a carried cell to set it here.");
                } else {
                    tip.add(coloured(rgb, cell.getDisplayName()));
                    tip.add(TextFormatting.GRAY + rf(e[0]) + " / " + rf(e[1]) + " RF");
                    tip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + "Click to take it out");
                }
            }
        }
        float ab = reveal(6, t);
        fadeSmall("CELL BAYS", x + 10, bayY - 18, lighten(accent, 0.3F), ab);

        // The cells (and brow stones) they carry, any of which goes in with a click.
        float ac = reveal(10, t);
        int cx = x + 150;
        fadeSmall("CARRIED", cx, bayY - 18, lighten(accent, 0.3F), ac);
        List<Integer> slots = new ArrayList<>();
        for (int s = 0; s < 36; s++) {
            if (carriable(player.inventory.getStackInSlot(s))) {
                slots.add(s);
            }
        }
        if (carriable(player.inventory.getStackInSlot(40))) {
            slots.add(40);
        }
        if (slots.isEmpty()) {
            fadeSmall("None", cx, bayY - 8, 0xFF5A6670, ac);
            if (inside(mouseX, mouseY, cx, bayY - 10, 40, 10)) {
                tip.add(coloured(rgb, "No cells carried"));
                tip.add(TextFormatting.GRAY + "Anything that holds FE can power the body.");
            }
        }
        for (int k = 0; k < Math.min(slots.size(), 6); k++) {
            int slot = slots.get(k);
            int ix = cx + (k % 3) * 18, iy = bayY - 9 + (k / 3) * 20;
            ItemStack stack = player.inventory.getStackInSlot(slot);
            boolean over = inside(mouseX, mouseY, ix, iy, 16, 16);
            float h = hovered("carried/" + slot, over);
            if (ac <= 0F) {
                continue;
            }
            boolean gem = SynthPlayer.browGem(stack);
            fill(ix - 1, iy - 1, ix + 17, iy + 17, mix(0xFF05080B, accent, 0.06F + 0.25F * h));
            outline(ix - 1, iy - 1, 18, 18, alpha(accent, 0.25F + 0.6F * h));
            item(stack, ix, iy);
            int[] e = charge(stack);
            if (!gem) {
                fill(ix, iy + 17, ix + Math.round(16F * (e[1] <= 0 ? 0F : e[0] / (float) e[1])), iy + 18, accent);
            }
            carried.add(new int[]{slot, ix, iy});
            if (over) {
                tip.add(coloured(rgb, stack.getDisplayName()));
                if (gem) {
                    tip.add(TextFormatting.GRAY + "Limitless power, set in your brow.");
                    tip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + (SynthSelf.brow.isEmpty() ? "Click to set it in your brow" : "Click to set it in your brow, in place of the one there"));
                } else {
                    tip.add(TextFormatting.GRAY + rf(e[0]) + " / " + rf(e[1]) + " RF");
                    tip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + (SynthSelf.cellCount() >= SynthEnergy.CELLS ? "Every bay is full" : "Click to set it in your body"));
                }
            }
        }
    }

    /** What the power page offers to set in the body: a cell, or a stone or the Solar Gem for the brow. */
    private static boolean carriable(ItemStack stack) {
        return SynthEnergy.isCell(stack) || SynthPlayer.browGem(stack);
    }

    /** A label over a value, fading in from the right. */
    private static void stat(int x, int y, int w, String label, String value, int colour, float a) {
        if (a <= 0.02F) {
            return;
        }
        int slide = Math.round((1F - easeOutCubic(a)) * 8F);
        small(label, x + slide, y, alpha(0xFF8A96A0, a));
        text(fit(value, w), x + slide, y + 7, alpha(colour, a));
    }

    /** How long what it holds lasts at what it draws now. */
    private static String runtime() {
        if (SynthSelf.failing > 0) {
            return "shutdown " + Math.max(0, (SynthEnergy.GRACE - SynthSelf.failing) / 20) + "s";
        }
        if (SynthSelf.rate <= 0L) {
            return "∞";
        }
        long seconds = SynthSelf.stored / SynthSelf.rate / 20L;
        if (seconds >= 3600L) {
            return seconds / 3600L + "h " + String.format(Locale.ROOT, "%02dm", seconds / 60L % 60L);
        }
        if (seconds >= 60L) {
            return seconds / 60L + "m " + String.format(Locale.ROOT, "%02ds", seconds % 60L);
        }
        return seconds + "s";
    }

    /** RF, short: 950, 12.5k, 1.25M. */
    private static String rf(long amount) {
        if (amount < 1_000L) {
            return String.valueOf(amount);
        }
        if (amount < 1_000_000L) {
            return trim(amount / 1_000D) + "k";
        }
        return trim(amount / 1_000_000D) + "M";
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, v < 10D ? "%.2f" : v < 100D ? "%.1f" : "%.0f", v);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    /** What an energy item holds, and can: {stored, capacity}. */
    private static int[] charge(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasCapability(CapabilityEnergy.ENERGY, null)) {
            return new int[]{0, 0};
        }
        IEnergyStorage storage = stack.getCapability(CapabilityEnergy.ENERGY, null);
        return storage == null ? new int[]{0, 0} : new int[]{storage.getEnergyStored(), storage.getMaxEnergyStored()};
    }

    // ------------------------------------------------------------------ identity

    private void identity(EntityPlayer player, EntitySynthezoid body, int x, int y, int mouseX, int mouseY, float t, int accent) {
        // The face it wears, framed large, and its switch under it.
        float a0 = reveal(0, t);
        int fx = x + 14, fy = y + 14, fs = 40;
        float pop = easeOutBack(a0);
        int glowColour = SynthSelf.projecting ? 0xCFF4FF : accent & 0xFFFFFF;
        glow(fx + fs / 2F, fy + fs / 2F, 34F * pop, glowColour, SynthSelf.projecting ? 0.45F : 0.2F);
        push();
        GlStateManager.translate(fx + fs / 2F, fy + fs / 2F, 0F);
        GlStateManager.scale(pop, pop, 1F);
        GlStateManager.translate(-fs / 2F, -fs / 2F, 0F);
        cut(-3, -3, fs + 6, fs + 6, 4, 0, 0xFF020304, 0xFF05080B);
        edge(-3, -3, fs + 6, fs + 6, 4, 0, alpha(SynthSelf.projecting ? 0xFFCFF4FF : accent, SynthSelf.projecting ? 0.85F : 0.4F));
        face(RenderSynthezoid.skinOf(body, player), 0, 0, fs);
        if (!SynthSelf.projecting) {
            fill(0, 0, fs, fs, 0x90060A10);
        } else {
            int scan = (int) ((t * 14F) % fs);
            fill(0, scan, fs, scan + 1, 0x60CFF4FF);
        }
        pop();
        int[] project = projectBox();
        float a1 = reveal(1, t);
        if (a1 > 0.05F) {
            button(project[0], project[1], project[2], project[3], SynthSelf.projecting ? "RELEASE" : "PROJECT",
                    SynthSelf.projecting ? 0xFF5EC8FF : accent, true, inside(mouseX, mouseY, project), t * 20F);
        }
        if (inside(mouseX, mouseY, project)) {
            tip.add(coloured(accent & 0xFFFFFF, SynthSelf.projecting ? "Drop the projection" : "Put on the human projection"));
        }

        // Name and face.
        int lx = x + 74;
        float a2 = reveal(2, t), a3 = reveal(3, t);
        fadeSmall("NAME", lx, y + 12, GREY, a2);
        if (a2 > 0.5F) {
            field(nameBox, lx, y + 20, accent, "");
            int[] setName = setNameBox();
            button(setName[0], setName[1], setName[2], setName[3], "SET", accent, changed(nameBox, SynthSelf.name, true), inside(mouseX, mouseY, setName), t * 20F);
        }
        fadeSmall("PROJECTED FACE", lx, y + 40, GREY, a3);
        if (a3 > 0.5F) {
            field(faceBox, lx, y + 48, accent, player.getGameProfile().getName());
            int[] setFace = setFaceBox();
            button(setFace[0], setFace[1], setFace[2], setFace[3], "SET", accent, changed(faceBox, SynthSelf.projectAs, false), inside(mouseX, mouseY, setFace), t * 20F);
            if (inside(mouseX, mouseY, lx, y + 48, 92, 12) && !faceBox.isFocused()) {
                tip.add(TextFormatting.GRAY + "A player's name. Empty: your own face.");
            }
        }

        // Their armour, shown or not.
        float a4 = reveal(4, t);
        fill(x + 8, y + 76, x + PW - 8, y + 77, alpha(accent, 0.15F * a4));
        fadeSmall("DISPLAY ARMOR", x + 14, y + 84, GREY, a4);
        if (a4 > 0.5F) {
            toggle(armorBodyBox(), "ON THE BODY", SynthSelf.armorBody, accent, mouseX, mouseY);
            toggle(armorFaceBox(), "ON THE PROJECTION", SynthSelf.armorProjection, accent, mouseX, mouseY);
        }

        // New Vision's look, while the Solar Gem is in their brow.
        float a5 = reveal(5, t);
        fill(x + 8, y + 113, x + PW - 8, y + 114, alpha(accent, 0.15F * a5));
        boolean solar = SynthSelf.stone.equals("SOLAR");
        fadeSmall("SOLAR GEM LOOK", x + 14, y + 121, solar ? 0xFFFFC85A : GREY, a5);
        if (a5 > 0.5F) {
            int[] look = lookBox();
            toggle(look, "NEW VISION", SynthSelf.newLook, solar ? 0xFF000000 | EntitySynthezoid.SOLAR_COLOUR : GREY, mouseX, mouseY);
            if (inside(mouseX, mouseY, look)) {
                tip.add(coloured(0xFFC85A, SynthSelf.newLook ? "Drawn as New Vision while the Solar Gem is worn" : "Your body's own look, even with the Solar Gem"));
                if (!solar) {
                    tip.add(TextFormatting.GRAY + "Set the Solar Gem in your brow to take it on.");
                }
            }
        }
    }

    private static boolean changed(GuiTextField box, String now, boolean needsText) {
        String value = box.getText().trim();
        return !(needsText && value.isEmpty()) && !value.equals(now);
    }

    /** A text field's well, dark, its edge lit while it is typed in; the field in it, or a hint while it is empty. */
    private static void field(GuiTextField box, int x, int y, int accent, String hint) {
        box.x = x + 4;
        box.y = y + 2;
        cut(x, y, 92, 12, 3, 0, 0xFF030507, 0xFF06090C);
        edge(x, y, 92, 12, 3, 0, alpha(accent, box.isFocused() ? 0.9F : 0.3F));
        if (box.getText().isEmpty() && !box.isFocused() && !hint.isEmpty()) {
            text(hint, box.x, box.y, GREY);
        } else {
            flush();
            box.drawTextBox();
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.enableBlend();
        }
    }

    /** A switch: a light that is lit when it is on, and its name. */
    private static void toggle(int[] b, String label, boolean on, int accent, int mouseX, int mouseY) {
        boolean over = inside(mouseX, mouseY, b);
        cut(b[0], b[1], b[2], b[3], 3, 0, mix(0xFF0B1116, accent, on ? (over ? 0.35F : 0.22F) : over ? 0.1F : 0.03F), 0xFF080C10);
        edge(b[0], b[1], b[2], b[3], 3, 0, on ? alpha(accent, over ? 1F : 0.75F) : over ? 0xFF4A5560 : 0xFF262D33);
        fill(b[0] + 5, b[1] + 5, b[0] + 10, b[1] + 10, on ? lighten(accent, 0.4F) : 0xFF20262C);
        if (on) {
            glow(b[0] + 7.5F, b[1] + 7.5F, 7F, accent & 0xFFFFFF, 0.5F);
        }
        small(label, b[0] + 14, b[1] + 5, on ? WHITE : GREY);
    }

    // ------------------------------------------------------------------ text, fading in; pictures

    private static void fade(String text, int x, int y, int colour, float a, boolean shadow) {
        if (a <= 0.03F) {
            return;
        }
        int slide = Math.round((1F - easeOutCubic(a)) * 6F);
        if (shadow) {
            shadow(text, x + slide, y, alpha(colour, a));
        } else {
            text(text, x + slide, y, alpha(colour, a));
        }
    }

    private static void fadeSmall(String text, int x, int y, int colour, float a) {
        if (a <= 0.03F) {
            return;
        }
        int slide = Math.round((1F - easeOutCubic(a)) * 6F);
        small(text, x + slide, y, alpha(colour, a));
    }

    /** A 16-pixel picture. */
    private static void icon(ResourceLocation texture, int x, int y) {
        flush();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc().getTextureManager().bindTexture(texture);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, 16, 16, 16, 16);
    }

    /** A skin's face, and its hat layer over it, {@code size} pixels square. */
    private static void face(ProjectionSkins.Skin skin, int x, int y, int size) {
        flush();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc().getTextureManager().bindTexture(skin.texture());
        Gui.drawScaledCustomSizeModalRect(x, y, 8F, 8F, 8, 8, size, size, 64F, 64F);
        Gui.drawScaledCustomSizeModalRect(x, y, 40F, 8F, 8, 8, size, size, 64F, 64F);
    }

    // ------------------------------------------------------------------ what each shows

    /** Their ability by its key, as Lucraft has it for them. */
    @Nullable
    private static Ability ability(EntityPlayer player, String key) {
        for (Ability ability : Ability.getAbilities(player)) {
            if (key.equals(ability.getKey())) {
                return ability;
            }
        }
        return null;
    }

    /** An ability's state, and its colour (hex). */
    private static String[] state(EntityPlayer player, String ability) {
        boolean failing = SynthSelf.failing > 0;
        switch (ability) {
            case "synth_beam": {
                Ability beam = ability(player, ability);
                if (beam != null && beam.isEnabled() || SynthPlayer.firing(player)) {
                    return new String[]{"FIRING", "FFFFD45A"};
                }
                if (failing) {
                    return new String[]{"OFFLINE", "FFFF5A4A"};
                }
                if (cooling(player, ability) > 0F) {
                    return new String[]{"COOLING", "FF8A96A0"};
                }
                return SynthSelf.limitless() || SynthSelf.stored >= SynthEnergy.BEAM_START ? new String[]{"HOLD", "FF7CF0A0"}
                        : new String[]{"NEED POWER", "FFFF6A6A"};
            }
            case "synth_projection":
                return SynthSelf.projecting ? new String[]{"ON", "FFCFF4FF"} : new String[]{"OFF", "FF8A96A0"};
            case "synth_phase":
            case "synth_density": {
                boolean phase = "synth_phase".equals(ability);
                if (phase ? SynthSelf.phased() : SynthSelf.dense()) {
                    return phase ? new String[]{"PHASED", "FFCFF4FF"} : new String[]{"DENSE", "FFC8CED8"};
                }
                if (failing) {
                    return new String[]{"OFFLINE", "FFFF5A4A"};
                }
                return SynthSelf.limitless() || SynthSelf.stored >= SynthEnergy.SHIFT ? new String[]{"READY", "FF7CF0A0"}
                        : new String[]{"NEED POWER", "FFFF6A6A"};
            }
            case "synth_flight":
                if (failing) {
                    return new String[]{"OFFLINE", "FFFF5A4A"};
                }
                return !player.onGround ? new String[]{"AIRBORNE", "FFDDF4FF"} : new String[]{"READY", "FF7CF0A0"};
            default:
                return new String[]{"PASSIVE", "FFB49CFF"};
        }
    }

    /** How much of its cooldown an ability has left, 0 to 1. */
    private static float cooling(EntityPlayer player, String key) {
        Ability ability = ability(player, key);
        return ability == null || !ability.hasCooldown() ? 0F : MathHelper.clamp(ability.getCooldown() / (float) ability.getMaxCooldown(), 0F, 1F);
    }

    /** Its power level, one to ten: its body's, and its stone's on top of that. */
    static int powerLevel(EntitySynthezoid body, @Nullable EnumInfinityStone stone) {
        int base = body.getVariant() == EntitySynthezoid.Variant.WHITE_VISION ? 5 : 4;
        if (stone == null) {
            return base;
        }
        int extra;
        switch (stone) {
            case POWER:
                extra = 6;
                break;
            case SPACE:
            case REALITY:
            case TIME:
                extra = 5;
                break;
            default:
                extra = 4;
                break;
        }
        return Math.min(10, base + extra);
    }

    private static String stoneTitle(@Nullable EnumInfinityStone stone) {
        if (stone == null) {
            return "Infinity Stone";
        }
        return capital(stone.name()) + " Stone";
    }

    private static String capital(String s) {
        String n = s.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private static ResourceLocation icon(String ability) {
        return new ResourceLocation("eternity", "textures/abilities/" + ability + ".png");
    }

    private static int healthColour(float hp) {
        return hp > 0.5F ? 0xFFDDF4FF : hp > 0.25F ? 0xFFFFC060 : 0xFFFF4A4A;
    }

    private static int accent(EntitySynthezoid body) {
        return palette(body.palette());
    }

    // ------------------------------------------------------------------ where things are, and input

    private int[] setNameBox() {
        return new int[]{ox + PX + 170, oy + PY + 20, 26, 12};
    }

    private int[] setFaceBox() {
        return new int[]{ox + PX + 170, oy + PY + 48, 26, 12};
    }

    private int[] projectBox() {
        return new int[]{ox + PX + 8, oy + PY + 62, 52, 12};
    }

    private int[] armorBodyBox() {
        return new int[]{ox + PX + 14, oy + PY + 94, 80, 15};
    }

    private int[] armorFaceBox() {
        return new int[]{ox + PX + 100, oy + PY + 94, 96, 15};
    }

    private int[] lookBox() {
        return new int[]{ox + PX + 100, oy + PY + 117, 96, 15};
    }

    private static boolean over(GuiTextField box, int mouseX, int mouseY) {
        return mouseX >= box.x - 4 && mouseX < box.x + 88 && mouseY >= box.y - 2 && mouseY < box.y + 10;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        super.mouseClicked(mouseX, mouseY, button);
        // The rail.
        if (inside(mouseX, mouseY, ox, oy, RAIL_W, H)) {
            int i = (mouseY - oy - 4) / 30;
            if (button == 0 && mouseY >= oy + 4 && i < Page.values().length && Page.values()[i] != page) {
                choose(Page.values()[i]);
            }
            return;
        }
        if (page == Page.IDENTITY) {
            boolean name = over(nameBox, mouseX, mouseY), face = over(faceBox, mouseX, mouseY);
            if (name) {
                nameBox.mouseClicked(mouseX, mouseY, button);
            }
            if (face) {
                faceBox.mouseClicked(mouseX, mouseY, button);
            }
            nameBox.setFocused(name);
            faceBox.setFocused(face);
            if (name || face) {
                return;
            }
        }
        if (button != 0) {
            return;
        }
        switch (page) {
            case IDENTITY:
                if (inside(mouseX, mouseY, setNameBox())) {
                    rename();
                } else if (inside(mouseX, mouseY, setFaceBox())) {
                    setFace();
                } else if (inside(mouseX, mouseY, projectBox())) {
                    send(MsgSynthSelf.PROJECT, "");
                } else if (inside(mouseX, mouseY, armorBodyBox())) {
                    send(MsgSynthSelf.ARMOR_BODY, "");
                } else if (inside(mouseX, mouseY, armorFaceBox())) {
                    send(MsgSynthSelf.ARMOR_PROJECTION, "");
                } else if (inside(mouseX, mouseY, lookBox())) {
                    send(MsgSynthSelf.LOOK, "");
                }
                break;
            case POWER: {
                int coreX = ox + PX + 46, coreY = oy + PY + 40;
                if (!SynthSelf.brow.isEmpty() && inside(mouseX, mouseY, coreX - 26, coreY - 26, 52, 52)) {
                    send(MsgSynthSelf.EJECT, String.valueOf(MsgSynthSelf.BROW_BAY));
                    return;
                }
                for (int i = 0; i < SynthEnergy.CELLS; i++) {
                    if (!SynthSelf.cells[i].isEmpty() && inside(mouseX, mouseY, ox + PX + 10 + i * 34, oy + PY + BAY_Y, NODE, NODE)) {
                        send(MsgSynthSelf.EJECT, String.valueOf(i));
                        return;
                    }
                }
                for (int[] c : carried) {
                    if (inside(mouseX, mouseY, c[1], c[2], 16, 16)) {
                        send(MsgSynthSelf.INSTALL, String.valueOf(c[0]));
                        return;
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    private void choose(Page next) {
        page = next;
        remembered = next;
        shownAt = now();
        hover.clear();
        nameBox.setFocused(false);
        faceBox.setFocused(false);
        play(SoundEvents.BLOCK_NOTE_CHIME, 0.9F + next.ordinal() * 0.1F, 0.8F);
    }

    /**
     * A key: while a field is typed in, Enter sets it, Escape leaves it, the rest are its; otherwise Escape or the
     * inventory key closes the menu.
     */
    @Override
    protected void keyTyped(char c, int key) throws IOException {
        GuiTextField box = nameBox.isFocused() ? nameBox : faceBox.isFocused() ? faceBox : null;
        if (box == null) {
            if (mc.gameSettings.keyBindInventory.isActiveAndMatches(key)) {
                mc.displayGuiScreen(null);
                return;
            }
            super.keyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            if (box == nameBox) {
                rename();
            } else {
                setFace();
            }
            box.setFocused(false);
        } else if (key == Keyboard.KEY_ESCAPE) {
            box.setFocused(false);
        } else {
            box.textboxKeyTyped(c, key);
        }
    }

    private void rename() {
        if (changed(nameBox, SynthSelf.name, true)) {
            send(MsgSynthSelf.RENAME, nameBox.getText().trim());
        }
    }

    private void setFace() {
        if (changed(faceBox, SynthSelf.projectAs, false)) {
            send(MsgSynthSelf.PROJECT_AS, faceBox.getText().trim());
        }
    }

    private void send(int action, String text) {
        play(SoundEvents.UI_BUTTON_CLICK, 1.4F, 0.35F);
        EternityNetwork.sendToServer(new MsgSynthSelfAct(action, text));
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        mc.getSoundHandler().playSound(PositionedSoundRecord.getRecord(sound, pitch, volume));
    }
}
