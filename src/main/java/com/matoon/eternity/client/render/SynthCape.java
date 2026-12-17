package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Vision's cape (and White Vision's), as cloth: not boxes, not simulated, but a smooth sheet whose shape is worked
 * out afresh every frame from a few values that only ever ease toward where they are going, so it is smooth at every
 * moment:
 * <ul>
 * <li>where the air takes it: its weight, and the wind of its going, seen from the body (so flying laid out it streams
 * out behind the feet, running it lifts out behind, falling it rises, sidestepping it swings), never into the
 * body;</li>
 * <li>how hard: the faster it goes, the more it lifts, widens and ripples.</li>
 * </ul>
 * Down its length it curves from lying along the back to going where the air takes it; across, it falls in soft
 * pleats and flares toward the hem; and waves run down it always, slow and shallow at rest, quicker and deeper in
 * flight. It is drawn a little see-through, its outside the cape's colour and its inside the lining's, a soft sheen
 * sliding down it, lit as the world is (it doesn't glow).
 */
@SideOnly(Side.CLIENT)
public final class SynthCape {

    private static final ResourceLocation SILK = new ResourceLocation(Eternity.MODID, "textures/models/synth_cape_silk.png");

    /** Points across and down. */
    private static final int COLS = 11, ROWS = 18;
    /** Its length, its width at the top and at the hem, and where it hangs from on the body, in pixels. */
    private static final float LENGTH = 22F, TOP_W = 10F, HEM_W = 14.5F, HANG_Y = 0.1F, HANG_Z = 2.9F;
    /** How quickly its shape follows the air: springs' stiffness (rad/s), critically damped, so it never overshoots. */
    private static final float FOLLOW = 5.5F, SWELL = 3F;

    private static final Map<UUID, Shape> SHAPES = new HashMap<>();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static long lastPrune;

    private SynthCape() {
    }

    /** What the cape's shape is made from, each eased toward its target. */
    private static final class Shape {
        final Vector3f dir = new Vector3f(0F, 1F, 0.1F), dirV = new Vector3f();
        float speed, speedV, time;
        long last, seen;
        boolean started;
    }

    /**
     * Its cape, worn on a body posed as {@code body} (from its feet, in the world's axes, to its body bone); drawn with
     * the GL matrix standing at its feet in the world's axes. {@code fade} thins it as the body gives way to a human
     * projection; {@code light} is packed as {@link EternityRenderTypes#vertex} takes it.
     */
    public static void render(UUID key, EntitySynthezoid entity, Matrix4f body, int light, float fade) {
        if (fade <= 0.01F) {
            return;
        }
        long now = System.nanoTime();
        prune(now);
        Shape shape = SHAPES.computeIfAbsent(key, k -> new Shape());
        shape.seen = now;
        float dt = shape.started ? MathHelper.clamp((now - shape.last) / 1e9F, 0F, 0.1F) : 0F;
        shape.last = now;
        if (Minecraft.getMinecraft().isGamePaused()) {
            dt = 0F;
        }

        // The air, as the body feels it: its weight, and the wind of its going, in the body's own frame (y down it,
        // z out of its back).
        Matrix4f inverse = new Matrix4f(body);
        inverse.invert();
        Vector3f weight = new Vector3f(0F, -1F, 0F);
        inverse.transform(weight);
        weight.normalize();
        double mx = (entity.posX - entity.prevPosX) * 20D, my = (entity.posY - entity.prevPosY) * 20D, mz = (entity.posZ - entity.prevPosZ) * 20D;
        float speed = (float) Math.sqrt(mx * mx + my * my + mz * mz);
        Vector3f wind = new Vector3f((float) -mx, (float) -my, (float) -mz);
        inverse.transform(wind);
        // The wind counts for more the faster it blows; a little billow out behind, always.
        wind.scale(0.11F);
        Vector3f target = new Vector3f(weight);
        target.add(wind);
        target.z += 0.22F;
        float length = target.length();
        // Never into the body: always at least a little out behind it.
        if (target.z < 0.18F * length) {
            target.z = 0.18F * length;
        }
        target.normalize();
        float speedTarget = MathHelper.clamp(speed / 14F, 0F, 1F);

        if (!shape.started) {
            shape.dir.set(target);
            shape.speed = speedTarget;
            shape.started = true;
        }
        // Eased there: critically damped springs, in small steps so it is the same at any frame rate.
        for (float left = dt; left > 1.0E-5F; left -= 1F / 120F) {
            float h = Math.min(left, 1F / 120F);
            spring(shape.dir, shape.dirV, target, FOLLOW, h);
            shape.speedV += (SWELL * SWELL * (speedTarget - shape.speed) - 2F * SWELL * shape.speedV) * h;
            shape.speed += shape.speedV * h;
            shape.time += h * (1F + 1.6F * MathHelper.clamp(shape.speed, 0F, 1F));
        }
        Vector3f dir = new Vector3f(shape.dir);
        dir.normalize();
        if (dir.z < 0.15F) {
            dir.z = 0.15F;
            dir.normalize();
        }
        draw(shape, entity, dir, MathHelper.clamp(shape.speed, 0F, 1F), body, light, fade);
    }

    private static void spring(Vector3f x, Vector3f v, Vector3f target, float omega, float h) {
        v.x += (omega * omega * (target.x - x.x) - 2F * omega * v.x) * h;
        v.y += (omega * omega * (target.y - x.y) - 2F * omega * v.y) * h;
        v.z += (omega * omega * (target.z - x.z) - 2F * omega * v.z) * h;
        x.x += v.x * h;
        x.y += v.y * h;
        x.z += v.z * h;
    }

    /** Multiplies the GL matrix by a vecmath one. */
    static void multiply(Matrix4f m) {
        MATRIX.clear();
        MATRIX.put(m.m00).put(m.m10).put(m.m20).put(m.m30)
                .put(m.m01).put(m.m11).put(m.m21).put(m.m31)
                .put(m.m02).put(m.m12).put(m.m22).put(m.m32)
                .put(m.m03).put(m.m13).put(m.m23).put(m.m33);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
    }

    // ------------------------------------------------------------------ its shape, and drawing it

    private static void draw(Shape shape, EntitySynthezoid entity, Vector3f dir, float swell, Matrix4f body, int light, float fade) {
        // The points, in the body's pixels.
        float[] px = new float[COLS * ROWS], py = new float[COLS * ROWS], pz = new float[COLS * ROWS];
        float seg = LENGTH / (ROWS - 1);
        Vector3f along = new Vector3f(0F, 1F, 0.06F);
        along.normalize();
        float cx = 0F, cy = HANG_Y, cz = HANG_Z;
        float t = shape.time;
        Vector3f d = new Vector3f(), out = new Vector3f(), side = new Vector3f(1F, 0F, 0F);
        for (int r = 0; r < ROWS; r++) {
            float v = r / (float) (ROWS - 1);
            // Down the row: from lying along the back, curving into where the air takes it.
            float bend = smooth(MathHelper.clamp(v * 1.7F, 0F, 1F));
            d.interpolate(along, dir, bend);
            d.normalize();
            if (r > 0) {
                cx += d.x * seg;
                cy += d.y * seg;
                cz += d.z * seg;
            }
            // Out of its face (behind it), for the waves and pleats.
            out.cross(side, d);
            out.normalize();
            float width = TOP_W + (HEM_W - TOP_W) * v + 2.5F * swell * v;
            float amp = (0.35F + 1.6F * swell) * v * v;
            for (int c = 0; c < COLS; c++) {
                float u = c / (float) (COLS - 1);
                float across = (u - 0.5F) * width;
                // Waves running down it, a little out of step across it; soft pleats, deeper toward the hem.
                float wave = amp * MathHelper.sin(v * 6.5F - t * 3.2F + u * 1.4F) + amp * 0.4F * MathHelper.sin(v * 11F - t * 4.7F - u * 2.1F);
                float pleat = (0.25F + 0.55F * v) * MathHelper.cos(u * (float) Math.PI * 4F) * (1F - 0.6F * swell);
                // The hem's corners a touch behind its middle, as a hanging cape falls.
                float corners = (u - 0.5F) * (u - 0.5F) * 2.2F * v;
                float off = wave + pleat + corners;
                int i = r * COLS + c;
                px[i] = cx + across + out.x * off;
                py[i] = cy + out.y * off;
                pz[i] = cz + out.z * off;
            }
        }

        boolean white = entity.getVariant() == Variant.WHITE_VISION;
        // A body with no cape of its own (Ultron) grows New Vision's down its back with the rest of the look.
        boolean caped = entity.getVariant().caped;
        // Vision's pale gold over maroon; White Vision's white over slate; New Vision's gold through and through, which
        // runs down it row by row as New Vision's look spreads down the body (RenderSynthezoid.Nova).
        int outer = white ? 0xE6E9F0 : 0xD8B866, lining = white ? 0x3A3D46 : 0x7C1A30;
        int sheen = white ? 0xF6FAFF : 0xFFF0C4;
        int novaOuter = 0xDCA43A, novaLining = 0xA8721C, novaSheen = 0xFFEDB0;
        float nova = RenderSynthezoid.shift(entity).nova;
        float front = nova >= 0.999F ? 99F : nova <= 0.001F ? -99F : RenderSynthezoid.Nova.front(nova);
        float alpha = 0.82F * fade;
        if (entity.isPhasing()) {
            outer = lining = 0xCFEFFF;
            novaOuter = novaLining = 0xCFEFFF;
            alpha *= 0.45F;
        } else if (entity.isDense()) {
            outer = brighten(outer, -0.55F);
            lining = brighten(lining, -0.55F);
            novaOuter = brighten(novaOuter, -0.55F);
            novaLining = brighten(novaLining, -0.55F);
        }
        // A normal at each point, out of its outside.
        float[] nx = new float[COLS * ROWS], ny = new float[COLS * ROWS], nz = new float[COLS * ROWS];
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int l = r * COLS + Math.max(0, c - 1), rr = r * COLS + Math.min(COLS - 1, c + 1);
                int up = Math.max(0, r - 1) * COLS + c, dn = Math.min(ROWS - 1, r + 1) * COLS + c;
                float ax = px[rr] - px[l], ay = py[rr] - py[l], az = pz[rr] - pz[l];
                float dx = px[dn] - px[up], dy = py[dn] - py[up], dz = pz[dn] - pz[up];
                float x = ay * dz - az * dy, y = az * dx - ax * dz, z = ax * dy - ay * dx;
                float len = MathHelper.sqrt(x * x + y * y + z * z);
                int i = r * COLS + c;
                if (len < 1.0E-4F) {
                    nz[i] = 1F;
                } else {
                    nx[i] = x / len;
                    ny[i] = y / len;
                    nz[i] = z / len;
                }
            }
        }

        // Each point's colour, outside and in, with how opaque it is, worked out once (each point is a corner of up to
        // four quads).
        int n = COLS * ROWS;
        int[][] colours = new int[2][n];
        for (int q = 0; q < n; q++) {
            int row = q / COLS, col = q % COLS;
            float u = col / (float) (COLS - 1), v = row / (float) (ROWS - 1);
            float wave = Math.max(0F, MathHelper.sin(v * 4.6F - t * 0.9F + u * 1.5F));
            float band = wave * wave;
            band *= band;
            band *= band;
            float shimmer = 0.035F * MathHelper.sin(u * 29F + v * 13F + t * 2.2F);
            // Gold where New Vision has reached, its edge a soft band.
            float g = MathHelper.clamp((front - (HANG_Y + v * LENGTH) / 16F) / 0.2F + 0.5F, 0F, 1F);
            int o = mix(outer, novaOuter, g), l = mix(lining, novaLining, g), sh = mix(sheen, novaSheen, g);
            float edge = col == 0 || col == COLS - 1 ? 0.8F : 1F;
            int a = (int) (MathHelper.clamp(alpha * edge * (1F - 0.28F * v) * (caped ? 1F : g), 0F, 1F) * 255F);
            colours[0][q] = a << 24 | brighten(mix(o, sh, band * 0.4F), shimmer);
            colours[1][q] = a << 24 | brighten(mix(l, sh, band * 0.15F), shimmer);
        }

        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        multiply(body);
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        GL11.glEnable(GL11.GL_NORMALIZE);
        EternityRenderTypes.translucent(SILK, false);
        GlStateManager.enableCull();
        GlStateManager.cullFace(GlStateManager.CullFace.BACK);
        GlStateManager.color(1F, 1F, 1F, 1F);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = EternityRenderTypes.quads(tess.getBuffer());
        int[] quad = new int[4];
        for (int s = 0; s < 2; s++) {
            boolean outside = s == 0;
            int[] cols = colours[s];
            float sign = outside ? 1F : -1F;
            for (int r = 0; r < ROWS - 1; r++) {
                for (int c = 0; c < COLS - 1; c++) {
                    int a = r * COLS + c, bb = a + 1, cc = a + COLS + 1, dd = a + COLS;
                    // Wound so that each side shows only from its own side.
                    quad[0] = a;
                    quad[1] = outside ? bb : dd;
                    quad[2] = cc;
                    quad[3] = outside ? dd : bb;
                    for (int q : quad) {
                        EternityRenderTypes.vertex(b, px[q], py[q], pz[q], (q % COLS) / (float) (COLS - 1), (q / COLS) / (float) (ROWS - 1),
                                cols[q], light, nx[q] * sign, ny[q] * sign, nz[q] * sign);
                    }
                }
            }
        }
        tess.draw();
        GL11.glDisable(GL11.GL_NORMALIZE);
        GlStateManager.popMatrix();
        EternityRenderTypes.reset();
        before.restore();
    }

    private static float smooth(float t) {
        return t * t * (3F - 2F * t);
    }

    private static void prune(long now) {
        if (now - lastPrune < 2_000_000_000L) {
            return;
        }
        lastPrune = now;
        Iterator<Shape> it = SHAPES.values().iterator();
        while (it.hasNext()) {
            if (now - it.next().seen > 5_000_000_000L) {
                it.remove();
            }
        }
    }

    private static int mix(int a, int b, float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int brighten(int c, float by) {
        float f = 1F + by;
        return MathHelper.clamp((int) ((c >> 16 & 255) * f), 0, 255) << 16 | MathHelper.clamp((int) ((c >> 8 & 255) * f), 0, 255) << 8
                | MathHelper.clamp((int) ((c & 255) * f), 0, 255);
    }
}
