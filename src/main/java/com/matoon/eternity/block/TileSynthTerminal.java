package com.matoon.eternity.block;

import com.matoon.eternity.entity.SynthProgram;
import com.matoon.eternity.entity.SynthSfx;
import com.matoon.eternity.item.ItemMindChip;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;

/**
 * The terminal's one slot: a chip (a Mind Chip, a programmed one, or a blank circuit) to read a program off and write
 * one onto ({@link #write}).
 */
public class TileSynthTerminal extends TileEntity {

    private final InventoryBasic inventory = new InventoryBasic("tile.eternity.synth_terminal.name", false, 1) {
        @Override
        public void markDirty() {
            super.markDirty();
            TileSynthTerminal.this.markDirty();
        }

        @Override
        public boolean isUsableByPlayer(EntityPlayer player) {
            return !isInvalid() && world != null && world.getTileEntity(pos) == TileSynthTerminal.this
                    && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return ItemMindChip.isBrain(stack);
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }
    };

    public InventoryBasic getInventory() {
        return inventory;
    }

    /** A program onto the chip in it, by a player at it (an empty one wipes it); whether there was a chip to write. */
    public boolean write(EntityPlayer player, SynthProgram program) {
        ItemStack chip = inventory.getStackInSlot(0);
        if (!ItemMindChip.isBrain(chip) || !inventory.isUsableByPlayer(player)) {
            return false;
        }
        inventory.setInventorySlotContents(0, ItemMindChip.program(chip, program, player));
        if (world != null) {
            world.playSound(null, pos, program.isEmpty() ? SynthSfx.DEACTIVATE : SynthSfx.SELECT, SoundCategory.BLOCKS, 0.8F, 1.6F);
        }
        return true;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("Chip", inventory.getStackInSlot(0).writeToNBT(new NBTTagCompound()));
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        inventory.setInventorySlotContents(0, new ItemStack(tag.getCompoundTag("Chip")));
    }
}
