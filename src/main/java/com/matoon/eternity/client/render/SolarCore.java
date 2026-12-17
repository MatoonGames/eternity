package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The Solar Gem in a synthezoid's brow, in place of the core ({@link SynthCore}), as Vision wore it in the films: a
 * small triangle of gold, point down, cut like a jewel.
 * <ul>
 * <li>A thin rim of gold round it; inside, three facets slope up from its edges to a point, each lit by how it
 * faces, so it reads as cut metal from any side.</li>
 * <li>The sun is in it: a warm light from within that swells and settles like a slow heartbeat, brightest at the
 * point; now and then a sheen sweeps across it, and a glint flares on one of its corners.</li>
 * <li>Its light spills: rays turning slowly round it on the skin, a halo, and a haze standing off the brow.</li>
 * </ul>
 * Drawn in the head's own pixels (y down, the face toward -z, the skin's front at z -4), where the empty setting was
 * ({@link ModelSynthezoid#bareBrow}).
 */
@SideOnly(Side.CLIENT)
public final class SolarCore {

    private static final ResourceLocation WHITE = new ResourceLocation(Eternity.MODID, "textures/models/synth_glasses.png");

    /** The skin's front; the rim's top; the height of the point the facets rise to. */
    private static final float SKIN = -4.0F, RIM = -4.24F, TABLE = -4.5F;
    /** Its outline, point down, its corners softened: the rim's outer edge. */
    private static final float[][] OUT = soften(new float[][]{{-1.1F, -7.25F}, {1.1F, -7.25F}, {0F, -5.48F}}, 0.11F);
    /** The rim's inner edge (the facets' foot), the point they rise to (one for each edge, all the same), the bezel's foot on the skin, the halo's edge. */
    private static final float[][] IN = inset(OUT, 0.15F), TOP = apex(OUT), FOOT = inset(OUT, -0.1F), HALO = inset(OUT, -0.85F);
    private static final float CX, CY;
    /** How finely each facet is split, so light can move over it. */
    private static final int SPLIT = 5;

    private static final int DEEP = 0x8A3A00, GOLD = 0xFFA61C, SUN = 0xFFF0B8;
    private static final int FULL = EternityRenderTypes.FULL_BRIGHT;
    private static final float TWO_PI = (float) (Math.PI * 2D);

    static {
        float x = 0F, y = 0F;
        for (float[] p : OUT) {
            x += p[0];
            y += p[1];
        }
        CX = x / OUT.length;
        CY = y / OUT.length;
    }

    private SolarCore() {
    }

    /**
     * The gem in the brow of {@code model}, as it is posed; the GL matrix at the model's root (as a layer finds it).
     * {@code power} is how brightly it burns (0 dark, 1 awake, a little past at full power); {@code flash} is a burst
     * of white over it, as it ignites. {@code light} is packed (block | sky << 16).
     */
    public static void render(ModelSynthezoid model, int light, float time, float power, float flash) {
        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        model.bipedHead.postRender(0.0625F);
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        Minecraft.getMinecraft().getTextureManager().bindTexture(WHITE);
        GlStateManager.enableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
        EternityRenderTypes.quads(b);
        gem(b, light);
        tess.draw();
        float p = Math.max(0F, power);
        if (p + flash > 0.01F) {
            EternityRenderTypes.glow(WHITE);
            EternityRenderTypes.quads(b);
            light(b, time, p, flash);
            spill(b, time, Math.min(1.2F, p + flash));
            tess.draw();
        }
        GlStateManager.popMatrix();
        EternityRenderTypes.reset();
        before.restore();
    }

    // ------------------------------------------------------------------ the gold

    /** The rim and its bevel down to the skin, and the three facets: polished gold, each face lit by how it faces. */
    static void gem(BufferBuilder vc, int light) {
        int k = OUT.length;
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            float[] f0 = FOOT[a], f1 = FOOT[b], o0 = OUT[a], o1 = OUT[b], i0 = IN[a], i1 = IN[b];
            float up = facingUp(o0, o1);
            quad(vc, f0[0], f0[1], SKIN, f1[0], f1[1], SKIN, o1[0], o1[1], RIM, o0[0], o0[1], RIM, gold(0.25F + 0.35F * up), light);
            quad(vc, o0[0], o0[1], RIM, o1[0], o1[1], RIM, i1[0], i1[1], RIM, i0[0], i0[1], RIM, gold(0.62F + 0.1F * up), light);
        }
        // The facets, from the rim up to the point: one face for each side of the triangle (its softened corners
        // folded in with the sides they turn into).
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            float[] i0 = IN[a], i1 = IN[b], t0 = TOP[a], t1 = TOP[b];
            float tone = facetTone(i0, i1);
            quad(vc, i0[0], i0[1], RIM, i1[0], i1[1], RIM, t1[0], t1[1], TABLE, t0[0], t0[1], TABLE, gold(tone), light);
        }
    }

    /** How a facet sloping up from the edge a to b toward the middle faces the light (from above and a little left). */
    private static float facetTone(float[] a, float[] b) {
        float up = facingUp(a, b), left = facingLeft(a, b);
        return MathHelper.clamp(0.5F + 0.4F * up + 0.12F * left, 0.12F, 1F);
    }

    /** Which way an edge's outside faces: 1 straight up, -1 straight down. */
    private static float facingUp(float[] a, float[] b) {
        return -normal(a, b)[1];
    }

    private static float facingLeft(float[] a, float[] b) {
        return -normal(a, b)[0];
    }

    // ------------------------------------------------------------------ the light

    /** The sun in it, laid over the gold: a heartbeat of warmth, a sheen, a glint. */
    static void light(BufferBuilder vc, float time, float power, float flash) {
        // Swelling and settling: a quick rise, a long fall, every four seconds or so.
        float beat = (time % 80F) / 80F;
        float pulse = beat < 0.12F ? beat / 0.12F : (float) Math.exp(-(beat - 0.12F) * 5F);
        float sweep = (time % 120F) / 120F * 4.2F - 1.6F;
        int k = OUT.length;
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            facet(vc, IN[a], IN[b], TOP[b], TOP[a], RIM - 0.004F, TABLE - 0.004F, power, flash, pulse, sweep);
        }
        // A glint on one corner at a time, a star that flares and goes.
        float g = (time % 150F) / 150F;
        if (g < 0.16F) {
            int corner = (int) (time / 150F) % 3;
            float[] c = {(OUT[2 * corner][0] + OUT[2 * corner + 1][0]) * 0.5F, (OUT[2 * corner][1] + OUT[2 * corner + 1][1]) * 0.5F};
            float s = MathHelper.sin(g / 0.16F * (float) Math.PI) * power;
            int col = colour(1.6F * s);
            float len = 0.95F * s, w = 0.07F * s, z = TABLE - 0.05F;
            fade(vc, c[0] - w, c[1], z, c[0] + w, c[1], z, col, c[0] + w * 0.1F, c[1] - len, z, c[0] - w * 0.1F, c[1] - len, z, 0);
            fade(vc, c[0] + w, c[1], z, c[0] - w, c[1], z, col, c[0] - w * 0.1F, c[1] + len, z, c[0] + w * 0.1F, c[1] + len, z, 0);
            fade(vc, c[0], c[1] + w, z, c[0], c[1] - w, z, col, c[0] - len, c[1] - w * 0.1F, z, c[0] - len, c[1] + w * 0.1F, z, 0);
            fade(vc, c[0], c[1] - w, z, c[0], c[1] + w, z, col, c[0] + len, c[1] + w * 0.1F, z, c[0] + len, c[1] - w * 0.1F, z, 0);
        }
    }

    /** One face (a, b along its foot at {@code zFoot}, c, d along its top at {@code zTop}), split so its light can vary across it. */
    private static void facet(BufferBuilder vc, float[] a, float[] b, float[] c, float[] d, float zFoot, float zTop,
                              float power, float flash, float pulse, float sweep) {
        for (int i = 0; i < SPLIT; i++) {
            float s0 = i / (float) SPLIT, s1 = (i + 1) / (float) SPLIT;
            for (int j = 0; j < SPLIT; j++) {
                float t0 = j / (float) SPLIT, t1 = (j + 1) / (float) SPLIT;
                float[][] pts = {at(a, b, c, d, s0, t0), at(a, b, c, d, s1, t0), at(a, b, c, d, s1, t1), at(a, b, c, d, s0, t1)};
                float[] zs = {lerp(t0, zFoot, zTop), lerp(t0, zFoot, zTop), lerp(t1, zFoot, zTop), lerp(t1, zFoot, zTop)};
                for (int v = 0; v < 4; v++) {
                    float x = pts[v][0], y = pts[v][1];
                    // Brightest at its heart, and at the band of the sheen as it crosses.
                    float dx = (x - CX) / 1.1F, dy = (y - CY) / 0.85F;
                    float heart = Math.max(0F, 1F - (dx * dx + dy * dy));
                    float band = (x - CX) * 0.55F + (y - CY) * 0.85F - sweep;
                    float bright = (0.1F + 0.22F * heart + 0.4F * heart * pulse) * power + 0.75F * (float) Math.exp(-band * band / 0.03F) * power
                            + flash * 1.6F;
                    EternityRenderTypes.vertex(vc, x, y, zs[v], 0.5F, 0.5F, colour(bright), FULL, 0F, 0F, -1F);
                }
            }
        }
    }

    /** A point across a face: {@code s} along its foot and top, {@code t} from foot to top. */
    private static float[] at(float[] a, float[] b, float[] c, float[] d, float s, float t) {
        float fx = lerp(s, a[0], b[0]), fy = lerp(s, a[1], b[1]), tx = lerp(s, d[0], c[0]), ty = lerp(s, d[1], c[1]);
        return new float[]{lerp(t, fx, tx), lerp(t, fy, ty)};
    }

    /** Its light out of it: rays turning slowly round it on the skin, a halo, and a haze before the brow. */
    static void spill(BufferBuilder vc, float time, float power) {
        int k = OUT.length;
        int halo = colour(0.2F * power);
        for (int a = 0; a < k; a++) {
            int b = (a + 1) % k;
            float[] o0 = FOOT[a], o1 = FOOT[b], h0 = HALO[a], h1 = HALO[b];
            fade(vc, o0[0], o0[1], SKIN - 0.03F, o1[0], o1[1], SKIN - 0.03F, halo, h1[0], h1[1], SKIN - 0.03F, h0[0], h0[1], SKIN - 0.03F, 0);
        }
        // The rays: twelve, each breathing in its own time, the whole crown of them turning.
        int rays = 12;
        float turn = time * 0.006F;
        for (int r = 0; r < rays; r++) {
            float ang = turn + TWO_PI * r / rays;
            float breathe = 0.55F + 0.45F * MathHelper.sin(time * 0.05F + r * 2.1F);
            float len = (r % 2 == 0 ? 1.6F : 1.15F) * (0.8F + 0.2F * breathe), half = 0.09F;
            float ca = MathHelper.cos(ang), sa = MathHelper.sin(ang);
            float bx = CX + ca * 0.6F, by = CY + sa * 0.6F;
            float ex = CX + ca * len, ey = CY + sa * len;
            int col = colour(0.26F * power * breathe);
            float z = SKIN - 0.02F;
            fade(vc, bx - sa * half, by + ca * half, z, bx + sa * half, by - ca * half, z, col, ex, ey, z, ex, ey, z, 0);
        }
        // The haze: two soft layers standing off the brow, wider the further out.
        float[][] layers = {{-4.85F, 1.25F, 0.16F}, {-5.35F, 1.55F, 0.08F}};
        for (float[] layer : layers) {
            int centre = colour(layer[2] * power * 3F);
            for (int a = 0; a < k; a++) {
                int b = (a + 1) % k;
                float ax = CX + (OUT[a][0] - CX) * layer[1], ay = CY + (OUT[a][1] - CY) * layer[1];
                float bx = CX + (OUT[b][0] - CX) * layer[1], by = CY + (OUT[b][1] - CY) * layer[1];
                fade(vc, CX, CY, layer[0], CX, CY, layer[0], centre, bx, by, layer[0], ax, ay, layer[0], 0);
            }
        }
    }

    // ------------------------------------------------------------------ the shape

    /** Its middle, once for each point of the outline: where the facets meet. */
    private static float[][] apex(float[][] poly) {
        float x = 0F, y = 0F;
        for (float[] p : poly) {
            x += p[0];
            y += p[1];
        }
        float[][] out = new float[poly.length][];
        for (int i = 0; i < poly.length; i++) {
            out[i] = new float[]{x / poly.length, y / poly.length + 0.12F};
        }
        return out;
    }

    /** A polygon with each corner cut back by {@code cut} along both its edges. */
    private static float[][] soften(float[][] poly, float cut) {
        int k = poly.length;
        float[][] out = new float[k * 2][];
        for (int i = 0; i < k; i++) {
            float[] p = poly[(i + k - 1) % k], c = poly[i], q = poly[(i + 1) % k];
            out[2 * i] = toward(c, p, cut);
            out[2 * i + 1] = toward(c, q, cut);
        }
        return out;
    }

    private static float[] toward(float[] from, float[] to, float by) {
        float dx = to[0] - from[0], dy = to[1] - from[1], len = (float) Math.sqrt(dx * dx + dy * dy);
        return new float[]{from[0] + dx / len * by, from[1] + dy / len * by};
    }

    /** The outline shrunk inward by {@code r} (grown, if negative), its corners mitred. */
    private static float[][] inset(float[][] poly, float r) {
        int k = poly.length;
        float[][] out = new float[k][];
        for (int i = 0; i < k; i++) {
            float[] p = poly[(i + k - 1) % k], c = poly[i], q = poly[(i + 1) % k];
            float[] n1 = normal(p, c), n2 = normal(c, q);
            float d = 1F + n1[0] * n2[0] + n1[1] * n2[1];
            out[i] = new float[]{c[0] - r * (n1[0] + n2[0]) / d, c[1] - r * (n1[1] + n2[1]) / d};
        }
        return out;
    }

    /** The outward normal of an edge (the outline runs clockwise as the face is seen, y down). */
    private static float[] normal(float[] a, float[] b) {
        float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.sqrt(dx * dx + dy * dy);
        return new float[]{dy / len, -dx / len};
    }

    // ------------------------------------------------------------------ drawing

    private static void quad(BufferBuilder vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, int colour, int light) {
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

    private static void fade(BufferBuilder vc, float ax, float ay, float az, float bx, float by, float bz, int from,
                             float cx, float cy, float cz, float dx, float dy, float dz, int to) {
        SynthCore.fade(vc, ax, ay, az, bx, by, bz, from, cx, cy, cz, dx, dy, dz, to);
    }

    /** Polished gold at a brightness, 0 in shadow to 1 catching the light. */
    private static int gold(float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        return t < 0.5F ? mix(0xFF6E4208, 0xFFD69A2A, t / 0.5F) : mix(0xFFD69A2A, 0xFFFFE9A6, (t - 0.5F) / 0.5F);
    }

    /** Light, drawn additively: a deep ember when faint, through gold, to sunlight past full. */
    private static int colour(float bright) {
        bright = MathHelper.clamp(bright, 0F, 2F);
        int c;
        if (bright <= 0.6F) {
            c = mix(0, DEEP, bright / 0.6F);
        } else if (bright <= 1.1F) {
            c = mix(DEEP, GOLD, (bright - 0.6F) / 0.5F);
        } else {
            c = mix(GOLD, SUN, (bright - 1.1F) / 0.9F);
        }
        return 0xFF000000 | c;
    }

    private static int mix(int a, int b, float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        int al = (int) lerp(t, a >>> 24, b >>> 24), r = (int) lerp(t, a >> 16 & 255, b >> 16 & 255),
                g = (int) lerp(t, a >> 8 & 255, b >> 8 & 255), bl = (int) lerp(t, a & 255, b & 255);
        return al << 24 | r << 16 | g << 8 | bl;
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}
