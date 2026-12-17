package com.matoon.eternity.block;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthLink;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.entity.SynthSfx;
import com.matoon.eternity.soul.Bodies;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A synthezoid's chamber ({@link BlockSynthChamber}): a glass tube two blocks across in a frame three blocks each way,
 * ringed with light, that one synthezoid sleeps in, on its feet, and charges.
 * <p>
 * Sent in (by its owner at the chamber, or through their glasses), it flies to the step before it and backs in through
 * the opening glass, turning to face out; then the chamber takes it: it is kept here, written down, not in the world, so
 * however far off its owner is, and whether or not its chunk is loaded, they can wake it through their glasses
 * ({@link SynthLink}) and it comes to them. While it sleeps it mends (from nothing to whole in {@link #MEND_TICKS}), and
 * it wakes with everything its stone does ready again; asleep that long or more, it wakes overcharged.
 * <p>
 * Someone living in a synthezoid can step into an empty one themselves: standing in it charges their power (reserve,
 * then cells) and mends them.
 */
public class TileSynthChamber extends TileEntity implements ITickable {

    /** How long a sleeper takes to mend from nothing to whole. */
    public static final int MEND_TICKS = 1200;
    /** Where the floor of the tube is, over the foot of the block. */
    public static final double FLOOR = 5.0D / 16.0D;
    /** What standing in it gives someone living in a synthezoid, every tick: power, and health. */
    private static final long CHARGE = 1500L;
    private static final float MEND = 0.12F;

    /** The chambers loaded on the server, for finding the nearest free one. */
    private static final Set<TileSynthChamber> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    /** Whoever sleeps in it, as it was written down going in (empty: no one). */
    private NBTTagCompound sleeper = new NBTTagCompound();
    @Nullable
    private UUID sleeperId, sleeperOwner;
    private float sleeperHealth;
    private float maxHealth = 1F;
    private long since;
    /** Until when its glass stands open (world time). */
    private long openUntil;

    // ------------------------------------------------------------------ client
    /** How far open the glass is, 0 to 1, this tick and the last. */
    public float door, doorO;
    /** How bright it burns, 0 to 1 (up when someone sleeps or stands in it), this tick and the last. */
    public float lit, litO;
    /** Someone living in a synthezoid standing in it, as the client sees. */
    public boolean guest;
    @Nullable
    private EntitySynthezoid picture;
    @Nullable
    private NBTTagCompound pictured;

    // ------------------------------------------------------------------ where

    public EnumFacing facing() {
        IBlockState state = world == null ? null : world.getBlockState(pos);
        return state != null && state.getBlock() instanceof BlockSynthChamber ? state.getValue(BlockSynthChamber.FACING) : EnumFacing.NORTH;
    }

    /** The way out of it. */
    public Vec3d front() {
        EnumFacing f = facing();
        return new Vec3d(f.getXOffset(), 0D, f.getZOffset());
    }

    /** Where it stands in it. */
    public Vec3d inside() {
        return new Vec3d(pos.getX() + 0.5D, pos.getY() + FLOOR, pos.getZ() + 0.5D);
    }

    /** The step before it. */
    public Vec3d doorstep() {
        return new Vec3d(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D).add(front().scale(2.3D));
    }

    /** The space inside the tube. */
    public AxisAlignedBB tube() {
        return new AxisAlignedBB(pos.getX() - 0.45D, pos.getY() + FLOOR, pos.getZ() - 0.45D, pos.getX() + 1.45D, pos.getY() + 2.7D, pos.getZ() + 1.45D);
    }

    // ------------------------------------------------------------------ who is in it

    public boolean occupied() {
        return !sleeper.isEmpty();
    }

    public boolean free() {
        return sleeper.isEmpty() && !isInvalid();
    }

    @Nullable
    public UUID sleeperId() {
        return sleeperId;
    }

    /** Its sleeper's owner (whose chip it carries), or null. */
    @Nullable
    public UUID sleeperOwner() {
        return sleeperOwner;
    }

    /** Its sleeper as written down (empty: no one). */
    public NBTTagCompound sleeper() {
        return sleeper;
    }

    /** How far its sleeper has mended (charged), 0 to 1, by now. */
    public float charge() {
        if (sleeper.isEmpty() || world == null) {
            return 0F;
        }
        return charge(sleeperHealth, maxHealth, since, world.getTotalWorldTime());
    }

    /** How far one gone to sleep with this much health of so much, at {@code since}, has mended by {@code now}. */
    public static float charge(float health, float max, long since, long now) {
        if (max <= 0F) {
            return 1F;
        }
        return MathHelper.clamp((health + Math.max(0L, now - since) * max / MEND_TICKS) / max, 0F, 1F);
    }

    // ------------------------------------------------------------------ in and out

    /** Its glass opens (and stays open a moment), for someone going in or coming out. */
    public void openDoor() {
        if (world == null || world.isRemote) {
            return;
        }
        long now = world.getTotalWorldTime(), until = now + 30L;
        if (until - openUntil > 10L) {
            if (now >= openUntil) {
                sound(SoundEvents.BLOCK_PISTON_EXTEND, 0.6F, 1.6F);
                sound(SynthSfx.SELECT, 0.6F, 1.8F);
            }
            openUntil = until;
            sync();
        }
    }

    /** Takes a synthezoid in: written down as it is, and gone from the world into here. */
    public boolean take(EntitySynthezoid synth) {
        if (!free() || !(world instanceof WorldServer)) {
            return false;
        }
        synth.markDocking();
        NBTTagCompound tag = new NBTTagCompound();
        if (!synth.writeToNBTAtomically(tag)) {
            return false;
        }
        sleeper = tag;
        sleeperId = synth.getUniqueID();
        sleeperOwner = synth.getOwnerId();
        sleeperHealth = synth.getHealth();
        maxHealth = synth.getMaxHealth();
        since = world.getTotalWorldTime();
        openUntil = since + 12L;
        synth.setDead();
        sound(SynthSfx.DEACTIVATE, 1.0F, 1.3F);
        sound(SoundEvents.BLOCK_PISTON_CONTRACT, 0.7F, 1.4F);
        markDirty();
        sync();
        return true;
    }

    /**
     * Wakes whoever sleeps in it: it powers on in the tube and walks out. With someone to come to ({@code to}), it then
     * comes to them; and if they are far off, it is already on its way, out of the sky toward them.
     */
    @Nullable
    public EntitySynthezoid release(@Nullable EntityPlayerMP to) {
        if (sleeper.isEmpty() || !(world instanceof WorldServer)) {
            return null;
        }
        WorldServer server = (WorldServer) world;
        NBTTagCompound was = sleeper;
        UUID wasId = sleeperId, wasOwner = sleeperOwner;
        float wasHealth = sleeperHealth;
        sleeper = new NBTTagCompound();
        sleeperId = null;
        sleeperOwner = null;
        markDirty();
        long now = server.getTotalWorldTime();
        Entity made = EntityList.createEntityFromNBT(was, server);
        if (!(made instanceof EntitySynthezoid)) {
            sync();
            return null;
        }
        EntitySynthezoid synth = (EntitySynthezoid) made;
        float rested = charge(wasHealth, maxHealth, since, now);
        boolean far = to != null && to.world == server && to.getDistanceSq(inside().x, inside().y, inside().z) > 96.0D * 96.0D;
        float yaw = facing().getHorizontalAngle();
        if (far) {
            // Out of the sky toward them, from the way its chamber lies.
            Vec3d from = inside().subtract(to.getPositionVector());
            Vec3d dirn = new Vec3d(from.x, 0D, from.z).normalize();
            Vec3d at = to.getPositionVector().add(dirn.scale(40D)).add(0D, 14D, 0D);
            synth.setLocationAndAngles(at.x, at.y, at.z, yaw, 0F);
            for (int i = 0; i < 40 && !server.getCollisionBoxes(synth, synth.getEntityBoundingBox()).isEmpty(); i++) {
                synth.setPosition(synth.posX, synth.posY + 1D, synth.posZ);
            }
        } else {
            Vec3d at = inside();
            synth.setLocationAndAngles(at.x, at.y, at.z, yaw, 0F);
        }
        synth.rotationYawHead = yaw;
        synth.renderYawOffset = yaw;
        synth.motionX = synth.motionY = synth.motionZ = 0D;
        synth.setHealth(Math.max(1F, rested * synth.getMaxHealth()));
        synth.chargedUp(now - since >= MEND_TICKS);
        if (!server.spawnEntity(synth)) {
            // It could not be put back: keep it asleep.
            sleeper = was;
            sleeperId = wasId;
            sleeperOwner = wasOwner;
            sync();
            return null;
        }
        if (far) {
            synth.comeNow();
        } else {
            synth.wakeInChamber(doorstep(), to != null);
        }
        SynthLink.remember(synth);
        openUntil = now + 60L;
        sound(SynthSfx.ACTIVATE, 1.2F, 1.5F);
        sound(SoundEvents.BLOCK_PISTON_EXTEND, 0.7F, 1.4F);
        server.spawnParticle(EnumParticleTypes.CLOUD, inside().x, inside().y + 0.2D, inside().z, 24, 0.3D, 0.1D, 0.3D, 0.03D);
        sync();
        return synth;
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void update() {
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            clientTick();
            return;
        }
        LOADED.add(this);
        // Someone living in a synthezoid, standing in it: charged and mended.
        if (sleeper.isEmpty()) {
            for (EntityPlayerMP player : world.getEntitiesWithinAABB(EntityPlayerMP.class, tube())) {
                if (!SynthPlayer.inSynth(player)) {
                    continue;
                }
                float full = SynthEnergy.charge(player, CHARGE);
                if (player.getHealth() < player.getMaxHealth()) {
                    player.heal(MEND);
                }
                if (world.getTotalWorldTime() % 20L == 0L) {
                    int pct = Math.round(Math.min(full, player.getHealth() / player.getMaxHealth()) * 100F);
                    player.sendStatusMessage(new TextComponentString(pct >= 100 ? TextFormatting.AQUA + "Fully charged"
                            : TextFormatting.GRAY + "Charging: " + pct + "%"), true);
                    if (pct < 100) {
                        sound(SynthSfx.AMBIENT, 0.2F, 1.6F);
                    }
                }
            }
        } else if (world.getTotalWorldTime() % 80L == 0L) {
            sound(SynthSfx.AMBIENT, 0.15F, charge() >= 1F ? 1.2F : 0.8F);
        }
    }

    private void clientTick() {
        doorO = door;
        litO = lit;
        float want = world.getTotalWorldTime() < openUntil ? 1F : 0F;
        door += MathHelper.clamp(want - door, -0.07F, 0.07F);
        guest = false;
        for (EntityPlayer player : world.getEntitiesWithinAABB(EntityPlayer.class, tube())) {
            if (Bodies.inSynth(player)) {
                guest = true;
            }
        }
        float bright = occupied() || guest ? 1F : 0.35F;
        lit += (bright - lit) * 0.05F;
    }

    /** Its sleeper as a picture to draw (client), asleep on its feet: never ticked, never in the world. */
    @Nullable
    public EntitySynthezoid picture() {
        if (sleeper.isEmpty() || world == null) {
            picture = null;
            pictured = null;
            return null;
        }
        if (pictured != sleeper) {
            pictured = sleeper;
            Entity made = EntityList.createEntityFromNBT(sleeper, world);
            picture = made instanceof EntitySynthezoid ? (EntitySynthezoid) made : null;
            if (picture != null) {
                picture.asSleeping();
                picture.settleSize();
            }
        }
        return picture;
    }

    /** The nearest free chamber within reach of a point, on the server, or null. */
    @Nullable
    public static TileSynthChamber nearestFree(World world, Vec3d near, double reach) {
        TileSynthChamber best = null;
        double bestD = reach * reach;
        for (TileSynthChamber chamber : LOADED) {
            if (chamber.isInvalid() || chamber.world != world || !chamber.free()) {
                continue;
            }
            double d = chamber.inside().squareDistanceTo(near);
            if (d < bestD) {
                bestD = d;
                best = chamber;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ the rest

    private void sound(SoundEvent sound, float volume, float pitch) {
        if (world != null) {
            Vec3d c = inside();
            world.playSound(null, c.x, c.y + 1D, c.z, sound, SoundCategory.BLOCKS, volume, pitch);
        }
    }

    private void sync() {
        if (world != null && !world.isRemote) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        LOADED.remove(this);
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        LOADED.remove(this);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (!sleeper.isEmpty()) {
            tag.setTag("Sleeper", sleeper);
            tag.setFloat("Max", maxHealth);
            tag.setFloat("SleeperHealth", sleeperHealth);
            tag.setLong("Since", since);
            if (sleeperId != null) {
                tag.setUniqueId("SleeperId", sleeperId);
            }
            if (sleeperOwner != null) {
                tag.setUniqueId("SleeperOwner", sleeperOwner);
            }
        }
        tag.setLong("OpenUntil", openUntil);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        sleeper = tag.getCompoundTag("Sleeper");
        maxHealth = tag.hasKey("Max") ? tag.getFloat("Max") : 1F;
        sleeperHealth = tag.getFloat("SleeperHealth");
        since = tag.getLong("Since");
        sleeperId = tag.hasUniqueId("SleeperId") ? tag.getUniqueId("SleeperId") : null;
        sleeperOwner = tag.hasUniqueId("SleeperOwner") ? tag.getUniqueId("SleeperOwner") : null;
        openUntil = tag.getLong("OpenUntil");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readFromNBT(packet.getNbtCompound());
    }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).expand(0D, 2D, 0D).grow(2D);
    }
}
