package com.matoon.eternity.inventory;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.block.TileRegenerationCradle;
import com.matoon.eternity.block.TileSynthTerminal;
import com.matoon.eternity.entity.EntityDestroyerArmor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

import javax.annotation.Nullable;

/** The mod's menus. For the armour, x carries the entity a menu is about; for the synthezoid machines, x y z their block. */
public final class EternityGuis implements IGuiHandler {

    /** The Destroyer Armor's systems: its integrity and lava, its upgrades, and its cradle of stones. */
    public static final int ARMOR = 0;
    /** The Regeneration Cradle: its slots, the body to build, and how far along it is. */
    public static final int CRADLE = 1;
    /** The Synthezoid Terminal: its chip slot, under the program editor. */
    public static final int TERMINAL = 2;

    @Nullable
    private static EntityDestroyerArmor armor(World world, int id) {
        Entity entity = world.getEntityByID(id);
        return entity instanceof EntityDestroyerArmor ? (EntityDestroyerArmor) entity : null;
    }

    @Nullable
    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == CRADLE || id == TERMINAL) {
            TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));
            if (id == CRADLE && tile instanceof TileRegenerationCradle) {
                return new ContainerRegenerationCradle(player.inventory, (TileRegenerationCradle) tile);
            }
            if (id == TERMINAL && tile instanceof TileSynthTerminal) {
                return new ContainerSynthTerminal(player.inventory, (TileSynthTerminal) tile);
            }
            return null;
        }
        EntityDestroyerArmor armor = id == ARMOR ? armor(world, x) : null;
        return armor != null && armor.reachableBy(player) ? new ContainerDestroyerArmor(player.inventory, armor) : null;
    }

    @Nullable
    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == CRADLE) {
            TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));
            return tile instanceof TileRegenerationCradle
                    ? Eternity.proxy.machineMenu(new ContainerRegenerationCradle(player.inventory, (TileRegenerationCradle) tile)) : null;
        }
        if (id == TERMINAL) {
            TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));
            return tile instanceof TileSynthTerminal
                    ? Eternity.proxy.machineMenu(new ContainerSynthTerminal(player.inventory, (TileSynthTerminal) tile)) : null;
        }
        EntityDestroyerArmor armor = id == ARMOR ? armor(world, x) : null;
        return armor != null ? Eternity.proxy.armorMenu(player, armor) : null;
    }
}
