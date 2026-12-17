package com.matoon.eternity.client.gui;

import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.block.TileRegenerationCradle;
import com.matoon.eternity.block.TileRegenerationCradle.Stage;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import com.matoon.eternity.inventory.ContainerRegenerationCradle;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.item.ItemSolarGem;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgArmorButton;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.matoon.eternity.client.gui.SynthUi.*;

/**
 * The Regeneration Cradle's console, in the lab's teal ({@link SynthUi}). One thing at its heart: the body being built,
 * a hologram turning on a pedestal over a floor of light, its name between arrows, three marks over it for the three
 * bodies. On the left what goes into its head (the mind, the stone), on the right what it is made of (vibranium, its
 * own material), each a socket under a title with a word or two under it, and a trace of light running from it into
 * the hologram once it is filled. Along the bottom the build's six stages as nodes on a line, lit as it gets to them,
 * and the Build button, which while building fills and counts down. Everything longer is in the tooltips. The body and
 * Build go to the server as {@link MsgArmorButton}s.
 */
@SideOnly(Side.CLIENT)
public class GuiRegenerationCradle extends GuiContainer {

    // The lab: its teal, pale writing, dim writing, and what is ready and what is missing.
    static final int TEAL = 0xFF40FFE0, TEAL_DIM = 0xFF1A7C70, PALE = 0xFFCFEFEA, DIM = 0xFF5F7F86, GOOD = 0xFF5CFF8A, WANT = 0xFFFF6A50;
    private static final int HEADER = 18;
    /** The columns and the hologram, against the screen's corner. */
    private static final int LEFT = 8, RIGHT = 204, COLUMN = 76, ROW1 = 24, ROW2 = 80, SECTION = 52;
    private static final int HOLO_X = 92, HOLO_Y = 24, HOLO_W = 104, HOLO_H = 94, TRACK_Y = 138;

    private static final String[] TAGLINES = {
            "Balanced. With a stone in his brow, a beam from it.",
            "Cold and exact. Lives in the phase strike.",
            "Brute force: palm blasts, the drop. Cannot phase."};
    /** Each stone's gift, in Lucraft's order (space, mind, reality, power, time, soul). */
    private static final String[] GIFTS = new String[6];
    private static final String[] GIFT_TAGS = new String[6];

    static {
        gift(EnumInfinityStone.SPACE, "BLINK", "Steps through space, to its foe and out of blows");
        gift(EnumInfinityStone.SOUL, "LEECH", "Drains life with every hit of its beam");
        gift(EnumInfinityStone.REALITY, "BLIND", "Its beam blinds and confounds");
        gift(EnumInfinityStone.TIME, "SLOW", "Slows its foes, and mends itself");
        gift(EnumInfinityStone.POWER, "BLAST", "A harder beam, ending in a blast");
        gift(EnumInfinityStone.MIND, "WEAKEN", "Weakens its foes; slips out of phase more often");
    }

    private static void gift(EnumInfinityStone stone, String tag, String text) {
        int i = stone.ordinal() % GIFTS.length;
        GIFTS[i] = text;
        GIFT_TAGS[i] = tag;
    }

    private final ContainerRegenerationCradle menu;
    @Nullable
    private EntitySynthezoid preview;
    private float time;

    public GuiRegenerationCradle(ContainerRegenerationCradle menu) {
        super(menu);
        this.menu = menu;
        xSize = 288;
        ySize = 248;
    }

    private ItemStack stack(int slot) {
        return menu.getSlot(slot).getStack();
    }

    // ------------------------------------------------------------------ where things are

    private boolean overArrow(int mx, int my, boolean right) {
        return inside(mx, my, guiLeft + HOLO_X + (right ? HOLO_W - 12 : 0), guiTop + HOLO_Y + HOLO_H + 2, 12, 12);
    }

