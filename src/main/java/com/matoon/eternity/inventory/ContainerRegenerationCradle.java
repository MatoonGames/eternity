package com.matoon.eternity.inventory;

import com.matoon.eternity.block.TileRegenerationCradle;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The Regeneration Cradle's menu: its four slots (mind, stone, vibranium, material), the body to build, and how far
 * along the building is. Its buttons (a body by its {@code Variant} ordinal, then {@link TileRegenerationCradle#BUTTON_BUILD})
 * come through {@link #enchantItem}: vanilla's enchanting packet, or {@code MsgArmorButton}.
 */
public class ContainerRegenerationCradle extends Container {

    /** Where the cradle's slots sit in the screen. */
    public static final int[][] SLOT_XY = {{38, 41}, {38, 97}, {234, 41}, {234, 97}};

    private final TileRegenerationCradle cradle;
    private final IInventory cradleSlots;
    /** The cradle's progress, total, body and building, as last sent (server) or received (client). */
    private final int[] fields = new int[TileRegenerationCradle.FIELDS];

    public ContainerRegenerationCradle(InventoryPlayer player, TileRegenerationCradle cradle) {
        this.cradle = cradle;
        this.cradleSlots = cradle.getInventory();
        for (int i = 0; i < TileRegenerationCradle.SLOTS; i++) {
            final int index = i;
            addSlotToContainer(new Slot(cradleSlots, i, SLOT_XY[i][0], SLOT_XY[i][1]) {
                @Override
                public boolean isItemValid(ItemStack stack) {
                    return TileRegenerationCradle.accepts(index, stack);
                }

                @Override
                public int getSlotStackLimit() {
                    return index <= TileRegenerationCradle.SLOT_STONE ? 1 : 64;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player, col + row * 9 + 9, 63 + col * 18, 166 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player, col, 63 + col * 18, 224));
        }
        for (int i = 0; i < fields.length; i++) {
            fields[i] = cradle.getField(i);
        }
    }

    public TileRegenerationCradle cradle() {
        return cradle;
    }

    public BlockPos pos() {
        return cradle.getPos();
    }

    public int progress() {
        return fields[0];
    }

    public int total() {
        return Math.max(1, fields[1]);
    }

    public int variant() {
        return fields[2];
    }

    public boolean building() {
        return fields[3] != 0;
    }

    @Override
    public void addListener(IContainerListener listener) {
        super.addListener(listener);
        for (int i = 0; i < fields.length; i++) {
            listener.sendWindowProperty(this, i, cradle.getField(i));
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        for (int i = 0; i < fields.length; i++) {
            int now = cradle.getField(i);
            if (now != fields[i]) {
                fields[i] = now;
                for (IContainerListener listener : listeners) {
                    listener.sendWindowProperty(this, i, now);
                }
            }
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void updateProgressBar(int id, int data) {
        if (id >= 0 && id < fields.length) {
            fields[id] = data;
        }
    }

    /** A button in the screen: a body, or build. */
    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        cradle.button(player, id);
        return true;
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
        int own = TileRegenerationCradle.SLOTS;
        if (index < own) {
            if (!mergeItemStack(stack, own, inventorySlots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            for (int i = 0; i < own && !moved; i++) {
                if (TileRegenerationCradle.accepts(i, stack)) {
                    if (i <= TileRegenerationCradle.SLOT_STONE) {
                        // One only: a brain, a stone.
                        if (!inventorySlots.get(i).getHasStack()) {
                            inventorySlots.get(i).putStack(stack.splitStack(1));
                            moved = true;
                        }
                    } else {
                        moved = mergeItemStack(stack, i, i + 1, false);
                    }
                }
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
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
        return cradleSlots.isUsableByPlayer(player);
    }
}
