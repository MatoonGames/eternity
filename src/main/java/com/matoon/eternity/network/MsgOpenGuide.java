package com.matoon.eternity.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Opens the guide ({@code client.gui.GuiGuide}) on a page, or where it was left when the page is empty. Sent by /eternity guide. */
public class MsgOpenGuide implements IMessage {

    public String page = "";

    public MsgOpenGuide() {
    }

    public MsgOpenGuide(String page) {
        this.page = page == null ? "" : page;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        page = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, page);
    }
}
