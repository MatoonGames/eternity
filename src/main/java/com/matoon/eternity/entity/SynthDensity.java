package com.matoon.eternity.entity;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgTribunalFx;
import com.matoon.eternity.soul.Bodies;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Vision's density, for someone living in a synthezoid: two abilities, each a toggle, and only one of them at a time.
 * <ul>
 * <li><b>Intangible</b>: out of phase. Walls are nothing to them (their {@code noClip}, set each tick on both sides
 * before they move, the floor still holding them unless they crouch to sink through it), and blows, shots, fire and
 * falls pass through them; magic, what nothing stops and this mod's creatures still reach them. Their own blows pass
 * through too. Let go of inside a wall, they stay out of phase until they are clear of it.</li>
 * <li><b>Dense</b>: their density raised. Far slower on foot and in the air, but nothing under {@link #THRESHOLD} so much
 * as marks them, and what is over it does half; heavier blows; nothing knocks them back; they sink in water, their steps
 * shake the ground, and a fall is not a fall but a slam into whatever is under them.</li>
 * </ul>
 * Both are the body's own state, kept in its look ("Phasing", "Dense", as {@link EntitySynthezoid}'s own) so the body
 * they are drawn as wears it; both draw on its power ({@link SynthEnergy}).
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class SynthDensity {

    public static final SynthDensity INSTANCE = new SynthDensity();

    public static final String PHASING = "Phasing", DENSE = "Dense";
    public static final String PHASED_TAG = "eternity.synth_phased", DENSE_TAG = "eternity.synth_dense";
    /** Dense: what a blow must do (before armour) to so much as mark them, and the share of it that goes in past that. */
    public static final float THRESHOLD = 12.0F, PAST_THRESHOLD = 0.5F;

    private static final class Weight {
        final IAttribute attribute;
        final UUID id;
        final double amount;
        final int operation;

        Weight(IAttribute attribute, String id, double amount, int operation) {
            this.attribute = attribute;
            this.id = UUID.fromString(id);
            this.amount = amount;
            this.operation = operation;
        }
    }

    /** Dense, what changes in them: slow on foot, armoured, unmoved, hitting harder. (Flight slows in SynthAbilities.) */
    private static final Weight[] WEIGHTS = {
            new Weight(SharedMonsterAttributes.MOVEMENT_SPEED, "2d7c3a14-8e5b-4f61-a0c9-3b1e7d5f2a01", -0.6D, 2),
            new Weight(SharedMonsterAttributes.ARMOR, "2d7c3a14-8e5b-4f61-a0c9-3b1e7d5f2a04", 10.0D, 0),
            new Weight(SharedMonsterAttributes.ARMOR_TOUGHNESS, "2d7c3a14-8e5b-4f61-a0c9-3b1e7d5f2a05", 8.0D, 0),
            new Weight(SharedMonsterAttributes.KNOCKBACK_RESISTANCE, "2d7c3a14-8e5b-4f61-a0c9-3b1e7d5f2a06", 1.0D, 0),
            new Weight(SharedMonsterAttributes.ATTACK_DAMAGE, "2d7c3a14-8e5b-4f61-a0c9-3b1e7d5f2a07", 0.75D, 2)};

    /** Let go of phasing inside something solid: they come back into phase as soon as they are out of it. */
    private static final Set<UUID> SURFACING = new HashSet<>();

    private SynthDensity() {
    }

    public enum Mode { SOLID, PHASED, DENSE }

    // ------------------------------------------------------------------ the state

    public static Mode mode(EntityPlayer player) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return Mode.SOLID;
        }
        return look.getBoolean(PHASING) ? Mode.PHASED : look.getBoolean(DENSE) ? Mode.DENSE : Mode.SOLID;
    }

    /** Out of phase: someone living in a synthezoid, or a synthezoid of its own. Either side. */
    public static boolean phased(Entity entity) {
        if (entity instanceof EntitySynthezoid) {
            return ((EntitySynthezoid) entity).isPhasing();
        }
        return entity instanceof EntityPlayer && mode((EntityPlayer) entity) == Mode.PHASED;
    }

    /** Dense: someone living in a synthezoid. Either side. */
    public static boolean dense(Entity entity) {
        return entity instanceof EntityPlayer && mode((EntityPlayer) entity) == Mode.DENSE;
    }

    /** An ability's key: into the state, or out of it, back to solid. */
    public static void toggle(EntityPlayerMP player, Mode want) {
        if (!SynthPlayer.inSynth(player)) {
            return;
        }
        Mode now = mode(player);
        if (now == want) {
            set(player, Mode.SOLID);
            return;
        }
        if (player.getTags().contains(SynthEnergy.OFFLINE_TAG) || !SynthEnergy.afford(player, SynthEnergy.SHIFT)) {
            sound(player, SynthSfx.DEACTIVATE, 0.8F, 1.8F);
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Not enough power"), true);
            return;
        }
        SynthEnergy.drain(player, SynthEnergy.SHIFT);
        set(player, want);
    }

    /** Into a state (or back to solid), with all it takes and shows. */
    public static void set(EntityPlayerMP player, Mode want) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return;
        }
        Mode was = mode(player);
        if (was == Mode.PHASED && want != Mode.PHASED && buried(player)) {
            // Solid inside a wall would kill them: they stay out of phase until they are clear of it.
            SURFACING.add(player.getUniqueID());
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + "Can't become solid inside something"), true);
            sound(player, SynthSfx.DEACTIVATE, 0.6F, 2.0F);
            return;
        }
        SURFACING.remove(player.getUniqueID());
        if (was == want) {
            return;
        }
        if (want != Mode.SOLID) {
            SynthPlayer.reveal(player);
        }
        look.setBoolean(PHASING, want == Mode.PHASED);
        look.setBoolean(DENSE, want == Mode.DENSE);
        apply(player, want);
        Vec3d c = player.getPositionVector().add(0D, 1D, 0D);
        switch (want) {
            case PHASED:
                // Light running up through them as they go out of phase, a hollow chime.
                fx(player, MsgTribunalFx.SYNTH_PHASE, player.getPositionVector(), c.x, c.y + 1.0D, c.z, 14);
                sound(player, SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 1.2F, 1.4F);
                sound(player, SynthSfx.RESONATE, 1.5F, 0.6F);
                sound(player, SynthSfx.SELECT, 0.8F, 1.9F);
                break;
            case DENSE:
                // The air sinking in round them, and a groan of metal settling.
                fx(player, MsgTribunalFx.SYNTH_DENSITY, c, 2.2D, 0D, 0D, 20);
                sound(player, SoundEvents.BLOCK_ANVIL_PLACE, 0.7F, 0.5F);
                sound(player, SynthSfx.HEAVY_PLACE, 1.4F, 0.5F);
                sound(player, SynthSfx.ANCHOR, 0.9F, 0.6F);
                if (player.onGround) {
                    dust(player, 24, 0.5D, 0.12D);
                }
                break;
            default:
                if (was == Mode.PHASED) {
                    fx(player, MsgTribunalFx.SYNTH_SOLID, c, 0D, 0D, 0D, 14);
                    sound(player, SynthSfx.CHIME, 1.6F, 1.2F);
                    sound(player, SynthSfx.SELECT, 0.8F, 1.3F);
                } else {
                    // Lightening: the metal easing, a breath let out.
                    sound(player, SynthSfx.HEAVY_BREAK, 0.9F, 1.4F);
                    sound(player, SynthSfx.DEACTIVATE, 0.6F, 1.6F);
                }
                break;
        }
        Bodies.sync(player, Bodies.FX_NONE);
    }

    /** What each state does to them that a tag or attribute carries. */
    private static void apply(EntityPlayerMP player, Mode mode) {
        if (mode == Mode.PHASED) {
            player.addTag(PHASED_TAG);
        } else {
            player.removeTag(PHASED_TAG);
            player.noClip = player.isSpectator();
        }
        if (mode == Mode.DENSE) {
            player.addTag(DENSE_TAG);
        } else {
            player.removeTag(DENSE_TAG);
        }
        for (Weight w : WEIGHTS) {
            IAttributeInstance instance = player.getEntityAttribute(w.attribute);
            if (instance == null) {
                continue;
            }
            boolean has = instance.getModifier(w.id) != null;
            if (mode == Mode.DENSE && !has) {
                instance.applyModifier(new AttributeModifier(w.id, "Synthezoid density", w.amount, w.operation).setSaved(false));
            } else if (mode != Mode.DENSE && has) {
                instance.removeModifier(w.id);
            }
        }
    }

    /** Out of the body: neither state goes with them. */
    public static void reset(EntityPlayerMP player) {
        SURFACING.remove(player.getUniqueID());
        apply(player, Mode.SOLID);
    }

    // ------------------------------------------------------------------ every tick

    public static void tick(EntityPlayerMP player) {
        Mode mode = mode(player);
        // The look is what they are; the tags and attributes follow it (a death, a login, a body swapped).
        if (player.getTags().contains(PHASED_TAG) != (mode == Mode.PHASED) || player.getTags().contains(DENSE_TAG) != (mode == Mode.DENSE)) {
            apply(player, mode);
        }
        if (mode == Mode.SOLID) {
            return;
        }
        if (player.getTags().contains(SynthEnergy.OFFLINE_TAG)) {
            // No power to hold it with.
            set(player, Mode.SOLID);
            return;
        }
        if (mode == Mode.PHASED) {
            player.extinguish();
            if (SURFACING.contains(player.getUniqueID()) && !buried(player)) {
                set(player, Mode.SOLID);
            }
            return;
        }
        // Dense.
        if (player.isInWater() || player.isInLava()) {
            // It sinks like the stone it is.
            player.motionX *= 0.7D;
            player.motionZ *= 0.7D;
            player.motionY = Math.min(player.motionY, -0.18D);
            player.velocityChanged = true;
        }
        double moved = (player.posX - player.prevPosX) * (player.posX - player.prevPosX) + (player.posZ - player.prevPosZ) * (player.posZ - player.prevPosZ);
        if (player.onGround && moved > 4.0E-4D && player.ticksExisted % 8 == 0) {
            // Each step a weight coming down.
            dust(player, 6, 0.2D, 0.05D);
            sound(player, SynthSfx.HEAVY_STEP, 1.0F, 0.5F);
        }
    }

    /** Anything solid where they are: the blocks their body is in. */
    private static boolean buried(EntityPlayer player) {
        return player.world.collidesWithAnyBlock(player.getEntityBoundingBox().shrink(1.0E-3D));
    }

    /**
     * Out of phase, walls are nothing: {@code noClip} on, after vanilla has turned it off for the tick and before they
     * move, on both sides. The floor still holds them (it is walls they walk through) unless they crouch to sink.
     */
    @SubscribeEvent
    public static void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (!phased(player) || player.isSpectator()) {
            return;
        }
        player.noClip = true;
        player.fallDistance = 0F;
        if (player.isSneaking() || player.capabilities.isFlying || player.motionY > 0D) {
            return;
        }
        // The floor: a solid top just under their feet (or that they have just sunk into) holds them up.
        BlockPos under = new BlockPos(player.posX, player.posY - 0.05D, player.posZ);
        IBlockState state = player.world.getBlockState(under);
        AxisAlignedBB top = state.getCollisionBoundingBox(player.world, under);
        if (top != null && top != Block.NULL_AABB) {
            double floor = under.getY() + top.maxY;
            if (player.posY - floor < 0.05D && floor - player.posY < 0.6D) {
                player.motionY = 0D;
                player.setPosition(player.posX, floor, player.posZ);
                player.onGround = true;
            }
        }
    }

    // ------------------------------------------------------------------ the events

    /** What still reaches someone out of phase: magic, what nothing stops, and this mod's own. */
    private static boolean reaches(DamageSource source) {
        return source.canHarmInCreative() || source.isMagicDamage() || SynthArmor.ours(source.getTrueSource())
                || SynthArmor.ours(source.getImmediateSource());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (victim.world.isRemote || !(victim instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) victim;
        DamageSource source = event.getSource();
        if (phased(player)) {
            if (!reaches(source)) {
                event.setCanceled(true);
            }
            return;
        }
        if (dense(player) && !source.canHarmInCreative() && source != DamageSource.FALL && event.getAmount() < THRESHOLD) {
            // It doesn't so much as mark them.
            event.setCanceled(true);
            if (player.ticksExisted % 2 == 0 || source.getTrueSource() != null) {
                SynthArmor.ring(player, source);
                sound(player, SoundEvents.BLOCK_ANVIL_LAND, 0.4F, 0.7F);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntityLiving().world.isRemote) {
            return;
        }
        if (dense(event.getEntityLiving()) && !event.getSource().canHarmInCreative()) {
            event.setAmount(event.getAmount() * PAST_THRESHOLD);
        }
        // Dense, their blows throw what they strike (1.20's attack knockback).
        Entity striker = event.getSource().getTrueSource();
        if (striker instanceof EntityPlayerMP && event.getSource().getImmediateSource() == striker && dense(striker)) {
            event.getEntityLiving().knockBack(striker, 0.75F, MathHelper.sin(striker.rotationYaw * 0.017453292F),
                    -MathHelper.cos(striker.rotationYaw * 0.017453292F));
        }
    }

    /** Out of phase, their fists go through what they strike. */
    @SubscribeEvent
    public static void onStrike(AttackEntityEvent event) {
        if (phased(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    /** Out of phase, a shot goes on through them. */
    @SubscribeEvent
    public static void onShot(ProjectileImpactEvent event) {
        RayTraceResult hit = event.getRayTraceResult();
        if (hit != null && hit.entityHit instanceof EntityPlayer && phased(hit.entityHit)) {
            event.setCanceled(true);
        }
    }

    /** Out of phase a fall is nothing; dense, it is a slam into the ground that shakes everything round it. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        if (phased(player)) {
            event.setCanceled(true);
            return;
        }
        if (!dense(player)) {
            return;
        }
        float distance = event.getDistance();
        event.setCanceled(true);
        if (distance < 3.0F) {
            return;
        }
        float reach = Math.min(2.5F + distance * 0.18F, 7.0F), damage = Math.min(4.0F + distance * 0.9F, 24.0F);
        Vec3d at = player.getPositionVector();
        fx(player, MsgTribunalFx.SYNTH_SLAM, at, reach, 0D, 0D, 40);
        sound(player, SoundEvents.BLOCK_ANVIL_LAND, 1.6F, 0.5F);
        sound(player, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0F + reach * 0.15F, 1.3F);
        for (EntityLivingBase near : player.world.getEntitiesWithinAABB(EntityLivingBase.class, player.getEntityBoundingBox().grow(reach, 1.5D, reach),
                e -> e != player && e.isEntityAlive() && SynthPlayer.victim(player, e))) {
            double d = near.getDistance(player);
            if (d > reach) {
                continue;
            }
            float share = (float) (1.0D - d / reach * 0.6D);
            near.attackEntityFrom(DamageSource.causePlayerDamage(player), damage * share);
            Vec3d away = new Vec3d(near.posX - at.x, 0D, near.posZ - at.z);
            away = away.lengthSquared() < 1.0E-4D ? Vec3d.ZERO : away.normalize();
            near.addVelocity(away.x * 0.9D * share, 0.45D * share, away.z * 0.9D * share);
            near.velocityChanged = true;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void dust(EntityPlayerMP player, int count, double spread, double speed) {
        BlockPos below = new BlockPos(player.posX, player.posY - 0.2D, player.posZ);
        IBlockState under = player.world.getBlockState(below);
        if (under.getMaterial() != Material.AIR && player.world instanceof WorldServer) {
            ((WorldServer) player.world).spawnParticle(EnumParticleTypes.BLOCK_CRACK, player.posX, player.posY + 0.05D, player.posZ,
                    count, spread, 0.02D, spread, speed, Block.getStateId(under));
        }
    }

    private static void fx(EntityPlayerMP player, byte type, Vec3d at, double a, double b, double c, int time) {
        EternityNetwork.sendAround(new MsgTribunalFx(type, at.x, at.y, at.z, a, b, c, player.getEntityId(), time),
                player.dimension, at.x, at.y, at.z, 128D);
    }

    private static void sound(EntityPlayerMP player, SoundEvent sound, float volume, float pitch) {
        player.world.playSound(null, player.posX, player.posY + 1D, player.posZ, sound, SoundCategory.PLAYERS, volume, pitch);
    }
}
