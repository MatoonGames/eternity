package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.block.BlockSynthChamber;
import com.matoon.eternity.block.SynthChamberShape;
import com.matoon.eternity.block.TileSynthChamber;
import com.matoon.eternity.entity.EntitySynthezoid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * The synthezoid chamber ({@link TileSynthChamber}), after the one White Vision stands in. Its frame is its blocks'
 * own models ({@link SynthChamberShape}, baked JSON block models), built once with the chunk around it. Drawn here,
 * every frame, only what moves: the light along its strips (over the frame's unlit strips, a hair proud of them), the
 * front of its glass swinging round behind it to let someone in or out, whoever sleeps in it, and the soft light about
 * it. While someone mends in it, light rises through the tube, ring after ring, slower as they near whole, and the
 * bands burn brighter.
 * <p>
 * The strips and the door are compiled once into GL display lists (their shape never changes), so drawing them is a
 * call each whatever their size, their brightness given by the GL colour.
 * <p>
 * Model space: pixels, from the middle of its floor block; y up, +z out of its opening; an angle round it runs from the
 * front (0) toward +x.
 */
@SideOnly(Side.CLIENT)
public class RenderSynthChamber extends TileEntitySpecialRenderer<TileSynthChamber> {

    private static final ResourceLocation LAMP = tex("lamp"), GLASS = tex("glass");

    private static final float[] ICE = {0.85F, 1F, 1F}, CYAN = {0.35F, 0.9F, 1F}, DEEP = {0.1F, 0.45F, 0.9F};

    private static final int HALF = SynthChamberShape.HALF;
    private static final float FLOOR = SynthChamberShape.FLOOR, ROOF = SynthChamberShape.ROOF;
    private static final int[] BANDS = SynthChamberShape.BANDS;
    private static final float OPENING = SynthChamberShape.OPENING, GLASS_IN = SynthChamberShape.GLASS_IN, BAND_IN = SynthChamberShape.BAND_IN;
    /** How far off the soft light about it is still drawn, in blocks. */
    private static final double LIGHT_RANGE = 48.0D;

    /** The door, among the parts compiled (after the materials). */
    private static final int DOOR_PART = SynthChamberShape.MATERIALS;
    /** Each part's display list once compiled (0: not yet; -1: nothing to draw). */
    private static final int[] LISTS = new int[DOOR_PART + 1];

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(Eternity.MODID, "textures/blocks/synth_chamber_" + name + ".png");
    }

    /**
     * The faces of a shape as quads, by material: four corners (x, y, z, u, v) then the normal, set {@code proud}
     * pixels out along it (so light laid over a face of the frame never meets it in the same place).
     */
    private static List<List<float[]>> quads(byte[][][] g, float proud) {
        List<List<float[]>> out = new ArrayList<>();
        for (int m = 0; m < SynthChamberShape.MATERIALS; m++) {
            out.add(new ArrayList<float[]>());
        }
        for (SynthChamberShape.Face f : SynthChamberShape.faces(g, false)) {
            int axis = f.axis(), ua = (axis + 1) % 3, va = (axis + 2) % 3, sign = f.sign();
            int[][] corners = sign > 0 ? new int[][]{{f.u0(), f.v0()}, {f.u1(), f.v0()}, {f.u1(), f.v1()}, {f.u0(), f.v1()}}
                    : new int[][]{{f.u0(), f.v0()}, {f.u0(), f.v1()}, {f.u1(), f.v1()}, {f.u1(), f.v0()}};
            float[] q = new float[23];
            for (int k = 0; k < 4; k++) {
                float[] p = new float[3];
                p[axis] = f.plane() + sign * proud;
                p[ua] = corners[k][0];
                p[va] = corners[k][1];
                float x = p[0] - HALF, y = p[1], z = p[2] - HALF;
                // Laid over the world's own grid, a block to a repeat, as block textures are.
                q[k * 5] = x;
                q[k * 5 + 1] = y;
                q[k * 5 + 2] = z;
                q[k * 5 + 3] = (axis == 0 ? z : x) / 16F;
                q[k * 5 + 4] = (axis == 1 ? z : -y) / 16F;
            }
            q[20] = axis == 0 ? sign : 0;
            q[21] = axis == 1 ? sign : 0;
            q[22] = axis == 2 ? sign : 0;
            out.get(f.material()).add(q);
        }
        return out;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(TileSynthChamber tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (tile.getWorld() == null) {
            return;
        }
        IBlockState state = tile.getWorld().getBlockState(tile.getPos());
        if (!(state.getBlock() instanceof BlockSynthChamber)) {
            return;
        }
        EnumFacing facing = state.getValue(BlockSynthChamber.FACING);
        float time = tile.getWorld().getTotalWorldTime() + partialTicks;
        float door = ease(tile.doorO + (tile.door - tile.doorO) * partialTicks);
        float lit = tile.litO + (tile.lit - tile.litO) * partialTicks;
        float charge = tile.charge();
        boolean busy = tile.occupied() || tile.guest;
        int light = EternityRenderTypes.currentLight();

        GlSnapshot before = GlSnapshot.take();

        // Whoever sleeps in it.
        EntitySynthezoid sleeper = tile.picture();
        if (sleeper != null) {
            sleeper(sleeper, tile, facing, x, y, z, time, partialTicks, light);
            before.restore();
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5D, y, z + 0.5D);
        GlStateManager.rotate(-facing.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        GlStateManager.enableDepth();
        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableTexture2D();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        // Its light: drawn bright over the frame's strips, adding to whatever is behind, as glowing things are.
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        GlStateManager.depthMask(false);
        GlStateManager.disableAlpha();
        bindTexture(LAMP);
        float base = 0.35F + 0.65F * lit;
        for (int i = 0; i < BANDS.length; i++) {
            // Charging, the light climbs the bands from the foot.
            float climb = busy ? 0.5F + 0.5F * MathHelper.sin(time * (0.06F + 0.1F * (1F - charge)) - i * 1.4F) : 0F;
            float b = (0.3F + 0.5F * lit) * (0.75F + 0.25F * climb);
            draw(SynthChamberShape.BAND_LAMP + i, scale(mix(DEEP, ICE, b), b));
        }
        draw(SynthChamberShape.FLOOR_LAMP, scale(CYAN, base));
        draw(SynthChamberShape.ROOF_LAMP, scale(ICE, base));
        GlStateManager.depthMask(true);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        // The door, cut out as the rest of the glass is, lit as the world about it is.
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        float sky = tile.getWorld().getSunBrightness(partialTicks);
        float bright = 0.35F + 0.65F * Math.max((light & 0xFFFF) / 240F, (light >>> 16) / 240F * sky);
        bright = Math.min(1F, bright);
        GlStateManager.rotate(door * (180F - 0.15F * 180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        bindTexture(GLASS);
        draw(DOOR_PART, new float[]{bright, bright, bright});
        GlStateManager.popMatrix();

        double dx = x + 0.5D, dy = y + FLOOR / 16D, dz = z + 0.5D;
        if (dx * dx + dy * dy + dz * dz < LIGHT_RANGE * LIGHT_RANGE) {
            light(facing, x, y, z, time, lit, charge, busy);
        }
        EternityRenderTypes.reset();
        before.restore();
    }

    /** One part of what moves, from its display list: a single call whatever its size, its brightness the GL colour. */
    private static void draw(int part, float[] col) {
        int list = list(part);
        if (list <= 0) {
            return;
        }
        GlStateManager.color(col[0], col[1], col[2], 1F);
        GlStateManager.callList(list);
    }

    /** A part's display list, compiled the first time it is drawn: the light strips by material, then the door. */
    private static int list(int part) {
        if (LISTS[part] == 0) {
            List<float[]> quads = part == DOOR_PART ? quads(SynthChamberShape.door(), 0F).get(SynthChamberShape.GLASS)
                    : quads(SynthChamberShape.frame(), 0.05F).get(part);
            if (quads.isEmpty()) {
                LISTS[part] = -1;
                return -1;
            }
            int list = GLAllocation.generateDisplayLists(1);
            GlStateManager.glNewList(list, GL11.GL_COMPILE);
            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            for (float[] q : quads) {
                for (int k = 0; k < 4; k++) {
                    buffer.pos(q[k * 5], q[k * 5 + 1], q[k * 5 + 2]).tex(q[k * 5 + 3], q[k * 5 + 4]).endVertex();
                }
            }
            tessellator.draw();
            GlStateManager.glEndList();
            LISTS[part] = list;
        }
        return LISTS[part];
    }

    private static void sleeper(EntitySynthezoid s, TileSynthChamber tile, EnumFacing facing, double x, double y, double z, float time,
                                float partialTicks, int light) {
        float yaw = facing.getHorizontalAngle();
        Vec3d at = tile.inside();
        s.setPosition(at.x, at.y, at.z);
        s.prevPosX = s.lastTickPosX = at.x;
        s.prevPosY = s.lastTickPosY = at.y;
        s.prevPosZ = s.lastTickPosZ = at.z;
        s.ticksExisted = (int) time;
        s.rotationYaw = s.prevRotationYaw = yaw;
        s.renderYawOffset = s.prevRenderYawOffset = yaw;
        s.rotationYawHead = s.prevRotationYawHead = yaw;
        s.rotationPitch = s.prevRotationPitch = 0F;
        // Lit from the bands round it, whatever the light outside.
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, Math.max(11 * 16, light & 0xFFFF), light >>> 16);
        GlStateManager.color(1F, 1F, 1F, 1F);
        RenderManager manager = Minecraft.getMinecraft().getRenderManager();
        boolean shadows = manager.isRenderShadow();
        manager.setRenderShadow(false);
        try {
            // A picture: no shadow or hitbox.
            manager.renderEntity(s, x + 0.5D, y + FLOOR / 16D, z + 0.5D, yaw, partialTicks, true);
        } catch (RuntimeException ignored) {
            // Not drawable this frame: the tube stands empty.
        } finally {
            manager.setRenderShadow(shadows);
        }
    }

    // ------------------------------------------------------------------ light

    /**
     * Soft light over it all, additively: halos at the bands' ends and over the floor's ring; while someone mends in
     * it, a glow filling the tube and rings rising through it, slower as they near whole. Camera-relative.
     */
    private static void light(EnumFacing facing, double x, double y, double z, float time, float lit, float charge, boolean busy) {
        double ox = x + 0.5D, oy = y, oz = z + 0.5D;
        double angle = Math.toRadians(-facing.getHorizontalAngle());
        double cos = Math.cos(angle), sin = Math.sin(angle);

        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        WarlockFx.additive();

        float base = 0.3F + 0.7F * lit;
        for (int band : BANDS) {
            for (int side = -1; side <= 1; side += 2) {
                float a = side * OPENING;
                Vec3d end = at(ox, oy, oz, cos, sin, MathHelper.sin(a) * BAND_IN, band, MathHelper.cos(a) * BAND_IN);
                WarlockFx.glow(end, 0.18D, ICE, 0.45F * base);
                WarlockFx.glow(end, 0.5D, CYAN, 0.12F * base);
            }
        }
        Vec3d up = new Vec3d(0D, 1D, 0D);
        WarlockFx.glow(at(ox, oy, oz, cos, sin, 0F, FLOOR + 1F, 0F), 0.9D, CYAN, 0.12F * base);
        WarlockFx.glow(at(ox, oy, oz, cos, sin, 0F, ROOF - 1F, 0F), 0.8D, ICE, 0.16F * base);
        if (busy) {
            WarlockFx.glow(at(ox, oy, oz, cos, sin, 0F, 24F, 0F), 1.5D, CYAN, 0.1F + 0.06F * MathHelper.sin(time * 0.08F));
            // Rings of it rising through the tube: brisk while it has far to go, unhurried near whole.
            float speed = 0.012F + 0.02F * (1F - charge);
            for (int k = 0; k < 3; k++) {
                float rise = (time * speed + k / 3F) % 1F;
                float ry = FLOOR + 1F + rise * (ROOF - FLOOR - 2F);
                WarlockFx.ring(at(ox, oy, oz, cos, sin, 0F, ry, 0F), up, (GLASS_IN - 3F) / 16D, 0.05D, ICE,
                        0.45F * MathHelper.sin(rise * (float) Math.PI));
            }
        }

        GlStateManager.depthMask(true);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** A point in its model space (pixels), turned with it about y, camera-relative. */
    private static Vec3d at(double ox, double oy, double oz, double cos, double sin, float x, float y, float z) {
        double px = x / 16D, py = y / 16D, pz = z / 16D;
        // Turned about y as glRotate turns it.
        return new Vec3d(ox + px * cos + pz * sin, oy + py, oz - px * sin + pz * cos);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static float[] scale(float[] c, float by) {
        return new float[]{c[0] * by, c[1] * by, c[2] * by};
    }

    @Override
    public boolean isGlobalRenderer(TileSynthChamber tile) {
        // Its bounds (TileSynthChamber#getRenderBoundingBox) cover all of it: culled like anything else.
        return false;
    }
}
