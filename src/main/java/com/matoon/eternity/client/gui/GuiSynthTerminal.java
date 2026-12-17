package com.matoon.eternity.client.gui;

import com.matoon.eternity.entity.SynthProgram;
import com.matoon.eternity.entity.SynthProgram.Block;
import com.matoon.eternity.entity.SynthProgram.Category;
import com.matoon.eternity.entity.SynthProgram.Param;
import com.matoon.eternity.entity.SynthProgram.Rule;
import com.matoon.eternity.entity.SynthProgram.Type;
import com.matoon.eternity.inventory.ContainerSynthTerminal;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthProgram;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
import java.util.Arrays;
import java.util.List;

import static com.matoon.eternity.client.gui.SynthUi.*;

/**
 * The Synthezoid Terminal's editor: the program on the chip in its slot ({@link SynthProgram}), as blocks, in the
 * link's blue ({@link SynthUi}).
 * <ul>
 * <li>On the left, the chip: what it is, whose, whether what is on screen is written to it, and how many of its rules
 * are used. Under it <b>Write</b>, <b>Erase</b> and <b>Template</b> (a bodyguard to start from), and under those the
 * palette, a tab for each kind of block: WHEN (amber), IF (blue), DO (red).</li>
 * <li>On the right, the workspace. Each rule is a clamp, as in block-code editors: its WHEN on top, its IFs and DOs held
 * in its mouth, and along its foot its number and its arrows. Drag a block from the palette into a rule's mouth to add
 * it, or a WHEN onto the empty space to start a new rule. Click a block's parameter to step it on (right-click back;
 * scroll a number); a player's name is typed in. Drag a block away, or right-click it, to remove it; a rule moves with
 * its WHEN, or with the arrows on its foot.</li>
 * </ul>
 * The program's name is typed in the header. Written to the chip with {@link MsgSynthProgram}.
 */
@SideOnly(Side.CLIENT)
public class GuiSynthTerminal extends GuiContainer {

    private static final int BLUE = 0xFF5EC8FF, BLUE_DIM = 0xFF22507A, PALE = 0xFFD6EAF8, DIM = 0xFF5F7786, GOOD = 0xFF5CFF8A, WARN = 0xFFFFB347, RED = 0xFFE5484D;
    private static final int HEADER = 18, BLOCK_H = 16, HAT = 2, FOOT = 11, MOUTH = 8, SPINE = 8, RULE_GAP = 6, ROW = 18;
    /** The left column, the buttons, the palette and the workspace, against the screen's corner. */
    private static final int COL_X = 8, COL_W = 160, CHIP_Y = 24, WRITE_Y = 80, MORE_Y = 100, TABS_Y = 120;
    private static final int PAL_X = 8, PAL_Y = 136, PAL_W = 160, PAL_H = 112, WS_X = 176, WS_Y = 24, WS_W = 188, WS_H = 136;

    private static final String[] TIPS = new String[Type.values().length];

    static {
        tip(Type.ALWAYS, "Checked every half second.");
        tip(Type.BOOTED, "Once, as it powers on.");
        tip(Type.OWNER_HURT, "When you have just been hurt.");
        tip(Type.SELF_HURT, "When it has just been hurt.");
        tip(Type.ENEMY_NEAR, "When a hostile is within range.");
        tip(Type.HEALTH_LOW, "When its health is at or under this.");
        tip(Type.OWNER_FAR, "When you are farther than this.");
        tip(Type.TARGET_IS, "If what it is fighting is of this kind.");
        tip(Type.ATTACK, "Goes after the nearest of these. It may strike first.");
        tip(Type.PRIORITISE, "Turns from whatever it is fighting to one of these.");
        tip(Type.IGNORE, "It will not fight these, while the rule holds.");
        tip(Type.USE_MOVE, "Its next move in a fight.");
        tip(Type.FLEE, "Breaks off and flies to you, or away.");
        tip(Type.RETURN, "Flies back to you, fast.");
        tip(Type.SHUT_DOWN, "Shuts itself down. It stays down until a chip goes in.");
        tip(Type.SELF_DESTRUCT, "Three seconds, then it blows itself apart. Its stone and chip are thrown clear.");
    }

    private static void tip(Type type, String text) {
        TIPS[type.ordinal()] = text;
    }

    private final ContainerSynthTerminal menu;
    private SynthProgram program = new SynthProgram();
    private ItemStack loadedFrom = ItemStack.EMPTY;
    private Category tab = Category.WHEN;
    private int paletteScroll, workspaceScroll;
    private GuiTextField nameBox, playerBox;
    /** The block whose player's name is being typed, if any. */
    @Nullable
    private Block naming;

