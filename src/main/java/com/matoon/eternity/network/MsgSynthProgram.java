package com.matoon.eternity.network;

import com.matoon.eternity.block.TileSynthTerminal;
import com.matoon.eternity.entity.SynthProgram;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * A program written at the Synthezoid Terminal: onto the chip in the terminal at pos ({@link TileSynthTerminal#write}).
 * The server reads it back through {@link SynthProgram#load}, which drops anything malformed and holds it to its
 * limits, and checks the player is at the terminal.
 */
public class MsgSynthProgram implements IMessage {

    public BlockPos pos = BlockPos.ORIGIN;
    public NBTTagCompound program = new NBTTagCompound();

    public MsgSynthProgram() {
    }

    public MsgSynthProgram(BlockPos pos, SynthProgram program) {
        this.pos = pos;
        this.program = program.save();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = BlockPos.fromLong(buf.readLong());
        NBTTagCompound tag = ByteBufUtils.readTag(buf);
        program = tag == null ? new NBTTagCompound() : tag;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos.toLong());
        ByteBufUtils.writeTag(buf, program);
    }

    public static class Handler implements IMessageHandler<MsgSynthProgram, IMessage> {
        @Override
        public IMessage onMessage(MsgSynthProgram message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (player.getDistanceSqToCenter(message.pos) > 64.0D || !player.world.isBlockLoaded(message.pos)) {
                    return;
                }
                TileEntity tile = player.world.getTileEntity(message.pos);
                if (tile instanceof TileSynthTerminal) {
                    ((TileSynthTerminal) tile).write(player, SynthProgram.load(message.program));
                }
            });
            return null;
        }
    }
}
