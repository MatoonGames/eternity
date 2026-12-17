package com.matoon.eternity.entity;

import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;

import javax.annotation.Nullable;

/**
 * Damage Eternity deals. None of it can be blocked, armoured against or enchanted
 * away, and creative mode is no protection.
 */
public final class EternityDamage {

    private EternityDamage() {
    }

    public static DamageSource unmake(@Nullable Entity eternity) {
        return absolute("eternity.unmade", eternity);
    }

    public static DamageSource gaze(@Nullable Entity eternity) {
        return absolute("eternity.gaze", eternity);
    }

    public static DamageSource lance(@Nullable Entity eternity) {
        return absolute("eternity.lance", eternity);
    }

    public static DamageSource collapse(@Nullable Entity eternity) {
        return absolute("eternity.collapse", eternity);
    }

    public static DamageSource starfall(@Nullable Entity eternity) {
        return absolute("eternity.starfall", eternity);
    }

    public static DamageSource shatter(@Nullable Entity eternity) {
        return absolute("eternity.shatter", eternity);
    }

    /**
     * His power in mortal hands, through the Astral Regulator. It ignores armour like
     * his own, but unlike his own it does not reach into creative mode.
     */
    public static DamageSource wielded(String type, Entity wielder) {
        return new EntityDamageSource("eternity." + type, wielder).setDamageBypassesArmor().setMagicDamage();
    }

    /**
     * The Cosmic Comet's heat. Armour, resistance, enchantments and fire resistance
     * are all useless against it. Only absorption stands between it and you.
     */
    public static DamageSource cometHeat() {
        return new DamageSource("eternity.comet").setDamageBypassesArmor().setDamageIsAbsolute().setMagicDamage();
    }

    /** The comet bursting apart. */
    public static DamageSource cometBlast() {
        return new DamageSource("eternity.comet_blast").setDamageBypassesArmor().setExplosion();
    }

    /** The Living Tribunal's judgement, delivered by hand. Armour means nothing to him, and neither does creative mode. */
    public static DamageSource tribunal(Entity tribunal) {
        return new EntityDamageSource("eternity.tribunal", tribunal).setDamageBypassesArmor().setDamageIsAbsolute().setMagicDamage()
                .setDamageAllowedInCreativeMode();
    }

    /**
     * The In-Betweener, inside his bubble, where he is everything. Nothing reaches him
     * there, and nothing stops him: not armour, not creative mode, not a totem.
     */
    public static DamageSource inBetweener(@Nullable Entity inBetweener) {
        return absolute("eternity.inbetweener", inBetweener);
    }

    /**
     * Master Order and Lord Chaos. Armour is a little order and a little chaos, and both are
     * theirs; it means nothing to them, and so does creative mode.
     */
    public static DamageSource orderAndChaos(Entity master) {
        return new EntityDamageSource("eternity.order_and_chaos", master).setDamageBypassesArmor().setDamageIsAbsolute().setMagicDamage()
                .setDamageAllowedInCreativeMode();
    }

    /**
     * Adam Warlock's fists and quantum energy. Armour is no match for him, but he is no
     * cosmic being, and creative mode is beyond him.
     */
    public static DamageSource warlock(Entity warlock) {
        return new EntityDamageSource("eternity.warlock", warlock).setDamageBypassesArmor();
    }

    /**
     * The Champion of the Universe's fists. Armour folds under them like foil, but he is a
     * fighter, not a god, and creative mode is beyond him.
     */
    public static DamageSource champion(Entity champion) {
        return new EntityDamageSource("eternity.champion", champion).setDamageBypassesArmor();
    }

    /** A synthezoid body run out of power. Nothing softens it. */
    public static DamageSource synthPower(@Nullable Entity victim) {
        return new DamageSource("eternity.synth_power").setDamageBypassesArmor().setDamageIsAbsolute();
    }

    /**
     * A synthezoid's blows and blasts: a mob's attack, so armour still counts and its fights read as theirs in the
     * death messages ("was slain by Vision").
     */
    public static DamageSource synthBlow(Entity synth) {
        return new EntityDamageSource("mob", synth);
    }

    /** The hands in the abyss beneath the Nexus. Nothing they take comes back. */
    public static DamageSource abyss() {
        return absolute("eternity.abyss", null);
    }

    private static DamageSource absolute(String type, @Nullable Entity eternity) {
        DamageSource source = eternity != null ? new EntityDamageSource(type, eternity) : new DamageSource(type);
        return source.setDamageBypassesArmor().setDamageIsAbsolute().setMagicDamage().setDamageAllowedInCreativeMode();
    }
}