    /** What is being dragged: a block (new from the palette, or taken off a rule), or a whole rule. */
    @Nullable
    private Block dragBlock;
    @Nullable
    private Rule dragRule;
    private int dragOffX, dragOffY;
    private float time;

    /** Where each block was drawn this frame, for the mouse. */
    private static final class Hit {
        final Rule rule;
        final Block block;
        final int x, y, w, paramX0, paramX1;

        Hit(Rule rule, Block block, int x, int y, int w, int paramX0, int paramX1) {
            this.rule = rule;
            this.block = block;
            this.x = x;
            this.y = y;
            this.w = w;
            this.paramX0 = paramX0;
            this.paramX1 = paramX1;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    /** Each rule's extent this frame. */
    private static final class Area {
        final Rule rule;
        final int y, h;

        Area(Rule rule, int y, int h) {
            this.rule = rule;
            this.y = y;
            this.h = h;
        }
    }

    private final List<Area> areas = new ArrayList<>();

    public GuiSynthTerminal(ContainerSynthTerminal menu) {
        super(menu);
        this.menu = menu;
        xSize = 372;
        ySize = 256;
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        nameBox = new GuiTextField(0, fontRenderer, guiLeft + WS_X + 52, guiTop + 6, WS_W - 58, 10);
        nameBox.setMaxStringLength(24);
        nameBox.setEnableBackgroundDrawing(false);
        nameBox.setTextColor(PALE & 0xFFFFFF);
        nameBox.setText(program.name);
        playerBox = new GuiTextField(1, fontRenderer, 0, 0, 80, 12);
        playerBox.setMaxStringLength(16);
        playerBox.setEnableBackgroundDrawing(true);
        playerBox.setVisible(false);
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    // ------------------------------------------------------------------ the chip

    @Override
    public void updateScreen() {
        super.updateScreen();
        nameBox.updateCursorCounter();
        playerBox.updateCursorCounter();
        ItemStack chip = menu.chip();
        // A chip with a program on it shows its program; a blank one keeps whatever is being written.
        if (!ItemStack.areItemStacksEqual(chip, loadedFrom)) {
            loadedFrom = chip.copy();
            if (ItemMindChip.isProgrammed(chip)) {
                program = ItemMindChip.programOf(chip);
                nameBox.setText(program.name);
                closeNaming();
            }
        }
    }

    private boolean unsaved() {
        SynthProgram on = ItemMindChip.programOf(menu.chip());
        return !on.save().equals(program.save());
    }

    private void write(boolean erase) {
        if (!ItemMindChip.isBrain(menu.chip())) {
            return;
        }
        EternityNetwork.sendToServer(new MsgSynthProgram(menu.pos(), erase ? new SynthProgram() : program));
        if (erase) {
            program = new SynthProgram();
            nameBox.setText("");
        }
        loadedFrom = ItemStack.EMPTY;
        click(erase ? 0.7F : 1.6F);
    }

    // ------------------------------------------------------------------ where things are

    private boolean overWrite(int mx, int my) {
        return inside(mx, my, guiLeft + COL_X, guiTop + WRITE_Y, COL_W, 16);
    }

    private boolean overErase(int mx, int my) {
        return inside(mx, my, guiLeft + COL_X, guiTop + MORE_Y, COL_W / 2 - 2, 14);
    }

    private boolean overTemplate(int mx, int my) {
        return inside(mx, my, guiLeft + COL_X + COL_W / 2 + 2, guiTop + MORE_Y, COL_W / 2 - 2, 14);
    }

    private int tabX(Category c) {
        return guiLeft + PAL_X + c.ordinal() * ((PAL_W + 3) / 3);
    }

    private static int tabW() {
        return (PAL_W + 3) / 3 - 3;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        GlStateManager.disableLighting();
        nameBox.drawTextBox();
        if (playerBox.getVisible()) {
            push();
            translate(0F, 0F, 300F);
            playerBox.drawTextBox();
            pop();
        }
        if (dragBlock != null || dragRule != null) {
            push();
            translate(0F, 0F, 400F);
            begin();
            if (dragRule != null) {
                drawRule(dragRule, mouseX - dragOffX, mouseY - dragOffY - HAT, -1, -1, -1, false, true);
            } else {
                drawBlock(dragBlock, mouseX - dragOffX, mouseY - dragOffY, null, -1, false, true, -1, -1);
            }
            end();
            pop();
        } else {
            renderHoveredToolTip(mouseX, mouseY);
            tooltips(mouseX, mouseY);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        time = (mc.player != null ? mc.player.ticksExisted : 0) + partialTicks;
        begin();
        int x = guiLeft, y = guiTop;
        window(x, y, xSize, ySize, HEADER, "SYNTHEZOID TERMINAL", BLUE, time);
        programName(x + WS_X, y + 3);
        chipPanel(x + COL_X, y + CHIP_Y);
        buttons(mouseX, mouseY);
        palette(mouseX, mouseY);
        workspace(mouseX, mouseY);
        for (Slot slot : inventorySlots.inventorySlots) {
            if (slot.slotNumber > 0) {
                hole(x + slot.xPos - 1, y + slot.yPos - 1, BLUE);
            }
        }
        end();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    /** The program's name, typed into the header over the workspace. */
    private void programName(int x, int y) {
        cut(x, y, WS_W, 13, 3, 0, 0xFF060A0E, 0xFF09111A);
        edge(x, y, WS_W, 13, 3, 0, alpha(BLUE, nameBox.isFocused() ? 0.9F : 0.3F));
        small("PROGRAM", x + 6, y + 4, DIM);
        fill(x + 44, y + 2, x + 45, y + 11, alpha(BLUE, 0.3F));
        if (nameBox.getText().isEmpty() && !nameBox.isFocused()) {
            text("untitled", x + 52, y + 3, DIM);
        }
    }

    /** The chip: what it is and whose, whether it is written, and how many rules it holds. */
    private void chipPanel(int x, int y) {
        ItemStack chip = menu.chip();
        String state = chip.isEmpty() ? null : unsaved() ? "UNSAVED" : program.isEmpty() ? "BLANK" : "WRITTEN";
        int stateColour = unsaved() ? WARN : program.isEmpty() ? DIM : GOOD;
        section(x, y, COL_W, 52, "CHIP", BLUE, state, stateColour);
        Item circuit = ForgeRegistries.ITEMS.getValue(ItemMindChip.CIRCUIT);
        ItemStack ghost = chip.isEmpty() && circuit != null && circuit != Items.AIR ? new ItemStack(circuit) : null;
        socket(guiLeft + ContainerSynthTerminal.CHIP_X - 1, guiTop + ContainerSynthTerminal.CHIP_Y - 1, BLUE, ghost, !chip.isEmpty(), time);
        int tx = x + 34, ty = y + 19;
        if (chip.isEmpty()) {
            text("No chip", tx, ty, DIM);
            small("a chip or a circuit", tx, ty + 11, DIM);
        } else {
            boolean mind = ItemMindChip.owner(chip) != null, programmed = ItemMindChip.isProgrammed(chip);
            text(mind ? "Mind Chip" : programmed ? "Programmed Chip" : "Blank Circuit", tx, ty, BLUE);
            text(fit(mind ? ItemMindChip.ownerName(chip) : programmed ? "no mind" : "takes a program", COL_W - 40), tx, ty + 10, mind ? PALE : DIM);
        }
        int rules = program.rules.size();
        small(rules + "/" + SynthProgram.MAX_RULES, x + 8, y + 42, rules > 0 ? PALE : DIM);
        gauge(x + 34, y + 43, COL_W - 42, 3, rules / (float) SynthProgram.MAX_RULES, SynthProgram.MAX_RULES, BLUE, 0xFF0C1620);
    }

    private void buttons(int mouseX, int mouseY) {
        ItemStack chip = menu.chip();
        boolean can = ItemMindChip.isBrain(chip);
        int x = guiLeft + COL_X;
        button(x, guiTop + WRITE_Y, COL_W, 16, "WRITE TO CHIP", BLUE, can && unsaved(), overWrite(mouseX, mouseY), time);
        button(x, guiTop + MORE_Y, COL_W / 2 - 2, 14, "ERASE", RED, can && ItemMindChip.isProgrammed(chip), overErase(mouseX, mouseY), time);
        button(x + COL_W / 2 + 2, guiTop + MORE_Y, COL_W / 2 - 2, 14, "TEMPLATE", 0xFF8A9AAA, true, overTemplate(mouseX, mouseY), time);
    }

    // ------------------------------------------------------------------ the palette

    private List<Type> paletteTypes() {
        List<Type> out = new ArrayList<>();
        for (Type t : Type.values()) {
            if (t.category == tab) {
                out.add(t);
            }
        }
        return out;
    }

    private int paletteRows() {
        return (PAL_H - 3) / ROW;
    }

    private void palette(int mouseX, int mouseY) {
        int x = guiLeft + PAL_X, y = guiTop + PAL_Y;
        for (Category c : Category.values()) {
            int cx = tabX(c), tw = tabW();
            boolean on = c == tab, over = inside(mouseX, mouseY, cx, guiTop + TABS_Y, tw, 14);
            cut(cx, guiTop + TABS_Y, tw, 15, 4, 0, on ? c.colour : darken(c.colour, over ? 0.55F : 0.72F), on ? darken(c.colour, 0.3F) : darken(c.colour, 0.8F));
            if (!on) {
                edge(cx, guiTop + TABS_Y, tw, 15, 4, 0, alpha(c.colour, over ? 0.7F : 0.35F));
            }
            centred(c.name(), cx + tw / 2, guiTop + TABS_Y + 4, on ? WHITE : lighten(c.colour, 0.2F));
        }
        cut(x, y, PAL_W, PAL_H, 0, 4, 0xFF070A0D, 0xFF0A0F13);
        edge(x, y, PAL_W, PAL_H, 0, 4, alpha(tab.colour, 0.45F));
        fill(x, y, x + PAL_W, y + 1, tab.colour);
        List<Type> types = paletteTypes();
        int rows = paletteRows();
        paletteScroll = MathHelper.clamp(paletteScroll, 0, Math.max(0, types.size() - rows));
        scissor(x + 1, y + 1, x + PAL_W - 1, y + PAL_H - 1);
        for (int i = paletteScroll; i < types.size(); i++) {
            int by = y + 3 + HAT + (i - paletteScroll) * ROW;
            boolean over = dragBlock == null && dragRule == null && inside(mouseX, mouseY, x + 3, by, PAL_W - 10, BLOCK_H);
            drawBlock(new Block(types.get(i)), x + 3, by, null, PAL_W - 10, over, false, mouseX, mouseY);
        }
        noScissor();
        if (types.size() > rows) {
            int trackH = PAL_H - 6, thumbH = Math.max(8, trackH * rows / types.size());
            int thumbY = y + 3 + (trackH - thumbH) * paletteScroll / Math.max(1, types.size() - rows);
            fill(x + PAL_W - 4, y + 3, x + PAL_W - 3, y + 3 + trackH, alpha(BLUE, 0.15F));
            fill(x + PAL_W - 5, thumbY, x + PAL_W - 2, thumbY + thumbH, BLUE_DIM);
        }
    }

    @Nullable
    private Type paletteAt(int mx, int my) {
        int x = guiLeft + PAL_X, y = guiTop + PAL_Y;
        if (!inside(mx, my, x, y, PAL_W, PAL_H)) {
            return null;
        }
        List<Type> types = paletteTypes();
        int i = paletteScroll + (int) Math.floor((my - y - 3) / (double) ROW);
        return i >= 0 && i < types.size() ? types.get(i) : null;
    }

    // ------------------------------------------------------------------ the workspace

    private void workspace(int mouseX, int mouseY) {
        int x = guiLeft + WS_X, y = guiTop + WS_Y;
        cut(x, y, WS_W, WS_H, 5, 5, 0xFF060A0E, 0xFF09101A);
        edge(x, y, WS_W, WS_H, 5, 5, alpha(BLUE, 0.3F));
        // A grid of crosses, as an editor's.
        for (int gx = x + 8; gx < x + WS_W - 4; gx += 12) {
            for (int gy = y + 8; gy < y + WS_H - 4; gy += 12) {
                fill(gx - 1, gy, gx + 2, gy + 1, alpha(BLUE, 0.08F));
                fill(gx, gy - 1, gx + 1, gy + 2, alpha(BLUE, 0.08F));
            }
        }
        hits.clear();
        areas.clear();
        int content = 6;
        for (Rule r : program.rules) {
            content += ruleHeight(r) + RULE_GAP;
        }
        content += 30;
        workspaceScroll = MathHelper.clamp(workspaceScroll, 0, Math.max(0, content - WS_H));
        scissor(x + 1, y + 1, x + WS_W - 1, y + WS_H - 1);
        int ry = y + 6 - workspaceScroll;
        for (int i = 0; i < program.rules.size(); i++) {
            Rule r = program.rules.get(i);
            int rh = ruleHeight(r);
            areas.add(new Area(r, ry, rh));
            boolean target = (dragBlock != null || dragRule != null) && inside(mouseX, mouseY, x, ry, WS_W, rh) && inside(mouseX, mouseY, x, y, WS_W, WS_H);
            drawRule(r, x + 5, ry, i, mouseX, mouseY, target, false);
            ry += rh + RULE_GAP;
        }
        // Where a new rule starts: large and plain while there are none.
        boolean dropHere = dragBlock != null && dragBlock.type.category == Category.WHEN || dragRule != null;
        boolean overDrop = dropHere && inside(mouseX, mouseY, x, ry, WS_W, WS_H);
        int zh = program.rules.isEmpty() ? WS_H - 12 : 22;
        fill(x + 5, ry, x + WS_W - 9, ry + zh, overDrop ? alpha(BLUE, 0.18F) : 0x0CFFFFFF);
        dashed(x + 5, ry, WS_W - 14, zh, dropHere ? BLUE : 0xFF2A3A48);
        if (program.rules.isEmpty()) {
            int cy = ry + zh / 2;
            diamond(x + WS_W / 2 - 2, cy - 14, 4, alpha(Category.WHEN.colour, 0.6F + 0.3F * MathHelper.sin(time * 0.15F)));
            centred("Drag a WHEN block here", x + WS_W / 2 - 2, cy - 4, dropHere ? BLUE : PALE);
            centred("to start a rule", x + WS_W / 2 - 2, cy + 6, DIM);
        } else {
            centred("+ new rule", x + WS_W / 2 - 2, ry + 7, dropHere ? BLUE : DIM);
        }
        noScissor();
        if (content > WS_H) {
            int trackH = WS_H - 8, thumbH = Math.max(10, trackH * WS_H / content);
            int thumbY = y + 4 + (trackH - thumbH) * workspaceScroll / Math.max(1, content - WS_H);
            fill(x + WS_W - 4, y + 4, x + WS_W - 3, y + 4 + trackH, alpha(BLUE, 0.15F));
            fill(x + WS_W - 5, thumbY, x + WS_W - 2, thumbY + thumbH, BLUE_DIM);
        }
    }

    private static int mouth(Rule r) {
        int n = r.ifs.size() + r.dos.size();
        return n == 0 ? MOUTH : n * BLOCK_H;
    }

    private static int ruleHeight(Rule r) {
        return HAT + BLOCK_H + mouth(r) + FOOT;
    }

    /**
     * A rule as a clamp: its WHEN across the top, a spine of the same colour down its left, its IFs and DOs held in its
     * mouth, and its foot along the bottom with its number and its arrows.
     */
    private void drawRule(Rule r, int x, int y, int index, int mouseX, int mouseY, boolean target, boolean lifted) {
        int w = WS_W - 18, rh = ruleHeight(r), colour = Category.WHEN.colour;
        if (lifted) {
            fill(x + 3, y + HAT + 3, x + w + 3, y + rh + 3, 0x70000000);
        }
        if (target) {
            edge(x - 2, y - 1, w + 4, rh + 3, 0, 0, alpha(BLUE, 0.9F));
        }
        boolean live = index >= 0;
        int top = y + HAT;
        drawBlock(r.when, x, top, live ? r : null, w, live && overBlock(mouseX, mouseY, x, top, w), lifted, mouseX, mouseY);
        int my = top + BLOCK_H, mh = mouth(r);
        gradient(x, my, x + SPINE, my + mh, darken(colour, 0.12F), darken(colour, 0.25F));
        fill(x, my, x + 1, my + mh, lighten(colour, 0.3F));
        fill(x + SPINE - 1, my, x + SPINE, my + mh, darken(colour, 0.5F));
        if (r.ifs.isEmpty() && r.dos.isEmpty()) {
            fill(x + SPINE, my, x + w, my + mh, 0x30000000);
            small("drop IF and DO blocks here", x + SPINE + 4, my + 1, alpha(colour, 0.5F));
        }
        int by = my;
        for (Block b : r.blocks()) {
            if (b == r.when) {
                continue;
            }
            boolean over = live && overBlock(mouseX, mouseY, x + SPINE, by, w - SPINE);
            drawBlock(b, x + SPINE, by, live ? r : null, w - SPINE, over, lifted, mouseX, mouseY);
            by += BLOCK_H;
        }
        // The foot.
        int fy = my + mh;
        gradient(x, fy, x + w, fy + FOOT, darken(colour, 0.15F), darken(colour, 0.35F));
        fill(x + SPINE, fy, x + w, fy + 1, lighten(colour, 0.2F));
        fill(x, fy + FOOT - 1, x + w, fy + FOOT, darken(colour, 0.55F));
        fill(x + 9, fy + FOOT, x + 15, fy + FOOT + 1, darken(colour, 0.35F));
        small(index >= 0 ? "RULE " + (index + 1) : "RULE", x + 4, fy + 3, 0xE0FFFFFF);
        if (live) {
            boolean upOk = index > 0, downOk = index < program.rules.size() - 1;
            footButton(0, x + w - 31, fy, upOk, upOk && inside(mouseX, mouseY, x + w - 32, fy, 10, FOOT));
            footButton(1, x + w - 21, fy, downOk, downOk && inside(mouseX, mouseY, x + w - 22, fy, 10, FOOT));
            footButton(2, x + w - 11, fy, true, inside(mouseX, mouseY, x + w - 12, fy, 12, FOOT));
        }
    }

    /** An arrow up (0), down (1) or a cross (2), drawn: Minecraft's font has none of the glyphs. */
    private static void footButton(int glyph, int x, int y, boolean can, boolean over) {
        if (over) {
            fill(x - 1, y + 1, x + 9, y + FOOT - 1, 0x40000000);
        }
        int c = !can ? 0x60FFFFFF : over ? WHITE : 0xC0FFFFFF;
        int cx = x + 4, cy = y + 5;
        if (glyph == 2) {
            for (int i = -2; i <= 2; i++) {
                fill(cx + i, cy + i, cx + i + 1, cy + i + 1, c);
                fill(cx + i, cy - i, cx + i + 1, cy - i + 1, c);
            }
            return;
        }
        for (int i = 0; i < 3; i++) {
            int row = glyph == 0 ? cy - 1 + i : cy + 1 - i;
            fill(cx - i, row, cx + i + 1, row + 1, c);
        }
    }

    private boolean overBlock(int mouseX, int mouseY, int x, int y, int w) {
        return dragBlock == null && dragRule == null && inside(mouseX, mouseY, x, y, w, BLOCK_H)
                && inside(mouseX, mouseY, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H);
    }

    /**
     * A block, as a puzzle piece: its kind's colour, lit along its top and its left; a WHEN with a hat over it, the
     * others with a notch the piece above fits; its words in full, and its parameter in a dark well that lights under the
     * mouse. Notes where it was drawn, for the mouse, if it sits in a rule.
     */
    private void drawBlock(Block b, int x, int y, @Nullable Rule rule, int width, boolean over, boolean lifted, int mouseX, int mouseY) {
        String text = b.type.text;
        int split = text.indexOf('%');
        String before = split >= 0 ? text.substring(0, split) : text, after = split >= 0 ? text.substring(split + 1) : "";
        String param = b.type.param == Param.NONE ? "" : b.paramText();
        if (rule == null && !lifted) {
            // In the palette, room is short: the unit is in the tooltip.
            param = param.replace(" blocks", "");
        }
        int need = 7 + width(before) + (param.isEmpty() ? 0 : width(param) + 8) + width(after) + 6;
        int w = Math.max(width > 0 ? width : PAL_W - 10, need);
        int colour = b.type.category.colour;
        int top = lighten(colour, over ? 0.28F : 0.06F), bottom = darken(colour, 0.25F);
        int h = BLOCK_H;
        if (lifted && rule == null) {
            fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x70000000);
        }
        if (b.type.category == Category.WHEN) {
            fill(x + 3, y - 1, x + 40, y, top);
            fill(x + 7, y - 2, x + 36, y - 1, top);
        }
        gradient(x, y, x + w, y + h, top, bottom);
        fill(x, y, x + w, y + 1, lighten(colour, 0.4F));
        fill(x, y + 1, x + 1, y + h - 1, lighten(colour, 0.3F));
        fill(x, y + h - 1, x + w, y + h, darken(colour, 0.5F));
        fill(x + w - 1, y + 1, x + w, y + h - 1, darken(colour, 0.4F));
        if (b.type.category != Category.WHEN) {
            fill(x + 9, y, x + 15, y + 2, darken(colour, 0.6F));
        }
        int cx = x + 7, ty = y + 4;
        int p0 = -1, p1 = -1;
        if (!param.isEmpty()) {
            p0 = cx + width(before);
            p1 = p0 + width(param) + 8;
            boolean onWell = rule != null && inside(mouseX, mouseY, p0, y, p1 - p0, h);
            fill(p0, y + 2, p1, y + h - 2, darken(colour, onWell ? 0.4F : 0.62F));
            fill(p0, y + h - 3, p1, y + h - 2, lighten(colour, onWell ? 0.5F : 0.15F));
        }
        shadow(before, cx, ty, WHITE);
        cx += width(before);
        if (!param.isEmpty()) {
            text(param, p0 + 4, ty, 0xFFFFF2C8);
            cx = p1;
        }
        shadow(after, cx, ty, WHITE);
        if (rule != null) {
            hits.add(new Hit(rule, b, x, y, w, p0, p1));
        }
    }

    @Nullable
    private Hit hitAt(int mx, int my) {
        if (!inside(mx, my, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H)) {
            return null;
        }
        for (Hit h : hits) {
            if (inside(mx, my, h.x, h.y, h.w, BLOCK_H)) {
                return h;
            }
        }
        return null;
    }

    @Nullable
    private Area areaAt(int mx, int my) {
        if (!inside(mx, my, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H)) {
            return null;
        }
        for (Area a : areas) {
            if (my >= a.y && my < a.y + a.h + RULE_GAP) {
                return a;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ input

    private static boolean overBox(GuiTextField box, int mx, int my) {
        return mx >= box.x && mx < box.x + box.width && my >= box.y && my < box.y + box.height;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (playerBox.getVisible() && !overBox(playerBox, mx, my)) {
            closeNaming();
        } else if (playerBox.getVisible()) {
            playerBox.mouseClicked(mx, my, button);
            return;
        }
        if (inside(mx, my, guiLeft + WS_X, guiTop + 3, WS_W, 13)) {
            nameBox.setFocused(true);
            nameBox.mouseClicked(mx, my, button);
            return;
        }
        nameBox.setFocused(false);
        if (button == 0 && overWrite(mx, my)) {
            if (ItemMindChip.isBrain(menu.chip()) && unsaved()) {
                write(false);
            }
            return;
        }
        if (button == 0 && overErase(mx, my)) {
            if (ItemMindChip.isProgrammed(menu.chip())) {
                write(true);
            }
            return;
        }
        if (button == 0 && overTemplate(mx, my)) {
            program = SynthProgram.example();
            nameBox.setText(program.name);
            click(1.2F);
            return;
        }
        for (Category c : Category.values()) {
            if (inside(mx, my, tabX(c), guiTop + TABS_Y, tabW(), 14)) {
                tab = c;
                paletteScroll = 0;
                click(1.4F);
                return;
            }
        }
        Type fresh = paletteAt(mx, my);
        if (fresh != null && button == 0) {
            int py = guiTop + PAL_Y + 3 + HAT;
            dragBlock = new Block(fresh);
            dragOffX = mx - (guiLeft + PAL_X + 3);
            dragOffY = Math.floorMod(my - py, ROW);
            click(1.8F);
            return;
        }
        // A rule's foot: its arrows.
        int sx = guiLeft + WS_X + 5, w = WS_W - 18;
        for (int i = 0; i < areas.size(); i++) {
            Area a = areas.get(i);
            int fy = a.y + a.h - FOOT;
            if (inside(mx, my, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H) && my >= fy && my < fy + FOOT) {
                if (mx >= sx + w - 32 && mx < sx + w - 22 && i > 0) {
                    program.rules.add(i - 1, program.rules.remove(i));
                    click(1.5F);
                } else if (mx >= sx + w - 22 && mx < sx + w - 12 && i < program.rules.size() - 1) {
                    program.rules.add(i + 1, program.rules.remove(i));
                    click(1.5F);
                } else if (mx >= sx + w - 12 && mx < sx + w) {
                    program.rules.remove(i);
                    click(0.6F);
                }
                return;
            }
        }
        Hit hit = hitAt(mx, my);
        if (hit != null) {
            boolean onParam = hit.paramX0 >= 0 && mx >= hit.paramX0 && mx < hit.paramX1;
            if (onParam && button == 0 && hit.block.type.param == Param.TARGET && hit.block.target() == SynthProgram.Target.NAMED) {
                openNaming(hit);
                return;
            }
            if (onParam) {
                hit.block.cycle(button == 1 ? -1 : 1);
                click(button == 1 ? 1.2F : 1.6F);
                return;
            }
            if (button == 1) {
                remove(hit);
                click(0.6F);
                return;
            }
            if (button == 0) {
                if (hit.block == hit.rule.when) {
                    // A rule moves with its WHEN.
                    dragRule = hit.rule;
                    program.rules.remove(hit.rule);
                } else {
                    dragBlock = hit.block;
                    hit.rule.ifs.remove(hit.block);
                    hit.rule.dos.remove(hit.block);
                }
                dragOffX = mx - hit.x;
                dragOffY = my - hit.y;
                click(1.8F);
                return;
            }
        }
        super.mouseClicked(mx, my, button);
    }

    private void remove(Hit hit) {
        if (hit.block == hit.rule.when) {
            program.rules.remove(hit.rule);
        } else {
            hit.rule.ifs.remove(hit.block);
            hit.rule.dos.remove(hit.block);
        }
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (dragBlock == null && dragRule == null) {
            super.mouseReleased(mx, my, state);
            return;
        }
        Area area = areaAt(mx, my);
        boolean inWorkspace = inside(mx, my, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H);
        if (dragRule != null) {
            if (inWorkspace) {
                int at = area == null ? program.rules.size() : program.rules.indexOf(area.rule);
                program.rules.add(MathHelper.clamp(at, 0, program.rules.size()), dragRule);
                click(1.4F);
            } else {
                click(0.6F);
            }
        } else if (inWorkspace) {
            Block b = dragBlock;
            if (area != null) {
                Rule r = area.rule;
                switch (b.type.category) {
                    case WHEN:
                        r.when = b;
                        break;
                    case IF:
                        if (r.ifs.size() < SynthProgram.MAX_BLOCKS) {
                            r.ifs.add(b);
                        }
                        break;
                    default:
                        if (r.dos.size() < SynthProgram.MAX_BLOCKS) {
                            r.dos.add(b);
                        }
                        break;
                }
                click(1.4F);
            } else if (b.type.category == Category.WHEN && program.rules.size() < SynthProgram.MAX_RULES) {
                program.rules.add(new Rule(b));
                click(1.4F);
            } else {
                click(0.6F);
            }
        } else {
            click(0.6F);
        }
        dragBlock = null;
        dragRule = null;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mx = Mouse.getEventX() * width / mc.displayWidth, my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int step = wheel > 0 ? 1 : -1;
        if (inside(mx, my, guiLeft + PAL_X, guiTop + PAL_Y, PAL_W, PAL_H)) {
            paletteScroll -= step;
            return;
        }
        Hit hit = hitAt(mx, my);
        if (hit != null && hit.paramX0 >= 0 && mx >= hit.paramX0 && mx < hit.paramX1 && hit.block.type.param != Param.NONE) {
            hit.block.cycle(step);
            return;
        }
        if (inside(mx, my, guiLeft + WS_X, guiTop + WS_Y, WS_W, WS_H)) {
            workspaceScroll -= step * 14;
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (playerBox.getVisible() && playerBox.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER || key == Keyboard.KEY_ESCAPE) {
                closeNaming();
                return;
            }
            playerBox.textboxKeyTyped(c, key);
            if (naming != null) {
                naming.text = playerBox.getText();
            }
            return;
        }
        if (nameBox.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_ESCAPE) {
                nameBox.setFocused(false);
                return;
            }
            nameBox.textboxKeyTyped(c, key);
            program.name = nameBox.getText();
            return;
        }
        super.keyTyped(c, key);
    }

    private void openNaming(Hit hit) {
        naming = hit.block;
        playerBox.x = Math.min(hit.paramX0, guiLeft + WS_X + WS_W - 84);
        playerBox.y = hit.y + BLOCK_H;
        playerBox.setText(hit.block.text);
        playerBox.setVisible(true);
        playerBox.setFocused(true);
        click(1.6F);
    }

    private void closeNaming() {
        naming = null;
        if (playerBox != null) {
            playerBox.setFocused(false);
            playerBox.setVisible(false);
        }
    }

    private void tooltips(int mouseX, int mouseY) {
        Hit hit = hitAt(mouseX, mouseY);
        Type type = hit != null ? hit.block.type : paletteAt(mouseX, mouseY);
        if (type != null) {
            List<String> lines = new ArrayList<>();
            lines.add(TextFormatting.AQUA + type.category.name() + " " + type.text.replace("%", "..."));
            String tip = TIPS[type.ordinal()];
            if (tip != null) {
                lines.add(TextFormatting.GRAY + tip);
            }
            if (type.param != Param.NONE) {
                lines.add(TextFormatting.DARK_GRAY + (type.param == Param.TARGET ? "Click the well to change; on \"the player named\", click to type a name"
                        : "Click the well to step it, right-click back, or scroll"));
            }
            lines.add(TextFormatting.DARK_GRAY + (hit != null ? "Drag away or right-click to remove" : "Drag into a rule"));
            tooltip(lines, mouseX, mouseY, 220);
        } else if (overWrite(mouseX, mouseY)) {
            tooltip(Arrays.asList(TextFormatting.AQUA + "Write the program onto the chip",
                    TextFormatting.GRAY + "A blank circuit becomes a Programmed Chip: whoever writes it is its owner.",
                    TextFormatting.GRAY + "A Mind Chip keeps its mind and gains the program."), mouseX, mouseY, 220);
        } else if (overErase(mouseX, mouseY)) {
            tooltip(Arrays.asList(TextFormatting.RED + "Erase the chip's program", TextFormatting.GRAY + "A Mind Chip keeps its mind."), mouseX, mouseY, 220);
        } else if (overTemplate(mouseX, mouseY)) {
            tooltip(Arrays.asList(TextFormatting.AQUA + "Start from a template: Bodyguard",
                    TextFormatting.GRAY + "Replaces what is on screen; nothing is written until you write it."), mouseX, mouseY, 220);
        }
    }

    // ------------------------------------------------------------------ pieces

    private static void dashed(int x, int y, int w, int h, int colour) {
        begin();
        for (int i = 0; i < w; i += 4) {
            fill(x + i, y, x + Math.min(w, i + 2), y + 1, colour);
            fill(x + i, y + h - 1, x + Math.min(w, i + 2), y + h, colour);
        }
        for (int i = 0; i < h; i += 4) {
            fill(x, y + i, x + 1, y + Math.min(h, i + 2), colour);
            fill(x + w - 1, y + i, x + w, y + Math.min(h, i + 2), colour);
        }
        end();
    }

    private static void click(float pitch) {
        SynthUi.sound(SoundEvents.UI_BUTTON_CLICK, pitch);
    }
}
