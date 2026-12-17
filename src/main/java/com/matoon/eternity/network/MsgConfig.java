package com.matoon.eternity.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** The server's settings ({@code ConfigSync}), sent to each player who joins and again whenever they change. */
public class MsgConfig implements IMessage {

    public NBTTagCompound tag = new NBTTagCompound();

    public MsgConfig() {
    }

    public MsgConfig(NBTTagCompound tag) {
        this.tag = tag;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        NBTTagCompound read = ByteBufUtils.readTag(buf);
        tag = read == null ? new NBTTagCompound() : read;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, tag);
    }
}
