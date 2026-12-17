package com.matoon.eternity.client.render;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.soul.client.ClientSouls;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.Random;

import static com.matoon.eternity.client.render.WarlockFx.basis;
import static com.matoon.eternity.client.render.WarlockFx.flat;
import static com.matoon.eternity.client.render.WarlockFx.glow;
import static com.matoon.eternity.client.render.WarlockFx.nearBeam;
import static com.matoon.eternity.client.render.WarlockFx.ring;
import static com.matoon.eternity.client.render.WarlockFx.star;
import static com.matoon.eternity.client.render.WarlockFx.strip;
import static com.matoon.eternity.client.render.WarlockFx.WHITE;

/**
 * The synthezoids' effects: what their density, their phasing and the stones in their brows do to the air. Drawn as
 * Adam Warlock's are ({@link WarlockFx}'s soft primitives, additively, camera-relative), each in a palette of three:
 * a white-hot core, the main light, and the deep colour at its edges. Vision's own is the gold of his yoke over his
 * crimson, White Vision's a cold pearl, Ultron's a furnace red; a stone in the brow brings its own.
 */
@SideOnly(Side.CLIENT)
public final class SynthFx {

    /** Core, main, deep: by palette index (a body's own, then the six stones in Lucraft's order, then the Solar Gem). */
    public static final float[][][] PALETTES = {
            {{1F, 0.97F, 0.86F}, {1F, 0.8F, 0.3F}, {0.9F, 0.15F, 0.35F}},
            {{1F, 1F, 1F}, {0.8F, 0.9F, 1F}, {0.55F, 0.55F, 0.9F}},
            {{1F, 0.75F, 0.6F}, {1F, 0.22F, 0.08F}, {0.55F, 0.02F, 0.02F}},
            {{0.85F, 0.95F, 1F}, {0.25F, 0.66F, 1F}, {0.1F, 0.2F, 0.85F}},
            {{1F, 0.95F, 0.8F}, {1F, 0.55F, 0.1F}, {0.85F, 0.25F, 0.02F}},
            {{1F, 0.85F, 0.85F}, {0.95F, 0.15F, 0.18F}, {0.5F, 0.02F, 0.08F}},
            {{0.85F, 1F, 0.9F}, {0.2F, 0.95F, 0.45F}, {0.02F, 0.5F, 0.25F}},
            {{1F, 0.85F, 1F}, {0.75F, 0.25F, 1F}, {0.4F, 0.04F, 0.8F}},
            {{1F, 0.98F, 0.85F}, {1F, 0.85F, 0.15F}, {0.95F, 0.55F, 0.05F}},
            {{1F, 1F, 0.88F}, {1F, 0.72F, 0.16F}, {0.88F, 0.4F, 0.03F}}};

    private static final Vec3d UP = new Vec3d(0D, 1D, 0D);

    private SynthFx() {
    }

    public static float[][] palette(int index) {
        return PALETTES[MathHelper.clamp(index, 0, PALETTES.length - 1)];
    }

