package com.matoon.eternity.client.gui;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.State;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import com.matoon.eternity.entity.LinkedSynths;
import com.matoon.eternity.entity.SynthLink;
import com.matoon.eternity.item.EternityItems;
import com.matoon.eternity.item.ItemSolarGem;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthAct;
import com.matoon.eternity.network.MsgSynthMenu;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static com.matoon.eternity.client.gui.SynthUi.*;

/**
 * The link glasses' window onto every synthezoid that answers to you, live (it asks again every half second while
 * open), laid out as the power menu is ({@link SynthezoidTab}): down the left a rail of them, however many, each a gem
 * in its body's colour with its health under it (dim when out of range, scrolled with the wheel), and at its foot,
 * calling every one back at once; over the page a header with the chosen one's name and what it is doing; the page
 * itself popping in piece by piece as one is chosen, motes of the link's blue drifting up behind it, detail in tooltips.
 * <p>
 * The page: the synthezoid itself in a lit alcove, turning to follow the pointer, its integrity under it; beside it what
 * it is doing and to whom, how far, the stone in its brow, whose mind or what program, its chip; under those, its
 * orders: follow or stay, its human projection, call it back to you (flying, phasing through what is in its way),
 * rename it, dock it, and shut it down (held a moment, so it is never an accident), which leaves it defenceless until a
 * chip is put back in its head. {@link MsgSynthMenu} in, {@link MsgSynthAct} out.
 */
@SideOnly(Side.CLIENT)
public class GuiSynthControl extends GuiScreen {

    private static final int BLUE = 0xFF5EC8FF, CYAN = 0xFF8FF4FF, MUTED = 0xFF8AA0B4, FAINT = 0xFF4A5A6C;
    private static final int RED = 0xFFE5484D, GREEN = 0xFF5BD68A, AMBER = 0xFFFFB347;
    private static final long SHUTDOWN_HOLD = 800L;
    /** The window, and inside it the rail, the header and the page. */
    private static final int WW = 300, WH = 196, IX = 8, IY = 18, IW = WW - 16, IH = WH - IY - 8;
    private static final int RAIL_W = 32, HEADER_H = 26, PITCH = 30;
    private static final int PX = RAIL_W + 1, PY = HEADER_H, PW = IW - RAIL_W - 1, PH = IH - HEADER_H;

    private MsgSynthMenu menu;
    @Nullable
    private UUID selected;
    private int left, top, ticks, updatedAt, scroll;
    private float openedAt = -10F, shownAt = -10F, ghost = -1F, dt;
    private long lastFrame, holdSince = -1L;
    private final Map<String, Float> hover = new HashMap<>();
    private final List<String> tip = new ArrayList<>();
    @Nullable
    private GuiTextField renaming;

    public GuiSynthControl(MsgSynthMenu menu) {
        this.menu = menu;
        if (!menu.entries.isEmpty()) {
            selected = menu.entries.get(0).id;
        }
    }

    /** Who answers to you, as the server last said (every second while the glasses are on). */
    private static List<MsgSynthMenu.Entry> roster = Collections.emptyList();

    public static List<MsgSynthMenu.Entry> roster() {
        return roster;
    }

    /**
     * The server's answer: opens the window (on one of them, if a slot on the bar named it), or updates it in place.
     * Also keeps {@link LinkedSynths#clientCount} for the glasses' slot abilities.
     */
    public static void receive(MsgSynthMenu menu) {
        roster = Collections.unmodifiableList(new ArrayList<>(menu.entries));
        LinkedSynths.clientCount = menu.entries.size();
        Minecraft mc = Minecraft.getMinecraft();
        UUID focus = menu.focus >= 0 && menu.focus < menu.entries.size() ? menu.entries.get(menu.focus).id : null;
        if (mc.currentScreen instanceof GuiSynthControl) {
            GuiSynthControl open = (GuiSynthControl) mc.currentScreen;
            open.menu = menu;
            open.updatedAt = open.ticks;
            if (focus != null) {
                open.choose(focus, true);
                open.scrollTo(menu.focus);
            } else if (open.entry() == null && !menu.entries.isEmpty()) {
                open.choose(menu.entries.get(0).id, false);
            }
        } else if (menu.open) {
            GuiSynthControl screen = new GuiSynthControl(menu);
            if (focus != null) {
                screen.selected = focus;
                screen.scrollTo(menu.focus);
            }
            mc.displayGuiScreen(screen);
        }
    }

