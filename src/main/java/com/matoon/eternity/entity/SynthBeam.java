package com.matoon.eternity.entity;

import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Where a synthezoid's beam goes, whoever fires it: a synthezoid ({@link EntitySynthezoid}), or someone living in one.
 * It stops at the first wall, or the first body in its way. The Power Stone's is unstable: it wanders off its aim, and
 * its lightning leaps to whatever is near it.
 */
public final class SynthBeam {

    public static final double RANGE = 32.0D;

    private SynthBeam() {
    }

    /** Where it stops, and whom it burns there (null if a wall stopped it, or nothing). */
    public static final class Hit {
        private final Vec3d end;
        @Nullable
        private final EntityLivingBase struck;

        public Hit(Vec3d end, @Nullable EntityLivingBase struck) {
            this.end = end;
            this.struck = struck;
        }

        public Vec3d end() {
            return end;
        }

        @Nullable
        public EntityLivingBase struck() {
            return struck;
        }
    }

    public static Hit trace(World world, Entity shooter, Vec3d from, Vec3d dir, Predicate<EntityLivingBase> targets) {
        Vec3d far = from.add(dir.scale(RANGE));
        RayTraceResult wall = world.rayTraceBlocks(from, far, false, true, false);
        Vec3d end = wall != null && wall.typeOfHit == RayTraceResult.Type.BLOCK ? wall.hitVec : far;
        EntityLivingBase struck = null;
        double nearest = Double.MAX_VALUE;
        for (EntityLivingBase victim : world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(from.x, from.y, from.z, end.x, end.y, end.z).grow(2.0D),
                e -> e != shooter && e.isEntityAlive() && !SynthDensity.phased(e) && targets.test(e))) {
            Vec3d body = centre(victim);
            double reach = Math.max(1.0D, victim.width * 0.7D);
            Vec3d on = closest(from, end, body);
            if (on.distanceTo(body) < reach && on.distanceTo(from) < nearest) {
                nearest = on.distanceTo(from);
                struck = victim;
            }
        }
        if (struck != null) {
            end = from.add(dir.scale(Math.max(0.5D, nearest)));
        }
        return new Hit(end, struck);
    }

    /**
     * How hard it burns, against a bare brow's: any stone set in it puts two and a half times as much behind it; the
     * Power Stone, four times.
     */
    public static float strength(@Nullable EnumInfinityStone stone) {
        return stone == null ? 1.0F : stone == EnumInfinityStone.POWER ? 4.0F : 2.5F;
    }

    /** The same, the Solar Gem burning as a stone does (it has no Power Stone's fury). */
    public static float strength(@Nullable EnumInfinityStone stone, boolean solar) {
        return stone == null && solar ? 2.5F : strength(stone);
    }

    /** The Power Stone's beam, never quite where it is aimed: a direction knocked a little off, anew every tick. */
    public static Vec3d wander(Vec3d dir, Random random, float tick) {
        double drift = 0.035D + 0.025D * Math.sin(tick * 0.7D);
        return dir.add((random.nextDouble() - 0.5D) * drift * 2D, (random.nextDouble() - 0.5D) * drift * 2D,
                (random.nextDouble() - 0.5D) * drift * 2D).normalize();
    }

    /** Where it burns into a wall: whatever there will burn, catches. */
    public static void scorch(World world, Entity shooter, Vec3d from, Vec3d end) {
        Vec3d dir = end.subtract(from);
        if (dir.lengthSquared() < 1.0E-6D) {
            return;
        }
        dir = dir.normalize();
        RayTraceResult wall = world.rayTraceBlocks(end.subtract(dir.scale(0.3D)), end.add(dir.scale(0.6D)), false, true, false);
        if (wall == null || wall.typeOfHit != RayTraceResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = wall.getBlockPos(), out = pos.offset(wall.sideHit);
        if (world.isAirBlock(out) && world.getBlockState(pos).getBlock().isFlammable(world, pos, wall.sideHit)) {
            world.setBlockState(out, Blocks.FIRE.getDefaultState());
        }
    }

    /** Living things within reach of the line from a to b: what the Power Stone's lightning leaps to. */
    public static List<EntityLivingBase> near(World world, Entity shooter, Vec3d a, Vec3d b, double reach, Predicate<EntityLivingBase> targets) {
        return world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(a.x, a.y, a.z, b.x, b.y, b.z).grow(reach),
                e -> e != shooter && e.isEntityAlive() && targets.test(e) && closest(a, b, centre(e)).distanceTo(centre(e)) < reach);
    }

    static Vec3d centre(Entity e) {
        AxisAlignedBB box = e.getEntityBoundingBox();
        return new Vec3d((box.minX + box.maxX) * 0.5D, (box.minY + box.maxY) * 0.5D, (box.minZ + box.maxZ) * 0.5D);
    }

    static Vec3d closest(Vec3d a, Vec3d b, Vec3d p) {
        Vec3d ab = b.subtract(a);
        double len = ab.lengthSquared();
        if (len < 1.0E-8) {
            return a;
        }
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / len, 0D, 1D);
        return a.add(ab.scale(t));
    }
}
