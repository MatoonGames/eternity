package com.matoon.eternity.network;

import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthPlayer;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.util.Arrays;

/**
 * Someone living in a synthezoid, as they see themselves: its energy (stored, what it can hold, its own reserve, what it
 * draws, how long it has been failing) and the cells in its body, the stone or gem in its brow socket, the name they
 * answer to, whose face their projection wears, the stone in their brow and the body they are. Kept up to date while
 * they live in it, for their HUD and their power menu; {@link #open} opens that menu (the menu ability). Client-bound;
 * handled by the GUI agent in {@code ClientProxy.receive}.
 */
public class MsgSynthSelf implements IMessage {

    /** What they can ask of themselves from the power menu ({@link MsgSynthSelfAct}). */
    public static final int RENAME = 0, PROJECT_AS = 1, PROJECT = 2, ARMOR_BODY = 3, ARMOR_PROJECTION = 4, INSTALL = 5, EJECT = 6, LOOK = 7;
    /** EJECT's bay for the brow socket (bays 0 to 3 are the cells). INSTALL of a stone or the Solar Gem goes to the brow. */
    public static final int BROW_BAY = SynthEnergy.CELLS;

    /** In RF: stored, capacity, reserve, draw per tick; and ticks failing. */
    public long stored, capacity = 1L, reserve, rate, failing;
    public final ItemStack[] cells = new ItemStack[SynthEnergy.CELLS];
    /** The stone or gem in the brow socket (empty if none; a helmet-worn one shows in {@link #stone} only). */
    public ItemStack brow = ItemStack.EMPTY;
    public String name = "", projectAs = "", stone = "", variant = "";
    public boolean projecting;
    /** Whether armour is drawn on the synthezoid body, and on the human projection. */
    public boolean armorBody = true, armorProjection = true;
    /** Whether the Solar Gem gives them New Vision's look (it does unless they turned it off). */
    public boolean newLook = true;
    /** Open the power menu (the menu ability), not just update it. */
    public boolean open;

    public MsgSynthSelf() {
        Arrays.fill(cells, ItemStack.EMPTY);
    }

    public MsgSynthSelf(long[] energy, ItemStack[] cells, String name, String projectAs, boolean projecting, String stone, String variant,
                        boolean armorBody, boolean armorProjection, boolean newLook) {
        stored = energy[0];
        capacity = energy[1];
        reserve = energy[2];
        rate = energy[3];
        failing = energy[4];
        System.arraycopy(cells, 0, this.cells, 0, SynthEnergy.CELLS);
        this.armorBody = armorBody;
        this.armorProjection = armorProjection;
        this.newLook = newLook;
        this.name = name;
        this.projectAs = projectAs;
        this.projecting = projecting;
        this.stone = stone;
        this.variant = variant;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        stored = buf.readLong();
        capacity = buf.readLong();
        reserve = buf.readLong();
        rate = buf.readLong();
        failing = buf.readLong();
        for (int i = 0; i < SynthEnergy.CELLS; i++) {
            cells[i] = ByteBufUtils.readItemStack(buf);
        }
        brow = ByteBufUtils.readItemStack(buf);
        name = ByteBufUtils.readUTF8String(buf);
        projectAs = ByteBufUtils.readUTF8String(buf);
        projecting = buf.readBoolean();
        stone = ByteBufUtils.readUTF8String(buf);
        variant = ByteBufUtils.readUTF8String(buf);
        armorBody = buf.readBoolean();
        armorProjection = buf.readBoolean();
        newLook = buf.readBoolean();
        open = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(stored);
        buf.writeLong(capacity);
        buf.writeLong(reserve);
        buf.writeLong(rate);
        buf.writeLong(failing);
        for (ItemStack cell : cells) {
            ByteBufUtils.writeItemStack(buf, cell);
        }
        ByteBufUtils.writeItemStack(buf, brow);
        ByteBufUtils.writeUTF8String(buf, trim(name, SynthPlayer.NAME_LENGTH * 4));
        ByteBufUtils.writeUTF8String(buf, trim(projectAs, 64));
        buf.writeBoolean(projecting);
        ByteBufUtils.writeUTF8String(buf, stone);
        ByteBufUtils.writeUTF8String(buf, variant);
        buf.writeBoolean(armorBody);
        buf.writeBoolean(armorProjection);
        buf.writeBoolean(newLook);
        buf.writeBoolean(open);
    }

    private static String trim(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
