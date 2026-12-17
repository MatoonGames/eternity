package com.matoon.eternity.entity;

import com.matoon.eternity.Eternity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * A synthezoid's vibranium, whether a synthezoid's own or someone's living in one: the common run of weapons does
 * nothing to it. A vanilla blade, axe or bow (or a bare fist) rings off it and is turned back, sparks flying; another
 * mod's ordinary weapon gets a little way in. Uru goes through it (Mjolnir, Stormbreaker, Jarnbjorn, anything forged of
 * it), as do vibranium, the Infinity Gauntlet, anything of this mod's (and anything in the ore dictionary as uru), and
 * every creature of this mod. Only blows and shots: fire, falls, blasts and magic go to its armour as they would.
 * <p>
 * Subscribed by annotation; 1.20's {@code #eternity:pierces_synthezoids} tag is the hard-coded word list below.
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class SynthArmor {

    /** What another mod's common weapon still does to it. */
    private static final float MODDED_SHARE = 0.3F;
    /** What a vanilla creature's own claws and teeth still do to it. */
    private static final float CLAWS_SHARE = 0.2F;
    private static final String[] URU = {"uru", "mjolnir", "stormbreaker", "jarnbjorn", "vibranium", "gauntlet", "infinity"};

    private SynthArmor() {
    }

    /** What becomes of a blow: it goes in whole, a share of it, or not at all. */
    private enum Verdict { PIERCES, BLUNTED, CLAWS, BOUNCES }

    /** Whether this is vibranium: a synthezoid, or someone living in one. */
    public static boolean vibranium(EntityLivingBase entity) {
        if (entity instanceof EntitySynthezoid) {
            return true;
        }
        return entity instanceof EntityPlayerMP && SynthPlayer.inSynth((EntityPlayerMP) entity);
    }

    private static Verdict judge(DamageSource source) {
        if (source.canHarmInCreative() || source.isExplosion()) {
            return Verdict.PIERCES;
        }
        boolean shot = source.isProjectile();
        boolean blow = "player".equals(source.getDamageType()) || "mob".equals(source.getDamageType());
        if (!shot && !blow) {
            return Verdict.PIERCES;
        }
        Entity by = source.getTrueSource(), direct = source.getImmediateSource();
        if (ours(by) || ours(direct)) {
            return Verdict.PIERCES;
        }
        if (shot) {
            // What was thrown or shot: a thrown hammer of Uru goes in; an arrow rings off.
            ResourceLocation kind = direct == null ? null : EntityList.getKey(direct);
            if (uru(kind)) {
                return Verdict.PIERCES;
            }
            return kind == null || "minecraft".equals(kind.getNamespace()) ? Verdict.BOUNCES : Verdict.BLUNTED;
        }
        ItemStack weapon = by instanceof EntityLivingBase ? ((EntityLivingBase) by).getHeldItemMainhand() : ItemStack.EMPTY;
        if (pierces(weapon)) {
            return Verdict.PIERCES;
        }
        if (weapon.isEmpty()) {
            return by instanceof EntityPlayer ? Verdict.BOUNCES : Verdict.CLAWS;
        }
        ResourceLocation item = weapon.getItem().getRegistryName();
        return item == null || "minecraft".equals(item.getNamespace()) ? Verdict.BOUNCES : Verdict.BLUNTED;
    }

    /** A creature of this mod (not a player). */
    static boolean ours(@Nullable Entity entity) {
        if (entity == null || entity instanceof EntityPlayer) {
            return false;
        }
        ResourceLocation key = EntityList.getKey(entity);
        return key != null && Eternity.MODID.equals(key.getNamespace());
    }

    private static boolean pierces(ItemStack weapon) {
        if (weapon.isEmpty()) {
            return false;
        }
        ResourceLocation key = weapon.getItem().getRegistryName();
        if (key != null && (Eternity.MODID.equals(key.getNamespace()) || uru(key))) {
            return true;
        }
        for (int id : OreDictionary.getOreIDs(weapon)) {
            String name = OreDictionary.getOreName(id).toLowerCase(Locale.ROOT);
            if (name.contains("uru") || name.contains("vibranium")) {
                return true;
            }
        }
        return false;
    }

    private static boolean uru(@Nullable ResourceLocation key) {
        if (key == null) {
            return false;
        }
        String path = key.getPath().toLowerCase(Locale.ROOT);
        for (String word : URU) {
            if (path.contains(word)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ the events

    /** A synthezoid doesn't eat: food is turned away (its hunger is kept full by {@code SynthPlayer.tick}). */
    @SubscribeEvent
    public static void onEat(LivingEntityUseItemEvent.Start event) {
        if (event.getEntityLiving() instanceof EntityPlayer && vibranium(event.getEntityLiving()) && event.getItem().getItem() instanceof ItemFood) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(LivingAttackEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (victim.world.isRemote || !vibranium(victim) || judge(event.getSource()) != Verdict.BOUNCES) {
            return;
        }
        event.setCanceled(true);
        ring(victim, event.getSource());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (victim.world.isRemote || !vibranium(victim)) {
            return;
        }
        Verdict verdict = judge(event.getSource());
        if (verdict == Verdict.BLUNTED || verdict == Verdict.CLAWS) {
            event.setAmount(event.getAmount() * (verdict == Verdict.BLUNTED ? MODDED_SHARE : CLAWS_SHARE));
            if (victim.ticksExisted % 3 == 0) {
                ring(victim, event.getSource());
            }
        }
    }

    /** The blow ringing off: a clang, sparks where it struck, the striker thrown back, their blade nicked. */
    static void ring(EntityLivingBase victim, DamageSource source) {
        if (!(victim.world instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) victim.world;
        Entity by = source.getTrueSource(), direct = source.getImmediateSource();
        Entity from = direct != null ? direct : by;
        Vec3d c = SynthBeam.centre(victim);
        Vec3d at = from == null ? c : c.add(new Vec3d(from.posX, from.posY + from.height * 0.6D, from.posZ).subtract(c).normalize().scale(victim.width * 0.6D));
        world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, at.x, at.y, at.z, 12, 0.08D, 0.08D, 0.08D, 0.2D);
        world.spawnParticle(EnumParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.05D, 0.05D, 0.05D, 0.4D);
        float pitch = 1.3F + victim.getRNG().nextFloat() * 0.4F;
        world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.35F, pitch + 0.3F);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.HOSTILE, 0.9F, pitch - 0.5F);
        if (by instanceof EntityLivingBase && direct == by && by.getDistanceSq(victim) < 36D) {
            EntityLivingBase striker = (EntityLivingBase) by;
            striker.knockBack(victim, 0.45F, victim.posX - striker.posX, victim.posZ - striker.posZ);
            striker.velocityChanged = true;
            ItemStack weapon = striker.getHeldItemMainhand();
            if (weapon.isItemStackDamageable()) {
                weapon.damageItem(2, striker);
            }
        }
    }
}