    /** One of the three marks over the hologram, one for each body. */
    private int overMark(int mx, int my) {
        for (int i = 0; i < Variant.values().length; i++) {
            if (inside(mx, my, markX(i) - 4, guiTop + HOLO_Y + 3, 9, 9)) {
                return i;
            }
        }
        return -1;
    }

    private int markX(int i) {
        return guiLeft + HOLO_X + HOLO_W / 2 + (i - 1) * 12;
    }

    private boolean overBuild(int mx, int my) {
        return inside(mx, my, guiLeft + RIGHT, guiTop + TRACK_Y, COLUMN, 20);
    }

    private boolean overHologram(int mx, int my) {
        return inside(mx, my, guiLeft + HOLO_X, guiTop + HOLO_Y + 12, HOLO_W, HOLO_H - 12);
    }

    /** Which of the four sections the mouse is over, by slot index, or -1. */
    private int overSection(int mx, int my) {
        for (int i = 0; i < 4; i++) {
            if (inside(mx, my, guiLeft + (i < 2 ? LEFT : RIGHT), guiTop + (i % 2 == 0 ? ROW1 : ROW2), COLUMN, SECTION)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ input

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button == 0 && !menu.building()) {
            int n = Variant.values().length;
            int pick = -1;
            if (overArrow(mx, my, false)) {
                pick = Math.floorMod(menu.variant() - 1, n);
            } else if (overArrow(mx, my, true)) {
                pick = Math.floorMod(menu.variant() + 1, n);
            } else if (overMark(mx, my) >= 0) {
                pick = overMark(mx, my);
            }
            if (pick >= 0) {
                press(pick);
                return;
            }
            if (overBuild(mx, my) && missing().isEmpty()) {
                press(TileRegenerationCradle.BUTTON_BUILD);
                return;
            }
        }
        super.mouseClicked(mx, my, button);
    }

    private void press(int id) {
        EternityNetwork.sendToServer(new MsgArmorButton(inventorySlots.windowId, id));
        sound(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.4F);
    }

    /** What it still needs before it can start, as far as this side can tell (the room above it the server checks). */
    private List<String> missing() {
        List<String> out = new ArrayList<>();
        if (menu.building()) {
            out.add("Already building");
            return out;
        }
        Variant v = Variant.byId(menu.variant());
        if (stack(TileRegenerationCradle.SLOT_BRAIN).isEmpty()) {
            out.add("A mind: a Mind Chip, or a blank Advanced Circuit");
        }
        int cost = EternityConfig.synthezoids.vibraniumCost;
        int have = stack(TileRegenerationCradle.SLOT_VIBRANIUM).getCount();
        if (have < cost) {
            out.add((cost - have) + " more vibranium ingots");
        }
        ItemStack material = stack(TileRegenerationCradle.SLOT_MATERIAL);
        int got = material.getItem() == v.material() ? material.getCount() : 0;
        if (got < v.materialCost) {
            out.add((v.materialCost - got) + " more " + new ItemStack(v.material()).getDisplayName());
        }
        return out;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);
        tooltips(mouseX, mouseY);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        time = (mc.player != null ? mc.player.ticksExisted : 0) + partialTicks;
        GlStateManager.color(1F, 1F, 1F, 1F);
        begin();
        int x = guiLeft, y = guiTop;
        window(x, y, xSize, ySize, HEADER, "REGENERATION CRADLE", TEAL, time);
        status();
        traces();
        mind(x + LEFT, y + ROW1);
        stone(x + LEFT, y + ROW2);
        hologram(mouseX, mouseY);
        int cost = EternityConfig.synthezoids.vibraniumCost;
        Variant v = Variant.byId(menu.variant());
        ItemStack mat = stack(TileRegenerationCradle.SLOT_MATERIAL);
        material(x + RIGHT, y + ROW1, "VIBRANIUM", TileRegenerationCradle.SLOT_VIBRANIUM,
                ghost(new ResourceLocation("lucraftcore", "ingot_vibranium")), stack(TileRegenerationCradle.SLOT_VIBRANIUM).getCount(), cost);
        material(x + RIGHT, y + ROW2, "MATERIAL", TileRegenerationCradle.SLOT_MATERIAL, new ItemStack(v.material()),
                mat.getItem() == v.material() ? mat.getCount() : 0, v.materialCost);
        stages(x + LEFT, y + TRACK_Y, HOLO_X + HOLO_W - LEFT);
        buildButton(x + RIGHT, y + TRACK_Y, mouseX, mouseY);
        for (Slot slot : inventorySlots.inventorySlots) {
            if (slot.slotNumber >= TileRegenerationCradle.SLOTS) {
                hole(x + slot.xPos - 1, y + slot.yPos - 1, TEAL);
            }
        }
        end();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    /** Its state, in a pill at the header's right. */
    private void status() {
        String status;
        int colour;
        if (menu.building()) {
            float p = menu.progress() / (float) menu.total();
            status = Stage.at(p).name() + " " + (int) (p * 100) + "%";
            colour = TEAL;
        } else {
            boolean ready = missing().isEmpty();
            status = ready ? "READY" : "IDLE";
            colour = ready ? GOOD : DIM;
        }
        pill(guiLeft + xSize - 14 - width(status) - 8, guiTop + 4, status, colour);
    }

    /** The traces from each section into the hologram, lit once the section is filled. */
    private void traces() {
        int hx0 = guiLeft + HOLO_X, hx1 = guiLeft + HOLO_X + HOLO_W - 1;
        for (int i = 0; i < 4; i++) {
            int[] s = ContainerRegenerationCradle.SLOT_XY[i];
            boolean lit = !stack(i).isEmpty();
            int sy = guiTop + s[1] + 8, ty = guiTop + HOLO_Y + (i % 2 == 0 ? 34 : 64);
            if (i < 2) {
                trace(guiLeft + s[0] + 20, sy, hx0, ty, TEAL, lit, time + i * 13);
            } else {
                trace(guiLeft + s[0] - 4, sy, hx1, ty, TEAL, lit, time + i * 13);
            }
        }
    }

    private void socketFor(int slot, @Nullable ItemStack ghost) {
        int[] s = ContainerRegenerationCradle.SLOT_XY[slot];
        boolean filled = !stack(slot).isEmpty();
        socket(guiLeft + s[0] - 1, guiTop + s[1] - 1, TEAL, filled ? null : ghost, filled, time);
    }

    /** The mind: whose it is, or that it will have its own. */
    private void mind(int x, int y) {
        ItemStack mind = stack(TileRegenerationCradle.SLOT_BRAIN);
        boolean ally = !mind.isEmpty() && ItemMindChip.owner(mind) != null;
        section(x, y, COLUMN, SECTION, "MIND", TEAL, mind.isEmpty() ? null : ally ? "ALLY" : "ROGUE", ally ? TEAL : WANT);
        socketFor(TileRegenerationCradle.SLOT_BRAIN, ghost(ItemMindChip.CIRCUIT));
        String line = mind.isEmpty() ? "Empty" : ally ? ItemMindChip.ownerName(mind) : "Its own";
        centred(fit(line, COLUMN - 8), x + COLUMN / 2, y + 38, mind.isEmpty() ? DIM : ally ? PALE : WANT);
    }

    /** The stone for its brow, and its gift. */
    private void stone(int x, int y) {
        ItemStack stone = stack(TileRegenerationCradle.SLOT_STONE);
        EnumInfinityStone type = EntitySynthezoid.stoneOf(stone);
        boolean solar = ItemSolarGem.is(stone);
        int c = solar ? 0xFF000000 | EntitySynthezoid.SOLAR_COLOUR : type == null ? DIM : 0xFF000000 | EntitySynthezoid.colour(type);
        section(x, y, COLUMN, SECTION, "STONE", TEAL, solar ? "SUN" : type == null ? null : GIFT_TAGS[type.ordinal() % GIFT_TAGS.length], c);
        socketFor(TileRegenerationCradle.SLOT_STONE, ghost(new ResourceLocation("infinity", "mind_stone")));
        String name = solar ? "Solar Gem" : type == null ? "Optional" : stone.getDisplayName().replace(" Stone", "");
        centred(fit(name, COLUMN - 8), x + COLUMN / 2, y + 38, c);
    }

    /** A material: its socket, how much there is against what it takes, and a gauge that turns green when there's enough. */
    private void material(int x, int y, String title, int slot, @Nullable ItemStack ghost, int have, int need) {
        boolean met = have >= need;
        section(x, y, COLUMN, SECTION, title, TEAL, met ? "✔" : null, GOOD);
        socketFor(slot, ghost);
        String count = Math.min(have, 999) + " / " + need;
        centred(count, x + COLUMN / 2, y + 37, met ? GOOD : have > 0 ? PALE : DIM);
        gauge(x + 8, y + 47, COLUMN - 16, 2, have / (float) need, Math.min(need, 12), met ? GOOD : TEAL, 0xFF0E1A1C);
    }

    /** Whether the Solar Gem is set in its brow: whatever body is chosen, it is built as New Vision. */
    private boolean newVision() {
        return ItemSolarGem.is(stack(TileRegenerationCradle.SLOT_STONE));
    }

    /** What it builds, by name. */
    private String title(Variant v) {
        return newVision() ? "New Vision" : v.title;
    }

    /**
     * The body: a hologram over a floor of light in perspective, a beam of its colour rising behind it, rings turning
     * under its feet, a scan running down it, a ruler beside it, and its name under it between the arrows.
     */
    private void hologram(int mouseX, int mouseY) {
        int x = guiLeft + HOLO_X, y = guiTop + HOLO_Y, w = HOLO_W, h = HOLO_H;
        Variant v = Variant.byId(menu.variant());
        // The Solar Gem set in its brow, any body comes out as New Vision: gold, and drawn so.
        boolean nova = newVision();
        int tint = palette(nova ? EntitySynthezoid.SOLAR_PALETTE : v.ordinal());
        cut(x, y, w, h, 6, 6, 0xFF030607, mix(0xFF030607, TEAL, 0.14F));
        edge(x, y, w, h, 6, 6, alpha(TEAL, 0.3F));
        int cx = x + w / 2, horizon = y + h - 30, floor = y + h - 3;
        // The floor: lines across, closer together toward the horizon, and lines running to it.
        for (int k = 0; k <= 6; k++) {
            float t = k / 6F;
            int fy = horizon + (int) ((floor - horizon) * t * t);
            fill(x + 4, fy, x + w - 4, fy + 1, alpha(TEAL, 0.04F + 0.12F * t));
        }
        for (int fy = horizon; fy <= floor; fy++) {
            float t = (fy - horizon) / (float) (floor - horizon);
            for (int r = -7; r <= 7; r++) {
                int px = cx + Math.round(r * (2F + 6.5F * t));
                if (px > x + 3 && px < x + w - 4) {
                    fill(px, fy, px + 1, fy + 1, alpha(TEAL, 0.04F + 0.14F * t));
                }
            }
        }
        // The beam behind it.
        int base = floor - 8;
        gradient(cx - 16, y + 10, cx + 16, base, alpha(tint, 0F), alpha(tint, 0.14F));
        gradient(cx - 5, y + 10, cx + 5, base, alpha(tint, 0F), alpha(tint, 0.18F));
        // The pedestal: rings of light, ticks turning round the outer one.
        ellipse(cx, base, 26, 5, alpha(TEAL, 0.65F));
        ellipse(cx, base, 18, 3, alpha(tint, 0.6F));
        ellipse(cx, base, 9, 2, alpha(TEAL, 0.85F));
        for (int i = 0; i < 12; i++) {
            double a = time * 0.03D + i * Math.PI / 6D;
            int px = cx + (int) Math.round(Math.cos(a) * 30), py = base + (int) Math.round(Math.sin(a) * 6);
            fill(px, py, px + (Math.sin(a) > 0 ? 2 : 1), py + 1, alpha(TEAL, Math.sin(a) > 0 ? 0.9F : 0.35F));
        }
        if (mc.world != null) {
            if (preview == null || preview.world != mc.world) {
                preview = new EntitySynthezoid(mc.world);
                preview.settleSize();
            }
            preview.setVariant(v);
            preview.wornStone = nova ? stack(TileRegenerationCradle.SLOT_STONE) : null;
            preview.ticksExisted = (int) time;
            scissor(x + 2, y + 12, x + w - 2, y + h - 2);
            if (!body(preview, cx, base - 1, 30, cx - mouseX, y + 30 - mouseY)) {
                silhouette(cx, base - 1, tint);
            }
            noScissor();
        }
        // The scan, over the body, with a tail of light above it.
        int top = y + 16, sy = top + (int) ((time * 0.7F) % (base - top));
        push();
        translate(0F, 0F, 150F);
        gradient(cx - 24, Math.max(top, sy - 10), cx + 24, sy, alpha(TEAL, 0F), alpha(TEAL, 0.2F));
        fill(cx - 26, sy, cx + 26, sy + 1, alpha(TEAL, 0.75F));
        pop();
        // The ruler beside it.
        for (int ry = top, i = 0; ry <= base; ry += 3, i++) {
            fill(x + 6, ry, x + 6 + (i % 5 == 0 ? 5 : 2), ry + 1, alpha(TEAL, i % 5 == 0 ? 0.5F : 0.22F));
        }
        fill(x + w - 8, sy, x + w - 5, sy + 1, alpha(TEAL, 0.9F));
        diamond(x + w - 9, sy, 1, TEAL);
        brackets(x + 3, y + 3, w - 6, h - 6, 6, alpha(TEAL, 0.55F));
        // The three marks over it, one a body.
        boolean can = !menu.building();
        int over = overMark(mouseX, mouseY);
        for (int i = 0; i < Variant.values().length; i++) {
            boolean on = i == v.ordinal();
            diamond(markX(i), y + 7, on ? 3 : 2, on ? TEAL : over == i && can ? TEAL_DIM : alpha(TEAL, 0.25F));
            if (on) {
                diamond(markX(i), y + 7, 1, WHITE);
            }
        }
        // Its name, between the arrows.
        arrow(x, y + h + 2, false, can, overArrow(mouseX, mouseY, false));
        arrow(x + w - 12, y + h + 2, true, can, overArrow(mouseX, mouseY, true));
        centred(title(v).toUpperCase(), cx, y + h + 4, tint);
    }

    /** A body of light, while there is nothing yet to draw the real one. */
    private static void silhouette(int cx, int feet, int tint) {
        int c = alpha(tint, 0.35F);
        fill(cx - 4, feet - 58, cx + 4, feet - 50, c);
        fill(cx - 7, feet - 49, cx + 7, feet - 30, c);
        fill(cx - 10, feet - 48, cx - 7, feet - 32, c);
        fill(cx + 7, feet - 48, cx + 10, feet - 32, c);
        fill(cx - 6, feet - 30, cx - 1, feet, c);
        fill(cx + 1, feet - 30, cx + 6, feet, c);
        diamond(cx, feet - 55, 1, tint);
    }

    /** The build's six stages: nodes on a line, the line filling between them, the one it is in lit. */
    private void stages(int x, int y, int w) {
        cut(x, y, w, 20, 4, 0, 0xFF070A0D, 0xFF0A0F13);
        edge(x, y, w, 20, 4, 0, alpha(TEAL, 0.2F));
        Stage[] all = Stage.values();
        boolean building = menu.building();
        float p = building ? menu.progress() / (float) menu.total() : 0F;
        Stage now = building ? Stage.at(p) : null;
        int n = all.length, x0 = x + 16, span = w - 32, ny = y + 6;
        for (int i = 0; i < n - 1; i++) {
            int a = x0 + i * span / (n - 1), b = x0 + (i + 1) * span / (n - 1);
            fill(a + 4, ny, b - 3, ny + 1, alpha(TEAL, 0.15F));
            float fill = building ? all[i].local(p) : 0F;
            if (fill > 0F) {
                fill(a + 4, ny, a + 4 + (int) ((b - a - 7) * fill), ny + 1, now == all[i] ? TEAL : TEAL_DIM);
            }
        }
        for (int i = 0; i < n; i++) {
            Stage s = all[i];
            int nx = x0 + i * span / (n - 1);
            boolean done = building && p >= s.to, here = s == now;
            if (here) {
                float pulse = 0.5F + 0.5F * MathHelper.sin(time * 0.4F);
                diamond(nx, ny, 5, alpha(TEAL, 0.15F + 0.2F * pulse));
                diamond(nx, ny, 3, TEAL);
                diamond(nx, ny, 1, WHITE);
            } else {
                diamond(nx, ny, 3, done ? TEAL_DIM : 0xFF1A2428);
                diamond(nx, ny, 1, done ? TEAL : 0xFF33444A);
            }
        }
        for (int i = 0; i < n; i++) {
            Stage s = all[i];
            int nx = x0 + i * span / (n - 1);
            boolean done = building && p >= s.to, here = s == now;
            String label = s.name();
            small(label, nx - smallWidth(label) / 2, y + 12, here ? PALE : done ? TEAL_DIM : DIM);
        }
    }

    /** Build: lit when it can start; while building, a bar that fills and the seconds left. */
    private void buildButton(int x, int y, int mouseX, int mouseY) {
        if (menu.building()) {
            float p = menu.progress() / (float) menu.total();
            cut(x, y, COLUMN, 20, 4, 0, 0xFF0A1416, 0xFF071012);
            gradient(x + 1, y + 1, x + 1 + (int) ((COLUMN - 2) * p), y + 19, alpha(TEAL, 0.45F), alpha(TEAL, 0.2F));
            edge(x, y, COLUMN, 20, 4, 0, alpha(TEAL, 0.7F + 0.3F * MathHelper.sin(time * 0.3F)));
            int left = (menu.total() - menu.progress()) / 20;
            centred(left + "s", x + COLUMN / 2, y + 6, WHITE);
            return;
        }
        button(x, y, COLUMN, 20, "BUILD", TEAL, missing().isEmpty(), overBuild(mouseX, mouseY), time);
    }

    private void tooltips(int mouseX, int mouseY) {
        Slot hovered = getSlotUnderMouse();
        if (hovered != null && hovered.getHasStack()) {
            return;
        }
        if (hovered != null && hovered.slotNumber < TileRegenerationCradle.SLOTS) {
            tooltip(hint(hovered.slotNumber), mouseX, mouseY, 220);
            return;
        }
        Variant v = Variant.byId(menu.variant());
        int section = overSection(mouseX, mouseY);
        if (section >= 0) {
            tooltip(about(section), mouseX, mouseY, 220);
        } else if (overHologram(mouseX, mouseY) || overMark(mouseX, mouseY) >= 0) {
            Variant c = overMark(mouseX, mouseY) >= 0 ? Variant.byId(overMark(mouseX, mouseY)) : v;
            tooltip(Arrays.asList(TextFormatting.AQUA + c.title, TextFormatting.GRAY + TAGLINES[c.ordinal()],
                    TextFormatting.DARK_GRAY + "" + c.materialCost + " " + new ItemStack(c.material()).getDisplayName() + " and "
                            + EternityConfig.synthezoids.vibraniumCost + " vibranium"), mouseX, mouseY, 220);
        } else if (overBuild(mouseX, mouseY)) {
            List<String> missing = missing();
            List<String> lines = new ArrayList<>();
            if (menu.building()) {
                lines.add(TextFormatting.AQUA + "Building " + title(v));
            } else if (missing.isEmpty()) {
                lines.add(TextFormatting.AQUA + "Build " + title(v));
                lines.add(TextFormatting.GRAY + "Takes " + EternityConfig.synthezoids.buildSeconds + " seconds, and open air above it");
            } else {
                lines.add(TextFormatting.RED + "It still needs:");
                for (String c : missing) {
                    lines.add(TextFormatting.GRAY + "  " + c);
                }
            }
            tooltip(lines, mouseX, mouseY, 220);
        }
    }

    /** What a filled section means. */
    private List<String> about(int slot) {
        ItemStack stack = stack(slot);
        if (slot == TileRegenerationCradle.SLOT_BRAIN && !stack.isEmpty()) {
            return ItemMindChip.owner(stack) != null
                    ? Arrays.asList(TextFormatting.AQUA + "Mind of " + ItemMindChip.ownerName(stack),
                    TextFormatting.GRAY + "Their ally, for good. Should they die while it stands,", TextFormatting.GRAY + "they wake in it.")
                    : Arrays.asList(TextFormatting.RED + "A mind of its own",
                    TextFormatting.GRAY + "It answers to no one: rogue, and trackable by relic.");
        }
        if (slot == TileRegenerationCradle.SLOT_STONE && ItemSolarGem.is(stack)) {
            return Arrays.asList(TextFormatting.GOLD + stack.getDisplayName(),
                    TextFormatting.GRAY + "A beam from its brow, and golden light. No stone's gifts.",
                    TextFormatting.GOLD + "The body comes out as New Vision.");
        }
        EnumInfinityStone type = slot == TileRegenerationCradle.SLOT_STONE ? EntitySynthezoid.stoneOf(stack) : null;
        if (type != null) {
            return Arrays.asList(TextFormatting.AQUA + stack.getDisplayName(), TextFormatting.GRAY + GIFTS[type.ordinal() % GIFTS.length]);
        }
        return hint(slot);
    }

    private List<String> hint(int slot) {
        Variant variant = Variant.byId(menu.variant());
        switch (slot) {
            case TileRegenerationCradle.SLOT_BRAIN:
                return Arrays.asList(TextFormatting.AQUA + "Mind", TextFormatting.GRAY + "A Mind Chip: the body is that mind's ally.",
                        TextFormatting.GRAY + "A blank Advanced Circuit: it has a mind of its own.");
            case TileRegenerationCradle.SLOT_STONE:
                return Arrays.asList(TextFormatting.AQUA + "Stone (optional)", TextFormatting.GRAY + "Set in its brow, it lends the body its powers.");
            case TileRegenerationCradle.SLOT_VIBRANIUM:
                return Arrays.asList(TextFormatting.AQUA + "" + EternityConfig.synthezoids.vibraniumCost + " Vibranium Ingots");
            default:
                return Arrays.asList(TextFormatting.AQUA + "" + variant.materialCost + " " + new ItemStack(variant.material()).getDisplayName(),
                        TextFormatting.GRAY + "What " + variant.title + "'s body takes besides vibranium.");
        }
    }

    // ------------------------------------------------------------------ pieces

    @Nullable
    private static ItemStack ghost(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null || item == Items.AIR ? null : new ItemStack(item);
    }

    /** A left or right arrow button, cut at a corner. */
    private static void arrow(int x, int y, boolean right, boolean can, boolean over) {
        cut(x, y, 12, 12, right ? 0 : 3, right ? 3 : 0, can ? (over ? 0xFF1E5C56 : 0xFF12302D) : 0xFF14181C, 0xFF0A1214);
        edge(x, y, 12, 12, right ? 0 : 3, right ? 3 : 0, can ? (over ? TEAL : TEAL_DIM) : 0xFF262D33);
        int c = can ? (over ? WHITE : PALE) : GREY;
        for (int i = 0; i < 4; i++) {
            int ax = right ? x + 4 + i : x + 7 - i;
            fill(ax, y + 2 + i, ax + 1, y + 10 - i, c);
        }
    }
}
