package com.matoon.eternity.inventory;

import com.matoon.eternity.block.TileSynthTerminal;
import com.matoon.eternity.item.ItemMindChip;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/** The Synthezoid Terminal's menu: its chip slot, and the player's inventory under the editor. */
public class ContainerSynthTerminal extends Container {

    /** Where the chip slot and the inventory sit in the screen. */
    public static final int CHIP_X = 16, CHIP_Y = 42, INV_X = 189, INV_Y = 168;

    private final IInventory chip;
    private final BlockPos pos;

    public ContainerSynthTerminal(InventoryPlayer player, TileSynthTerminal terminal) {
        this.chip = terminal.getInventory();
        this.pos = terminal.getPos();
        addSlotToContainer(new Slot(chip, 0, CHIP_X, CHIP_Y) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return ItemMindChip.isBrain(stack);
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    public BlockPos pos() {
        return pos;
    }

    public ItemStack chip() {
        return getSlot(0).getStack();
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!mergeItemStack(stack, 1, inventorySlots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!ItemMindChip.isBrain(stack) || getSlot(0).getHasStack()) {
            return ItemStack.EMPTY;
        } else {
            getSlot(0).putStack(stack.splitStack(1));
        }
        if (stack.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return chip.isUsableByPlayer(player);
    }
}