    /** An entity by id in the client world, or null. */
    @Nullable
    static Entity entity(int id) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.world == null ? null : mc.world.getEntityByID(id);
    }

    /** The body a player living in a synthezoid is drawn as, or null. */
    @Nullable
    static EntitySynthezoid body(EntityPlayer player) {
        EntityLivingBase body = ClientSouls.disguise(player);
        return body instanceof EntitySynthezoid ? (EntitySynthezoid) body : null;
    }

    /** A synthezoid's palette by its id, or Vision's if it isn't here. */
    public static float[][] paletteOf(int entityId) {
        Entity e = entity(entityId);
        if (e instanceof EntityPlayer) {
            EntitySynthezoid body = body((EntityPlayer) e);
            if (body != null) {
                // Someone living in a synthezoid: its light, which is the light of the stone they wear on their head.
                body.wornStone = SynthPlayer.stoneStack((EntityPlayer) e);
                return palette(body.palette());
            }
        }
        return palette(e instanceof EntitySynthezoid ? ((EntitySynthezoid) e).palette() : 0);
    }

    /** Where an entity's feet are, as of this frame. */
    static Vec3d feet(Entity e, float partialTicks) {
        return new Vec3d(e.prevPosX + (e.posX - e.prevPosX) * partialTicks, e.prevPosY + (e.posY - e.prevPosY) * partialTicks,
                e.prevPosZ + (e.posZ - e.prevPosZ) * partialTicks);
    }

    /** The way an entity's view points up (its look turned 90 degrees up), as of this frame. */
    static Vec3d up(Entity e, float partialTicks) {
        float pitch = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * partialTicks;
        float yaw = e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * partialTicks;
        return Vec3d.fromPitchYaw(pitch - 90F, yaw);
    }

    /**
     * The brow of someone living in a synthezoid, where its beam leaves them, as of this frame (the server's is a tick
     * old, and the beam would trail behind them). Seen from outside it is the stone in the body they are drawn as,
     * where it was just drawn: however their flight has laid them out or rolled them, the beam leaves the stone.
     * Seen through their own eyes it is just above the top of the screen, so it comes down from their brow to where
     * they look, not out of their chest, and not a light filling the screen.
     */
    static Vec3d brow(EntityPlayer player, float partialTicks) {
        Vec3d eye = player.getPositionEyes(partialTicks), look = player.getLook(partialTicks);
        if (firstPerson(player)) {
            return eye.add(look.scale(0.3D)).add(up(player, partialTicks).scale(0.3D));
        }
        EntitySynthezoid body = body(player);
        if (body != null && body.browDrawn != null && body.browDrawnAt == body.ticksExisted + partialTicks) {
            return body.browDrawn;
        }
        return eye.add(look.scale(0.3D)).add(0D, 0.1D, 0D);
    }

    /**
     * Where the beam of someone living in a synthezoid ends, {@code length} out from the server's brow (a tick old):
     * along where they look now, from the same brow as of now, wherever on screen or on their body it starts.
     */
    static Vec3d aimed(EntityPlayer player, float partialTicks, double length) {
        Vec3d look = player.getLook(partialTicks);
        return player.getPositionEyes(partialTicks).add(look.scale(0.3D + length)).add(0D, 0.1D, 0D);
    }

    /** Whether we see through this one's eyes. */
    static boolean firstPerson(Entity entity) {
        Minecraft mc = Minecraft.getMinecraft();
        return entity == mc.getRenderViewEntity() && mc.gameSettings.thirdPersonView == 0;
    }

    /** Where on a synthezoid light gathers: its brow, its chest, between its palms. */
    static Vec3d anchor(EntitySynthezoid s, int where, float partialTicks) {
        if (where == 0 && s.browDrawn != null && s.browDrawnAt == s.ticksExisted + partialTicks) {
            // Drawn this frame: exactly where the stone is, however it leans.
            return s.browDrawn;
        }
        Vec3d base = feet(s, partialTicks);
        Vec3d off = (where == 0 ? s.brow() : where == 2 ? s.hands() : s.chest()).subtract(s.getPositionVector());
        return base.add(off);
    }

    // ------------------------------------------------------------------ gathering

    /** Light drawn in: streaks converging on the brow (or the chest, or the palms), and the light there growing. */
    public static class Charge extends FxRenderer.Fx {
        final Vec3d fallback;
        final double radius;
        final int entityId, where;
        final long seed;

        public Charge(Vec3d at, double radius, int where, int entityId, int ticks, long seed) {
            super(ticks);
            this.fallback = at;
            this.radius = radius;
            this.where = where;
            this.entityId = entityId;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            Vec3d centre = fallback;
            Entity e = entity(entityId);
            float[][] col = paletteOf(entityId);
            double radius = this.radius;
            float size = 1F;
            if (e instanceof EntitySynthezoid) {
                centre = anchor((EntitySynthezoid) e, where, partialTicks);
            } else if (e instanceof EntityPlayer) {
                centre = brow((EntityPlayer) e, partialTicks);
                if (firstPerson(e)) {
                    radius *= 0.45D;
                    size = 0.35F;
                }
            }
            Vec3d c = centre.subtract(camera);
            float time = age + partialTicks;
            Random rand = new Random(seed);
            for (int i = 0; i < 20; i++) {
                Vec3d d = new Vec3d(rand.nextGaussian(), rand.nextGaussian() * 0.7D, rand.nextGaussian()).normalize();
                float phase = (time * 0.08F + rand.nextFloat()) % 1F;
                double r0 = radius * (1D - phase);
                double r1 = Math.max(0D, r0 - radius * 0.3D);
                float a = MathHelper.sin(phase * (float) Math.PI) * (0.4F + 0.6F * p);
                strip(c.add(d.scale(r0)), c.add(d.scale(r1)), 0.035D, col[1], a);
            }
            // A ring tightening round the point, faster as it fills.
            ring(c, c.normalize(), radius * 0.5D * (1D - p) + 0.12D, 0.06D, col[2], 0.5F * p);
            glow(c, (0.12D + 0.35D * p) * size, col[0], 0.5F + 0.5F * p);
            glow(c, (0.6D + 0.9D * p) * size, col[1], 0.3F * p);
            star(c, 0.04D * size, (0.3D + 0.5D * p) * size, 8, seed, time * 0.05F, col[0], 0.5F * p);
        }
    }

    // ------------------------------------------------------------------ the beam

    /**
     * The beam: a white core in a broad shaft of the stone's light, a sun at the brow and a splash of light where it
     * strikes; and round it, each stone's own: the Time Stone's two coiling strands (a bare body's too), the Power
     * Stone's lightning ({@link #arcs}), the Space Stone's folded rings ({@link #fold}), the Soul Stone's wisps
     * ({@link #wisps}), the Reality Stone's Aether ({@link #ribbons}), the Mind Stone's racing thought ({@link #signals}),
     * the Solar Gem's corona ({@link #corona}).
     */
    public static class Beam extends FxRenderer.Fx {
        final Vec3d from, to;
        final int phase;
        public final int owner;
        /** The Power Stone's: unstable, crackling, arcs crawling round it and spitting off it. */
        final boolean unstable;
        /** A newer instant of the same beam has arrived; this one makes way for it. */
        public boolean replaced;

        public Beam(Vec3d from, Vec3d to, int owner, int phase, int ticks, boolean unstable) {
            super(ticks);
            this.from = from;
            this.to = to;
            this.owner = owner;
            this.phase = phase;
            this.unstable = unstable;
        }

        @Override
        public boolean isDead() {
            return replaced || super.isDead();
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - Math.max(0F, p - 0.5F) * 2F;
            float[][] col = paletteOf(owner);
            Vec3d start = from, stop = to;
            float origin = 1F;
            Entity e = entity(owner);
            if (e instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) e;
                // From where they are now, and (for whoever fires it) where they look now, as far as the server found it went.
                start = brow(player, partialTicks);
                if (player == Minecraft.getMinecraft().player) {
                    stop = aimed(player, partialTicks, to.distanceTo(from));
                }
                if (firstPerson(player)) {
                    origin = 0.25F;
                }
            } else if (e instanceof EntitySynthezoid && ((EntitySynthezoid) e).stone() != null) {
                // From the stone itself, where it was drawn this frame.
                start = anchor((EntitySynthezoid) e, 0, partialTicks);
            }
            Vec3d a = start.subtract(camera), b = stop.subtract(camera);
            float time = phase + age + partialTicks;
            // It swells in over its first few ticks.
            float swell = Math.min(1F, (phase + partialTicks) / 4F);
            float pulse = (0.85F + 0.15F * MathHelper.sin(time * 1.9F)) * swell;
            Random rand = new Random(owner * 31L + (long) Math.floor(time * 2F) * 7919L);
            if (unstable) {
                // It stutters: never the same width two moments running.
                pulse *= 0.7F + 0.6F * rand.nextFloat();
            }
            Vec3d axis = b.subtract(a);
            double length = axis.length();
            if (length < 1.0E-3D) {
                return;
            }
            Vec3d d = axis.normalize();
            Vec3d[] base = basis(d);
            int pieces = Math.max(1, (int) Math.ceil(length / 1.5D));
            Vec3d lastJog = Vec3d.ZERO;
            for (int i = 0; i < pieces; i++) {
                Vec3d jog = unstable && i < pieces - 1 ? base[0].scale((rand.nextFloat() - 0.5F) * 0.22F).add(base[1].scale((rand.nextFloat() - 0.5F) * 0.22F)) : Vec3d.ZERO;
                Vec3d p0 = a.add(d.scale(length * i / pieces)).add(lastJog), p1 = a.add(d.scale(length * (i + 1) / pieces)).add(jog);
                lastJog = jog;
                float f0 = fade * nearBeam(p0), f1 = fade * nearBeam(p1);
                if (f0 < 0.01F && f1 < 0.01F) {
                    continue;
                }
                float flare = unstable ? 0.8F + 0.5F * rand.nextFloat() : 1F;
                strip(p0, p1, 0.7D * pulse * flare, 0.7D * pulse * flare, col[2], col[2], 0.3F * f0, 0.3F * f1);
                strip(p0, p1, 0.34D * pulse, 0.34D * pulse, col[1], col[1], 0.55F * f0, 0.55F * f1);
                strip(p0, p1, 0.1D, 0.1D, col[0], col[0], 0.85F * f0, 0.85F * f1);
            }
            EnumInfinityStone stone = stoneOf(e);
            if (unstable) {
                arcs(a, d, base, length, col, fade, rand);
            } else if (solarOf(e)) {
                corona(a, b, d, base, length, col, fade, time, swell);
            } else if (stone == EnumInfinityStone.SPACE) {
                fold(a, b, d, base, length, col, fade, time, swell);
            } else if (stone == EnumInfinityStone.SOUL) {
                wisps(a, b, d, base, length, col, fade, time, swell);
            } else if (stone == EnumInfinityStone.REALITY) {
                ribbons(a, b, d, base, length, col, fade, time, swell);
            } else if (stone == EnumInfinityStone.MIND) {
                signals(a, b, d, base, length, col, fade, time, swell, origin);
            } else {
                strands(a, d, base, length, col, fade, time, swell);
            }
            glow(a, 0.55D * pulse * origin, col[0], 0.75F * fade);
            glow(a, 1.2D * pulse * origin, col[1], 0.35F * fade);
            star(a, 0.08D * origin, 0.9D * pulse * origin, 8, owner * 7L, time * 0.12F, col[0], 0.55F * fade);
            glow(b, 1.2D * pulse, col[0], 0.55F * fade);
            glow(b, 2.2D, col[2], 0.3F * fade);
            star(b, 0.3D, (unstable ? 2.4D : 1.6D) * pulse, unstable ? 14 : 10, phase * 13L + (unstable ? rand.nextInt(1000) : 0), time * 0.1F, col[1], 0.5F * fade);
        }

        /** The stone the beam's firer wears in their brow (a player's head slot or brow socket, a synthezoid's own), or none. */
        @Nullable
        private static EnumInfinityStone stoneOf(@Nullable Entity e) {
            if (e instanceof EntityPlayer) {
                return SynthPlayer.stone((EntityPlayer) e);
            }
            return e instanceof EntitySynthezoid ? ((EntitySynthezoid) e).stone() : null;
        }

        /** Whether the beam's firer has the Solar Gem in their brow. */
        private static boolean solarOf(@Nullable Entity e) {
            if (e instanceof EntityPlayer) {
                return SynthPlayer.solar((EntityPlayer) e);
            }
            return e instanceof EntitySynthezoid && ((EntitySynthezoid) e).solar();
        }

        /** A point {@code along} the beam, {@code r} out from its axis at {@code angle}. */
        private static Vec3d off(Vec3d a, Vec3d d, Vec3d[] base, double along, double angle, double r) {
            return a.add(d.scale(along)).add(base[0].scale(Math.cos(angle) * r)).add(base[1].scale(Math.sin(angle) * r));
        }

        /**
         * The Space Stone's: space folded round it. Rings of it run down the beam from the brow, breathing as they go, a
         * tunnel it travels through; stars stream along inside; where it strikes, a portal's rim turns.
         */
        private void fold(Vec3d a, Vec3d b, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell) {
            double spacing = 1.4D;
            for (double along = (time * 0.32D) % spacing; along < length; along += spacing) {
                Vec3d c = a.add(d.scale(along));
                float f = fade * nearBeam(c) * (float) Math.min(1D, along / 1.5D);
                double r = (0.5D + 0.14D * Math.sin(along * 1.7D - time * 0.25D)) * swell;
                ring(c, d, r, 0.05D, col[1], 0.45F * f);
                ring(c, d, r * 0.62D, 0.025D, col[0], 0.3F * f);
            }
            Random stars = new Random(owner * 17L + 3L);
            for (int i = 0; i < 26; i++) {
                double speed = 0.35D + stars.nextDouble() * 0.6D;
                double along = (stars.nextDouble() * length + time * speed) % length;
                Vec3d pt = off(a, d, base, along, stars.nextDouble() * Math.PI * 2D, (0.12D + stars.nextDouble() * 0.3D) * swell);
                float f = fade * nearBeam(pt);
                strip(pt.subtract(d.scale(0.25D + speed * 0.5D)), pt, 0.0D, 0.03D, col[1], col[0], 0F, 0.6F * f);
                glow(pt, 0.05D, col[0], 0.8F * f);
            }
            float spin = time * 0.15F;
            for (int k = 0; k < 6; k++) {
                // The portal's rim: arcs of light turning round where it strikes.
                double angle = spin + k * Math.PI / 3D;
                Vec3d p0 = off(b, d, base, 0D, angle, 0.9D * swell), p1 = off(b, d, base, 0D, angle + 0.6D, 0.9D * swell);
                strip(p0, p1, 0.09D, 0.09D, col[1], col[1], 0.6F * fade, 0.6F * fade);
            }
            ring(b, d, 0.65D * swell, 0.05D, col[0], 0.5F * fade);
        }

        /**
         * The Soul Stone's: it takes as well as gives. Wisps drift back up the beam from what it burns to the brow, tails
         * behind them; tongues of its fire lick up off the shaft; pale motes rise where it strikes.
         */
        private void wisps(Vec3d a, Vec3d b, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell) {
            Random r = new Random(owner * 23L + 5L);
            for (int i = 0; i < 9; i++) {
                double speed = 0.18D + r.nextDouble() * 0.2D, spin = 0.08D + r.nextDouble() * 0.1D, phase = r.nextDouble() * Math.PI * 2D;
                double run = (r.nextDouble() * length + time * speed) % length;
                Vec3d last = null;
                for (int k = 0; k < 6; k++) {
                    // The head nearest the brow, the tail trailing back toward the target.
                    double along = length - run + k * 0.22D;
                    if (along > length) {
                        break;
                    }
                    double rad = (0.35D + 0.15D * Math.sin(time * 0.2D + i + k * 0.3D)) * swell;
                    Vec3d pt = off(a, d, base, along, phase + time * spin + k * 0.15D, rad);
                    float f = fade * nearBeam(pt) * (1F - k / 6F) * (float) Math.min(1D, (length - along) / 1.5D + 0.2D);
                    if (k == 0) {
                        glow(pt, 0.14D, col[0], 0.7F * f);
                        glow(pt, 0.35D, col[1], 0.3F * f);
                    } else {
                        strip(last, pt, 0.07D * (1D - k / 7D), 0.07D * (1D - (k + 1) / 7D), col[1], col[2], 0.5F * f, 0.4F * f);
                    }
                    last = pt;
                }
            }
            Random lick = new Random(owner * 29L + (long) Math.floor(time / 2F) * 31L);
            for (int k = 0; k < 7; k++) {
                double along = lick.nextDouble() * length;
                Vec3d root = off(a, d, base, along, lick.nextDouble() * Math.PI * 2D, 0.25D * swell);
                Vec3d tip = root.add(UP.scale(0.3D + lick.nextDouble() * 0.4D)).add(base[0].scale((lick.nextDouble() - 0.5D) * 0.2D));
                float f = fade * nearBeam(root);
                strip(root, tip, 0.12D, 0.0D, col[1], col[2], 0.45F * f, 0F);
            }
            Random rise = new Random(owner * 37L);
            for (int k = 0; k < 8; k++) {
                float life = (float) ((time * 0.04D + rise.nextDouble()) % 1D);
                Vec3d pt = b.add(rise.nextGaussian() * 0.4D, life * 1.6D, rise.nextGaussian() * 0.4D);
                glow(pt, 0.1D + life * 0.15D, col[0], 0.6F * fade * MathHelper.sin(life * (float) Math.PI));
            }
        }

        /**
         * The Reality Stone's: the Aether, liquid. Three dark ribbons writhe along the beam, thick and thin by turns,
         * and reality slips round it: pieces of the shaft thrown aside, flickering, a few moments at a time.
         */
        private void ribbons(Vec3d a, Vec3d b, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell) {
            int steps = Math.max(10, (int) (length * 4D));
            for (int ribbon = 0; ribbon < 3; ribbon++) {
                Vec3d last = null;
                double lastW = 0D;
                float lastF = 0F;
                for (int s = 0; s <= steps; s++) {
                    double along = length * s / steps;
                    double amp = (0.32D + 0.2D * Math.sin(along * 0.7D + time * 0.13D + ribbon * 2.1D)) * swell;
                    double angle = ribbon * Math.PI * 2D / 3D + Math.sin(along * 0.45D - time * 0.12D + ribbon) * 1.3D;
                    Vec3d pt = off(a, d, base, along, angle, amp);
                    double w = 0.05D + 0.07D * (0.5D + 0.5D * Math.sin(along * 1.3D - time * 0.3D + ribbon * 1.7D));
                    float f = fade * nearBeam(pt);
                    if (last != null) {
                        strip(last, pt, lastW * 1.8D, w * 1.8D, col[2], col[2], 0.55F * lastF, 0.55F * f);
                        strip(last, pt, lastW * 0.4D, w * 0.4D, col[1], col[1], 0.6F * lastF, 0.6F * f);
                    }
                    last = pt;
                    lastW = w;
                    lastF = f;
                }
            }
            // Reality slipping: a few pieces of the shaft thrown aside, a new few every moment.
            Random slip = new Random(owner * 41L + (long) Math.floor(time / 3F) * 977L);
            for (int k = 0; k < 3; k++) {
                if (slip.nextFloat() < 0.35F) {
                    continue;
                }
                double s0 = slip.nextDouble() * length, s1 = Math.min(length, s0 + 0.4D + slip.nextDouble() * 1.2D);
                double angle = slip.nextDouble() * Math.PI * 2D, r = 0.25D + slip.nextDouble() * 0.35D;
                Vec3d p0 = off(a, d, base, s0, angle, r), p1 = off(a, d, base, s1, angle, r);
                float f = fade * nearBeam(p0) * (0.5F + 0.5F * slip.nextFloat());
                strip(p0, p1, 0.22D, 0.22D, col[1], col[1], 0.35F * f, 0.35F * f);
                strip(p0, p1, 0.06D, 0.06D, col[0], col[0], 0.7F * f, 0.7F * f);
            }
            // Where it strikes, the Aether pools and runs.
            for (int k = 0; k < 5; k++) {
                double angle = k * Math.PI * 2D / 5D + Math.sin(time * 0.1D + k) * 0.5D;
                Vec3d tip = off(b, d, base, -0.3D, angle, (0.8D + 0.3D * Math.sin(time * 0.17D + k * 2D)) * swell);
                strip(b, tip, 0.18D, 0.02D, col[2], col[1], 0.5F * fade, 0.2F * fade);
            }
        }

        /**
         * The Mind Stone's: thought, racing. Bright packets run down the beam from the brow, a ring flaring round each as
         * it passes; fine traces run beside it; a halo sits at the brow; at what it strikes, ripples spread, as through a
         * mind.
         */
        private void signals(Vec3d a, Vec3d b, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell, float origin) {
            int packets = Math.max(2, (int) (length / 5D));
            for (int i = 0; i < packets; i++) {
                double along = (time * 0.9D + i * length / packets) % length;
                Vec3d c = a.add(d.scale(along));
                float f = fade * nearBeam(c);
                Vec3d back = a.add(d.scale(Math.max(0D, along - 1.6D)));
                strip(back, c, 0.0D, 0.16D * swell, col[1], col[0], 0F, 0.6F * f);
                glow(c, 0.3D * swell, col[0], 0.65F * f);
                ring(c, d, 0.45D * swell, 0.04D, col[1], 0.55F * f);
            }
            // Two fine traces alongside, their dashes running toward the target.
            for (int side = 0; side < 2; side++) {
                double angle = side * Math.PI + time * 0.02D;
                for (double s = (time * 0.6D) % 0.8D; s + 0.35D < length; s += 0.8D) {
                    Vec3d p0 = off(a, d, base, s, angle, 0.42D * swell), p1 = off(a, d, base, s + 0.35D, angle, 0.42D * swell);
                    float f = fade * nearBeam(p0);
                    strip(p0, p1, 0.03D, 0.03D, col[0], col[0], 0.5F * f, 0.5F * f);
                }
            }
            ring(a, d, 0.35D * origin * swell, 0.04D * origin, col[0], 0.6F * fade);
            for (int k = 0; k < 3; k++) {
                float wave = (float) ((time * 0.05D + k / 3D) % 1D);
                ring(b, d, 0.3D + wave * 1.8D, 0.06D, col[1], 0.55F * fade * (1F - wave));
            }
        }

        /**
         * The Solar Gem's: the sun's light. Flares loop up off the shaft and fall back into it as a star's do, each rising
         * and fading in its turn; bursts of rays run down it toward what it burns; where it strikes, a corona turns.
         */
        private void corona(Vec3d a, Vec3d b, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell) {
            Random r = new Random(owner * 29L + 11L);
            int loops = Math.max(3, Math.min(8, (int) (length / 2.2D)));
            for (int i = 0; i < loops; i++) {
                double life = 34D + r.nextDouble() * 22D, offset = r.nextDouble() * life;
                double age = ((time + offset) % life) / life;
                double from = (i + 0.2D + r.nextDouble() * 0.5D) * length / loops, span = (0.7D + r.nextDouble() * 0.9D) * swell;
                double angle = r.nextDouble() * Math.PI * 2D, lean = (r.nextDouble() - 0.5D) * 1.2D;
                // Up, and back down: tallest midway through its life, gone at either end.
                float rise = (float) Math.sin(age * Math.PI);
                double height = (0.25D + 0.6D * r.nextDouble()) * rise * swell;
                Vec3d last = null;
                float lastF = 0F;
                for (int k = 0; k <= 10; k++) {
                    double s = k / 10D;
                    double along = Math.min(length, from + span * s);
                    double out = 0.18D * swell + height * Math.sin(s * Math.PI);
                    Vec3d pt = off(a, d, base, along, angle + lean * Math.sin(s * Math.PI), out);
                    float f = fade * nearBeam(pt) * rise;
                    if (last != null && (f > 0.01F || lastF > 0.01F)) {
                        strip(last, pt, 0.11D, 0.11D, col[2], col[2], 0.35F * lastF, 0.35F * f);
                        strip(last, pt, 0.04D, 0.04D, col[0], col[0], 0.7F * lastF, 0.7F * f);
                    }
                    last = pt;
                    lastF = f;
                }
            }
            double spacing = 2.1D;
            for (double along = (time * 0.45D) % spacing + 0.6D; along < length - 0.4D; along += spacing) {
                // A burst of rays, and the heat round it.
                Vec3d c = a.add(d.scale(along));
                float f = fade * nearBeam(c) * (float) Math.min(1D, along / 1.2D);
                star(c, 0.1D * swell, 0.75D * swell, 8, (long) (along * 7D) + owner, time * 0.05F, col[1], 0.35F * f);
                ring(c, d, 0.42D * swell, 0.035D, col[0], 0.3F * f);
            }
            float spin = time * 0.06F;
            ring(b, d, 0.9D * swell, 0.08D, col[1], 0.5F * fade);
            ring(b, d, 0.55D * swell, 0.04D, col[0], 0.55F * fade);
            star(b, 0.5D * swell, 1.9D * swell, 16, owner * 5L, spin, col[2], 0.35F * fade);
        }

        /** The Time Stone's (and a bare body's): two strands of its light coiling round it, turning as time runs. */
        private static void strands(Vec3d a, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, float time, float swell) {
            for (int strand = 0; strand < 2; strand++) {
                Vec3d last = null;
                float lastFade = 0F;
                int steps = Math.max(8, (int) (length * 3D));
                for (int s = 0; s <= steps; s++) {
                    double along = length * s / steps;
                    double angle = along * 1.8D - time * 0.8D + strand * Math.PI;
                    double r = (0.4D + 0.1D * Math.sin(along * 0.9D + time)) * swell;
                    Vec3d pt = a.add(d.scale(along)).add(base[0].scale(Math.cos(angle) * r)).add(base[1].scale(Math.sin(angle) * r));
                    float f = fade * nearBeam(pt);
                    if (last != null && (f > 0.01F || lastFade > 0.01F)) {
                        strip(last, pt, 0.05D, 0.05D, col[1], col[1], 0.55F * lastFade, 0.55F * f);
                    }
                    last = pt;
                    lastFade = f;
                }
            }
        }

        /**
         * The Power Stone's lightning: arcs crawling along the beam, forked anew every moment, and discharges spitting off
         * it, white-hot at their cores.
         */
        private void arcs(Vec3d a, Vec3d d, Vec3d[] base, double length, float[][] col, float fade, Random rand) {
            for (int arc = 0; arc < 4; arc++) {
                double start = rand.nextDouble() * length * 0.5D, end = Math.min(length, start + length * (0.3D + rand.nextDouble() * 0.7D));
                int steps = Math.max(4, (int) ((end - start) * 2.5D));
                double reach = 0.35D + rand.nextDouble() * 0.45D;
                Vec3d last = null;
                for (int s = 0; s <= steps; s++) {
                    double along = start + (end - start) * s / steps;
                    double r = s == 0 || s == steps ? 0.1D : reach * (0.4D + rand.nextDouble() * 0.6D);
                    double angle = rand.nextDouble() * Math.PI * 2D;
                    Vec3d pt = a.add(d.scale(along)).add(base[0].scale(Math.cos(angle) * r)).add(base[1].scale(Math.sin(angle) * r));
                    if (last != null) {
                        float f = fade * nearBeam(pt);
                        strip(last, pt, 0.11D, 0.11D, col[1], col[1], 0.35F * f, 0.35F * f);
                        strip(last, pt, 0.028D, 0.028D, WHITE, WHITE, 0.9F * f, 0.9F * f);
                    }
                    last = pt;
                }
            }
            for (int spit = 0; spit < 5; spit++) {
                Vec3d at = a.add(d.scale(rand.nextDouble() * length));
                double angle = rand.nextDouble() * Math.PI * 2D;
                Vec3d out = base[0].scale(Math.cos(angle)).add(base[1].scale(Math.sin(angle))).add(d.scale((rand.nextDouble() - 0.5D) * 0.8D)).normalize();
                double reach = 0.5D + rand.nextDouble() * 1.4D;
                Vec3d last = at;
                for (int s = 1; s <= 3; s++) {
                    Vec3d pt = at.add(out.scale(reach * s / 3D)).add(base[0].scale((rand.nextDouble() - 0.5D) * 0.35D)).add(base[1].scale((rand.nextDouble() - 0.5D) * 0.35D));
                    float f = fade * nearBeam(pt) * (1F - s / 4F);
                    strip(last, pt, 0.07D, 0.02D, col[1], col[1], 0.5F * f, 0.2F * f);
                    strip(last, pt, 0.02D, 0.01D, WHITE, WHITE, 0.9F * f, 0.5F * f);
                    last = pt;
                }
                glow(last, 0.12D, col[0], 0.6F * fade);
            }
        }
    }

    // ------------------------------------------------------------------ blows

    /**
     * A blow landing: a flash, a starburst of light, and a ring of force driven on through what it hit. Kind 0 a jab,
     * 1 a big hit, 2 the density hammer: heavier, darker, a second ring.
     */
    public static class Impact extends FxRenderer.Fx {
        final Vec3d at, dir;
        final int kind;
        final float[][] col;
        final long seed;

        public Impact(Vec3d at, Vec3d dir, int kind, float[][] col, long seed) {
            super(kind == 0 ? 8 : 14);
            this.at = at;
            this.dir = dir.lengthSquared() < 1.0E-6 ? UP : dir.normalize();
            this.kind = kind;
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            double size = kind == 0 ? 0.4D : kind == 1 ? 0.75D : 1.0D;
            Vec3d c = at.subtract(camera);
            float flash = Math.max(0F, 1F - p * 3F);
            glow(c, size * (1D + 1.2D * flash), col[0], 0.85F * flash);
            glow(c, size * 2.2D, col[1], 0.35F * fade);
            star(c, size * 0.25D, size * (1.2D + p * 1.2D), 12, seed, (age + partialTicks) * 0.05F, col[0], 0.8F * fade);
            star(c, size * 0.25D, size * (1.8D + p * 1.6D), 9, seed + 7L, -(age + partialTicks) * 0.03F, col[1], 0.45F * fade);
            double grow = 1D - Math.pow(1D - p, 2.5D);
            ring(c.add(dir.scale(grow * size * 1.5D)), dir, size * (0.4D + 2.6D * grow), size * 0.5D, col[1], 0.7F * fade);
            if (kind > 0) {
                ring(c.add(dir.scale(grow * size * 3D)), dir, size * (0.3D + 1.8D * grow), size * 0.4D, col[2], 0.6F * fade);
            }
            if (kind == 2) {
                ring(c, UP, size * (0.5D + 3.5D * grow), size * 0.6D, col[2], 0.5F * fade);
            }
        }
    }

    // ------------------------------------------------------------------ where a beam lands

    /**
     * A beam striking a surface, each moment of it: a flash, rings of shock running out across the face it hits, and a
     * spray of light thrown back off it. The beam calls a new one every few ticks, so they overlap while it burns.
     */
    public static class Splash extends FxRenderer.Fx {
        final Vec3d at, normal;
        final float[][] col;
        final long seed;
        final boolean unstable, body;

        public Splash(Vec3d at, Vec3d normal, float[][] col, boolean unstable, boolean body, long seed) {
            super(unstable ? 12 : 10);
            this.at = at;
            this.normal = normal.lengthSquared() < 1.0E-6D ? UP : normal.normalize();
            this.col = col;
            this.unstable = unstable;
            this.body = body;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            double grow = 1D - Math.pow(1D - p, 2.2D);
            double size = (unstable ? 1.35D : 1D) * (body ? 0.8D : 1D);
            Vec3d c = at.subtract(camera).add(normal.scale(0.04D));
            float flash = Math.max(0F, 1F - p * 3.5F);
            glow(c, size * (0.5D + 0.6D * flash), WHITE, 0.7F * flash);
            // The shock, out across the face it struck.
            ring(c, normal, size * (0.2D + 1.5D * grow), size * 0.18D, col[1], 0.65F * fade);
            ring(c, normal, size * (0.1D + 0.9D * grow), size * 0.08D, col[0], 0.55F * fade * fade);
            // What it throws back: streaks out of the hit, mostly off the face, some skimming along it.
            Vec3d[] base = basis(normal);
            Random rand = new Random(seed);
            int streaks = unstable ? 9 : 6;
            for (int i = 0; i < streaks; i++) {
                double a = rand.nextDouble() * Math.PI * 2D;
                double lift = 0.25D + rand.nextDouble() * 1.1D;
                Vec3d out = normal.scale(lift).add(base[0].scale(Math.cos(a))).add(base[1].scale(Math.sin(a))).normalize();
                double reach = size * (0.5D + rand.nextDouble() * 0.9D);
                double head = reach * grow, tail = Math.max(0D, head - reach * 0.45D);
                strip(c.add(out.scale(tail)), c.add(out.scale(head)), 0.06D * size, 0.015D, col[1], col[0], 0F, 0.8F * fade);
            }
        }
    }

    /**
     * Where a beam has burnt across a surface: a spot left glowing on it, white-hot at first, cooling through the
     * stone's colour to its deep edge and out. Strung together as the beam sweeps, they are the line it cut.
     */
    public static class Ember extends FxRenderer.Fx {
        final Vec3d at, normal;
        final float[][] col;
        final double size;

        public Ember(Vec3d at, Vec3d normal, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.normal = normal.lengthSquared() < 1.0E-6D ? UP : normal.normalize();
            this.col = col;
            this.size = 0.16D + new Random(seed).nextDouble() * 0.12D;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            Vec3d c = at.subtract(camera).add(normal.scale(0.015D));
            float hot = Math.max(0F, 1F - p * 5F);
            float warm = (1F - p) * (1F - p);
            disc(c, normal, size * (1D + 0.4D * hot), col[2], 0.6F * warm);
            disc(c, normal, size * 0.7D, col[1], 0.7F * warm * (0.4F + 0.6F * (1F - p)));
            disc(c, normal, size * 0.4D, col[0], 0.9F * hot + 0.2F * warm);
            if (hot > 0F) {
                glow(c.add(normal.scale(0.1D)), size * 2.2D, col[1], 0.35F * hot);
            }
        }
    }

    /** A soft disc of light lying on a surface at c (camera-relative), facing along normal. */
    static void disc(Vec3d c, Vec3d normal, double radius, float[] col, float alpha) {
        if (radius <= 0D || alpha <= 0.003F) {
            return;
        }
        Vec3d[] b = basis(normal);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(c.x, c.y, c.z).color(col[0], col[1], col[2], Math.min(1F, alpha)).endVertex();
        for (int i = 0; i <= 20; i++) {
            double a = Math.PI * 2D * i / 20D;
            Vec3d o = b[0].scale(Math.cos(a) * radius).add(b[1].scale(Math.sin(a) * radius));
            buffer.pos(c.x + o.x, c.y + o.y, c.z + o.z).color(col[0], col[1], col[2], 0F).endVertex();
        }
        tessellator.draw();
    }

    // ------------------------------------------------------------------ phasing

    /**
     * Out of phase from here to there: a streak of pale light between the two, a ghost-silhouette's shimmer along it,
     * and motes of it hanging where it passed.
     */
    public static class Phase extends FxRenderer.Fx {
        final Vec3d from, to;
        final float[][] col;
        final long seed;

        public Phase(Vec3d from, Vec3d to, float[][] col, int ticks, long seed) {
            super(ticks);
            this.from = from;
            this.to = to;
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = (1F - p) * (1F - p);
            Vec3d a = from.subtract(camera), b = to.subtract(camera);
            strip(a, b, 0.55D * (1F - p) + 0.1D, ICE, 0.25F * fade);
            strip(a, b, 0.22D, col[1], 0.45F * fade);
            strip(a, b, 0.06D, col[0], 0.9F * fade);
            Random rand = new Random(seed);
            Vec3d d = b.subtract(a);
            for (int i = 0; i < 16; i++) {
                double t = rand.nextDouble();
                Vec3d m = a.add(d.scale(t)).add(rand.nextGaussian() * 0.35D, rand.nextGaussian() * 0.6D, rand.nextGaussian() * 0.35D)
                        .add(0D, p * 0.4D * rand.nextDouble(), 0D);
                glow(m, 0.08D + 0.06D * rand.nextDouble(), i % 3 == 0 ? col[1] : ICE, 0.7F * fade);
            }
            glow(a, 1.2D * (1F - p) + 0.2D, ICE, 0.5F * fade);
        }
    }

    /** The pale light of something passing out of phase. */
    public static final float[] ICE = {0.75F, 0.85F, 1F};

    /** Back into phase: a sphere of light snapping shut on it, and a ring thrown off as it does. */
    public static class Solid extends FxRenderer.Fx {
        final Vec3d at;
        final float[][] col;

        public Solid(Vec3d at, float[][] col, int ticks) {
            super(ticks);
            this.at = at;
            this.col = col;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            Vec3d c = at.subtract(camera);
            double snap = Math.max(0D, 1D - p * 3D);
            glow(c, 0.4D + 1.6D * snap, ICE, 0.7F * fade);
            glow(c, 0.25D, col[0], fade);
            double grow = 1D - Math.pow(1D - p, 3D);
            ring(c, c.normalize(), 0.3D + 2.2D * grow, 0.25D, col[1], 0.7F * fade);
            ring(c, UP, 0.4D + 1.8D * grow, 0.2D, ICE, 0.5F * fade);
        }
    }

    // ------------------------------------------------------------------ the density drop

    /** Where it will fall: a ring closing on the spot, darker and heavier than Warlock's, and a column of light up to it. */
    public static class Mark extends FxRenderer.Fx {
        final Vec3d at;
        final double radius;
        final float[][] col;

        public Mark(Vec3d at, double radius, float[][] col, int ticks) {
            super(ticks);
            this.at = at;
            this.radius = radius;
            this.col = col;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float time = age + partialTicks;
            float pulse = 0.6F + 0.4F * MathHelper.sin(time * (0.6F + p * 1.6F));
            Vec3d c = at.subtract(camera).add(0D, 0.08D, 0D);
            float in = Math.min(1F, time / 4F);
            ring(c, UP, radius, 0.25D, col[2], 0.85F * in);
            ring(c, UP, radius * (1D - p) + 0.5D, 0.35D, col[0], 0.9F * pulse * in);
            ring(c, UP, radius * 0.5D, 0.12D, col[1], 0.6F * in);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3D - time * 0.03D;
                Vec3d o = new Vec3d(Math.cos(a), 0D, Math.sin(a));
                strip(c.add(o.scale(radius * 0.6D)), c.add(o.scale(radius * 1.1D)), 0.1D, col[1], 0.8F * in);
            }
            flat(c, radius, col[2], 0.15F * pulse * in);
            strip(c, c.add(0D, 30D, 0D), 0.2D + 0.25D * p, col[1], 0.3F * pulse * in);
        }
    }

    /** It lands: rings of force race out across the ground, the ground flashes, and fissures run outward. */
    public static class Slam extends FxRenderer.Fx {
        final Vec3d at;
        final double reach;
        final float[][] col;
        final long seed;

        public Slam(Vec3d at, double reach, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.reach = reach;
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            Vec3d c = at.subtract(camera).add(0D, 0.12D, 0D);
            for (int i = 0; i < 3; i++) {
                float q = MathHelper.clamp(p * 1.6F - i * 0.18F, 0F, 1F);
                double grow = 1D - Math.pow(1D - q, 3D);
                ring(c.add(0D, 0.25D * i, 0D), UP, reach * (1.2D + i * 0.5D) * grow, 0.6D + i * 0.3D, col[i], 0.8F * (1F - q));
            }
            float flash = Math.max(0F, 1F - p * 3F);
            glow(c.add(0D, 1D, 0D), 4D * flash + 1D, col[0], flash);
            flat(c, reach * 0.6D, col[2], 0.5F * fade * fade);
            Random rand = new Random(seed);
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI * 2D / 10D + rand.nextDouble() * 0.5D;
                Vec3d last = c;
                double r = 0D;
                double reachThis = reach * (0.6D + rand.nextDouble() * 0.5D) * Math.min(1D, p * 6D);
                while (r < reachThis) {
                    r += 0.7D + rand.nextDouble() * 0.8D;
                    a += (rand.nextDouble() - 0.5D) * 0.6D;
                    Vec3d next = c.add(Math.cos(a) * r, 0D, Math.sin(a) * r);
                    strip(last, next, 0.1D, p < 0.4F ? col[0] : col[1], 0.9F * fade);
                    last = next;
                }
            }
        }
    }

    /** Made heavy: the air round it sinks in rings, and darkens at its heart. */
    public static class Density extends FxRenderer.Fx {
        final Vec3d at;
        final double radius;
        final float[][] col;

        public Density(Vec3d at, double radius, float[][] col, int ticks) {
            super(ticks);
            this.at = at;
            this.radius = radius;
            this.col = col;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            Vec3d c = at.subtract(camera);
            for (int i = 0; i < 3; i++) {
                float q = (p + i / 3F) % 1F;
                // Collapsing inward, as if pulled.
                double r = radius * (1D - q);
                ring(c.add(0D, -0.6D * q, 0D), UP, r, 0.18D, col[2], 0.7F * MathHelper.sin(q * (float) Math.PI) * fade);
            }
            glow(c, 0.7D, col[2], 0.5F * fade);
            star(c, 0.1D, radius * 0.5D * (1D - p), 6, 99L, p * 2F, col[1], 0.4F * fade);
        }
    }

    // ------------------------------------------------------------------ the human projection

    /**
     * Putting on (or dropping) the human projection: a band of light sweeping over the body, up from its feet as the face
     * is put on, down from its head as it is dropped, fine lines of light raining through it, motes of it left hanging,
     * and a flash where it finishes.
     */
    public static class Project extends FxRenderer.Fx {
        final int entityId;
        final boolean on;
        final Vec3d fallback;
        final long seed;

        public Project(Vec3d at, int entityId, boolean on, int ticks) {
            super(ticks);
            this.fallback = at;
            this.entityId = entityId;
            this.on = on;
            this.seed = entityId * 131L + ticks;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            Entity e = entity(entityId);
            Vec3d feet = e != null ? feet(e, partialTicks) : fallback.subtract(0D, 1D, 0D);
            double height = e != null ? e.height : 2D;
            float[][] col = paletteOf(entityId);
            float p = progress(partialTicks);
            float sweep = MathHelper.clamp(p * 1.25F, 0F, 1F);
            double y = (on ? sweep : 1F - sweep) * height;
            float fade = 1F - MathHelper.clamp((p - 0.8F) * 5F, 0F, 1F);
            Vec3d c = feet.subtract(camera);
            Vec3d band = c.add(0D, y, 0D);
            // The band: a bright ring, a softer one round it, its light on the body.
            ring(band, UP, 0.55D, 0.05D, WHITE, 0.9F * fade);
            ring(band, UP, 0.62D, 0.22D, col[1], 0.45F * fade);
            flat(band, 0.5D, col[1], 0.18F * fade);
            // Lines of light raining through the part it has passed.
            Random rand = new Random(seed + (long) (p * 20F));
            for (int k = 0; k < 10; k++) {
                double angle = rand.nextDouble() * Math.PI * 2D, r = 0.3D + rand.nextDouble() * 0.25D;
                double y0 = on ? rand.nextDouble() * y : y + rand.nextDouble() * (height - y);
                Vec3d top = c.add(Math.cos(angle) * r, y0 + 0.35D, Math.sin(angle) * r);
                strip(top, top.add(0D, -0.35D, 0D), 0.02D, col[0], 0.6F * fade);
            }
            // Motes shed as it goes, drifting.
            for (int k = 0; k < 8; k++) {
                double angle = rand.nextDouble() * Math.PI * 2D, r = 0.4D + rand.nextDouble() * 0.4D;
                glow(band.add(Math.cos(angle) * r, (rand.nextDouble() - 0.3D) * 0.4D + p * 0.3D, Math.sin(angle) * r), 0.06D, col[0], 0.7F * fade);
            }
            if (p > 0.78F) {
                // Where it finishes: a flash, and a star.
                float f = 1F - (p - 0.78F) / 0.22F;
                Vec3d end = c.add(0D, on ? height : 0.1D, 0D);
                glow(end, 0.8D, col[1], 0.6F * f);
                star(end, 0.05D, 0.9D, 8, seed, p, WHITE, 0.6F * f);
            }
        }
    }

    // ------------------------------------------------------------------ Ultron's blasts

    /** A blast from the palm: a white-hot core in a furnace-red flare, dragging a tail. Bursting kills it early. */
    public static class Bolt extends FxRenderer.Fx {
        public final int id;
        final Vec3d from, vel;
        final float[][] col;
        public boolean burst;

        public Bolt(Vec3d from, Vec3d vel, int id, float[][] col, int ticks) {
            super(ticks);
            this.from = from;
            this.vel = vel;
            this.id = id;
            this.col = col;
        }

        @Override
        public boolean isDead() {
            return burst || super.isDead();
        }

        public Vec3d at(float partialTicks) {
            return from.add(vel.scale(age + partialTicks));
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            Vec3d c = at(partialTicks).subtract(camera);
            float time = age + partialTicks;
            float flicker = 0.85F + 0.15F * MathHelper.sin(time * 2.3F);
            double tail = Math.min(age + partialTicks, 2.2F);
            Vec3d end = c.subtract(vel.scale(tail));
            strip(c, end, 0.26D, 0.04D, col[1], col[2], 0.55F, 0F);
            strip(c, end, 0.08D, 0.02D, col[0], col[1], 0.85F, 0F);
            glow(c, 0.7D * flicker, col[1], 0.75F);
            glow(c, 0.26D, col[0], 1F);
            star(c, 0.08D, 0.6D * flicker, 6, id * 31L, time * 0.2F, col[0], 0.6F);
        }
    }

    /** A blast bursting: a flash, a sphere of shocked air, spikes of light. */
    public static class Burst extends FxRenderer.Fx {
        final Vec3d at;
        final double radius;
        final float[][] col;
        final long seed;

        public Burst(Vec3d at, double radius, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.radius = radius;
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            Vec3d c = at.subtract(camera);
            float flash = Math.max(0F, 1F - p * 2.5F);
            glow(c, radius * (0.5D + flash), col[0], flash);
            glow(c, radius * 1.5D, col[1], 0.5F * fade);
            double grow = 1D - Math.pow(1D - p, 3D);
            ring(c, UP, radius * grow, 0.3D, col[1], 0.7F * fade);
            ring(c, c.normalize(), radius * 1.1D * grow, 0.35D, col[0], 0.5F * fade);
            star(c, radius * 0.1D, radius * (0.8D + p), 10, seed, 0F, col[2], 0.7F * fade);
        }
    }

    /** Tearing off: rings of shocked air racing out round where it left, and streaks of displaced air behind. */
    public static class Boom extends FxRenderer.Fx {
        final Vec3d at, dir;
        final float[][] col;
        final long seed;

        public Boom(Vec3d at, Vec3d dir, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.dir = dir.lengthSquared() < 1.0E-6 ? UP : dir.normalize();
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float fade = 1F - p;
            Vec3d c = at.subtract(camera);
            double grow = 1D - Math.pow(1D - p, 3D);
            ring(c, dir, 0.5D + 4.5D * grow, 0.3D + 0.5D * grow, col[0], 0.8F * fade * fade);
            ring(c.subtract(dir.scale(1.2D * grow)), dir, 0.4D + 3.2D * grow, 0.5D, col[1], 0.55F * fade);
            ring(c.subtract(dir.scale(2.4D * grow)), dir, 0.3D + 2.0D * grow, 0.4D, col[2], 0.4F * fade);
            if (p < 0.35F) {
                float f = 1F - p / 0.35F;
                glow(c, 2D * f + 0.3D, col[0], 0.8F * f);
            }
            Random rand = new Random(seed);
            Vec3d[] base = basis(dir);
            for (int i = 0; i < 12; i++) {
                double a = rand.nextDouble() * Math.PI * 2D;
                double r = 0.4D + rand.nextDouble() * 1.2D;
                Vec3d off = base[0].scale(Math.cos(a) * r).add(base[1].scale(Math.sin(a) * r));
                double len = (1.5D + rand.nextDouble() * 4D) * grow;
                Vec3d s = c.add(off.scale(1D + grow * 1.5D));
                strip(s, s.subtract(dir.scale(len)).add(off.scale(grow)), 0.06D, col[1], 0.6F * fade);
            }
        }
    }

    // ------------------------------------------------------------------ its own light, every frame

    /**
     * A synthezoid's own light, drawn afresh each frame: the stone burning in its brow (brighter as its power rises,
     * spiking past full), the cold shimmer standing off it while it is out of phase, the dark weight pooling under it
     * while it is dense, and the heat of it in a dash.
     */
    public static class Aura extends FxRenderer.Fx {
        final EntitySynthezoid s;

        public Aura(EntitySynthezoid s) {
            super(1);
            this.s = s;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float[][] col = palette(s.palette());
            float power = s.prevPower + (s.power - s.prevPower) * partialTicks;
            float time = s.ticksExisted + partialTicks;
            Vec3d base = feet(s, partialTicks).subtract(camera);
            if (s.stone() != null && !s.isProjecting() && !s.isInvisible()) {
                Vec3d brow = anchor(s, 0, partialTicks).subtract(camera);
                float flicker = 0.85F + 0.15F * MathHelper.sin(time * 0.7F);
                glow(brow, 0.08D + 0.08D * power, col[0], 0.8F * flicker);
                glow(brow, 0.25D + 0.35D * power, col[1], (0.25F + 0.3F * power) * flicker);
                if (power > 0.9F) {
                    star(brow, 0.03D, 0.25D + 0.35D * (power - 0.9F) * 3D, 6, s.getEntityId(), time * 0.04F, col[0], 0.5F * (power - 0.9F) * 3F);
                }
            }
            if (s.isPhasing()) {
                // Standing off it, cold, in bands that drift up its body.
                for (int i = 0; i < 4; i++) {
                    double y = ((time * 0.04D + i * 0.25D) % 1D) * 2.0D;
                    ring(base.add(0D, y, 0D), UP, 0.45D + 0.08D * Math.sin(time * 0.3D + i), 0.08D, ICE, 0.35F * (float) Math.sin(y / 2.0D * Math.PI));
                }
                glow(base.add(0D, 1.0D, 0D), 1.3D, ICE, 0.12F);
            }
            if (s.isDense()) {
                ring(base.add(0D, 0.05D, 0D), UP, 0.8D + 0.15D * Math.sin(time * 0.5D), 0.25D, col[2], 0.55F);
                glow(base.add(0D, 0.9D, 0D), 1.0D, col[2], 0.25F);
            }
            if (s.isStreaking() || power > 1.05F) {
                glow(base.add(0D, 1.1D, 0D), 0.9D + 0.6D * power, col[1], 0.12F * power);
            }
        }
    }

    // ------------------------------------------------------------------ the stones' own powers

    /**
     * Someone held in a synthezoid's stone's power, for as long as it holds them, drawn between the two of them each
     * frame: the Soul Stone's fire drawn out of them up to its brow; the Reality Stone's Aether coiled round them; the
     * Time Stone's rings, a gyroscope round them, turning slower and slower; the Mind Stone's halo on their head and
     * thought running down to it; the Space Stone's rift opening under them; the Power Stone's arcs crawling over the
     * one gathering it. Lets go as soon as the synthezoid isn't using it any more.
     */
    public static class Grip extends FxRenderer.Fx {
        final int owner, held, stone;
        final long seed;

        public Grip(int owner, int held, int stone, int ticks, long seed) {
            super(ticks);
            this.owner = owner;
            this.held = held;
            this.stone = stone;
            this.seed = seed;
        }

        @Override
        public boolean isDead() {
            if (super.isDead()) {
                return true;
            }
            Entity e = entity(owner);
            if (age <= 3) {
                return false;
            }
            if (!(e instanceof EntitySynthezoid)) {
                return true;
            }
            EntitySynthezoid.State state = ((EntitySynthezoid) e).getState();
            return state != EntitySynthezoid.State.SIGNATURE && state != EntitySynthezoid.State.TECHNIQUE;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            Entity me = entity(owner), them = entity(held);
            if (!(me instanceof EntitySynthezoid) || them == null) {
                return;
            }
            EntitySynthezoid s = (EntitySynthezoid) me;
            float[][] col = palette(s.palette());
            float p = progress(partialTicks);
            float time = age + partialTicks;
            float in = Math.min(1F, time / 5F) * (1F - Math.max(0F, p - 0.85F) / 0.15F);
            Vec3d brow = anchor(s, 0, partialTicks).subtract(camera);
            Vec3d feet = feet(them, partialTicks).subtract(camera);
            double h = them.height, w = Math.max(0.6D, them.width);
            Vec3d body = feet.add(0D, h * 0.55D, 0D);
            boolean self = me == them;
            switch (EnumInfinityStone.values()[MathHelper.clamp(stone, 0, 5)]) {
                case SOUL:
                    soul(brow, body, w, h, col, time, in);
                    break;
                case REALITY:
                    reality(brow, feet, body, w, h, col, time, in);
                    break;
                case TIME:
                    time(body, w, h, col, time, p, in);
                    break;
                case MIND:
                    mind(brow, feet.add(0D, h, 0D), body, w, col, time, in);
                    break;
                case SPACE:
                    space(feet, body, w, h, col, time, p, in);
                    break;
                case POWER:
                    power(self ? brow : body, col, time, p, in);
                    break;
                default:
                    break;
            }
        }

        /** Their soul drawn out of them: flames of it streaming up to its brow, and their outline burning. */
        private void soul(Vec3d brow, Vec3d body, double w, double h, float[][] col, float time, float in) {
            Vec3d axis = brow.subtract(body);
            double length = axis.length();
            if (length < 1.0E-3D) {
                return;
            }
            Vec3d d = axis.normalize();
            Vec3d[] base = basis(d);
            Random r = new Random(seed);
            for (int i = 0; i < 7; i++) {
                double speed = 0.05D + r.nextDouble() * 0.04D, phase = r.nextDouble() * Math.PI * 2D;
                double q = (r.nextDouble() + time * speed) % 1D;
                Vec3d last = null;
                for (int k = 0; k < 5; k++) {
                    double at = Math.max(0D, q - k * 0.04D);
                    // Bowed out in the middle, as if dragged.
                    double sway = Math.sin(at * Math.PI) * (0.5D + 0.3D * Math.sin(time * 0.1D + i));
                    double angle = phase + at * 4D + time * 0.05D;
                    Vec3d pt = body.add(d.scale(length * at)).add(base[0].scale(Math.cos(angle) * sway)).add(base[1].scale(Math.sin(angle) * sway));
                    float f = in * nearBeam(pt) * (1F - k / 5F) * (float) Math.sin(Math.max(0.05D, at) * Math.PI * 0.95D + 0.1D);
                    if (k == 0) {
                        glow(pt, 0.18D, col[0], 0.75F * f);
                        glow(pt, 0.45D, col[1], 0.3F * f);
                    } else {
                        strip(last, pt, 0.12D * (1D - k / 6D), 0.12D * (1D - (k + 1) / 6D), col[1], col[2], 0.55F * f, 0.4F * f);
                    }
                    last = pt;
                }
            }
            // Their outline, burning off them.
            Random lick = new Random(seed + (long) Math.floor(time / 2F) * 31L);
            for (int k = 0; k < 9; k++) {
                double a = lick.nextDouble() * Math.PI * 2D;
                Vec3d root = body.add(Math.cos(a) * w * 0.55D, (lick.nextDouble() - 0.5D) * h * 0.9D, Math.sin(a) * w * 0.55D);
                Vec3d tip = root.add(0D, 0.35D + lick.nextDouble() * 0.5D, 0D);
                strip(root, tip, 0.16D, 0.0D, col[1], col[2], 0.5F * in, 0F);
            }
            glow(body, w * 1.4D, col[2], 0.25F * in);
        }

        /** The Aether: dark ribbons coiled round them, tightening, more of it welling up out of the ground. */
        private void reality(Vec3d brow, Vec3d feet, Vec3d body, double w, double h, float[][] col, float time, float in) {
            double squeeze = 1D - 0.35D * Math.min(1D, time / 30D);
            for (int ribbon = 0; ribbon < 3; ribbon++) {
                Vec3d last = null;
                double lastW = 0D;
                int steps = 22;
                for (int k = 0; k <= steps; k++) {
                    double q = k / (double) steps;
                    double angle = ribbon * Math.PI * 2D / 3D + q * Math.PI * 4D + time * (0.12D + ribbon * 0.03D);
                    double r = w * (0.75D + 0.2D * Math.sin(q * 9D + time * 0.2D + ribbon)) * squeeze;
                    Vec3d pt = feet.add(Math.cos(angle) * r, q * h * 1.1D, Math.sin(angle) * r);
                    double wide = 0.05D + 0.08D * (0.5D + 0.5D * Math.sin(q * 11D - time * 0.3D + ribbon * 2D));
                    if (last != null) {
                        strip(last, pt, lastW * 1.8D, wide * 1.8D, col[2], col[2], 0.6F * in, 0.6F * in);
                        strip(last, pt, lastW * 0.4D, wide * 0.4D, col[1], col[1], 0.6F * in, 0.6F * in);
                    }
                    last = pt;
                    lastW = wide;
                }
            }
            // Tendrils up out of the ground to them.
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2D / 5D + Math.sin(time * 0.07D + k) * 0.4D;
                Vec3d root = feet.add(Math.cos(a) * 2.2D, 0.05D, Math.sin(a) * 2.2D);
                Vec3d mid = root.add(body.subtract(root).scale(0.5D)).add(0D, 0.6D + 0.2D * Math.sin(time * 0.2D + k), 0D);
                strip(root, mid, 0.22D, 0.14D, col[2], col[2], 0.55F * in, 0.5F * in);
                strip(mid, body, 0.14D, 0.04D, col[2], col[1], 0.5F * in, 0.4F * in);
            }
            ring(feet.add(0D, 0.06D, 0D), UP, 2.2D, 0.3D, col[2], 0.45F * in);
            // And a thread of it back to its hand, the brow, holding them.
            strip(brow, body, 0.05D, 0.08D, col[1], col[2], 0.35F * in * nearBeam(brow), 0.5F * in);
        }

        /** Time stopped round them: three rings turning about them on their own axes, slowing to a standstill. */
        private void time(Vec3d body, double w, double h, float[][] col, float time, float p, float in) {
            // Fast at first, almost still by the end.
            double turn = (1D - Math.pow(1D - Math.min(1D, time / 40D), 2D)) * 6D;
            double radius = Math.max(w, h * 0.6D) + 0.3D;
            for (int i = 0; i < 3; i++) {
                double tilt = i * Math.PI / 3D + turn * (i == 1 ? -1D : 1D) * (0.6D + i * 0.25D);
                Vec3d normal = new Vec3d(Math.sin(tilt), Math.cos(tilt) * Math.cos(i * 1.1D), Math.cos(tilt) * Math.sin(i * 1.1D)).normalize();
                ring(body, normal, radius * (1D + i * 0.12D), 0.07D, col[1], 0.6F * in);
                ring(body, normal, radius * (1D + i * 0.12D), 0.22D, col[2], 0.2F * in);
            }
            // A clock's face under them, its hand sweeping round.
            Vec3d floor = body.add(0D, -h * 0.55D + 0.06D, 0D);
            ring(floor, UP, radius + 0.4D, 0.12D, col[1], 0.5F * in);
            for (int k = 0; k < 12; k++) {
                double a = k * Math.PI / 6D;
                Vec3d o = new Vec3d(Math.cos(a), 0D, Math.sin(a));
                strip(floor.add(o.scale(radius + 0.15D)), floor.add(o.scale(radius + 0.55D)), k % 3 == 0 ? 0.12D : 0.05D, col[0], 0.6F * in);
            }
            double hand = -turn * 1.3D;
            strip(floor, floor.add(Math.cos(hand) * radius, 0D, Math.sin(hand) * radius), 0.08D, col[0], 0.7F * in);
            glow(body, radius * 1.3D, col[2], 0.15F * in);
        }

        /** Its thought, in their head: a halo turning on it, and bright pulses running from its brow to it. */
        private void mind(Vec3d brow, Vec3d head, Vec3d body, double w, float[][] col, float time, float in) {
            Vec3d axis = head.subtract(brow);
            double length = axis.length();
            for (int i = 0; i < 3; i++) {
                double y = 0.15D + i * 0.12D;
                ring(head.add(0D, -0.25D + y, 0D), UP, w * 0.55D + 0.15D * Math.sin(time * 0.25D + i * 2D), 0.04D, col[0], 0.7F * in);
            }
            star(head.add(0D, 0.1D, 0D), 0.05D, 0.6D, 6, seed, time * 0.08F, col[1], 0.5F * in);
            glow(head, 0.6D, col[1], 0.35F * in);
            if (length > 1.0E-3D) {
                Vec3d d = axis.normalize();
                strip(brow, head, 0.03D, 0.03D, col[0], col[1], 0.3F * in * nearBeam(brow), 0.4F * in);
                for (int k = 0; k < 3; k++) {
                    double q = (time * 0.06D + k / 3D) % 1D;
                    Vec3d pt = brow.add(d.scale(length * q));
                    glow(pt, 0.2D, col[0], 0.7F * in * nearBeam(pt));
                    ring(pt, d, 0.25D, 0.03D, col[1], 0.5F * in * nearBeam(pt));
                }
            }
            for (int k = 0; k < 3; k++) {
                // Ripples off them, as through a mind.
                float wave = (float) ((time * 0.05D + k / 3D) % 1D);
                ring(body, UP, w * 0.5D + wave * 1.6D, 0.05D, col[1], 0.45F * in * (1F - wave));
            }
        }

        /** The floor out from under them: a rift opening, stars in it, the rim turning; a second one in the sky. */
        private void space(Vec3d feet, Vec3d body, double w, double h, float[][] col, float time, float p, float in) {
            double open = Math.min(1D, time / 10D) * (1.2D + w * 0.5D);
            Vec3d c = feet.add(0D, 0.07D, 0D);
            flat(c, open, col[2], 0.55F * in);
            ring(c, UP, open, 0.18D, col[1], 0.8F * in);
            ring(c, UP, open * 0.6D, 0.06D, col[0], 0.5F * in);
            for (int k = 0; k < 6; k++) {
                double a = time * 0.15D + k * Math.PI / 3D;
                Vec3d p0 = c.add(Math.cos(a) * open * 1.1D, 0D, Math.sin(a) * open * 1.1D);
                Vec3d p1 = c.add(Math.cos(a + 0.6D) * open * 1.1D, 0D, Math.sin(a + 0.6D) * open * 1.1D);
                strip(p0, p1, 0.1D, col[1], 0.6F * in);
            }
            Random stars = new Random(seed);
            for (int k = 0; k < 14; k++) {
                double a = stars.nextDouble() * Math.PI * 2D, r = Math.sqrt(stars.nextDouble()) * open * 0.9D;
                float twinkle = 0.5F + 0.5F * MathHelper.sin(time * 0.4F + k * 1.7F);
                glow(c.add(Math.cos(a) * r, 0.02D, Math.sin(a) * r), 0.06D, col[0], 0.8F * in * twinkle);
            }
            // Space folding in round them as it takes them.
            for (int k = 0; k < 3; k++) {
                float q = (float) ((time * 0.08D + k / 3D) % 1D);
                ring(body.add(0D, -h * 0.5D * q, 0D), UP, (w + 1.2D) * (1D - q), 0.05D, col[1], 0.5F * in * q);
            }
        }

        /** Gathering it: arcs crawling over it, snapping out and back. */
        private void power(Vec3d c, float[][] col, float time, float p, float in) {
            Random r = new Random(seed + (long) Math.floor(time) * 7919L);
            double reach = 1.2D + p * 1.6D;
            for (int k = 0; k < 6; k++) {
                Vec3d last = c;
                Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
                for (int s = 1; s <= 4; s++) {
                    Vec3d next = c.add(dir.scale(reach * s / 4D)).add(r.nextGaussian() * 0.18D, r.nextGaussian() * 0.18D, r.nextGaussian() * 0.18D);
                    strip(last, next, 0.06D, col[0], 0.85F * in);
                    strip(last, next, 0.22D, col[1], 0.3F * in);
                    last = next;
                }
            }
            glow(c, 0.6D + p * 1.4D, col[0], 0.6F * in);
            glow(c, 1.5D + p * 2.5D, col[1], 0.3F * in);
            ring(c, UP, 0.8D + p * 1.5D, 0.06D, col[1], 0.5F * in);
        }
    }

    /**
     * The Power Stone let go: a sphere of it bursting out, rings racing out round it on every side, lightning flung to
     * the edge of it, and its heart white for a moment.
     */
    public static class Nova extends FxRenderer.Fx {
        final Vec3d at;
        final double reach;
        final float[][] col;
        final long seed;

        public Nova(Vec3d at, double reach, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.reach = reach;
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            Vec3d c = at.subtract(camera);
            double grow = 1D - Math.pow(1D - Math.min(1D, p * 2.2D), 3D);
            double r = reach * grow;
            float fade = 1F - p;
            // The shell, as rings of latitude and longitude.
            for (int i = -3; i <= 3; i++) {
                double lat = i * Math.PI / 8D;
                ring(c.add(0D, Math.sin(lat) * r, 0D), UP, Math.cos(lat) * r, 0.25D, col[1], 0.4F * fade * fade);
            }
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 4D + p * 0.6D;
                ring(c, new Vec3d(Math.cos(a), 0D, Math.sin(a)), r, 0.2D, col[2], 0.35F * fade * fade);
            }
            ring(c, UP, r * 1.15D, 0.6D, col[0], 0.6F * fade);
            float flash = Math.max(0F, 1F - p * 4F);
            glow(c, 2D + r * 0.8D * flash, col[0], flash);
            glow(c, r * 0.9D, col[1], 0.3F * fade);
            // Lightning flung out to the edge.
            Random rand = new Random(seed + (long) Math.floor((age + partialTicks) / 2F) * 131L);
            for (int k = 0; k < 10; k++) {
                Vec3d dir = new Vec3d(rand.nextGaussian(), rand.nextGaussian() * 0.5D, rand.nextGaussian()).normalize();
                Vec3d last = c;
                for (int s = 1; s <= 6; s++) {
                    Vec3d next = c.add(dir.scale(r * s / 6D)).add(rand.nextGaussian() * 0.3D, rand.nextGaussian() * 0.3D, rand.nextGaussian() * 0.3D);
                    strip(last, next, 0.08D, col[0], 0.9F * fade);
                    strip(last, next, 0.3D, col[1], 0.3F * fade);
                    last = next;
                }
            }
        }
    }

    /** A Space Stone portal, a moment open: its rim turning, the dark of space in it, stars, and it closing again. */
    public static class Portal extends FxRenderer.Fx {
        final Vec3d at, normal;
        final float[][] col;
        final long seed;

        public Portal(Vec3d at, Vec3d normal, float[][] col, int ticks, long seed) {
            super(ticks);
            this.at = at;
            this.normal = normal.lengthSquared() < 1.0E-6D ? UP : normal.normalize();
            this.col = col;
            this.seed = seed;
        }

        @Override
        void render(Vec3d camera, float partialTicks) {
            float p = progress(partialTicks);
            float time = age + partialTicks;
            double r = 0.75D * Math.min(1D, time / 2.5D) * (1D - Math.max(0D, p - 0.6D) / 0.4D);
            if (r < 0.02D) {
                return;
            }
            Vec3d c = at.subtract(camera);
            Vec3d[] base = basis(normal);
            for (int i = 0; i < 3; i++) {
                ring(c, normal, r * (0.2D + 0.25D * i), r * 0.22D, col[2], 0.4F);
            }
            ring(c, normal, r, 0.12D, col[1], 0.85F);
            ring(c, normal, r * 0.72D, 0.05D, col[0], 0.6F);
            for (int k = 0; k < 5; k++) {
                double a = time * 0.3D + k * Math.PI * 2D / 5D;
                Vec3d p0 = c.add(base[0].scale(Math.cos(a) * r * 1.15D)).add(base[1].scale(Math.sin(a) * r * 1.15D));
                Vec3d p1 = c.add(base[0].scale(Math.cos(a + 0.7D) * r * 1.15D)).add(base[1].scale(Math.sin(a + 0.7D) * r * 1.15D));
                strip(p0, p1, 0.07D, col[1], 0.7F);
            }
            Random stars = new Random(seed);
            for (int k = 0; k < 8; k++) {
                double a = stars.nextDouble() * Math.PI * 2D, d = Math.sqrt(stars.nextDouble()) * r * 0.8D;
                Vec3d s = c.add(base[0].scale(Math.cos(a) * d)).add(base[1].scale(Math.sin(a) * d));
                glow(s, 0.05D, col[0], 0.8F * (0.5F + 0.5F * MathHelper.sin(time * 0.6F + k)));
            }
            glow(c, r * 1.4D, col[1], 0.3F);
        }
    }
}
