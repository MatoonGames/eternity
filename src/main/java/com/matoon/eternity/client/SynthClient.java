package com.matoon.eternity.client;

import com.matoon.eternity.EternitySounds;
import com.matoon.eternity.client.render.FxRenderer;
import com.matoon.eternity.client.render.GlSnapshot;
import com.matoon.eternity.client.render.SynthFx;
import com.matoon.eternity.client.sound.EntityLoopSound;
import com.matoon.eternity.client.sound.SoundFx;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.network.MsgTribunalFx;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The synthezoids on the client: their effects as the server calls them ({@link MsgTribunalFx}'s SYNTH_*), each
 * synthezoid's own light every frame (the stone burning in its brow, the shimmer of it out of phase, the dark of it made
 * dense), the motes it sheds, and what its blows feel like when they land on you (the same jolt, flash and rush as
 * Warlock's: {@link WarlockClient#jolt}).
 */
@SideOnly(Side.CLIENT)
public final class SynthClient {

    public static final SynthClient INSTANCE = new SynthClient();

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<FxRenderer.Fx> effects = new ArrayList<>();
    private final Random rand = new Random();
    /** The beams sounding, by whoever fires them. */
    private final Map<Integer, Hum> hums = new HashMap<>();
    /** How far off a beam is heard, in blocks. */
    private static final float BEAM_RANGE = 40F;

    private SynthClient() {
    }

    // ------------------------------------------------------------------ what the server tells us

    public void effect(MsgTribunalFx m) {
        if (mc.world == null || mc.player == null) {
            return;
        }
        Vec3d at = new Vec3d(m.x, m.y, m.z);
        Vec3d to = new Vec3d(m.a, m.b, m.c);
        double dist = mc.player.getPositionVector().distanceTo(at);
        long seed = rand.nextLong();
        switch (m.type) {
            case MsgTribunalFx.SYNTH_CHARGE:
                effects.add(new SynthFx.Charge(at, m.a, (int) m.b, m.id, m.time, seed));
                break;
            case MsgTribunalFx.SYNTH_BEAM: {
                for (FxRenderer.Fx fx : effects) {
                    if (fx instanceof SynthFx.Beam && ((SynthFx.Beam) fx).owner == m.id) {
                        ((SynthFx.Beam) fx).replaced = true;
                    }
                }
                int tick = m.time & (MsgTribunalFx.UNSTABLE - 1);
                boolean unstable = (m.time & MsgTribunalFx.UNSTABLE) != 0;
                hum(m.id, unstable);
                effects.add(new SynthFx.Beam(at, to, m.id, tick, 3, unstable));
                splash(at, to, m.id, tick, unstable);
                if (tick == 1) {
                    WarlockClient.INSTANCE.jolt(1.4F * closeness(dist, 20D), 0F, false);
                }
                break;
            }
            case MsgTribunalFx.SYNTH_IMPACT: {
                int kind = m.time & 15;
                float weight = kind == 0 ? 0.6F : kind == 1 ? 1F : 1.3F;
                if (m.id == mc.player.getEntityId()) {
                    // Struck yourself, you feel it rather than see it.
                    WarlockClient.INSTANCE.jolt(3.5F * weight, 0.35F * weight, kind > 0);
                    break;
                }
                effects.add(new SynthFx.Impact(at, to, kind, SynthFx.palette(m.time >> 4), seed));
                WarlockClient.INSTANCE.jolt(1.8F * weight * closeness(dist, 24D), 0F, false);
                sparks(at, kind == 0 ? 8 : 20, m.time >> 4);
                break;
            }
            case MsgTribunalFx.SYNTH_PHASE:
                effects.add(new SynthFx.Phase(at, to, SynthFx.paletteOf(m.id), m.time, seed));
                break;
            case MsgTribunalFx.SYNTH_SOLID:
                effects.add(new SynthFx.Solid(at, SynthFx.paletteOf(m.id), m.time));
                break;
            case MsgTribunalFx.SYNTH_MARK:
                effects.add(new SynthFx.Mark(at, m.a, SynthFx.paletteOf(m.id), m.time));
                break;
            case MsgTribunalFx.SYNTH_SLAM:
                effects.add(new SynthFx.Slam(at, m.a, SynthFx.paletteOf(m.id), m.time, seed));
                WarlockClient.INSTANCE.jolt(4F * closeness(dist, 40D), 0.3F * closeness(dist, 12D), false);
                dust(at, m.a, 60);
                break;
            case MsgTribunalFx.SYNTH_BOLT:
                effects.add(new SynthFx.Bolt(at, to, m.id >> 4, SynthFx.palette(m.id & 15), m.time));
                break;
            case MsgTribunalFx.SYNTH_BURST:
                for (FxRenderer.Fx fx : effects) {
                    if (fx instanceof SynthFx.Bolt && ((SynthFx.Bolt) fx).id == m.id >> 4) {
                        ((SynthFx.Bolt) fx).burst = true;
                    }
                }
                effects.add(new SynthFx.Burst(at, m.a, SynthFx.palette(m.id & 15), m.time, seed));
                WarlockClient.INSTANCE.jolt(1.2F * closeness(dist, 14D), 0F, false);
                sparks(at, 14, m.id & 15);
                break;
            case MsgTribunalFx.SYNTH_BOOM:
                effects.add(new SynthFx.Boom(at, to, SynthFx.paletteOf(m.id), m.time, seed));
                WarlockClient.INSTANCE.jolt(1.2F * closeness(dist, 24D), 0F, false);
                break;
            case MsgTribunalFx.SYNTH_DENSITY:
                effects.add(new SynthFx.Density(at, m.a, SynthFx.paletteOf(m.id), m.time));
                break;
            case MsgTribunalFx.SYNTH_PROJECT:
                effects.add(new SynthFx.Project(at, m.id, m.a > 0.5D, m.time));
                break;
            case MsgTribunalFx.SYNTH_GRIP:
                effects.add(new SynthFx.Grip(m.id, (int) m.a, (int) m.b, m.time, seed));
                if ((int) m.a == mc.player.getEntityId() && m.id != mc.player.getEntityId()) {
                    // Held in it yourself, you feel it take hold.
                    WarlockClient.INSTANCE.jolt(2.5F, 0.2F, false);
                }
                break;
            case MsgTribunalFx.SYNTH_PORTAL:
                effects.add(new SynthFx.Portal(at, to, SynthFx.paletteOf(m.id), m.time, seed));
                break;
            case MsgTribunalFx.SYNTH_NOVA: {
                effects.add(new SynthFx.Nova(at, m.a, SynthFx.paletteOf(m.id), m.time, seed));
                WarlockClient.INSTANCE.jolt(6F * closeness(dist, 48D), 0.5F * closeness(dist, 14D), true);
                Entity source = mc.world.getEntityByID(m.id);
                sparks(at, 30, source instanceof EntitySynthezoid ? ((EntitySynthezoid) source).palette() : 0);
                dust(at.add(0D, -2D, 0D), m.a, 40);
                break;
            }
            default:
                break;
        }
    }

    /**
     * A beam's sound rides on whoever fires it, for as long as it pours out of them (the server sends the beam every
     * tick it burns): its onset, then a seamless loop under it, then its dying away once the beam stops coming. The
     * one firing hears it as their own, wherever they fly; everyone else hears it from them, out to {@link #BEAM_RANGE}.
     */
    private void hum(int owner, boolean unstable) {
        long now = mc.world.getTotalWorldTime();
        Hum hum = hums.get(owner);
        if (hum != null && !hum.loop.isStopped()) {
            hum.last = now;
            return;
        }
        Entity source = mc.world.getEntityByID(owner);
        if (source == null) {
            return;
        }
        boolean own = source == mc.player;
        float pitch = unstable ? 0.8F : 1.0F;
        SoundCategory category = source instanceof EntityPlayer ? SoundCategory.PLAYERS : SoundCategory.HOSTILE;
        // The Mind Stone's ray has its own voice.
        EnumInfinityStone stone = source instanceof EntityPlayer ? SynthPlayer.stone((EntityPlayer) source)
                : source instanceof EntitySynthezoid ? ((EntitySynthezoid) source).stone() : null;
        boolean mind = stone == EnumInfinityStone.MIND;
        EntityLoopSound loop = new EntityLoopSound(mind ? EternitySounds.SYNTH_BEAM_MIND_LOOP : EternitySounds.SYNTH_BEAM_LOOP, category, source,
                own ? 1F : BEAM_RANGE / 16F, 0.3F).pitch(pitch);
        if (own) {
            loop.own();
        }
        SoundFx.play(loop);
        once(mind ? EternitySounds.SYNTH_BEAM_MIND_START : EternitySounds.SYNTH_BEAM_START, category, source, own, pitch);
        hums.put(owner, new Hum(loop, now, own, pitch, category, mind));
    }

    /** A beam no longer coming: its loop fades as its dying away plays. */
    private void tickHums() {
        long now = mc.world.getTotalWorldTime();
        for (Iterator<Map.Entry<Integer, Hum>> it = hums.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Hum> entry = it.next();
            Hum hum = entry.getValue();
            if (now - hum.last <= 2 && !hum.loop.isStopped()) {
                continue;
            }
            hum.loop.fadeOut();
            Entity source = mc.world.getEntityByID(entry.getKey());
            if (source != null) {
                once(hum.mind ? EternitySounds.SYNTH_BEAM_MIND_END : EternitySounds.SYNTH_BEAM_END, hum.category, source, hum.own, hum.pitch);
            }
            it.remove();
        }
    }

    /**
     * A beam's onset or end, once. Heard as one's own: no falloff, at the ear. Otherwise from where the firer is
     * (1.12 has no entity-bound one-shot sound, so it stays where they were when it began; these are short).
     */
    private void once(SoundEvent sound, SoundCategory category, Entity source, boolean own, float pitch) {
        if (own) {
            SoundFx.play(new PositionedSoundRecord(sound.getSoundName(), category, 1F, pitch, false, 0, ISound.AttenuationType.NONE,
                    (float) source.posX, (float) (source.posY + source.getEyeHeight()), (float) source.posZ));
        } else {
            SoundFx.play(new PositionedSoundRecord(sound, category, BEAM_RANGE / 16F, pitch,
                    (float) source.posX, (float) (source.posY + source.height * 0.6D), (float) source.posZ));
        }
    }

    private static final class Hum {
        final EntityLoopSound loop;
        final boolean own;
        final float pitch;
        final SoundCategory category;
        final boolean mind;
        long last;

        Hum(EntityLoopSound loop, long last, boolean own, float pitch, SoundCategory category, boolean mind) {
            this.mind = mind;
            this.loop = loop;
            this.last = last;
            this.own = own;
            this.pitch = pitch;
            this.category = category;
        }
    }

    private static float closeness(double dist, double range) {
        return (float) MathHelper.clamp(1D - dist / range, 0D, 1D);
    }

    /** A coloured mote of light (1.12's redstone dust takes its colour as its "speed"; it cannot be flung). */
    private void mote(double x, double y, double z, float[] c) {
        // A red of exactly 0 is read as full red by the particle; keep it just above.
        mc.world.spawnParticle(EnumParticleTypes.REDSTONE, x, y, z, Math.max(0.001D, c[0]), c[1], c[2]);
    }

    /**
     * Where a beam lands, each tick it burns. On a wall: bits of the block itself and smoke thrown off the face, sparks
     * of its light, the surface left glowing where it passes, and a hiss. On a body: it sears (embers, smoke), and if
     * the body is yours you feel it every moment. Either way, rings of shock across whatever it struck.
     */
    private void splash(Vec3d from, Vec3d end, int owner, int tick, boolean unstable) {
        Vec3d dir = end.subtract(from);
        if (dir.lengthSquared() < 1.0E-6D) {
            return;
        }
        dir = dir.normalize();
        RayTraceResult wall = mc.world.rayTraceBlocks(end.subtract(dir.scale(0.3D)), end.add(dir.scale(0.6D)), false, true, false);
        boolean block = wall != null && wall.typeOfHit == RayTraceResult.Type.BLOCK;
        Vec3d normal = block ? new Vec3d(wall.sideHit.getDirectionVec()) : dir.scale(-1D);
        Vec3d at = block ? wall.hitVec : end;
        float[][] col = SynthFx.paletteOf(owner);
        Vec3d off = at.add(normal.scale(0.08D));
        int sparks = unstable ? 5 : 3;
        for (int i = 0; i < sparks; i++) {
            Vec3d v = normal.scale(0.1D + rand.nextDouble() * 0.25D).add(rand.nextGaussian() * 0.12D, rand.nextGaussian() * 0.1D + 0.06D, rand.nextGaussian() * 0.12D);
            if (i == 0) {
                mc.world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, off.x, off.y, off.z, v.x, v.y, v.z);
            } else {
                mote(off.x + v.x, off.y + v.y, off.z + v.z, col[1]);
            }
        }
        if (tick % 4 == 0) {
            effects.add(new SynthFx.Splash(at, normal, col, unstable, !block, rand.nextLong()));
        }
        if (block) {
            IBlockState state = mc.world.getBlockState(wall.getBlockPos());
            if (state.getMaterial() != Material.AIR && tick % 2 == 0) {
                for (int i = 0; i < (unstable ? 3 : 2); i++) {
                    Vec3d v = normal.scale(0.12D + rand.nextDouble() * 0.2D).add(rand.nextGaussian() * 0.1D, 0.12D + rand.nextDouble() * 0.15D, rand.nextGaussian() * 0.1D);
                    mc.world.spawnParticle(EnumParticleTypes.BLOCK_CRACK, off.x, off.y, off.z, v.x, v.y, v.z, Block.getStateId(state));
                }
            }
            if (tick % 3 == 0) {
                mc.world.spawnParticle(tick % 6 == 0 ? EnumParticleTypes.SMOKE_LARGE : EnumParticleTypes.SMOKE_NORMAL, off.x, off.y, off.z,
                        normal.x * 0.03D, normal.y * 0.03D + 0.04D, normal.z * 0.03D);
            }
            if (tick % 2 == 0) {
                effects.add(new SynthFx.Ember(at, normal, col, 60 + rand.nextInt(40), rand.nextLong()));
            }
            if (tick % 5 == 0) {
                mc.world.playSound(at.x, at.y, at.z, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.HOSTILE,
                        0.3F, 1.5F + rand.nextFloat() * 0.5F, false);
            }
        } else {
            if (tick % 3 == 0) {
                mc.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, off.x, off.y, off.z, normal.x * 0.04D, 0.05D, normal.z * 0.04D);
            }
            if (tick % 5 == 0) {
                mc.world.spawnParticle(EnumParticleTypes.LAVA, off.x, off.y, off.z, 0D, 0D, 0D);
                mc.world.playSound(at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_BURN, SoundCategory.HOSTILE,
                        0.35F, 1.3F + rand.nextFloat() * 0.4F, false);
            }
            if (owner != mc.player.getEntityId() && mc.player.getEntityBoundingBox().grow(0.6D).contains(end)) {
                // It is you it burns: you feel every moment of it.
                WarlockClient.INSTANCE.jolt(unstable ? 1.4F : 0.9F, tick % 4 == 0 ? 0.12F : 0F, false);
            }
        }
    }

    /** Sparks of the light, flung out of a point. */
    private void sparks(Vec3d at, int count, int palette) {
        float[] c = SynthFx.palette(palette)[1];
        for (int i = 0; i < count; i++) {
            double vx = rand.nextGaussian() * 0.25D, vy = rand.nextGaussian() * 0.25D + 0.05D, vz = rand.nextGaussian() * 0.25D;
            if (i % 3 == 0) {
                mc.world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, at.x, at.y, at.z, vx, vy, vz);
            } else {
                // Dust can't be flung in 1.12: scatter it where the throw would have carried it.
                mote(at.x + vx * 3D, at.y + vy * 3D, at.z + vz * 3D, c);
            }
        }
    }

    /** Ground thrown up in a ring round a point: whatever it is made of, and clouds of dust. */
    private void dust(Vec3d at, double reach, int count) {
        for (int i = 0; i < count; i++) {
            double a = rand.nextDouble() * Math.PI * 2D;
            double r = rand.nextDouble() * reach;
            double x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r;
            BlockPos ground = new BlockPos(x, at.y - 0.5D, z);
            IBlockState state = mc.world.getBlockState(ground);
            if (state.getMaterial() == Material.AIR) {
                state = mc.world.getBlockState(ground.down());
            }
            double out = 0.15D + rand.nextDouble() * 0.35D;
            if (state.getMaterial() != Material.AIR) {
                mc.world.spawnParticle(EnumParticleTypes.BLOCK_CRACK, x, at.y + 0.2D, z, Math.cos(a) * out, 0.3D + rand.nextDouble() * 0.5D,
                        Math.sin(a) * out, Block.getStateId(state));
            }
            if (i % 3 == 0) {
                mc.world.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, x, at.y + 0.3D, z, Math.cos(a) * out * 0.5D, 0.05D, Math.sin(a) * out * 0.5D);
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.world == null || mc.player == null || mc.isGamePaused()) {
            return;
        }
        FxRenderer.tickAll(effects);
        tickHums();
        for (Entity entity : mc.world.loadedEntityList) {
            if (entity instanceof EntitySynthezoid && entity.getDistanceSq(mc.player) < 64D * 64D) {
                shed((EntitySynthezoid) entity);
            }
        }
    }

    /** What streams off it: the stone's light from its brow as it burns, pale motes out of phase, grit made dense. */
    private void shed(EntitySynthezoid s) {
        float[][] col = SynthFx.palette(s.palette());
        if (s.stone() != null && !s.isProjecting() && rand.nextFloat() < 0.15F + s.power * 0.4F) {
            Vec3d b = s.browDrawn != null ? s.browDrawn : s.brow();
            mote(b.x + rand.nextGaussian() * 0.08D - s.velX * 0.2D, b.y + rand.nextGaussian() * 0.08D, b.z + rand.nextGaussian() * 0.08D - s.velZ * 0.2D, col[1]);
        }
        if (s.isPhasing() && rand.nextInt(2) == 0) {
            mc.world.spawnParticle(EnumParticleTypes.END_ROD, s.posX + s.width * (rand.nextDouble() * 2D - 1D) * 0.7D,
                    s.posY + s.height * rand.nextDouble(), s.posZ + s.width * (rand.nextDouble() * 2D - 1D) * 0.7D,
                    -s.velX * 0.1D, 0.005D, -s.velZ * 0.1D);
        }
        if (s.isDense() && rand.nextInt(2) == 0) {
            mc.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, s.posX + s.width * (rand.nextDouble() * 2D - 1D) * 0.5D,
                    s.posY + rand.nextDouble() * 1.8D, s.posZ + s.width * (rand.nextDouble() * 2D - 1D) * 0.5D, 0D, -0.06D, 0D);
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            effects.clear();
            hums.values().forEach(hum -> hum.loop.fadeOut());
            hums.clear();
        });
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Entity view = mc.getRenderViewEntity();
        if (mc.world == null || view == null) {
            return;
        }
        float pt = event.getPartialTicks();
        List<FxRenderer.Fx> frame = new ArrayList<>(effects);
        for (Entity entity : mc.world.loadedEntityList) {
            if (entity instanceof EntitySynthezoid && entity.getDistanceSq(view) < 96D * 96D && !entity.isInvisible()) {
                frame.add(new SynthFx.Aura((EntitySynthezoid) entity));
            }
        }
        if (frame.isEmpty()) {
            return;
        }
        Vec3d camera = new Vec3d(view.lastTickPosX + (view.posX - view.lastTickPosX) * pt,
                view.lastTickPosY + (view.posY - view.lastTickPosY) * pt,
                view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt);
        // Drawn after the world, before the hand and the HUD: put back exactly what was switched.
        GlSnapshot before = GlSnapshot.take();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        FxRenderer.renderAll(frame, camera, pt);
        before.restore();
    }
}
