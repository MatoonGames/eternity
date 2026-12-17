package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The core in the brow of a synthezoid with no stone, as White Vision's: a flat-topped diamond on a stem, a crystal cut
 * along the lines of a Y, sunk in a raised bezel of the body's metal (gold on Vision, pale on White Vision).
 * <ul>
 * <li>The crystal is a surface, not a picture: it rises to a ridge down its middle and falls away to the bezel, and
 * each little facet of it is lit by how it faces, so it reads as cut glass from any side.</li>
 * <li>Lit from within: cyan at its edges, white-hot along its ridge, breathing; the seams between its facets dark.</li>
 * <li>Light moves in it: pulses climb the stem into the diamond, motes of data wink on and off, and every few seconds
 * a sheen runs across it.</li>
 * <li>Its light spills: onto the bezel's inner walls, in a halo on the skin round it, and in a haze in front of it.</li>
 * </ul>
 * Drawn in the head's own pixels (y down, the face toward -z, the skin's front at z -4), where the empty setting was
 * ({@link ModelSynthezoid#bareBrow}).
 */
@SideOnly(Side.CLIENT)
public final class SynthCore {

    private static final ResourceLocation WHITE = new ResourceLocation(Eternity.MODID, "textures/models/synth_glasses.png");

    /** Its top edge, height and half-width, in pixels; the skin's front; the bezel's top; the crystal at its edges. */
    private static final float TOP = -6.95F, H = 2.3F, HW = 1.6F, SKIN = -4.0F, RIM = -4.44F, BED = -4.07F, RIDGE = 0.27F;
    /** The outline, in units of the half-width across and the height down, round from the top left. */
    private static final float[][] OUTLINE = {{-0.66F, 0F}, {0.66F, 0F}, {1F, 0.24F}, {0.29F, 0.72F}, {0.29F, 1F}, {-0.29F, 1F},
            {-0.29F, 0.72F}, {-1F, 0.24F}};
    /** The seams between the facets, as segments in the same units: the Y, the stem's sides, the bars across. */
    private static final float[][] SEAMS = {
            {-0.66F, 0F, -0.66F, 0.56F}, {0.66F, 0F, 0.66F, 0.56F},
            {-0.29F, 0F, -0.29F, 1F}, {0.29F, 0F, 0.29F, 1F},
            {-1F, 0.56F, 1F, 0.56F},
            {0F, 0.24F, 0F, 1F},
            {-0.4F, 0F, 0F, 0.44F}, {0.4F, 0F, 0F, 0.44F},
            {-0.29F, 0.08F, 0F, 0.24F}, {0.29F, 0.08F, 0F, 0.24F}};
    private static final int NX = 32, NY = 24;
    /** The seams' half-width, in pixels. */
    private static final float SEAM = 0.045F;

    private static final int DEEP = 0x1A8FD8, CYAN = 0x5EE6FF;
    private static final int FULL = EternityRenderTypes.FULL_BRIGHT;

    /** The outline and the bezel round it, in pixels: its inner edge, the edge of its flat top, its outer foot. */
    private static final float[][] IN, TOP_EDGE, OUT, HALO;
    /** The crystal's surface, at each corner of the grid. */
    private static final float[][] Z = new float[NX + 1][NY + 1];
    /** Which cells of the grid are any part inside, and which of those lie on a seam (both fixed). */
    private static final boolean[][] COVERS = new boolean[NX][NY], SEAMED = new boolean[NX][NY];

    static {
        IN = new float[OUTLINE.length][];
        for (int i = 0; i < OUTLINE.length; i++) {
            IN[i] = new float[]{OUTLINE[i][0] * HW, TOP + OUTLINE[i][1] * H};
        }
        TOP_EDGE = offset(IN, 0.13F);
        OUT = offset(IN, 0.26F);
        HALO = offset(IN, 0.95F);
        for (int i = 0; i <= NX; i++) {
            for (int j = 0; j <= NY; j++) {
                Z[i][j] = surface(-1F + 2F * i / NX, j / (float) NY);
            }
        }
        for (int i = 0; i < NX; i++) {
            for (int j = 0; j < NY; j++) {
                COVERS[i][j] = covers(i, j);
                float u = -1F + 2F * (i + 0.5F) / NX, v = (j + 0.5F) / NY;
                SEAMED[i][j] = seam(u * HW, TOP + v * H);
            }
        }
    }

    private SynthCore() {
    }

    /**
     * The core in the brow of {@code model}, as it is posed; the GL matrix at the model's root (as a layer finds it).
     * {@code power} is how brightly it burns (0 dark, 1 awake, a little past for a synthezoid at full power);
     * {@code flash} is a burst of white over it, as it ignites. {@code light} is packed (block | sky << 16).
     */
    public static void render(ModelSynthezoid model, Variant variant, int light, float time, float power, float flash) {
        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        // In the head's own pixels, as the setting is (1.20 did the same: the head's pose, then a pixel scale).
        model.bipedHead.postRender(0.0625F);
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        boolean gold = variant == Variant.VISION;
        int metal = gold ? 0xFFC79E48 : 0xFFD6DAE4, metalLit = gold ? 0xFFF2D68C : 0xFFFFFFFF, metalDark = gold ? 0xFF7A561A : 0xFF868CA0;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        Minecraft.getMinecraft().getTextureManager().bindTexture(WHITE);
        GlStateManager.enableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
        EternityRenderTypes.quads(b);
        bezel(b, light, metal, metalLit, metalDark);
        // The seams, and what is behind the light: dark glass.
        for (int i = 0; i < NX; i++) {
            for (int j = 0; j < NY; j++) {
                if (COVERS[i][j]) {
                    cell(b, i, j, 0.004F, 0xFF0A1824, light);
                }
            }
        }
        tess.draw();

        float breathe = 0.88F + 0.12F * MathHelper.sin(time * 0.09F);
        float p = Math.max(0F, power) * breathe;
        if (p + flash > 0.01F) {
            EternityRenderTypes.glow(WHITE);
            EternityRenderTypes.quads(b);
            crystal(b, time, p, flash);
            spill(b, Math.min(1.2F, p + flash));
            tess.draw();
        }
        GlStateManager.popMatrix();
        EternityRenderTypes.reset();
        before.restore();
    }

    // ------------------------------------------------------------------ the bezel

    private static void bezel(BufferBuilder vc, int light, int metal, int lit, int dark) {
        int k = IN.length;
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            float[] i0 = IN[a], i1 = IN[b], t0 = TOP_EDGE[a], t1 = TOP_EDGE[b], o0 = OUT[a], o1 = OUT[b];
            // Which way the edge faces: lit from above, shadowed below.
            float ex = i1[0] - i0[0], ey = i1[1] - i0[1];
            float up = -ex / (float) Math.sqrt(ex * ex + ey * ey);
            int face = up > 0.3F ? lit : up < -0.3F ? dark : metal;
            // The flat top, and the bevel down from it to the skin.
            quad(vc, i0[0], i0[1], RIM, i1[0], i1[1], RIM, t1[0], t1[1], RIM, t0[0], t0[1], RIM, metal == face ? metal : mix(metal, face, 0.5F), light);
            quad(vc, t0[0], t0[1], RIM, t1[0], t1[1], RIM, o1[0], o1[1], SKIN - 0.1F, o0[0], o0[1], SKIN - 0.1F, face, light);
            quad(vc, o0[0], o0[1], SKIN - 0.1F, o1[0], o1[1], SKIN - 0.1F, o1[0], o1[1], SKIN, o0[0], o0[1], SKIN, darker(face), light);
            // The inner wall down to the glass, in its shadow.
            quad(vc, i1[0], i1[1], RIM, i0[0], i0[1], RIM, i0[0], i0[1], BED + 0.02F, i1[0], i1[1], BED + 0.02F, darker(darker(dark)), light);
        }
    }

    // ------------------------------------------------------------------ the crystal

    private static void crystal(BufferBuilder vc, float time, float power, float flash) {
        // The sheen: a band of white across it, now and then.
        float sweep = (time % 110F) / 110F * 3.4F - 0.9F;
        for (int i = 0; i < NX; i++) {
            for (int j = 0; j < NY; j++) {
                if (!COVERS[i][j]) {
                    continue;
                }
                float u = -1F + 2F * (i + 0.5F) / NX, v = (j + 0.5F) / NY;
                float ridge = ridge(u, v);
                float b;
                if (SEAMED[i][j]) {
                    // The seams: grooves, faintly lit by the facets either side.
                    b = 0.3F + 0.15F * ridge;
                } else {
                    // How the facet faces: up and to the left, toward the light, is brighter.
                    float gx = (Z[i + 1][j] + Z[i + 1][j + 1] - Z[i][j] - Z[i][j + 1]) / (2F * 2F * HW / NX);
                    float gy = (Z[i][j + 1] + Z[i + 1][j + 1] - Z[i][j] - Z[i + 1][j]) / (2F * H / NY);
                    float len = (float) Math.sqrt(gx * gx + gy * gy + 1F);
                    float facing = (gx * -0.45F + gy * -0.6F + 0.66F) / len;
                    b = 0.4F + 0.5F * facing + 0.7F * ridge;
                    // Motes of data, winking.
                    int seed = i * 7349 + j * 9157;
                    float slot = time * 0.12F + hash(seed) * 9F;
                    if (hash(seed * 31 + (int) slot) > 0.9F) {
                        b += 0.45F * MathHelper.sin((slot - (int) slot) * (float) Math.PI);
                    }
                }
                // Pulses climbing the stem into the diamond, strongest down the middle.
                float climb = MathHelper.sin(v * 13F + time * 0.28F);
                b += 0.4F * climb * climb * climb * climb * climb * climb * Math.max(0F, 1F - Math.abs(u) * 1.6F) * (0.4F + 0.6F * v);
                float s = (u * 0.55F + v) - sweep;
                b += 1.1F * (float) Math.exp(-s * s / 0.012F);
                b = b * power + flash * 1.6F;
                cell(vc, i, j, 0F, colour(b), FULL);
            }
        }
    }

    /** Its light out of it: up the bezel's inner walls, a halo on the skin, a haze in front. */
    private static void spill(BufferBuilder vc, float power) {
        int k = IN.length;
        int wall = colour(0.42F * power), halo = colour(0.17F * power);
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            float[] i0 = IN[a], i1 = IN[b], o0 = OUT[a], o1 = OUT[b], h0 = HALO[a], h1 = HALO[b];
            // Slightly off the walls, from the glass up, fading.
            float[] w0 = toward(i0, 0.012F), w1 = toward(i1, 0.012F);
            fade(vc, w0[0], w0[1], BED, w1[0], w1[1], BED, wall, w1[0], w1[1], RIM + 0.15F, w0[0], w0[1], RIM + 0.15F, 0);
            fade(vc, o0[0], o0[1], SKIN - 0.03F, o1[0], o1[1], SKIN - 0.03F, halo, h1[0], h1[1], SKIN - 0.03F, h0[0], h0[1], SKIN - 0.03F, 0);
        }
        // The haze: two soft layers of light standing off the brow, wider the further out.
        float cx = 0F, cy = TOP + 0.45F * H;
        float[][] layers = {{-4.75F, 1.12F, 0.16F}, {-5.2F, 1.32F, 0.08F}};
        for (float[] layer : layers) {
            int centre = colour(layer[2] * power * 3F);
            for (int a = 0; a < k; a++) {
                int b = (a + 1) % k;
                float ax = cx + (IN[a][0] - cx) * layer[1], ay = cy + (IN[a][1] - cy) * layer[1];
                float bx = cx + (IN[b][0] - cx) * layer[1], by = cy + (IN[b][1] - cy) * layer[1];
                fade(vc, cx, cy, layer[0], cx, cy, layer[0], centre, bx, by, layer[0], ax, ay, layer[0], 0);
            }
        }
    }

    // ------------------------------------------------------------------ the shape

    /** How far in from its sides a point of it is, 0 at the bezel to 1 down its middle, easing off at its top and foot. */
    private static float ridge(float u, float v) {
        float across = MathHelper.clamp(1F - Math.abs(u) / halfWidth(v), 0F, 1F);
        float along = MathHelper.clamp(Math.min(v, 1F - v) / 0.12F, 0F, 1F);
        return (float) Math.pow(across, 0.75D) * along * along * (3F - 2F * along);
    }

    private static float surface(float u, float v) {
        return BED - RIDGE * ridge(u, v);
    }

    /** Its half-width at {@code v} down, in units of the whole. */
    private static float halfWidth(float v) {
        if (v < 0.24F) {
            return 0.66F + 0.34F * Math.max(0F, v) / 0.24F;
        }
        if (v < 0.72F) {
            return 1F - 0.71F * (v - 0.24F) / 0.48F;
        }
        return 0.29F;
    }

    private static boolean inside(float u, float v) {
        return v >= 0F && v <= 1F && Math.abs(u) <= halfWidth(v);
    }

    /** Whether a cell of the grid is any part inside: the bezel hides what spills past it. */
    private static boolean covers(int i, int j) {
        for (int di = 0; di <= 1; di++) {
            for (int dj = 0; dj <= 1; dj++) {
                if (inside(-1F + 2F * (i + di) / NX, (j + dj) / (float) NY)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean seam(float x, float y) {
        for (float[] s : SEAMS) {
            float ax = s[0] * HW, ay = TOP + s[1] * H, bx = s[2] * HW, by = TOP + s[3] * H;
            float dx = bx - ax, dy = by - ay;
            float t = MathHelper.clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0F, 1F);
            float ex = ax + dx * t - x, ey = ay + dy * t - y;
            if (ex * ex + ey * ey < SEAM * SEAM) {
                return true;
            }
        }
        return false;
    }

    /** The outline grown outward by {@code r}, its corners mitred. */
    private static float[][] offset(float[][] poly, float r) {
        int k = poly.length;
        float[][] out = new float[k][];
        for (int i = 0; i < k; i++) {
            float[] p = poly[(i + k - 1) % k], c = poly[i], q = poly[(i + 1) % k];
            float[] n1 = normal(p, c), n2 = normal(c, q);
            float d = 1F + n1[0] * n2[0] + n1[1] * n2[1];
            out[i] = new float[]{c[0] + r * (n1[0] + n2[0]) / d, c[1] + r * (n1[1] + n2[1]) / d};
        }
        return out;
    }

    /** The outward normal of an edge of the outline (which runs clockwise as the face is seen, y down). */
    private static float[] normal(float[] a, float[] b) {
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.sqrt(dx * dx + dy * dy);
        return new float[]{dy / len, -dx / len};
    }

    /** A point of the outline moved a little toward its middle. */
    private static float[] toward(float[] p, float by) {
        float cx = 0F, cy = TOP + 0.45F * H, dx = cx - p[0], dy = cy - p[1], len = (float) Math.sqrt(dx * dx + dy * dy);
        return new float[]{p[0] + dx / len * by, p[1] + dy / len * by};
    }

    // ------------------------------------------------------------------ drawing

    /** A cell of the grid on the crystal's surface, set back into it by {@code lift}. */
    private static void cell(BufferBuilder vc, int i, int j, float lift, int colour, int light) {
        float x0 = -HW + 2F * HW * i / NX, x1 = -HW + 2F * HW * (i + 1) / NX;
        float y0 = TOP + H * j / NY, y1 = TOP + H * (j + 1) / NY;
        EternityRenderTypes.quad(vc, x0, y0, Z[i][j] + lift, x1, y0, Z[i + 1][j] + lift, x1, y1, Z[i + 1][j + 1] + lift, x0, y1, Z[i][j + 1] + lift,
                0F, 0F, -1F, colour, light);
    }

    private static void quad(BufferBuilder vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, int colour, int light) {
        // Its normal, for the shading.
        float ux = cx - ax, uy = cy - ay, uz = cz - az, vx = dx - bx, vy = dy - by, vz = dz - bz;
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1.0E-6F;
        if (nz / len > 0F) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        EternityRenderTypes.quad(vc, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx / len, ny / len, nz / len, colour, light);
    }

    /** Light from one edge (a to b, {@code from}) fading to nothing at the other (c to d), drawn both ways round. */
    static void fade(BufferBuilder vc, float ax, float ay, float az, float bx, float by, float bz, int from,
                     float cx, float cy, float cz, float dx, float dy, float dz, int to) {
        int t = to | 0xFF000000;
        EternityRenderTypes.vertex(vc, ax, ay, az, 0.5F, 0.5F, from, FULL, 0F, 0F, -1F);
        EternityRenderTypes.vertex(vc, bx, by, bz, 0.5F, 0.5F, from, FULL, 0F, 0F, -1F);
        EternityRenderTypes.vertex(vc, cx, cy, cz, 0.5F, 0.5F, t, FULL, 0F, 0F, -1F);
        EternityRenderTypes.vertex(vc, dx, dy, dz, 0.5F, 0.5F, t, FULL, 0F, 0F, -1F);
        EternityRenderTypes.vertex(vc, dx, dy, dz, 0.5F, 0.5F, t, FULL, 0F, 0F, 1F);
        EternityRenderTypes.vertex(vc, cx, cy, cz, 0.5F, 0.5F, t, FULL, 0F, 0F, 1F);
        EternityRenderTypes.vertex(vc, bx, by, bz, 0.5F, 0.5F, from, FULL, 0F, 0F, 1F);
        EternityRenderTypes.vertex(vc, ax, ay, az, 0.5F, 0.5F, from, FULL, 0F, 0F, 1F);
    }

    /** Light, drawn additively: deep blue when faint, through cyan, to white past full. */
    private static int colour(float bright) {
        bright = MathHelper.clamp(bright, 0F, 2F);
        int c;
        if (bright <= 0.6F) {
            c = mix(0, DEEP, bright / 0.6F);
        } else if (bright <= 1.1F) {
            c = mix(DEEP, CYAN, (bright - 0.6F) / 0.5F);
        } else {
            c = mix(CYAN, 0xFFFFFF, (bright - 1.1F) / 0.9F);
        }
        return 0xFF000000 | c;
    }

    private static int mix(int a, int b, float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        int r = (int) lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) lerp(t, a >> 8 & 255, b >> 8 & 255),
                bl = (int) lerp(t, a & 255, b & 255);
        return a & 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    private static int darker(int argb) {
        return EternityRenderTypes.darker(argb);
    }

    private static float hash(int x) {
        x ^= x >>> 16;
        x *= 0x7FEB352D;
        x ^= x >>> 15;
        x *= 0x846CA68B;
        x ^= x >>> 16;
        return (x & 0xFFFFFF) / (float) 0x1000000;
    }
}
