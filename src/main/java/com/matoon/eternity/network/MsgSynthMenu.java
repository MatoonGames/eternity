package com.matoon.eternity.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Every synthezoid that answers to a player, for the glasses' screen ({@code client.gui.GuiSynthControl}): live where
 * loaded, as last seen where not. Opens the screen, or updates it in place while it is open. Client-bound; handled by
 * the GUI agent in {@code ClientProxy.receive}.
 */
public class MsgSynthMenu implements IMessage {

    /** One synthezoid, as the screen shows it. */
    public static class Entry {
        public UUID id;
        public int entityId = -1;
        public String variant = "VISION";
        public float health, maxHealth = 1F;
        public int armor;
        public int state;
        public boolean staying, hasChip = true, loaded;
        public String stone = "", mind = "", program = "", target = "", dim = "", name = "";
        public boolean projecting;
        /** Asleep in its chamber, and how far charged (0 to 1). */
        public boolean docked;
        public float charge;
        public double x, y, z;
    }

    public boolean open;
    /** Which of them to show, by place (from 0); -1 for whichever. */
    public int focus = -1;
    public final List<Entry> entries = new ArrayList<>();

    public MsgSynthMenu() {
    }

    public MsgSynthMenu(boolean open, List<Entry> entries) {
        this.open = open;
        this.entries.addAll(entries);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        open = buf.readBoolean();
        focus = buf.readInt();
        int n = buf.readInt();
        for (int i = 0; i < n; i++) {
            Entry e = new Entry();
            e.id = new UUID(buf.readLong(), buf.readLong());
            e.entityId = buf.readInt();
            e.variant = ByteBufUtils.readUTF8String(buf);
            e.health = buf.readFloat();
            e.maxHealth = buf.readFloat();
            e.armor = buf.readInt();
            e.state = buf.readInt();
            e.staying = buf.readBoolean();
            e.hasChip = buf.readBoolean();
            e.loaded = buf.readBoolean();
            e.stone = ByteBufUtils.readUTF8String(buf);
            e.mind = ByteBufUtils.readUTF8String(buf);
            e.program = ByteBufUtils.readUTF8String(buf);
            e.target = ByteBufUtils.readUTF8String(buf);
            e.dim = ByteBufUtils.readUTF8String(buf);
            e.x = buf.readDouble();
            e.y = buf.readDouble();
            e.z = buf.readDouble();
            e.name = ByteBufUtils.readUTF8String(buf);
            e.projecting = buf.readBoolean();
            e.docked = buf.readBoolean();
            e.charge = buf.readFloat();
            entries.add(e);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(open);
        buf.writeInt(focus);
        buf.writeInt(entries.size());
        for (Entry e : entries) {
            buf.writeLong(e.id.getMostSignificantBits());
            buf.writeLong(e.id.getLeastSignificantBits());
            buf.writeInt(e.entityId);
            ByteBufUtils.writeUTF8String(buf, e.variant);
            buf.writeFloat(e.health);
            buf.writeFloat(e.maxHealth);
            buf.writeInt(e.armor);
            buf.writeInt(e.state);
            buf.writeBoolean(e.staying);
            buf.writeBoolean(e.hasChip);
            buf.writeBoolean(e.loaded);
            ByteBufUtils.writeUTF8String(buf, e.stone);
            ByteBufUtils.writeUTF8String(buf, e.mind);
            ByteBufUtils.writeUTF8String(buf, e.program);
            ByteBufUtils.writeUTF8String(buf, trim(e.target, 128));
            ByteBufUtils.writeUTF8String(buf, e.dim);
            buf.writeDouble(e.x);
            buf.writeDouble(e.y);
            buf.writeDouble(e.z);
            ByteBufUtils.writeUTF8String(buf, e.name);
            buf.writeBoolean(e.projecting);
            buf.writeBoolean(e.docked);
            buf.writeFloat(e.charge);
        }
    }

    private static String trim(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
