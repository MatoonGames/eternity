package com.matoon.eternity.entity;

import com.matoon.eternity.soul.Bodies;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What keeps a synthezoid someone lives in running, in RF (Forge Energy). Everything it does draws on it: just being
 * awake ({@link #UPKEEP}), flying and boosting, sprinting, the projection, every blow and above all the beam.
 * <ul>
 * <li><b>An Infinity Stone</b> (or the Solar Gem) in their brow is a source without end: nothing it does runs it down,
 * the reserve stays full, and it charges the cells besides.</li>
 * <li><b>Cells</b>: up to {@link #CELLS} energy items (Lucraft's capacitors, or anything that holds FE and gives it up)
 * set in its body from their power menu. With no stone they carry it, and keep its reserve topped up.</li>
 * <li><b>Its reserve</b> ({@link #RESERVE}): what the body holds of its own, the last to go. With nothing left in it and
 * no source, it fails: flight cuts out ({@link #OFFLINE_TAG}), it slows, and if no power reaches it in {@link #GRACE}
 * ticks, it dies.</li>
 * </ul>
 * Kept in the body's look ({@link #RESERVE_KEY}, {@link #CELLS_KEY}), so it goes where the body goes; the cells fall
 * where it falls apart ({@link #spill}).
 */
public final class SynthEnergy {

    public static final int CELLS = 4;
    public static final long RESERVE = 60_000L;
    /** What it draws each tick: awake, flying, boosting, sprinting, projecting. */
    public static final int UPKEEP = 8, FLIGHT = 36, BOOST = 30, SPRINT = 6, PROJECTION = 2;
    /** What a blow takes, the beam to light, and each tick it burns. */
    public static final int MELEE = 250, BEAM_START = 1200, BEAM = 110;
    /** What going out of phase or dense takes, and what holding either takes each tick. */
    public static final int SHIFT = 400, PHASE = 22, DENSE = 14;
    /** How fast its cells top the reserve up, and the stone charges its cells. */
    private static final int REFILL = 400, STONE_CHARGE = 500;
    /** How long it lasts with nothing left, in ticks, before it dies. */
    public static final int GRACE = 200;
    public static final String OFFLINE_TAG = "eternity.synth_offline";
    public static final String RESERVE_KEY = "Reserve", CELLS_KEY = "Cells";
    /** What lights a power warning: a fifth left, then a twentieth. */
    private static final float[] WARNINGS = {0.2F, 0.05F};

    /** Each one's, as it runs, kept against the look it was read from. */
    private static final Map<UUID, Core> CORES = new HashMap<>();

    private static final class Core {
        final NBTTagCompound look;
        long reserve;
        final ItemStack[] cells = new ItemStack[CELLS];
        /** What it drew this tick, and that smoothed, for the menu. */
        long spent;
        float rate;
        int failing;
        /** The warnings already given, as {@link #WARNINGS} indices + 1. */
        int warned;
        long sentStored = -1L;
        int sentFailing = -1;

        Core(NBTTagCompound look) {
            this.look = look;
            reserve = look.hasKey(RESERVE_KEY) ? Math.max(0L, Math.min(RESERVE, look.getLong(RESERVE_KEY))) : RESERVE;
            Arrays.fill(cells, ItemStack.EMPTY);
            NBTTagList list = look.getTagList(CELLS_KEY, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                int slot = t.getByte("Slot");
                if (slot >= 0 && slot < CELLS) {
                    cells[slot] = new ItemStack(t);
                }
            }
        }

        void save() {
            look.setLong(RESERVE_KEY, reserve);
            NBTTagList list = new NBTTagList();
            for (int i = 0; i < CELLS; i++) {
                if (!cells[i].isEmpty()) {
                    NBTTagCompound t = cells[i].writeToNBT(new NBTTagCompound());
                    t.setByte("Slot", (byte) i);
                    list.appendTag(t);
                }
            }
            look.setTag(CELLS_KEY, list);
        }
    }

    private SynthEnergy() {
    }

    @Nullable
    private static Core core(EntityPlayerMP player) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return null;
        }
        Core core = CORES.get(player.getUniqueID());
        if (core == null || core.look != look) {
            // A new body (or the first look at this one): read from its look.
            core = new Core(look);
            CORES.put(player.getUniqueID(), core);
        }
        return core;
    }

    // ------------------------------------------------------------------ reading it

    @Nullable
    private static IEnergyStorage storage(ItemStack stack) {
        return stack.isEmpty() || !stack.hasCapability(CapabilityEnergy.ENERGY, null) ? null : stack.getCapability(CapabilityEnergy.ENERGY, null);
    }

    /** Whether something can be set in its body as a cell: it holds energy and gives it up. */
    public static boolean isCell(ItemStack stack) {
        IEnergyStorage storage = storage(stack);
        return storage != null && storage.getMaxEnergyStored() > 0 && storage.canExtract();
    }

    /** Whether a stone (or the Solar Gem) in their brow powers it, so it never runs down. */
    public static boolean limitless(EntityPlayerMP player) {
        return !SynthPlayer.stoneStack(player).isEmpty();
    }

    private static boolean exempt(EntityPlayerMP player) {
        return player.isCreative() || player.isSpectator();
    }

    private static long inCells(Core core) {
        long total = 0L;
        for (ItemStack cell : core.cells) {
            IEnergyStorage storage = storage(cell);
            if (storage != null) {
                total += storage.getEnergyStored();
            }
        }
        return total;
    }

    private static long cellCapacity(Core core) {
        long total = 0L;
        for (ItemStack cell : core.cells) {
            IEnergyStorage storage = storage(cell);
            if (storage != null) {
                total += storage.getMaxEnergyStored();
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ spending it

    /** Whether it has this much to spend now. */
    public static boolean afford(EntityPlayerMP player, long amount) {
        if (exempt(player) || limitless(player)) {
            return true;
        }
        Core core = core(player);
        return core != null && core.reserve + inCells(core) >= amount;
    }

    /** Draws on it, cells first, then the reserve; whether all of it was there. */
    public static boolean drain(EntityPlayerMP player, long amount) {
        Core core = core(player);
        if (core == null) {
            return false;
        }
        core.spent += amount;
        if (exempt(player) || limitless(player)) {
            return true;
        }
        long left = amount;
        for (ItemStack cell : core.cells) {
            IEnergyStorage storage = storage(cell);
            // Some cells give only so much at once: asked again until they give no more.
            for (int tries = 0; storage != null && left > 0 && tries < 8; tries++) {
                int got = storage.extractEnergy((int) Math.min(Integer.MAX_VALUE, left), false);
                if (got <= 0) {
                    break;
                }
                left -= got;
            }
        }
        long fromReserve = Math.min(left, core.reserve);
        core.reserve -= fromReserve;
        left -= fromReserve;
        return left <= 0;
    }

    /** Puts power back into it (a chamber): the reserve first, then the cells. Returns how full it now is, 0 to 1. */
    public static float charge(EntityPlayerMP player, long amount) {
        Core core = core(player);
        if (core == null) {
            return 1F;
        }
        long into = Math.min(RESERVE - core.reserve, amount);
        core.reserve += into;
        amount -= into;
        for (ItemStack cell : core.cells) {
            IEnergyStorage storage = storage(cell);
            if (storage != null && storage.canReceive() && amount > 0) {
                amount -= storage.receiveEnergy((int) Math.min(Integer.MAX_VALUE, amount), false);
            }
        }
        long capacity = RESERVE + cellCapacity(core);
        return capacity <= 0L ? 1F : Math.min(1F, (core.reserve + inCells(core)) / (float) capacity);
    }

    // ------------------------------------------------------------------ every tick

    public static void tick(EntityPlayerMP player) {
        Core core = core(player);
        if (core == null) {
            return;
        }
        boolean stone = limitless(player);
        // What being awake and moving costs this tick.
        long cost = UPKEEP;
        if (flying(player)) {
            cost += FLIGHT;
            if (player.isSprinting()) {
                cost += BOOST;
            }
        } else if (player.isSprinting()) {
            cost += SPRINT;
        }
        if (core.look.getBoolean("Projecting")) {
            cost += PROJECTION;
        }
        if (core.look.getBoolean(SynthDensity.PHASING)) {
            cost += PHASE;
        } else if (core.look.getBoolean(SynthDensity.DENSE)) {
            cost += DENSE;
        }
        drain(player, cost);
        if (stone) {
            // The stone: the reserve full, and the cells charging from it.
            core.reserve = RESERVE;
            for (ItemStack cell : core.cells) {
                IEnergyStorage storage = storage(cell);
                if (storage != null && storage.canReceive()) {
                    storage.receiveEnergy(STONE_CHARGE, false);
                }
            }
        } else if (core.reserve < RESERVE) {
            // The cells keep the reserve topped up.
            long want = Math.min(REFILL, RESERVE - core.reserve);
            for (ItemStack cell : core.cells) {
                IEnergyStorage storage = storage(cell);
                if (storage != null && want > 0) {
                    int got = storage.extractEnergy((int) want, false);
                    want -= got;
                    core.reserve += got;
                }
            }
        }
        core.rate = core.rate * 0.92F + core.spent * 0.08F;
        core.spent = 0L;

        long stored = core.reserve + inCells(core);
        long capacity = RESERVE + cellCapacity(core);
        failing(player, core, stone || exempt(player) || stored > 0L);
        warnings(player, core, stone || exempt(player) ? 1F : stored / (float) capacity);

        if (player.ticksExisted % 20 == 0) {
            core.save();
        }
        // Sent on as it moves enough to see, and now and then besides.
        if (Math.abs(stored - core.sentStored) > capacity / 400L || core.failing != core.sentFailing && core.failing % 20 == 0
                || player.ticksExisted % 40 == 0) {
            SynthPlayer.sync(player, false);
        }
    }

    /** Flying (their flight ability on, or vanilla flight), and off the ground. */
    static boolean flying(EntityPlayerMP player) {
        if (player.onGround || player.isRiding() || player.isInWater()) {
            return false;
        }
        return player.capabilities.isFlying || com.matoon.eternity.ability.SynthAbilities.flying(player);
    }

    /** With nothing left, it fails: flight out, slowed, a countdown; then it dies. Power back, it comes back. */
    private static void failing(EntityPlayerMP player, Core core, boolean powered) {
        if (powered) {
            if (core.failing > 0) {
                core.failing = 0;
                player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + "Power restored"), true);
                sound(player, SynthSfx.ACTIVATE, 1F, 1.4F);
            }
            player.removeTag(OFFLINE_TAG);
            return;
        }
        if (core.failing == 0) {
            sound(player, SynthSfx.DEACTIVATE, 1.2F, 0.6F);
        }
        core.failing++;
        player.addTag(OFFLINE_TAG);
        player.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 30, 3, false, false));
        player.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 30, 2, false, false));
        player.addPotionEffect(new PotionEffect(MobEffects.MINING_FATIGUE, 30, 2, false, false));
        int left = GRACE - core.failing;
        if (core.failing % 20 == 1) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "" + TextFormatting.BOLD + "POWER FAILURE: shutdown in "
                    + (left + 19) / 20 + "s"), true);
            sound(player, SoundEvents.BLOCK_NOTE_BASS, 1F, 0.5F + 0.5F * core.failing / GRACE);
        }
        if (left <= 0) {
            core.failing = 0;
            player.removeTag(OFFLINE_TAG);
            player.attackEntityFrom(EternityDamage.synthPower(player), Float.MAX_VALUE);
        }
    }

    private static void warnings(EntityPlayerMP player, Core core, float share) {
        int level = 0;
        for (int i = 0; i < WARNINGS.length; i++) {
            if (share <= WARNINGS[i]) {
                level = i + 1;
            }
        }
        if (level > core.warned) {
            String text = level == 1 ? TextFormatting.GOLD + "Power low: 20%" : TextFormatting.RED + "Power critical: 5%";
            player.sendStatusMessage(new TextComponentString(text), true);
            sound(player, SoundEvents.BLOCK_NOTE_PLING, 1F, level == 1 ? 0.8F : 0.6F);
            core.warned = level;
        } else if (level < core.warned && share > WARNINGS[core.warned - 1] + 0.03F) {
            // Charged well past it again: it can warn again.
            core.warned = level;
        }
    }

    // ------------------------------------------------------------------ the cells, from their menu

    /** Sets the energy item in that slot of their inventory in its body, in the first free bay. */
    public static void install(EntityPlayerMP player, int slot) {
        Core core = core(player);
        // From the main inventory or the offhand, as the menu offers them; not worn armour.
        if (core == null || !(slot >= 0 && slot < 36 || slot == 40)) {
            return;
        }
        ItemStack stack = player.inventory.getStackInSlot(slot);
        if (!isCell(stack)) {
            return;
        }
        for (int i = 0; i < CELLS; i++) {
            if (core.cells[i].isEmpty()) {
                core.cells[i] = stack.splitStack(1);
                player.inventory.markDirty();
                core.save();
                sound(player, SynthSfx.HEAVY_EQUIP, 1F, 1.3F);
                sound(player, SynthSfx.SELECT, 0.6F, 1.8F);
                return;
            }
        }
        player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Every cell bay is full"), true);
    }

    /** Takes the cell out of that bay, back to their inventory (or at their feet). */
    public static void eject(EntityPlayerMP player, int bay) {
        Core core = core(player);
        if (core == null || bay < 0 || bay >= CELLS || core.cells[bay].isEmpty()) {
            return;
        }
        ItemStack cell = core.cells[bay];
        core.cells[bay] = ItemStack.EMPTY;
        if (!player.inventory.addItemStackToInventory(cell)) {
            player.dropItem(cell, false);
        }
        core.save();
        sound(player, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 1F, 0.8F);
    }

    // ------------------------------------------------------------------ for the client, and the body's end

    /** {stored, capacity, reserve, rate, failing ticks}, and the cells (copies). */
    static long[] readout(EntityPlayerMP player, ItemStack[] cellsOut) {
        Core core = core(player);
        if (core == null) {
            Arrays.fill(cellsOut, ItemStack.EMPTY);
            return new long[]{RESERVE, RESERVE, RESERVE, 0L, 0L};
        }
        for (int i = 0; i < CELLS; i++) {
            cellsOut[i] = core.cells[i].copy();
        }
        long stored = core.reserve + inCells(core);
        core.sentStored = stored;
        core.sentFailing = core.failing;
        return new long[]{stored, RESERVE + cellCapacity(core), core.reserve, Math.round(core.rate), core.failing};
    }

    /** Leaving the body (alive), or logging out: what it holds is saved in it, and forgotten here. */
    public static void forget(EntityPlayerMP player) {
        Core core = CORES.remove(player.getUniqueID());
        if (core != null) {
            core.save();
        }
        player.removeTag(OFFLINE_TAG);
    }

    /** The body falling apart: its cells fall where it was. */
    public static void spill(EntityPlayerMP player, NBTTagCompound look, World world, Vec3d at) {
        Core core = CORES.remove(player.getUniqueID());
        if (core != null && core.look == look) {
            core.save();
        }
        NBTTagList list = look.getTagList(CELLS_KEY, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            ItemStack cell = new ItemStack(list.getCompoundTagAt(i));
            if (!cell.isEmpty()) {
                EntityItem item = new EntityItem(world, at.x, at.y + 0.5D, at.z, cell);
                item.setDefaultPickupDelay();
                world.spawnEntity(item);
            }
        }
        look.removeTag(CELLS_KEY);
        player.removeTag(OFFLINE_TAG);
    }

    private static void sound(EntityPlayerMP player, SoundEvent sound, float volume, float pitch) {
        player.world.playSound(null, player.posX, player.posY + 1D, player.posZ, sound, SoundCategory.PLAYERS, volume, pitch);
    }
}
