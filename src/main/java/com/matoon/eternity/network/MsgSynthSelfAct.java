package com.matoon.eternity.network;

import com.matoon.eternity.entity.SynthPlayer;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * What someone living in a synthezoid asks of themselves from their power menu ({@link SynthPlayer#act}): a new name, a
 * new face to project, the projection put on or dropped, armour shown or hidden on the body or the face, a cell or brow
 * stone installed (text: an inventory slot) or taken out (text: a bay, {@link MsgSynthSelf#BROW_BAY} for the brow).
 * The actions are {@link MsgSynthSelf}'s constants.
 */
public class MsgSynthSelfAct implements IMessage {

    public int action;
    public String text = "";

    public MsgSynthSelfAct() {
    }

    public MsgSynthSelfAct(int action, String text) {
        this.action = action;
        this.text = text;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readInt();
        text = ByteBufUtils.readUTF8String(buf);
        if (text.length() > SynthPlayer.NAME_LENGTH * 4) {
            text = text.substring(0, SynthPlayer.NAME_LENGTH * 4);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
        ByteBufUtils.writeUTF8String(buf, text);
    }

    public static class Handler implements IMessageHandler<MsgSynthSelfAct, IMessage> {
        @Override
        public IMessage onMessage(MsgSynthSelfAct message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> SynthPlayer.act(player, message.action, message.text));
            return null;
        }
    }
}
