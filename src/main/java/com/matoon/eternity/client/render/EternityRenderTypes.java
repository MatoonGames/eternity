package com.matoon.eternity.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.DoubleBuffer;

/**
 * The few ways the synthezoids' renderers draw, as GL state (1.12 has no render types: each is a state set before a
 * draw and {@link #reset} after it). Bracket a run of them with a {@link GlSnapshot} as the other effects do.
 * <ul>
 * <li>{@link #glow}: light added over what is drawn (vanilla's eyes: additive, full bright, no depth written).</li>
 * <li>{@link #swirl}: a texture sliding over a model, added (the charged creeper's look).</li>
 * <li>{@link #lightning}: untextured colour, added.</li>
 * <li>{@link #translucent}: blended by alpha, optionally full bright.</li>
 * </ul>
 * Also the cut a change of look runs at ({@link #slab}, GL clip planes in model space) and a vertex format carrying
 * colour, lightmap and normal per vertex for geometry drawn by hand ({@link #FORMAT}, {@link #vertex}).
 */
@SideOnly(Side.CLIENT)
public final class EternityRenderTypes {

    /** Position, colour, texture, lightmap, normal: what 1.20's entity vertices carry. */
    public static final VertexFormat FORMAT = new VertexFormat()
            .addElement(DefaultVertexFormats.POSITION_3F)
            .addElement(DefaultVertexFormats.COLOR_4UB)
            .addElement(DefaultVertexFormats.TEX_2F)
            .addElement(DefaultVertexFormats.TEX_2S)
            .addElement(DefaultVertexFormats.NORMAL_3B)
            .addElement(DefaultVertexFormats.PADDING_1B);

    /** Full brightness, packed as 1.20 packs light (block | sky << 16). */
    public static final int FULL_BRIGHT = 0xF000F0;

    private static final DoubleBuffer PLANE = BufferUtils.createDoubleBuffer(4);
    private static boolean texMatrix;

    private EternityRenderTypes() {
    }

    private static void bind(ResourceLocation texture) {
        GlStateManager.enableTexture2D();
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
    }

    private static void fullBright() {
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
    }

    /** Light added over what is drawn: the texture's colour times the colour given, no depth written. */
    public static void glow(ResourceLocation texture) {
        bind(texture);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.0F);
        fullBright();
    }

    /** {@code texture} sliding by (u, v) over what is drawn, added, full bright. */
    public static void swirl(ResourceLocation texture, float u, float v) {
        bind(texture);
        GlStateManager.matrixMode(GL11.GL_TEXTURE);
        GlStateManager.loadIdentity();
        GlStateManager.translate(u % 1F, v % 1F, 0F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        texMatrix = true;
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.0F);
        fullBright();
    }

    /** Untextured colour, added by its alpha (vanilla's lightning). */
    public static void lightning() {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.0F);
        fullBright();
    }

    /** Blended by alpha; {@code emissive}, full bright whatever the light round it. */
    public static void translucent(ResourceLocation texture, boolean emissive) {
        bind(texture);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003F);
        if (emissive) {
            fullBright();
        }
    }

    /** Back to how an entity layer expects to find things (call before a {@link GlSnapshot#restore}). */
    public static void reset() {
        if (texMatrix) {
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.loadIdentity();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            texMatrix = false;
        }
        unclip();
        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    // ------------------------------------------------------------------ cutting

    /**
     * Draws only what lies between heights {@code from} and {@code to} (y down) of the space the matrix is in now
     * (GL clip planes are fixed in eye space as they are given, so what is drawn after may be turned freely). A bound
     * past the body (below -1.5 or above 3) is left open. {@link #unclip} or {@link #reset} ends it.
     */
    public static void slab(float from, float to) {
        unclip();
        if (from > -1.5F) {
            // Keep y >= from.
            clip(0, 0D, 1D, 0D, -from);
        }
        if (to < 3F) {
            // Keep y <= to.
            clip(1, 0D, -1D, 0D, to);
        }
    }

    /** Keeps what has a*x + b*y + c*z + d >= 0, in the space the matrix is in now; up to four at once (index 0-3). */
    public static void clip(int index, double a, double b, double c, double d) {
        PLANE.clear();
        PLANE.put(a).put(b).put(c).put(d);
        PLANE.flip();
        GL11.glClipPlane(GL11.GL_CLIP_PLANE0 + index, PLANE);
        GL11.glEnable(GL11.GL_CLIP_PLANE0 + index);
    }

    public static void unclip() {
        for (int i = 0; i < 4; i++) {
            GL11.glDisable(GL11.GL_CLIP_PLANE0 + i);
        }
    }

    // ------------------------------------------------------------------ geometry by hand

    /**
     * Starts quads in {@link #FORMAT}, with normals normalised: drawn in pixels (a sixteenth), their normals come out
     * sixteen times too long, and vanilla's held-item layer turns RESCALE_NORMAL off before ours run, so lit faces would
     * wash out white in sunlight. Callers put the switch back with their {@link GlSnapshot}.
     */
    public static BufferBuilder quads(BufferBuilder buffer) {
        GlStateManager.enableNormalize();
        buffer.begin(GL11.GL_QUADS, FORMAT);
        return buffer;
    }

    /** One vertex in {@link #FORMAT}: in the space the GL matrix is in, as 1.20's posed vertices were. */
    public static void vertex(BufferBuilder b, float x, float y, float z, float u, float v, int argb, int light, float nx, float ny, float nz) {
        b.pos(x, y, z).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).tex(u, v)
                .lightmap(light >> 16 & 0xFFFF, light & 0xFFFF).normal(nx, ny, nz).endVertex();
    }

    /** A flat untextured quad (u, v at the middle of a white texture). */
    public static void quad(BufferBuilder b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                            float dx, float dy, float dz, float nx, float ny, float nz, int colour, int light) {
        vertex(b, ax, ay, az, 0.5F, 0.5F, colour, light, nx, ny, nz);
        vertex(b, bx, by, bz, 0.5F, 0.5F, colour, light, nx, ny, nz);
        vertex(b, cx, cy, cz, 0.5F, 0.5F, colour, light, nx, ny, nz);
        vertex(b, dx, dy, dz, 0.5F, 0.5F, colour, light, nx, ny, nz);
    }

    /** A box of flat quads, its back, bottom faces darker. */
    public static void box(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1, int colour, int light) {
        int dark = darker(colour);
        quad(b, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0F, 0F, -1F, colour, light);
        quad(b, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0F, 0F, 1F, dark, light);
        quad(b, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0F, -1F, 0F, colour, light);
        quad(b, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0F, 1F, 0F, dark, light);
        quad(b, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1F, 0F, 0F, colour, light);
        quad(b, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1F, 0F, 0F, colour, light);
    }

    public static int darker(int argb) {
        return argb & 0xFF000000 | (int) ((argb >> 16 & 255) * 0.7F) << 16 | (int) ((argb >> 8 & 255) * 0.7F) << 8 | (int) ((argb & 255) * 0.7F);
    }

    /** The light at the GL's current lightmap coordinates, packed (for hand-drawn geometry lit as the entity is). */
    public static int currentLight() {
        return (int) OpenGlHelper.lastBrightnessY << 16 | (int) OpenGlHelper.lastBrightnessX;
    }
}
