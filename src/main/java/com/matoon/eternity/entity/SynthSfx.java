package com.matoon.eternity.entity;

import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundEvent;

/**
 * The 1.20 synthezoid machines and powers lean on sounds 1.12 doesn't have (the beacon's, the conduit's, amethyst,
 * netherite, sculk). These are the nearest 1.12 has, in one place, named for what they stand in for.
 */
public final class SynthSfx {

    /** A beacon powering on. */
    public static final SoundEvent ACTIVATE = SoundEvents.BLOCK_END_PORTAL_FRAME_FILL;
    /** A beacon powering off. */
    public static final SoundEvent DEACTIVATE = SoundEvents.ENTITY_SHULKER_CLOSE;
    /** A beacon's power chosen: a bright blip. */
    public static final SoundEvent SELECT = SoundEvents.BLOCK_NOTE_CHIME;
    /** A beacon's hum. */
    public static final SoundEvent AMBIENT = SoundEvents.BLOCK_PORTAL_AMBIENT;
    /** A conduit waking. */
    public static final SoundEvent CONDUIT = SoundEvents.ENTITY_ILLAGER_PREPARE_MIRROR;
    /** Amethyst: a clear chime, and a deep resonance. */
    public static final SoundEvent CHIME = SoundEvents.BLOCK_NOTE_BELL, RESONATE = SoundEvents.BLOCK_NOTE_CHIME;
    /** Netherite: armour going on, a block set down, a step. */
    public static final SoundEvent HEAVY_EQUIP = SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, HEAVY_PLACE = SoundEvents.BLOCK_ANVIL_PLACE,
            HEAVY_BREAK = SoundEvents.BLOCK_METAL_BREAK, HEAVY_STEP = SoundEvents.BLOCK_METAL_STEP;
    /** Sculk spreading: something wet and alive laid down. */
    public static final SoundEvent SPREAD = SoundEvents.ENTITY_SLIME_SQUISH;
    /** A respawn anchor charging or spent. */
    public static final SoundEvent ANCHOR = SoundEvents.BLOCK_END_PORTAL_FRAME_FILL;

    private SynthSfx() {
    }
}
