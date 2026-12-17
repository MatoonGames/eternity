package com.matoon.eternity.client.render;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * How the Regeneration Cradle prints a body line by line, as the films' cradle does: every box of the body is drawn
 * first as its own edges and then as circuitry across its faces (a chamfered panel outline, runs of trace bent at 45
 * degrees ending in pads), each line crawling out from a white-hot pen just behind the scan; sweeping back, fibres run
 * down the length of every part as the muscle is laid; and the skin closes over the circuits, which flare once and
 * stay faintly lit beneath it.
 * <p>
 * The lines are generated once per box (seeded by its size) in the box's own space, so they follow the body however it
 * lies or twitches; each frame they are placed through the box's pose. Each line knows, from where its points fall
 * along the bed, when the scan reaches it; it then draws itself over a time proportional to its length, so a line
 * running against the sweep still crawls from its start. Everything goes into one batch of quads, drawn once.
 * <p>
 * The body's own layers (the light lattice, the muscle, the skin) are cut at the scan's plane by GL clip planes
 * ({@link EternityRenderTypes#clip}), so each is laid down exactly where the gantry has passed, and {@link #slice}
 * lights the cut where it crosses each box.
 */
@SideOnly(Side.CLIENT)
final class CradlePrint {

    static final int EDGE = 0, PANEL = 1, CIRCUIT = 2, FIBRE = 3;
    /** How far off each box's surface the lines sit, in pixels, so the skin cannot swallow them. */
    private static final float LIFT = 0.07F;
    /** How much of the scan's travel (pixels) a pixel of line takes to draw. */
    private static final float PEN = 0.3F;
    /** How long a freshly drawn line stays white-hot, in pixels of the scan's travel. */
    private static final float HEAT = 1.6F;

    private CradlePrint() {
    }

    /** A line of the print, in its box's own space (pixels). */
    static final class Trace {
        final int kind;
        final float[][] points;
        /** How far along the line each point is. */
        final float[] arc;
        /** How long after the scan reaches it the line starts, and its own seed for flicker and packets. */
        final float delay, seed;
        /** Whether it ends in a pad. */
        final boolean pad;

        Trace(int kind, List<float[]> points, float delay, float seed, boolean pad) {
            this.kind = kind;
            this.points = points.toArray(new float[0][]);
            this.delay = delay;
            this.seed = seed;
            this.pad = pad;
            arc = new float[this.points.length];
            for (int i = 1; i < arc.length; i++) {
                float[] a = this.points[i - 1], b = this.points[i];
                arc[i] = arc[i - 1] + (float) Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
            }
        }

        float length() {
            return arc[arc.length - 1];
        }
    }

    /** Each box's lines, grown once. The boxes are dropped with their model when the renderer goes. */
    private static final Map<ModelBox, List<Trace>> TRACES = Collections.synchronizedMap(new WeakHashMap<ModelBox, List<Trace>>());

    /** A box's lines; {@code inflate} is how far its faces are drawn out past its size (the box does not keep it). */
    static List<Trace> traces(ModelBox box, float inflate) {
        List<Trace> lines = TRACES.get(box);
        if (lines == null) {
            lines = grow(box, inflate);
            TRACES.put(box, lines);
        }
        return lines;
    }

    // ------------------------------------------------------------------ growing the lines

    private static List<Trace> grow(ModelBox c, float inflate) {
        float[] lo = {c.posX1 - inflate, c.posY1 - inflate, c.posZ1 - inflate}, hi = {c.posX2 + inflate, c.posY2 + inflate, c.posZ2 + inflate};
        Random rand = new Random(Float.floatToIntBits(c.posX1) * 31L + Float.floatToIntBits(c.posY1) * 961L
                + Float.floatToIntBits(c.posZ1) * 29791L + Float.floatToIntBits(c.posX2 + 2.0F * c.posY2 + 3.0F * c.posZ2));
        List<Trace> out = new ArrayList<>();
        // Its edges, just outside it: the lattice it is first drawn as.
        for (int axis = 0; axis < 3; axis++) {
            if (hi[axis] - lo[axis] < 0.05F) {
                continue;
            }
            int a = (axis + 1) % 3, b = (axis + 2) % 3;
            for (int i = 0; i < 4; i++) {
                float[] p0 = new float[3], p1 = new float[3];
                p0[a] = p1[a] = (i & 1) == 0 ? lo[a] - LIFT : hi[a] + LIFT;
                p0[b] = p1[b] = (i & 2) == 0 ? lo[b] - LIFT : hi[b] + LIFT;
                // Half the edges are drawn from the other end, as a pen would go round.
                boolean back = rand.nextBoolean();
                p0[axis] = back ? hi[axis] : lo[axis];
                p1[axis] = back ? lo[axis] : hi[axis];
                out.add(new Trace(EDGE, Arrays.asList(p0, p1), rand.nextFloat() * 0.8F, rand.nextFloat(), false));
            }
        }
        // Its faces.
        for (int axis = 0; axis < 3; axis++) {
            for (int side = 0; side < 2; side++) {
                final int a = (axis + 1) % 3, b = (axis + 2) % 3;
                float wa = hi[a] - lo[a], wb = hi[b] - lo[b];
                if (wa < 1.5F || wb < 1.5F) {
                    continue;
                }
                final int normal = axis;
                final float level = side == 0 ? lo[axis] - LIFT : hi[axis] + LIFT;
                Face face = (u, v) -> {
                    float[] p = new float[3];
                    p[normal] = level;
                    p[a] = lo[a] + u;
                    p[b] = lo[b] + v;
                    return p;
                };
                face(out, rand, face, wa, wb);
            }
        }
        return out;
    }

    private interface Face {
        float[] at(float u, float v);
    }

    /** One face's panel, its runs of circuit and its fibres. */
    private static void face(List<Trace> out, Random rand, Face face, float wa, float wb) {
        float small = Math.min(wa, wb);
        // The panel: an inset outline with its corners cut.
        if (small >= 3.0F && rand.nextFloat() < 0.8F) {
            float i = 0.5F, ch = Math.min(1.2F, small * 0.2F);
            float[][] uv = {{i + ch, i}, {wa - i - ch, i}, {wa - i, i + ch}, {wa - i, wb - i - ch}, {wa - i - ch, wb - i},
                    {i + ch, wb - i}, {i, wb - i - ch}, {i, i + ch}, {i + ch, i}};
            // Starting from any corner.
            int from = rand.nextInt(8);
            List<float[]> pts = new ArrayList<>();
            for (int k = 0; k <= 8; k++) {
                float[] p = uv[(from + k) % 8];
                pts.add(face.at(p[0], p[1]));
            }
            out.add(new Trace(PANEL, pts, 0.4F + rand.nextFloat() * 1.2F, rand.nextFloat(), false));
        }
        // Runs of circuit: in from an edge, a bend at 45 degrees, on again, a pad.
        int runs = MathHelper.clamp((int) (wa * wb / 9.0F), 1, 4);
        for (int r = 0; r < runs; r++) {
            boolean alongA = rand.nextBoolean();
            float along = alongA ? wa : wb, across = alongA ? wb : wa;
            if (along < 2.0F || across < 1.6F) {
                continue;
            }
            boolean fromFar = rand.nextBoolean();
            float c = 0.6F + rand.nextFloat() * (across - 1.2F);
            float s = 0.0F;
            List<float[]> run = new ArrayList<>();
            run.add(new float[]{s, c});
            s = Math.min(along - 0.6F, s + along * (0.2F + rand.nextFloat() * 0.3F));
            run.add(new float[]{s, c});
            float d = (rand.nextBoolean() ? 1.0F : -1.0F) * (0.6F + rand.nextFloat() * 1.2F);
            float c2 = MathHelper.clamp(c + d, 0.6F, across - 0.6F);
            float s2 = Math.min(along - 0.6F, s + Math.abs(c2 - c));
            if (s2 > s + 0.1F) {
                // As far across as it got before running out of length.
                c += Math.signum(c2 - c) * (s2 - s);
                s = s2;
                run.add(new float[]{s, c});
            }
            float s3 = Math.min(along - 0.6F, s + along * (0.1F + rand.nextFloat() * 0.3F));
            if (s3 > s + 0.1F) {
                run.add(new float[]{s3, c});
            }
            List<float[]> pts = new ArrayList<>();
            for (float[] p : run) {
                float u = fromFar ? along - p[0] : p[0];
                pts.add(alongA ? face.at(u, p[1]) : face.at(p[1], u));
            }
            out.add(new Trace(CIRCUIT, pts, 0.8F + rand.nextFloat() * 2.0F, rand.nextFloat(), true));
        }
        // Fibres down its length, slightly bowed, for the muscle.
        boolean alongA = wa >= wb;
        float along = alongA ? wa : wb, across = alongA ? wb : wa;
        int fibres = Math.min(4, (int) (across / 1.3F));
        if (along >= 2.0F) {
            for (int f = 0; f < fibres; f++) {
                float c = across * (f + 0.5F + (rand.nextFloat() - 0.5F) * 0.3F) / fibres;
                float bow = (rand.nextFloat() - 0.5F) * 0.5F;
                List<float[]> pts = new ArrayList<>();
                for (int k = 0; k <= 3; k++) {
                    float u = along * (0.06F + 0.88F * k / 3.0F);
                    float v = MathHelper.clamp(c + bow * MathHelper.sin(k * (float) Math.PI / 3.0F), 0.2F, across - 0.2F);
                    pts.add(alongA ? face.at(u, v) : face.at(v, u));
                }
                out.add(new Trace(FIBRE, pts, rand.nextFloat() * 1.5F, rand.nextFloat(), false));
            }
        }
    }

    // ------------------------------------------------------------------ placing them each frame

    /** A shown box this frame: the box, and its pose from pixels into the cradle's space and onto the camera. */
    static final class Box {
        final ModelBox cube;
        final float inflate;
        final Matrix4f bed, camera;

        Box(ModelBox cube, float inflate, Matrix4f bed, Matrix4f camera) {
            this.cube = cube;
            this.inflate = inflate;
            this.bed = bed;
            this.camera = camera;
        }

        ModelBox cube() {
            return cube;
        }

        float inflate() {
            return inflate;
        }
    }

    /**
     * Where a trace's points fall this frame: on the camera ({@code cam}, x y z per point) and along the bed
     * ({@code bz}, the cradle's pixels from the foot).
     */
    static final class Placed {
        float[] cam = new float[48], bz = new float[16];
        int n;
        private final Point3f v = new Point3f();

        void place(Box box, Trace trace) {
            n = trace.points.length;
            if (bz.length < n) {
                bz = new float[n];
                cam = new float[n * 3];
            }
            for (int i = 0; i < n; i++) {
                float[] p = trace.points[i];
                v.set(p[0], p[1], p[2]);
                box.bed.transform(v);
                bz[i] = v.z * 16.0F;
                v.set(p[0], p[1], p[2]);
                box.camera.transform(v);
                cam[i * 3] = v.x;
                cam[i * 3 + 1] = v.y;
                cam[i * 3 + 2] = v.z;
            }
        }
    }

    /** How far a point at bz is under a layer laid by a sweep now at {@code sweep} ({@code sign}: +1 up the bed), 0 to 1. */
    static float covered(float bz, float sweep, float sign) {
        return MathHelper.clamp((sweep - sign * bz) / 1.5F, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------ drawing them, in one batch

    /** Quads of light, gathered and drawn as one. */
    static final class Batch {
        private BufferBuilder buffer;

        void begin() {
            buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        }

        void draw() {
            Tessellator.getInstance().draw();
            buffer = null;
        }

        /** A camera-facing soft line, brightest down its middle, changing colour and brightness along it. */
        void line(float ax, float ay, float az, float bx, float by, float bz, float width, float[] ca, float alphaA, float[] cb, float alphaB) {
            float fade = WarlockFx.nearFade(Math.sqrt(ax * ax + ay * ay + az * az));
            alphaA = Math.min(1.0F, alphaA * fade);
            alphaB = Math.min(1.0F, alphaB * fade);
            if (alphaA <= 0.004F && alphaB <= 0.004F) {
                return;
            }
            // Across the line and the eye: half (a + b) cross (b - a).
            float dx = bx - ax, dy = by - ay, dz = bz - az, mx = (ax + bx) * 0.5F, my = (ay + by) * 0.5F, mz = (az + bz) * 0.5F;
            float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
            float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1.0E-7F) {
                return;
            }
            sx *= width / len;
            sy *= width / len;
            sz *= width / len;
            for (int half = -1; half <= 1; half += 2) {
                buffer.pos(ax + sx * half, ay + sy * half, az + sz * half).color(ca[0], ca[1], ca[2], 0.0F).endVertex();
                buffer.pos(ax, ay, az).color(ca[0], ca[1], ca[2], alphaA).endVertex();
                buffer.pos(bx, by, bz).color(cb[0], cb[1], cb[2], alphaB).endVertex();
                buffer.pos(bx + sx * half, by + sy * half, bz + sz * half).color(cb[0], cb[1], cb[2], 0.0F).endVertex();
            }
        }

        void line(float[] p, int a, int b, float width, float[] ca, float alphaA, float[] cb, float alphaB) {
            line(p[a * 3], p[a * 3 + 1], p[a * 3 + 2], p[b * 3], p[b * 3 + 1], p[b * 3 + 2], width, ca, alphaA, cb, alphaB);
        }

        /** A soft point of light facing the camera: an octagon, bright in its middle. */
        void dot(float x, float y, float z, float radius, float[] col, float alpha) {
            float dist = (float) Math.sqrt(x * x + y * y + z * z);
            alpha = Math.min(1.0F, alpha * WarlockFx.nearFade(dist));
            if (alpha <= 0.004F || dist < 1.0E-4F) {
                return;
            }
            // Two directions across the line of sight.
            float nx = x / dist, ny = y / dist, nz = z / dist;
            float ux, uy, uz;
            if (Math.abs(ny) < 0.9F) {
                ux = nz;
                uy = 0.0F;
                uz = -nx;
            } else {
                ux = 0.0F;
                uy = -nz;
                uz = ny;
            }
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            float vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
            for (int q = 0; q < 4; q++) {
                buffer.pos(x, y, z).color(col[0], col[1], col[2], alpha).endVertex();
                for (int k = 0; k < 3; k++) {
                    double a = Math.PI * 2.0D * (q * 2 + k) / 8.0D;
                    float cu = (float) Math.cos(a) * radius, cv = (float) Math.sin(a) * radius;
                    buffer.pos(x + ux * cu + vx * cv, y + uy * cu + vy * cv, z + uz * cu + vz * cv).color(col[0], col[1], col[2], 0.0F).endVertex();
                }
            }
        }

        void dot(float[] p, int i, float radius, float[] col, float alpha) {
            dot(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], radius, col, alpha);
        }

        /** A flat polygon of light, its points around c, as quads fanned from c (c bright, the rim dimmer). */
        void fan(float[] c, List<float[]> rim, float[] col, float centre, float edge) {
            int n = rim.size();
            for (int i = 0; i < n; i += 2) {
                // An odd rim closes with a triangle: a quad with its last corner twice.
                float[] p0 = rim.get(i), p1 = rim.get((i + 1) % n), p2 = i + 2 <= n ? rim.get((i + 2) % n) : p1;
                buffer.pos(c[0], c[1], c[2]).color(col[0], col[1], col[2], centre).endVertex();
                buffer.pos(p0[0], p0[1], p0[2]).color(col[0], col[1], col[2], edge).endVertex();
                buffer.pos(p1[0], p1[1], p1[2]).color(col[0], col[1], col[2], edge).endVertex();
                buffer.pos(p2[0], p2[1], p2[2]).color(col[0], col[1], col[2], edge).endVertex();
            }
        }
    }

    /** How bright a trace is at a point, given how far along the bed it lies (how far it is covered, fading, flaring). */
    interface Shade {
        float alpha(float bz);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /**
     * Draws as much of a trace as a sweep now at {@code sweep} has drawn ({@code sign} +1 sweeping up the bed),
     * cooling from white to its colour; returns where its pen is, or null when it is not drawing.
     */
    static float[] trace(Batch batch, Trace trace, Placed at, float sweep, float sign, float width, float[] col, float[] hot,
                         float alpha, Shade shade) {
        float[] p = at.cam;
        float reach = Float.NEGATIVE_INFINITY;
        float prevT = 0.0F;
        for (int k = 0; k < at.n; k++) {
            reach = Math.max(reach, sign * at.bz[k]);
            float t = reach + trace.delay + PEN * trace.arc[k];
            if (k > 0) {
                if (sweep <= prevT) {
                    return null;
                }
                float f = Math.min(1.0F, (sweep - prevT) / Math.max(1.0E-4F, t - prevT));
                float heat0 = (float) Math.exp(-(sweep - prevT) / HEAT), heat1 = f < 1.0F ? 1.0F : (float) Math.exp(-(sweep - t) / HEAT);
                float bz0 = at.bz[k - 1], bz1 = lerp(f, at.bz[k - 1], at.bz[k]);
                float a0 = alpha * shade.alpha(bz0), a1 = alpha * shade.alpha(bz1);
                int i0 = (k - 1) * 3, i1 = k * 3;
                float ex = lerp(f, p[i0], p[i1]), ey = lerp(f, p[i0 + 1], p[i1 + 1]), ez = lerp(f, p[i0 + 2], p[i1 + 2]);
                float[] c0 = mix(col, hot, heat0), c1 = mix(col, hot, heat1);
                batch.line(p[i0], p[i0 + 1], p[i0 + 2], ex, ey, ez, width, c0, a0 * (1.0F + 1.5F * heat0), c1, a1 * (1.0F + 1.5F * heat1));
                if (heat0 > 0.05F || heat1 > 0.05F) {
                    // A fresh line still glowing round it.
                    batch.line(p[i0], p[i0 + 1], p[i0 + 2], ex, ey, ez, width * 4.0F, col, 0.3F * heat0 * a0, col, 0.3F * heat1 * a1);
                }
                if (f < 1.0F) {
                    batch.dot(ex, ey, ez, width * 5.0F, hot, 0.9F);
                    batch.dot(ex, ey, ez, width * 14.0F, col, 0.35F);
                    return new float[]{ex, ey, ez};
                }
                if (k == at.n - 1 && trace.pad) {
                    batch.dot(p, k, width * 3.5F, mix(col, hot, heat1), a1 * (1.0F + heat1));
                }
            }
            prevT = t;
        }
        return null;
    }

    static float[] mix(float[] a, float[] b, float t) {
        if (t <= 0.003F) {
            return a;
        }
        return new float[]{lerp(t, a[0], b[0]), lerp(t, a[1], b[1]), lerp(t, a[2], b[2])};
    }

    /**
     * Where the scan's plane, at {@code cut} pixels along the bed, crosses a box: its corners' crossings around their
     * middle, on the camera; null when it misses.
     */
    static List<float[]> slice(Box box, float cut) {
        ModelBox c = box.cube;
        float g = box.inflate;
        float[] lo = {c.posX1 - g, c.posY1 - g, c.posZ1 - g}, hi = {c.posX2 + g, c.posY2 + g, c.posZ2 + g};
        float[][] bed = new float[8][], cam = new float[8][];
        Point3f v = new Point3f();
        boolean below = false, above = false;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? lo[0] : hi[0], y = (i & 2) == 0 ? lo[1] : hi[1], z = (i & 4) == 0 ? lo[2] : hi[2];
            v.set(x, y, z);
            box.bed.transform(v);
            bed[i] = new float[]{v.x * 16.0F, v.y * 16.0F, v.z * 16.0F};
            v.set(x, y, z);
            box.camera.transform(v);
            cam[i] = new float[]{v.x, v.y, v.z};
            below |= bed[i][2] < cut;
            above |= bed[i][2] >= cut;
        }
        if (!below || !above) {
            return null;
        }
        List<float[]> out = new ArrayList<>();
        List<float[]> flat = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                int j = i | bit;
                if (j == i) {
                    continue;
                }
                float d0 = bed[i][2] - cut, d1 = bed[j][2] - cut;
                if ((d0 < 0.0F) == (d1 < 0.0F)) {
                    continue;
                }
                float f = d0 / (d0 - d1);
                out.add(new float[]{lerp(f, cam[i][0], cam[j][0]), lerp(f, cam[i][1], cam[j][1]), lerp(f, cam[i][2], cam[j][2])});
                flat.add(new float[]{lerp(f, bed[i][0], bed[j][0]), lerp(f, bed[i][1], bed[j][1])});
            }
        }
        // Around their middle, as they lie in the plane.
        float mx = 0.0F, my = 0.0F;
        for (float[] f : flat) {
            mx += f[0] / flat.size();
            my += f[1] / flat.size();
        }
        Integer[] order = new Integer[out.size()];
        final double[] angle = new double[out.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
            angle[i] = Math.atan2(flat.get(i)[1] - my, flat.get(i)[0] - mx);
        }
        Arrays.sort(order, (a, b) -> Double.compare(angle[a], angle[b]));
        List<float[]> sorted = new ArrayList<>();
        for (Integer i : order) {
            sorted.add(out.get(i));
        }
        return sorted;
    }
}
