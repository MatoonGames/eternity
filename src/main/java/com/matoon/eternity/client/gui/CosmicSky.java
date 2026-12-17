package com.matoon.eternity.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * The creative tab's sky ({@link EternityTabArt}), for any screen: the space he is made of, as a
 * tile that repeats without a seam. Violet and teal nebulae drift through it with bright filaments
 * along their edges, and stars twinkle and now and then flare into four-pointed sparks. Each place
 * that shows it looks at its own part of the tile, so no two banners show the same sky.
 * <p>
 * Apart from it, a galaxy with two arms and a golden core, turning slowly, to set behind something
 * that deserves it. Both are repainted at most thirty times a second, and only while shown.
 */
@SideOnly(Side.CLIENT)
public final class CosmicSky {

    private static final int SIZE = 256, G = 128;
    private static final long FRAME_MS = 33L;

    private static ResourceLocation sky, galaxy;
    private static DynamicTexture skyTex, galaxyTex;
    private static long skyPainted = -1L, galaxyPainted = -1L;

    private static float[] nebulaA, nebulaB;
    private static Star[] stars;
    /** The galaxy's still parts, per pixel: its arms' phase before turning, how they fade, its core. */
    private static float[] armPhase, armFade, core;

    private CosmicSky() {
    }

    /**
     * The sky over a rectangle, in GUI pixels, {@code scale} pixels to a texel (1 for panels; 2 for a
     * whole screen, so the tile repeats less than twice across it). {@code seed} picks which part of
     * the tile it shows. Leaves 2D texturing off, as the guide draws.
     */
    public static void draw(float ax, float ay, float bx, float by, int seed, float alpha, float scale) {
        if (bx <= ax || by <= ay) {
            return;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(sky());
        float u0 = Math.floorMod(seed * 37, SIZE), v0 = Math.floorMod((seed >> 8) * 53, SIZE);
        quad(ax, ay, bx, by, u0 / SIZE, v0 / SIZE, (u0 + (bx - ax) / scale) / SIZE, (v0 + (by - ay) / scale) / SIZE, alpha, false);
    }

    /**
     * The galaxy, {@code size} pixels across, centred on (cx, cy), added onto what is under it and
     * cut off outside the box (kx0, ky0)-(kx1, ky1). Mirrored for odd seeds.
     */
    public static void galaxy(float cx, float cy, float size, int seed, float alpha, float kx0, float ky0, float kx1, float ky1) {
        float hw = size / 2, hh = hw * 0.62F;
        float ax = cx - hw, ay = cy - hh, bx = cx + hw, by = cy + hh;
        float x0 = Math.max(ax, kx0), y0 = Math.max(ay, ky0), x1 = Math.min(bx, kx1), y1 = Math.min(by, ky1);
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(galaxyTexture());
        float u0 = (x0 - ax) / (bx - ax), u1 = (x1 - ax) / (bx - ax), v0 = (y0 - ay) / (by - ay), v1 = (y1 - ay) / (by - ay);
        if ((seed & 1) == 1) {
            u0 = 1F - u0;
            u1 = 1F - u1;
        }
        quad(x0, y0, x1, y1, u0, v0, u1, v1, alpha, true);
    }

    private static void quad(float ax, float ay, float bx, float by, float u0, float v0, float u1, float v1, float alpha, boolean additive) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        if (additive) {
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        }
        GlStateManager.color(1F, 1F, 1F, 1F);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        b.pos(ax, by, 0).tex(u0, v1).color(1F, 1F, 1F, alpha).endVertex();
        b.pos(bx, by, 0).tex(u1, v1).color(1F, 1F, 1F, alpha).endVertex();
        b.pos(bx, ay, 0).tex(u1, v0).color(1F, 1F, 1F, alpha).endVertex();
        b.pos(ax, ay, 0).tex(u0, v0).color(1F, 1F, 1F, alpha).endVertex();
        t.draw();
        if (additive) {
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        }
        GlStateManager.disableTexture2D();
    }