    @Nullable
    private MsgSynthMenu.Entry entry() {
        for (MsgSynthMenu.Entry e : menu.entries) {
            if (e.id.equals(selected)) {
                return e;
            }
        }
        return null;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = (width - WW) / 2;
        top = (height - WH) / 2;
        if (openedAt < -5F) {
            openedAt = now();
            shownAt = openedAt + 0.36F;
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.9F);
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        ticks++;
        if (ticks % 10 == 0) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.OPEN, null));
        }
        // The server answers only while the glasses are on.
        if (ticks - updatedAt > 40) {
            mc.displayGuiScreen(null);
            return;
        }
        if (renaming != null) {
            renaming.updateCursorCounter();
        }
        MsgSynthMenu.Entry e = entry();
        if (holdSince >= 0L && Minecraft.getSystemTime() - holdSince >= SHUTDOWN_HOLD && e != null) {
            holdSince = -1L;
            sound(SoundEvents.BLOCK_PISTON_CONTRACT, 1.2F);
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.SHUT_DOWN, e.id));
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        tip.clear();
        long millis = Minecraft.getSystemTime();
        dt = lastFrame == 0L ? 0F : MathHelper.clamp((millis - lastFrame) / 1000F, 0F, 0.1F);
        lastFrame = millis;
        float t = now();
        // The window opens out from its middle.
        float open = easeOutBack(MathHelper.clamp((t - openedAt) / 0.35F, 0F, 1F));
        push();
        GlStateManager.translate(left + WW / 2F, top + WH / 2F, 0F);
        GlStateManager.scale(1F, Math.max(0.02F, open), 1F);
        GlStateManager.translate(-(left + WW / 2F), -(top + WH / 2F), 0F);
        begin();
        window(t);
        int x = left + IX, y = top + IY;
        gradient(x, y, x + IW, y + IH, mix(0xFF111921, BLUE, 0.08F), 0xFF06090C);
        if (open >= 0.99F) {
            // Clipped to the page, so only once the window has opened (the clip doesn't follow its scaling).
            scissor(x + PX, y + PY, x + IW, y + IH);
            motes(x + PX, y + PY, PW, PH, t);
            noScissor();
        }
        rail(x, y, mouseX, mouseY, t);
        MsgSynthMenu.Entry e = entry();
        if (e == null) {
            header(null, x + PX, y, t);
            String none = "NO SYNTHEZOIDS LINKED";
            float pulse = 0.6F + 0.3F * MathHelper.sin(t * 3F);
            text(none, x + PX + (PW - width(none)) / 2, y + PY + PH / 2 - 10, alpha(MUTED, pulse));
            String hint = "Build one round a Mind Chip or a chip you programmed.";
            small(hint, x + PX + (PW - smallWidth(hint)) / 2, y + PY + PH / 2 + 4, FAINT);
        } else {
            header(e, x + PX, y, t);
            page(e, x + PX, y + PY, mouseX, mouseY, t);
        }
        end();
        pop();
        if (!tip.isEmpty() && open >= 1F) {
            tooltip(tip, mouseX, mouseY, 180);
        }
    }

    /** The window round it all: dark glass, a hairline of blue, brackets at its corners, the glasses and the title. */
    private void window(float t) {
        int x = left, y = top;
        cut(x - 3, y - 3, WW + 6, WH + 6, 0, 0, 0x50000000, 0x50000000);
        gradient(x, y, x + WW, y + WH, mix(0xFA111921, BLUE, 0.06F), 0xFA080C10);
        edge(x, y, WW, WH, 0, 0, alpha(BLUE, 0.55F));
        edge(x + IX - 1, y + IY - 1, IW + 2, IH + 2, 0, 0, alpha(BLUE, 0.3F));
        brackets(x + 2, y + 2, WW - 4, WH - 4, 6, alpha(BLUE, 0.9F));
        // The glasses themselves.
        int gx = x + 13, gy = y + 9;
        glow(gx, gy, 9F + MathHelper.sin(t * 2F), BLUE & 0xFFFFFF, 0.45F);
        item(new ItemStack(EternityItems.SYNTH_GLASSES), gx - 8, gy - 8);
        text("SYNTHEZOID LINK", x + 23, y + 5, lighten(BLUE, 0.45F));
        float pulse = 0.6F + 0.4F * MathHelper.sin(t * 2F);
        fill(x + 6, y + IY - 3, x + 26 + width("SYNTHEZOID LINK"), y + IY - 2, alpha(BLUE, 0.85F * pulse));
        int inRange = 0;
        for (MsgSynthMenu.Entry e : menu.entries) {
            inRange += e.loaded ? 1 : 0;
        }
        String count = menu.entries.size() + " LINKED  //  " + inRange + " IN RANGE";
        small(count, x + WW - 8 - smallWidth(count), y + 7, alpha(lighten(BLUE, 0.2F), 0.8F));
    }

    /** Motes of the link's blue drifting up the page. */
    private static void motes(int x, int y, int w, int h, float t) {
        for (int i = 0; i < 18; i++) {
            float a = hash(i * 3 + 11), b = hash(i * 3 + 12), c = hash(i * 3 + 13);
            float speed = 3F + b * 7F;
            float mx = x + a * w + MathHelper.sin(t * 0.6F + i) * 5F;
            float my = y + h + 6F - (t * speed + c * (h + 12F)) % (h + 12F);
            glow(mx, my, 2.5F + c * 2.5F, BLUE & 0xFFFFFF, 0.08F + 0.16F * (0.5F + 0.5F * MathHelper.sin(t * 1.7F + i * 1.3F)));
        }
    }

    private float reveal(int i, float t) {
        return MathHelper.clamp((t - shownAt - i * 0.05F) / 0.3F, 0F, 1F);
    }

    private float hovered(String key, boolean over) {
        float h = hover.containsKey(key) ? hover.get(key) : 0F;
        h += ((over ? 1F : 0F) - h) * Math.min(1F, dt * 14F);
        hover.put(key, h);
        return h;
    }

    // ------------------------------------------------------------------ the rail

    private int rows() {
        return (IH - 8 - PITCH) / PITCH;
    }

    /** Every synthezoid linked, down the left, and at the foot, calling them all back. */
    private void rail(int x, int y, int mouseX, int mouseY, float t) {
        fill(x, y, x + RAIL_W, y + IH, 0xB00A0E12);
        fill(x + RAIL_W, y, x + RAIL_W + 1, y + IH, alpha(BLUE, 0.55F));
        int rows = rows();
        scroll = MathHelper.clamp(scroll, 0, Math.max(0, menu.entries.size() - rows));
        for (int i = scroll; i < Math.min(menu.entries.size(), scroll + rows); i++) {
            MsgSynthMenu.Entry e = menu.entries.get(i);
            int sy = y + 4 + (i - scroll) * PITCH, cx = x + RAIL_W / 2, cy = sy + 11;
            boolean chosen = e.id.equals(selected), over = inside(mouseX, mouseY, x, sy, RAIL_W, PITCH - 2);
            float h = hovered("rail/" + e.id, over || chosen);
            int body = variantColour(e), rgb = body & 0xFFFFFF;
            float pop = easeOutBack(MathHelper.clamp((t - openedAt - 0.1F - (i - scroll) * 0.05F) / 0.3F, 0F, 1F));
            if (chosen) {
                glow(cx, cy, 15F + 2F * MathHelper.sin(t * 2.4F), rgb, 0.5F);
                fill(x, sy, x + 2, sy + 22, body);
            } else if (over) {
                glow(cx, cy, 13F, rgb, 0.28F);
            }
            push();
            GlStateManager.translate(cx, cy + (chosen ? MathHelper.sin(t * 2F) * 0.8F : 0F), 0F);
            float scale = pop * (0.85F + 0.25F * h);
            GlStateManager.scale(scale, scale, 1F);
            int lit = e.loaded ? body : mix(body, 0xFF20262C, 0.7F);
            diamond(0, 0, 7, 0xFF080B0F);
            diamond(0, 0, 6, darken(lit, 0.4F));
            diamond(0, 0, 4, lit);
            diamond(0, 0, 1, e.loaded ? 0xE0FFFFFF : 0x60FFFFFF);
            if (e.state == State.OFFLINE.ordinal() && e.loaded) {
                fill(-5, -1, 6, 1, RED);
            }
            pop();
            // Its health, under it.
            float health = MathHelper.clamp(e.health / Math.max(1F, e.maxHealth), 0F, 1F);
            int bx = x + 5, bw = RAIL_W - 10, by = sy + 21;
            fill(bx, by, bx + bw, by + 2, 0xFF161C22);
            fill(bx, by, bx + Math.round(bw * health * pop), by + 2, e.loaded ? healthColour(health) : alpha(healthColour(health), 0.35F));
            if (over) {
                tip.add(coloured(rgb, TextFormatting.BOLD + displayName(e)));
                tip.add(coloured(stateColour(e) & 0xFFFFFF, stateName(e)));
                tip.add(TextFormatting.GRAY + distanceText(e));
            }
        }
        if (menu.entries.size() > rows) {
            // Where in the roster the rail is.
            int track = rows * PITCH - 4, thumb = Math.max(8, track * rows / menu.entries.size());
            int ty = y + 4 + (track - thumb) * scroll / Math.max(1, menu.entries.size() - rows);
            fill(x + RAIL_W - 2, ty, x + RAIL_W - 1, ty + thumb, alpha(BLUE, 0.7F));
        }
        // At the foot: every one of them, back to you.
        int[] all = recallAllBox();
        boolean any = anyCanCome(), over = inside(mouseX, mouseY, all);
        float h = hovered("recall_all", over && any);
        int cx = all[0] + all[2] / 2, cy = all[1] + all[3] / 2;
        fill(x + 4, all[1] - 3, x + RAIL_W - 4, all[1] - 2, alpha(BLUE, 0.2F));
        if (any) {
            glow(cx, cy, 11F + 3F * h, BLUE & 0xFFFFFF, 0.2F + 0.3F * h);
        }
        int c = any ? alpha(BLUE, 0.6F + 0.4F * h) : FAINT;
        for (int k = 0; k < 3; k++) {
            // Chevrons pointing in, toward you, running when it can be pressed.
            float phase = (t * 1.5F + k * 0.33F) % 1F;
            int a = any ? alpha(c, 0.4F + 0.6F * (1F - Math.abs(phase - 0.5F) * 2F)) : c;
            int oy = cy - 5 + k * 4;
            for (int s = 0; s < 4; s++) {
                fill(cx - 4 + s, oy + s, cx - 3 + s, oy + s + 1, a);
                fill(cx + 3 - s, oy + s, cx + 4 - s, oy + s + 1, a);
            }
        }
        if (over) {
            tip.add(coloured(BLUE, "Recall all"));
            tip.add(TextFormatting.GRAY + (any ? "Every synthezoid in range flies to you, through whatever is in its way." : "None in range can come."));
        }
    }

    private boolean anyCanCome() {
        for (MsgSynthMenu.Entry e : menu.entries) {
            if (e.loaded && e.state != State.OFFLINE.ordinal()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ the header

    private void header(@Nullable MsgSynthMenu.Entry e, int x, int y, float t) {
        int colour = e == null ? BLUE : variantColour(e), rgb = colour & 0xFFFFFF;
        gradient(x, y, x + PW, y + HEADER_H, 0x60000000 | rgb, 0x08000000 | rgb);
        fill(x, y + HEADER_H - 1, x + PW, y + HEADER_H, 0x80000000 | rgb);
        if (e == null) {
            shadow(TextFormatting.BOLD + "ROSTER", x + 6, y + 4, lighten(BLUE, 0.35F));
            small("Nothing answers to you yet", x + 6, y + 15, 0xFFB8C4CE);
            return;
        }
        float in = easeOutCubic(reveal(0, t));
        int slide = Math.round((1F - in) * 6F);
        if (renaming != null) {
            cut(x + 4, y + 2, 128, 12, 3, 0, 0xFF030507, 0xFF06090C);
            edge(x + 4, y + 2, 128, 12, 3, 0, alpha(CYAN, 0.9F));
            renaming.x = x + 8;
            renaming.y = y + 4;
            flush();
            renaming.drawTextBox();
        } else {
            shadow(TextFormatting.BOLD + fit(displayName(e).toUpperCase(Locale.ROOT), 130), x + 6 - slide, y + 4, alpha(lighten(colour, 0.35F), in));
        }
        String sub = variant(e).title.toUpperCase(Locale.ROOT) + " // " + (e.program.isEmpty() ? (e.mind.isEmpty() ? "NO PROGRAM" : "MIND OF " + e.mind.toUpperCase(Locale.ROOT))
                : "PROGRAM " + e.program.toUpperCase(Locale.ROOT));
        small(fit(sub, (int) (150 / 0.75F)), x + 6 - slide, y + 16, alpha(0xFFB8C4CE, in));
        // On the right: what it is doing, and how far.
        String state = stateName(e);
        int sc = stateColour(e);
        boolean urgent = e.loaded && (e.state == State.OFFLINE.ordinal() || e.health / Math.max(1F, e.maxHealth) < 0.25F);
        int shown = urgent && (t * 3F) % 1F < 0.5F ? lighten(sc, 0.3F) : sc;
        shadow(state, x + PW - 6 - width(state), y + 4, shown);
        String far = shortDistance(e).toUpperCase(Locale.ROOT);
        small(far, x + PW - 6 - smallWidth(far), y + 16, alpha(lighten(BLUE, 0.25F), 0.9F));
    }

    // ------------------------------------------------------------------ the page

    private void page(MsgSynthMenu.Entry e, int x, int y, int mouseX, int mouseY, float t) {
        int colour = variantColour(e), rgb = colour & 0xFFFFFF;
        float share = MathHelper.clamp(e.health / Math.max(1F, e.maxHealth), 0F, 1F);
        if (ghost < 0F || share > ghost) {
            ghost = share;
        } else {
            ghost = Math.max(share, ghost - dt * 0.4F);
        }

        // The synthezoid itself, in a lit alcove, turning to follow the pointer; its integrity under it.
        int ax = x + 6, ay = y + 6, aw = 74, ah = PH - 12;
        float a0 = reveal(0, t);
        cut(ax, ay, aw, ah, 4, 4, 0xFF05080B, mix(0xFF080C10, colour, 0.1F));
        edge(ax, ay, aw, ah, 4, 4, alpha(BLUE, 0.35F * a0));
        brackets(ax + 2, ay + 2, aw - 4, ah - 4, 5, alpha(BLUE, 0.8F * a0));
        int feet = ay + ah - 20, cx = ax + aw / 2;
        glow(cx, feet, 26F, rgb, 0.35F * a0);
        fill(cx - 20, feet, cx + 21, feet + 1, alpha(colour, 0.5F * a0));
        Entity found = e.entityId >= 0 && mc.world != null ? mc.world.getEntityByID(e.entityId) : null;
        boolean drawn = false;
        if (found instanceof EntitySynthezoid && a0 > 0.05F) {
            int scale = Math.max(1, Math.round(40F * easeOutBack(a0)));
            // Only once the window has opened: the clip doesn't follow its scaling.
            if (reveal(0, t) >= 0F && (t - openedAt) > 0.35F) {
                scissor(ax + 1, ay + 1, ax + aw - 1, ay + ah - 1);
                drawn = body((EntitySynthezoid) found, cx, feet, scale, cx - mouseX, feet - 62 - mouseY);
                noScissor();
            } else {
                drawn = true;
            }
        }
        if (!drawn) {
            String lost = e.docked ? "ASLEEP IN ITS CHAMBER" : e.loaded ? "OUT OF SIGHT" : "SIGNAL LOST";
            float pulse = 0.5F + 0.3F * MathHelper.sin(t * 3F);
            small(lost, cx - smallWidth(lost) / 2, ay + ah / 2 - 8, alpha(MUTED, pulse * a0));
        }
        int scan = ay + 3 + (int) ((t * 22F) % (ah - 6));
        push();
        translate(0F, 0F, 150F);
        fill(ax + 2, scan, ax + aw - 2, scan + 1, alpha(BLUE, 0.15F));
        pop();
        // Integrity: the ghost of what it just lost easing down behind it.
        int ix = ax + 5, iw = aw - 10, iy = ay + ah - 12;
        fill(ix - 1, iy - 1, ix + iw + 1, iy + 5, 0xFF030507);
        fill(ix, iy, ix + Math.round(iw * ghost * a0), iy + 4, 0x90CFE8FF);
        gauge(ix, iy, iw, 4, share * easeOutCubic(a0), 10, healthColour(share), 0xFF161C22);
        if (inside(mouseX, mouseY, ax, ay, aw, ah)) {
            tip.add(coloured(rgb, String.format(Locale.ROOT, "Integrity %.0f / %.0f", e.health, e.maxHealth)));
            tip.add(TextFormatting.GRAY + (e.loaded ? "Its gaze follows your cursor." : "Last seen " + distanceText(e) + "."));
        }

        // Beside it, at a glance.
        int rx = x + 88, cw = (PW - 96) / 2;
        String stone = stoneName(e);
        stat(rx, y + 6, cw, "STATE", stateName(e), stateColour(e), reveal(1, t), mouseX, mouseY,
                e.state == State.OFFLINE.ordinal() ? (e.hasChip ? "Its head stands open. The chip can be taken out." : "Its head is open and empty. Anyone could slip a chip in.") : null);
        stat(rx + cw + 6, y + 6, cw, "TARGET", e.target.isEmpty() ? "None" : e.target, e.target.isEmpty() ? FAINT : RED, reveal(2, t), mouseX, mouseY, null);
        stat(rx, y + 26, cw, "RANGE", shortDistance(e), e.loaded ? WHITE : FAINT, reveal(3, t), mouseX, mouseY, distanceText(e));
        stat(rx + cw + 6, y + 26, cw, "STONE", stone.isEmpty() ? "None" : stone.replace(" Stone", ""), stone.isEmpty() ? FAINT : stoneColour(e), reveal(4, t), mouseX, mouseY,
                stone.isEmpty() ? null : stone + " in its brow");
        stat(rx, y + 46, cw, "ARMOUR", e.loaded ? String.valueOf(e.armor) : "?", WHITE, reveal(5, t), mouseX, mouseY, null);
        stat(rx + cw + 6, y + 46, cw, "CHIP", e.hasChip ? "Seated" : "Removed", e.hasChip ? GREEN : RED, reveal(6, t), mouseX, mouseY,
                e.mind.isEmpty() ? (e.program.isEmpty() ? null : "Runs the program " + e.program) : "Holds the mind of " + e.mind);

        // Its orders.
        boolean offline = e.state == State.OFFLINE.ordinal() || e.state == State.BOOT.ordinal();
        boolean can = e.loaded && !offline;
        float a7 = reveal(7, t);
        fill(rx, y + 70, x + PW - 6, y + 71, alpha(BLUE, 0.18F * a7));
        fadeSmall("ORDERS", rx, y + 74, lighten(BLUE, 0.3F), a7);
        if (e.docked && a7 > 0.5F) {
            small("IN ITS CHAMBER", x + PW - 6 - smallWidth("IN ITS CHAMBER"), y + 74, CYAN);
        } else if (!can && a7 > 0.5F) {
            String why = !e.loaded ? "OUT OF RANGE" : e.state == State.BOOT.ordinal() ? "BOOTING" : "OFFLINE";
            small(why, x + PW - 6 - smallWidth(why), y + 74, AMBER);
        }
        if (reveal(8, t) > 0.5F) {
            toggle(followBox(), "FOLLOW", !e.staying, can, mouseX, mouseY, t);
            toggle(stayBox(), "STAY", e.staying, can, mouseX, mouseY, t);
            toggle(projectBox(), "PROJECT", e.projecting, can, mouseX, mouseY, t);
        }
        if (reveal(9, t) > 0.5F) {
            int[] r = recallBox(), s = shutdownBox(), n = renameBox();
            button(r[0], r[1], r[2], r[3], e.docked ? "WAKE" : "RECALL", e.docked ? CYAN : BLUE, can || e.docked, inside(mouseX, mouseY, r), t * 20F);
            float held = holdSince >= 0L ? MathHelper.clamp((Minecraft.getSystemTime() - holdSince) / (float) SHUTDOWN_HOLD, 0F, 1F) : 0F;
            button(s[0], s[1], s[2], s[3], held > 0F ? "HOLD..." : "SHUT DOWN", RED, can, inside(mouseX, mouseY, s), t * 20F);
            if (held > 0F) {
                fill(s[0] + 2, s[1] + s[3] - 3, s[0] + 2 + Math.round((s[2] - 4) * held), s[1] + s[3] - 2, RED);
                glow(s[0] + 2 + (s[2] - 4) * held, s[1] + s[3] - 2.5F, 6F, RED & 0xFFFFFF, 0.8F);
            }
            button(n[0], n[1], n[2], n[3], renaming != null ? "KEEP" : "RENAME", BLUE, e.loaded, inside(mouseX, mouseY, n), t * 20F);
            int[] d = dockBox();
            button(d[0], d[1], d[2], d[3], "DOCK", CYAN, can, inside(mouseX, mouseY, d), t * 20F);
        }
        orderTips(e, mouseX, mouseY, can);
    }

    private void orderTips(MsgSynthMenu.Entry e, int mouseX, int mouseY, boolean can) {
        if (inside(mouseX, mouseY, followBox())) {
            tips("Follow", "Keeps a little behind you, walking when you walk.");
        } else if (inside(mouseX, mouseY, stayBox())) {
            tips("Stay", "Holds where it stands.");
        } else if (inside(mouseX, mouseY, projectBox())) {
            tips("Human projection: " + (e.projecting ? "on" : "off"), "The face of the mind on its chip, projected over its body. It drops it to fight.");
        } else if (inside(mouseX, mouseY, recallBox())) {
            if (e.docked) {
                tips("Wake", "Powers on in its chamber and comes to you, from anywhere in this world.");
                return;
            }
            tips("Recall", "Flies to you, fast, phasing through what is in its way.");
        } else if (inside(mouseX, mouseY, dockBox())) {
            tips("Dock", "Goes to the nearest free chamber near it, to sleep and charge.");
        } else if (inside(mouseX, mouseY, shutdownBox()) && holdSince < 0L) {
            tips("Shut down (hold)", "It drops where it is, defenceless, its head open. It stays down until a chip goes in.");
        } else if (inside(mouseX, mouseY, renameBox())) {
            tips("Rename", renaming != null ? "Enter keeps it, Escape leaves it." : "Type a new name in the header.");
        } else {
            return;
        }
        if (!can && !inside(mouseX, mouseY, renameBox())) {
            tip.add(TextFormatting.RED + (e.loaded ? "It can't take orders now." : "Orders reach it only where it is loaded."));
        }
    }

    private void tips(String title, String body) {
        tip.add(coloured(BLUE, title));
        tip.add(TextFormatting.GRAY + body);
    }

    /** A label over a value, fading in; hovered, it says more if there is more. */
    private void stat(int x, int y, int w, String label, String value, int colour, float a, int mouseX, int mouseY, @Nullable String more) {
        if (a <= 0.02F) {
            return;
        }
        int slide = Math.round((1F - easeOutCubic(a)) * 8F);
        fill(x + slide, y, x + slide + 1, y + 16, alpha(colour, 0.7F * a));
        small(label, x + 4 + slide, y, alpha(MUTED, a));
        text(fit(value, w - 6), x + 4 + slide, y + 7, alpha(colour, a));
        if (inside(mouseX, mouseY, x, y, w, 16)) {
            tip.add(coloured(BLUE, label.charAt(0) + label.substring(1).toLowerCase(Locale.ROOT)));
            tip.add(coloured(colour & 0xFFFFFF, value));
            if (more != null) {
                tip.add(TextFormatting.GRAY + more);
            }
        }
    }

    /** A switch: a light lit when it is on, glowing, and its name. */
    private void toggle(int[] b, String label, boolean on, boolean can, int mouseX, int mouseY, float t) {
        boolean over = can && inside(mouseX, mouseY, b);
        int c = can ? BLUE : FAINT;
        cut(b[0], b[1], b[2], b[3], 3, 0, mix(0xFF0B1116, c, on ? (over ? 0.35F : 0.22F) : over ? 0.1F : 0.03F), 0xFF080C10);
        edge(b[0], b[1], b[2], b[3], 3, 0, on ? alpha(c, over ? 1F : 0.75F) : over ? 0xFF4A5560 : 0xFF262D33);
        fill(b[0] + 5, b[1] + 5, b[0] + 9, b[1] + 9, on ? lighten(c, 0.4F) : 0xFF20262C);
        if (on && can) {
            glow(b[0] + 7F, b[1] + 7F, 7F, BLUE & 0xFFFFFF, 0.4F + 0.15F * MathHelper.sin(t * 3F));
        }
        small(label, b[0] + 13, b[1] + 5, on ? WHITE : can ? MUTED : FAINT);
    }

    private static void fadeSmall(String text, int x, int y, int colour, float a) {
        if (a > 0.03F) {
            small(text, x + Math.round((1F - easeOutCubic(a)) * 6F), y, alpha(colour, a));
        }
    }

    // ------------------------------------------------------------------ where things are

    private int[] order(int column, int row) {
        int px = left + IX + PX, py = top + IY + PY;
        int bw = (PW - 94 - 8) / 3;
        return new int[]{px + 88 + column * (bw + 4), py + 84 + row * 18, bw, 14};
    }

    private int[] followBox() {
        return order(0, 0);
    }

    private int[] stayBox() {
        return order(1, 0);
    }

    private int[] projectBox() {
        return order(2, 0);
    }

    private int[] recallBox() {
        return order(0, 1);
    }

    private int[] shutdownBox() {
        return order(1, 1);
    }

    private int[] renameBox() {
        return order(2, 1);
    }

    private int[] dockBox() {
        return order(0, 2);
    }

    private int[] recallAllBox() {
        return new int[]{left + IX + 2, top + IY + IH - PITCH + 2, RAIL_W - 4, PITCH - 4};
    }

    // ------------------------------------------------------------------ input

    /** The rail scrolled so the {@code index}th of them is on it. */
    private void scrollTo(int index) {
        scroll = MathHelper.clamp(scroll, index - rows() + 1, index);
    }

    private void choose(UUID id, boolean sound) {
        if (id.equals(selected)) {
            return;
        }
        finishRenaming(false);
        selected = id;
        ghost = -1F;
        shownAt = now();
        holdSince = -1L;
        if (sound) {
            sound(SoundEvents.BLOCK_NOTE_CHIME, 1.1F);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (renaming != null && renaming.mouseClicked(mx, my, button)) {
            return;
        }
        if (button != 0) {
            super.mouseClicked(mx, my, button);
            return;
        }
        int x = left + IX, y = top + IY;
        for (int i = scroll; i < Math.min(menu.entries.size(), scroll + rows()); i++) {
            if (inside(mx, my, x, y + 4 + (i - scroll) * PITCH, RAIL_W, PITCH - 2)) {
                choose(menu.entries.get(i).id, true);
                return;
            }
        }
        if (inside(mx, my, recallAllBox()) && anyCanCome()) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.RECALL_ALL, null));
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.6F);
            return;
        }
        MsgSynthMenu.Entry e = entry();
        if (e == null) {
            return;
        }
        if (inside(mx, my, renameBox()) && e.loaded) {
            if (renaming != null) {
                finishRenaming(true);
            } else {
                renaming = new GuiTextField(0, fontRenderer, 0, 0, 120, 10);
                renaming.setEnableBackgroundDrawing(false);
                renaming.setMaxStringLength(SynthLink.NAME_LENGTH);
                renaming.setTextColor(0xF2FBFF);
                renaming.setText(e.name);
                renaming.setFocused(true);
                click(1.5F);
            }
            return;
        }
        finishRenaming(false);
        if (e.docked) {
            if (inside(mx, my, recallBox())) {
                EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.WAKE, e.id));
                sound(SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, 1.6F);
            }
            return;
        }
        if (!e.loaded || e.state == State.OFFLINE.ordinal() || e.state == State.BOOT.ordinal()) {
            return;
        }
        if (inside(mx, my, projectBox())) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.PROJECT, e.id));
            e.projecting = !e.projecting;
            sound(SoundEvents.BLOCK_NOTE_CHIME, 1.4F);
        } else if (inside(mx, my, followBox()) || inside(mx, my, stayBox())) {
            boolean stay = inside(mx, my, stayBox());
            EternityNetwork.sendToServer(new MsgSynthAct(stay ? SynthLink.STAY : SynthLink.FOLLOW, e.id));
            e.staying = stay;
            click(1.4F);
        } else if (inside(mx, my, recallBox())) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.RECALL, e.id));
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.8F);
        } else if (inside(mx, my, dockBox())) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.DOCK, e.id));
            sound(SoundEvents.BLOCK_PISTON_CONTRACT, 1.6F);
        } else if (inside(mx, my, shutdownBox())) {
            holdSince = Minecraft.getSystemTime();
            click(0.7F);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        holdSince = -1L;
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = MathHelper.clamp(scroll - Integer.signum(wheel), 0, Math.max(0, menu.entries.size() - rows()));
        }
    }

    /** Typing a name: Enter keeps it, Escape leaves it (without closing the window). */
    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (renaming == null) {
            super.keyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            finishRenaming(true);
        } else if (key == Keyboard.KEY_ESCAPE) {
            finishRenaming(false);
        } else {
            renaming.textboxKeyTyped(c, key);
        }
    }

    private void finishRenaming(boolean keep) {
        if (renaming == null) {
            return;
        }
        MsgSynthMenu.Entry e = entry();
        String name = renaming.getText().trim();
        if (keep && e != null && !name.equals(e.name)) {
            EternityNetwork.sendToServer(new MsgSynthAct(SynthLink.RENAME, e.id, name));
            e.name = name;
            click(1.8F);
        }
        renaming = null;
    }

    // ------------------------------------------------------------------ what things are

    private static Variant variant(MsgSynthMenu.Entry e) {
        try {
            return Variant.valueOf(e.variant);
        } catch (IllegalArgumentException ex) {
            return Variant.VISION;
        }
    }

    /** Its name, if it has one; else its body's. */
    private static String displayName(MsgSynthMenu.Entry e) {
        return e.name.isEmpty() ? variant(e).title : e.name;
    }

    private static int variantColour(MsgSynthMenu.Entry e) {
        return SynthUi.variantColour(variant(e));
    }

    private static String stateName(MsgSynthMenu.Entry e) {
        if (e.docked) {
            return e.charge >= 1F ? "ASLEEP, CHARGED" : "CHARGING " + Math.round(e.charge * 100F) + "%";
        }
        if (!e.loaded) {
            return "NO SIGNAL";
        }
        State s = State.values()[MathHelper.clamp(e.state, 0, State.values().length - 1)];
        switch (s) {
            case IDLE:
                return e.staying ? "HOLDING" : "STANDBY";
            case EMERGE:
                return "EMERGING";
            case RUSH:
                return "EN ROUTE";
            case OFFLINE:
                return "OFFLINE";
            case BOOT:
                return "BOOTING";
            case STAGGER:
                return "STAGGERED";
            default:
                return "IN COMBAT";
        }
    }

    private static int stateColour(MsgSynthMenu.Entry e) {
        if (e.docked) {
            return CYAN;
        }
        if (!e.loaded) {
            return FAINT;
        }
        State s = State.values()[MathHelper.clamp(e.state, 0, State.values().length - 1)];
        switch (s) {
            case IDLE:
            case EMERGE:
                return GREEN;
            case RUSH:
                return CYAN;
            case OFFLINE:
                return RED;
            case BOOT:
                return AMBER;
            default:
                return 0xFFFF7A5C;
        }
    }

    private boolean sameWorld(MsgSynthMenu.Entry e) {
        return mc.player != null && e.dim.equals(String.valueOf(mc.player.dimension));
    }

    private String distanceText(MsgSynthMenu.Entry e) {
        if (mc.player == null) {
            return "?";
        }
        if (!sameWorld(e)) {
            return "in another world";
        }
        double d = Math.sqrt(mc.player.getDistanceSq(e.x, e.y, e.z));
        return String.format(Locale.ROOT, "%.0f blocks away%s", d, e.loaded ? "" : " (last seen)");
    }

    /** How far, briefly. */
    private String shortDistance(MsgSynthMenu.Entry e) {
        if (mc.player == null) {
            return "?";
        }
        if (!sameWorld(e)) {
            return "Elsewhere";
        }
        return String.format(Locale.ROOT, "%.0f blocks", Math.sqrt(mc.player.getDistanceSq(e.x, e.y, e.z)));
    }

    private static ItemStack stoneStack(MsgSynthMenu.Entry e) {
        if (e.stone.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(e.stone));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static String stoneName(MsgSynthMenu.Entry e) {
        if (e.stone.isEmpty()) {
            return "";
        }
        ItemStack stack = stoneStack(e);
        return stack.isEmpty() ? e.stone : stack.getDisplayName();
    }

    private static int stoneColour(MsgSynthMenu.Entry e) {
        ItemStack stack = stoneStack(e);
        if (ItemSolarGem.is(stack)) {
            return 0xFF000000 | EntitySynthezoid.SOLAR_COLOUR;
        }
        EnumInfinityStone type = EntitySynthezoid.stoneOf(stack);
        return type != null ? 0xFF000000 | EntitySynthezoid.colour(type) : WHITE;
    }

    private static int healthColour(float share) {
        return share > 0.5F ? 0xFF4FC8FF : share > 0.25F ? AMBER : RED;
    }
}
