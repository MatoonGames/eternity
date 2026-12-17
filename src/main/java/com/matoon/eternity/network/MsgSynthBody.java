package com.matoon.eternity.network;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.soul.Bodies;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.UUID;

/**
 * Who lives in a synthezoid, as the clients see it (the 1.12 stand-in for 1.20's {@code MsgSoul}, synthezoid bodies
 * only): the player, whether they are in one, the body's look (its {@code Variant}, {@code Phasing}, {@code Dense},
 * {@code SynthName}, {@code ProjectAs}, {@code Projecting}, {@code HideArmor}, {@code HideProjectionArmor},
 * {@code ClassicLook}, {@code SolarWorn}, {@code Reserve}, {@code Cells}, {@code Brow} ...) and an effect to play
 * ({@link Bodies#FX_NONE}, {@link Bodies#FX_UPLOADED}). Sent to them and to everyone who can see them.
 * <p>
 * Its own handler files it in {@link Bodies#CLIENT} on the client's main thread (common code: size, eye height,
 * phasing and the abilities read it on both sides), then hands it to the proxy for the render side to react to.
 */
public class MsgSynthBody implements IMessage {

    public UUID player = new UUID(0L, 0L);
    public int entityId;
    public boolean inSynth;
    public NBTTagCompound look = new NBTTagCompound();
    public byte fx;

    public MsgSynthBody() {
    }

    public MsgSynthBody(UUID player, int entityId, boolean inSynth, NBTTagCompound look, byte fx) {
        this.player = player;
        this.entityId = entityId;
        this.inSynth = inSynth;
        this.look = look == null ? new NBTTagCompound() : look;
        this.fx = fx;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        player = new UUID(buf.readLong(), buf.readLong());
        entityId = buf.readInt();
        inSynth = buf.readBoolean();
        NBTTagCompound tag = ByteBufUtils.readTag(buf);
        look = tag == null ? new NBTTagCompound() : tag;
        fx = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(player.getMostSignificantBits());
        buf.writeLong(player.getLeastSignificantBits());
        buf.writeInt(entityId);
        buf.writeBoolean(inSynth);
        ByteBufUtils.writeTag(buf, look);
        buf.writeByte(fx);
    }

    public static class Handler implements IMessageHandler<MsgSynthBody, IMessage> {
        @Override
        public IMessage onMessage(MsgSynthBody message, MessageContext ctx) {
            FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(() -> {
                Bodies.received(message);
                // FX and anything drawn: handled by the render agent in ClientProxy.receive.
                Eternity.proxy.receive(message);
            });
            return null;
        }
    }
}