    private static double now() {
        return (System.currentTimeMillis() % 3_600_000L) / 1000D;
    }

    private static ResourceLocation sky() {
        if (sky == null) {
            build();
        }
        long ms = System.currentTimeMillis();
        if (ms - skyPainted >= FRAME_MS) {
            skyPainted = ms;
            paintSky(now());
            skyTex.updateDynamicTexture();
        }
        return sky;
    }

    private static ResourceLocation galaxyTexture() {
        if (galaxy == null) {
            build();
        }
        long ms = System.currentTimeMillis();
        if (ms - galaxyPainted >= FRAME_MS) {
            galaxyPainted = ms;
            paintGalaxy(now());
            galaxyTex.updateDynamicTexture();
        }
        return galaxy;
    }

    // ------------------------------------------------------------------ painting

    private static void paintSky(double t) {
        int[] px = skyTex.getTextureData();
        float ax = (float) (t * 2.2D), ay = (float) (t * 0.9D);
        float bx = (float) (-t * 1.6D), by = (float) (t * 1.3D);
        float[] rgb = new float[SIZE * SIZE * 3];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int k = (y * SIZE + x) * 3;
                float r = 0.036F, g = 0.020F, b = 0.110F;
                float a = EternityTabArt.sample(nebulaA, x + ax, y + ay);
                float c = EternityTabArt.sample(nebulaB, x + bx, y + by);
                float violet = smooth(0.46F, 0.86F, a), teal = smooth(0.56F, 0.92F, c);
                r += violet * 0.36F + teal * 0.03F;
                g += violet * 0.06F + teal * 0.24F;
                b += violet * 0.52F + teal * 0.38F;
                // Bright filaments along one contour of the violet cloud.
                float fil = 1F - Math.abs(a - 0.63F) * 16F;
                if (fil > 0F) {
                    fil *= fil * smooth(0.3F, 0.8F, c + 0.25F);
                    r += fil * 0.28F;
                    g += fil * 0.12F;
                    b += fil * 0.30F;
                }
                rgb[k] = r;
                rgb[k + 1] = g;
                rgb[k + 2] = b;
            }
        }
        for (Star s : stars) {
            double tw = 0.5D + 0.5D * Math.sin(t * s.speed + s.phase);
            float bright = (float) (s.base * (0.30D + 0.70D * tw * tw));
            add(rgb, s.x, s.y, s.r * bright, s.g * bright, s.b * bright);
            if (s.big && tw > 0.72D) {
                float f = (float) ((tw - 0.72D) / 0.28D) * bright;
                for (int d = 1; d <= 2; d++) {
                    float arm = f * (d == 1 ? 0.75F : 0.30F);
                    add(rgb, s.x + d, s.y, s.r * arm, s.g * arm, s.b * arm);
                    add(rgb, s.x - d, s.y, s.r * arm, s.g * arm, s.b * arm);
                    add(rgb, s.x, s.y + d, s.r * arm, s.g * arm, s.b * arm);
                    add(rgb, s.x, s.y - d, s.r * arm, s.g * arm, s.b * arm);
                }
            }
        }
        for (int i = 0; i < SIZE * SIZE; i++) {
            px[i] = 0xFF000000 | (channel(rgb[i * 3]) << 16) | (channel(rgb[i * 3 + 1]) << 8) | channel(rgb[i * 3 + 2]);
        }
    }

    private static void paintGalaxy(double t) {
        int[] px = galaxyTex.getTextureData();
        float spin = (float) (t * 0.16D);
        for (int k = 0; k < G * G; k++) {
            float fade = armFade[k];
            float r = core[k] * 0.85F, g = core[k] * 0.62F, b = core[k] * 0.38F;
            if (fade > 0.004F) {
                float arm = (float) Math.cos(armPhase[k] - 2F * spin);
                if (arm > 0F) {
                    float arms = arm * arm * fade;
                    r += arms * 0.95F;
                    g += arms * 0.75F;
                    b += arms * 1.25F;
                }
                // A haze of dust between the arms, so the disc reads as one thing.
                r += fade * 0.12F;
                g += fade * 0.07F;
                b += fade * 0.20F;
            }
            float m = Math.max(r, Math.max(g, b));
            if (m <= 0.002F) {
                px[k] = 0;
                continue;
            }
            // Stored as colour over brightness, drawn additively: the brightest channel is the alpha.
            float a = Math.min(1F, m);
            px[k] = (channel(a) << 24) | (channel(r / m) << 16) | (channel(g / m) << 8) | channel(b / m);
        }
    }

    private static void add(float[] rgb, int x, int y, float r, float g, float b) {
        int k = ((y & (SIZE - 1)) * SIZE + (x & (SIZE - 1))) * 3;
        rgb[k] += r;
        rgb[k + 1] += g;
        rgb[k + 2] += b;
    }

    private static int channel(float v) {
        return v <= 0F ? 0 : v >= 1F ? 255 : (int) (v * 255F);
    }

    private static float smooth(float lo, float hi, float v) {
        float u = Math.max(0F, Math.min(1F, (v - lo) / (hi - lo)));
        return u * u * (3F - 2F * u);
    }

    // ------------------------------------------------------------------ building, once

    private static void build() {
        Random rand = new Random(0x5C1E_57A2L);
        nebulaA = EternityTabArt.fbm(rand, 64, 5);
        nebulaB = EternityTabArt.fbm(rand, 64, 4);
        stars = new Star[420];
        for (int i = 0; i < stars.length; i++) {
            stars[i] = new Star(rand);
        }

        armPhase = new float[G * G];
        armFade = new float[G * G];
        core = new float[G * G];
        float c = G / 2F;
        for (int y = 0; y < G; y++) {
            for (int x = 0; x < G; x++) {
                float dx = x - c, dy = (y - c) * 1.15F;
                float rr = (float) Math.sqrt(dx * dx + dy * dy);
                int k = y * G + x;
                // Fades to nothing well before the edge, so the sprite never shows its square.
                float edge = smooth(c - 2F, c * 0.7F, rr);
                armPhase[k] = (float) (2D * Math.atan2(dy, dx) - Math.log(rr + 1F) * 3.4D);
                armFade[k] = (float) Math.exp(-rr / 34F) * edge;
                core[k] = (float) (Math.exp(-rr * rr / 60F) + 0.35D * Math.exp(-rr * rr / 400F)) * edge;
            }
        }

        Minecraft mc = Minecraft.getMinecraft();
        skyTex = new DynamicTexture(SIZE, SIZE);
        sky = mc.getTextureManager().getDynamicTextureLocation("eternity_cosmic_sky", skyTex);
        galaxyTex = new DynamicTexture(G, G);
        galaxy = mc.getTextureManager().getDynamicTextureLocation("eternity_cosmic_galaxy", galaxyTex);
    }

    private static final class Star {
        final int x, y;
        final float r, g, b, base;
        final double speed, phase;
        final boolean big;

        Star(Random rand) {
            x = rand.nextInt(SIZE);
            y = rand.nextInt(SIZE);
            big = rand.nextInt(9) == 0;
            base = big ? 0.9F + rand.nextFloat() * 0.3F : 0.25F + rand.nextFloat() * 0.55F;
            speed = 0.6D + rand.nextDouble() * 2.4D;
            phase = rand.nextDouble() * Math.PI * 2D;
            int tint = rand.nextInt(6);
            // Mostly white and blue-white; now and then gold, or a rose.
            r = tint == 4 ? 1F : tint == 5 ? 1F : tint < 2 ? 0.75F : 0.95F;
            g = tint == 4 ? 0.85F : tint == 5 ? 0.65F : tint < 2 ? 0.85F : 0.95F;
            b = tint == 4 ? 0.50F : tint == 5 ? 0.85F : 1F;
        }
    }
}
