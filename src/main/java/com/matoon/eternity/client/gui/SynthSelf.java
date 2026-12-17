package com.matoon.eternity.client.gui;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthDensity;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.network.MsgSynthSelf;
import com.matoon.eternity.soul.Bodies;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Arrays;

/**
 * What the client knows of the player as a synthezoid, from the server ({@link MsgSynthSelf}): for their HUD
 * ({@link SynthHud}) and their power menu ({@link SynthezoidTab}), which a message with {@code open} opens.
 */
@SideOnly(Side.CLIENT)
public final class SynthSelf {

    /** Its energy, in RF ({@link SynthEnergy}): stored, what it can hold, its own reserve, its draw per tick. */
    public static long stored = SynthEnergy.RESERVE, capacity = SynthEnergy.RESERVE, reserve = SynthEnergy.RESERVE, rate;
    /** How long it has had no power, in ticks (0: it has some). */
    public static int failing;
    public static final ItemStack[] cells = new ItemStack[SynthEnergy.CELLS];
    /** The stone or gem in the brow socket (one worn as a helmet shows only in {@link #stone}). */
    public static ItemStack brow = ItemStack.EMPTY;
    public static String name = "", projectAs = "", stone = "", variant = "";
    public static boolean projecting, armorBody = true, armorProjection = true, newLook = true;
    /** When the power last fell sharply (a shot fired), in world ticks: the bar flashes. */
    static long spentAt = -1000L;

    /** The body the menus draw, made from the look the server sent ({@link Bodies#CLIENT}), remade when it changes. */
    @Nullable
    private static EntitySynthezoid body;
    @Nullable
    private static NBTTagCompound bodyLook;
    @Nullable
    private static World bodyWorld;

    static {
        Arrays.fill(cells, ItemStack.EMPTY);
    }

    private SynthSelf() {
    }

    public static void receive(MsgSynthSelf message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world != null && message.stored < stored - Math.max(600L, message.capacity / 100L)) {
            spentAt = mc.world.getTotalWorldTime();
        }
        stored = message.stored;
        capacity = Math.max(1L, message.capacity);
        reserve = message.reserve;
        rate = message.rate;
        failing = (int) message.failing;
        System.arraycopy(message.cells, 0, cells, 0, SynthEnergy.CELLS);
        brow = message.brow;
        name = message.name;
        projectAs = message.projectAs;
        projecting = message.projecting;
        stone = message.stone;
        variant = message.variant;
        armorBody = message.armorBody;
        armorProjection = message.armorProjection;
        newLook = message.newLook;
        if (message.open && Bodies.inSynth(mc.player)) {
            if (mc.currentScreen instanceof SynthezoidTab) {
                return;
            }
            mc.displayGuiScreen(new SynthezoidTab());
        }
    }

    /** Whether a stone in their brow powers it: it never runs down. */
    public static boolean limitless() {
        return !stone.isEmpty();
    }

    /** How full it is, 0 to 1 (full, on a stone). */
    public static float share() {
        return limitless() ? 1F : Math.min(1F, stored / (float) capacity);
    }

    /** How many cells are set in its body. */
    public static int cellCount() {
        int n = 0;
        for (ItemStack cell : cells) {
            if (!cell.isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /**
     * The body the player lives in, if they live in a synthezoid: one made for the screens from its look, wearing the
     * stone in their brow, out of phase or dense as they are.
     */
    @Nullable
    public static EntitySynthezoid body() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        NBTTagCompound look = player == null ? null : Bodies.look(player);
        if (look == null || mc.world == null) {
            body = null;
            bodyLook = null;
            return null;
        }
        if (body == null || bodyWorld != mc.world || bodyLook == null || !bodyLook.equals(look)) {
            EntitySynthezoid made = new EntitySynthezoid(mc.world);
            try {
                made.readFromNBT(look.copy());
            } catch (RuntimeException ignored) {
                // A look it can't wear: a plain one of its kind.
            }
            made.setVariant(SynthPlayer.variant(look));
            made.settleSize();
            body = made;
            bodyLook = look.copy();
            bodyWorld = mc.world;
        }
        body.wornStone = SynthPlayer.stoneStack(player);
        body.ticksExisted = player.ticksExisted;
        body.rotationYawHead = 0F;
        return body;
    }

    /** Whether they are out of phase, or dense, now. */
    static boolean phased() {
        EntityPlayer player = Minecraft.getMinecraft().player;
        return player != null && SynthDensity.phased(player);
    }

    static boolean dense() {
        EntityPlayer player = Minecraft.getMinecraft().player;
        return player != null && SynthDensity.dense(player);
    }
}
