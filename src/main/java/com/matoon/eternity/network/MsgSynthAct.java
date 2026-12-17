package com.matoon.eternity.network;

import com.matoon.eternity.entity.SynthLink;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * What a player asks of their synthezoids from the glasses' screen ({@link SynthLink#act}): to refresh it, to call one
 * or all of them back, to have one stay or follow, to shut one down, to put on or drop its human projection, to rename
 * it, to dock or wake it, or to forget one long gone. The server checks they wear the glasses and that each synthezoid
 * answers to them.
 */
public class MsgSynthAct implements IMessage {

    public int action;
    @Nullable
    public UUID id;
    /** A new name, for RENAME. */
    public String text = "";

    public MsgSynthAct() {
    }

    public MsgSynthAct(int action, @Nullable UUID id) {
        this.action = action;
        this.id = id;
    }

    public MsgSynthAct(int action, UUID id, String text) {
        this(action, id);
        this.text = text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readInt();
        id = buf.readBoolean() ? new UUID(buf.readLong(), buf.readLong()) : null;
        text = ByteBufUtils.readUTF8String(buf);
        if (text.length() > SynthLink.NAME_LENGTH * 2) {
            text = text.substring(0, SynthLink.NAME_LENGTH * 2);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeLong(id.getMostSignificantBits());
            buf.writeLong(id.getLeastSignificantBits());
        }
        ByteBufUtils.writeUTF8String(buf, text);
    }

    public static class Handler implements IMessageHandler<MsgSynthAct, IMessage> {
        @Override
        public IMessage onMessage(MsgSynthAct message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (message.action == SynthLink.OPEN) {
                    if (SynthLink.wearsGlasses(player)) {
                        EternityNetwork.send(SynthLink.menu(player, false), player);
                    }
                    return;
                }
                SynthLink.act(player, message.action, message.id, message.text);
            });
            return null;
        }
    }
}
