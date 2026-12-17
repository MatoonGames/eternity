package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.item.ItemSynthGlasses;
import com.matoon.eternity.soul.client.ClientSouls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.function.Function;

/**
 * The Link Glasses as worn, after Stark's E.D.I.T.H. glasses: squared aviator lenses in thick black rims, a thin silver
 * rim inside each, a silver brow bar across the top with a stud at either end over the hinges, a silver bridge and nose
 * pads, and the temples back along the head. The lenses are tinted blue, darker at the top, and in them, faint, columns
 * of code run upward at two depths, with now and then a glint passing across. Worn as a helmet, on anyone with a head
 * shaped like a person's (and on the body of someone living in one). Built from geometry here, on the head, so it is
 * the same at every size of skin (the armour texture itself is empty, so the vanilla armour layer draws nothing).
 */
@SideOnly(Side.CLIENT)
public final class GlassesRender {

    private static final ResourceLocation WHITE = new ResourceLocation(Eternity.MODID, "textures/models/synth_glasses.png");
    private static final ResourceLocation CODE = new ResourceLocation(Eternity.MODID, "textures/models/synth_glasses_code.png");

    private static final int RIM = 0xFF1B1F24, SILVER = 0xFFC4CBD3, SILVER_DARK = 0xFF7E868F;
    /** Each lens: its centre either side of the nose, its half-width and half-height, its corners' radii, in pixels. */
    private static final float LENS_X = 2.05F, LENS_Y = -3.55F, HALF_W = 1.75F, HALF_H = 1.3F, TOP_R = 0.4F, BOTTOM_R = 0.85F;
    private static final float BLACK = 0.42F, SILVER_RIM = 0.6F;
    private static final int CORNER_STEPS = 4;
    private static final int FULL = EternityRenderTypes.FULL_BRIGHT;

    private static boolean added;

    private GlassesRender() {
    }

    /** On every renderer with a person's head, and on the players' (both skins). Once, at init. */
    public static void addLayers() {
        if (added) {
            return;
        }
        added = true;
        addToBipeds(Layer::new);
    }

    /**
     * Puts a layer made by {@code factory} on both player renderers and on every living renderer whose model is a
     * {@link ModelBiped} (which takes in the synthezoids').
     */
    static void addToBipeds(Function<RenderLivingBase<?>, LayerRenderer<EntityLivingBase>> factory) {
        for (RenderPlayer player : Minecraft.getMinecraft().getRenderManager().getSkinMap().values()) {
            player.addLayer(factory.apply(player));
        }
        for (Render<?> render : Minecraft.getMinecraft().getRenderManager().entityRenderMap.values()) {
            if (render instanceof RenderLivingBase && !(render instanceof RenderPlayer)
                    && ((RenderLivingBase<?>) render).getMainModel() instanceof ModelBiped) {
                RenderLivingBase<?> living = (RenderLivingBase<?>) render;
                living.addLayer(factory.apply(living));
            }
        }
    }

    /**
     * The model the entity is drawn with this frame: its renderer's now, not the one this layer was added to. Galacticraft
     * swaps the player renderers for its own after the layers go on, and the old model is never posed.
     */
    static ModelBase liveModel(EntityLivingBase entity, RenderLivingBase<?> parent) {
        Render<?> render = Minecraft.getMinecraft().getRenderManager().getEntityRenderObject(entity);
        return render instanceof RenderLivingBase ? ((RenderLivingBase<?>) render).getMainModel() : parent.getMainModel();
    }

    /** Whether they wear the glasses as a helmet (or the player living in this body does). */
    public static boolean wears(EntityLivingBase entity) {
        if (entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof ItemSynthGlasses) {
            return true;
        }
        EntityPlayer wearer = ClientSouls.wearer(entity);
        return wearer != null && wearer != entity && wearer.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof ItemSynthGlasses;
    }

    /**
     * Moves the matrix from a biped's root to its head's own space, as {@link ModelBiped#render} draws the head: down
     * for a sneak, smaller for a child (layers must do this themselves in 1.12). A synthezoid's model has no lift for a
     * crouch (its bones carry it, as in 1.20).
     */
    static void toHead(EntityLivingBase entity, ModelBiped model) {
        if (sneakLift(entity, model)) {
            GlStateManager.translate(0F, 0.2F, 0F);
        }
        if (model.isChild) {
            GlStateManager.scale(0.75F, 0.75F, 0.75F);
            GlStateManager.translate(0F, 1F, 0F);
        }
        model.bipedHead.postRender(0.0625F);
    }

    /** Whether {@link ModelBiped#render} lifts this model for a sneak (and so a layer on it must too). */
    static boolean sneakLift(EntityLivingBase entity, ModelBiped model) {
        return entity.isSneaking() && !(model instanceof ModelSynthezoid);
    }

    static class Layer implements LayerRenderer<EntityLivingBase> {

        private final RenderLivingBase<?> parent;

        Layer(RenderLivingBase<?> parent) {
            this.parent = parent;
        }

        @Override
        public void doRenderLayer(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                                  float netHeadYaw, float headPitch, float scale) {
            ModelBase main = GlassesRender.liveModel(entity, parent);
            if (!(main instanceof ModelBiped)) {
                return;
            }
            ModelBiped model = (ModelBiped) main;
            if (entity.isInvisible() || !model.bipedHead.showModel || model.bipedHead.isHidden || !wears(entity)) {
                return;
            }
            // In front of the hat layer a player's skin (and a zombie's) has; a synthezoid's face has none.
            float face = model instanceof ModelSynthezoid ? -4.15F : -4.5F;
            GlStateManager.pushMatrix();
            toHead(entity, model);
            draw(EternityRenderTypes.currentLight(), face, ageInTicks, entity.getEntityId());
            GlStateManager.popMatrix();
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }

    /** The glasses, the GL matrix in a head's space (as its box is drawn), its face at {@code face} pixels forward of its middle. */
    public static void draw(int light, float face, float time, int seed) {
        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        float front = face - 0.42F, back = face - 0.06F;
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();

        Minecraft.getMinecraft().getTextureManager().bindTexture(WHITE);
        GlStateManager.enableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
        EternityRenderTypes.quads(b);
        for (int side = -1; side <= 1; side += 2) {
            float cx = side * LENS_X;
            float[][] outer = outline(cx, LENS_Y, 0F), black = outline(cx, LENS_Y, BLACK), inner = outline(cx, LENS_Y, SILVER_RIM);
            ring(b, outer, black, front, back, RIM, light);
            ring(b, black, inner, front + 0.08F, back - 0.08F, SILVER, light);
            // The hinge, the temple back along the side of the head, and its tip bending down behind the ear.
            float hx = side * (LENS_X + HALF_W), tx = side * 4.62F;
            box(b, Math.min(hx, tx), LENS_Y - HALF_H - 0.05F, front + 0.04F, Math.max(hx, tx), LENS_Y - HALF_H + 0.45F, back + 0.1F, RIM, light);
            box(b, Math.min(tx, tx + side * 0.16F), LENS_Y - HALF_H - 0.02F, back + 0.1F, Math.max(tx, tx + side * 0.16F), LENS_Y - HALF_H + 0.26F, 2.6F, SILVER_DARK, light);
            box(b, Math.min(tx, tx + side * 0.16F), LENS_Y - HALF_H - 0.02F, 2.6F, Math.max(tx, tx + side * 0.16F), LENS_Y + 0.4F, 3.0F, RIM, light);
            // The stud at the end of the brow bar.
            float sx = side * (LENS_X + HALF_W - 0.35F);
            box(b, sx - 0.17F, LENS_Y - HALF_H - 0.5F, front - 0.12F, sx + 0.17F, LENS_Y - HALF_H - 0.16F, front + 0.1F, SILVER, light);
            // A nose pad.
            float px = side * 0.5F;
            box(b, Math.min(px, px + side * 0.22F), LENS_Y + 0.15F, back - 0.05F, Math.max(px, px + side * 0.22F), LENS_Y + 0.6F, back + 0.25F, SILVER_DARK, light);
        }
        // The brow bar across the top of both, and the bridge under it.
        float barTop = LENS_Y - HALF_H - 0.42F;
        box(b, -(LENS_X + HALF_W + 0.1F), barTop, front + 0.02F, LENS_X + HALF_W + 0.1F, barTop + 0.24F, back - 0.04F, SILVER, light);
        box(b, -0.42F, LENS_Y - HALF_H + 0.25F, front + 0.1F, 0.42F, LENS_Y - HALF_H + 0.47F, back - 0.08F, SILVER, light);
        box(b, -0.42F, LENS_Y - HALF_H - 0.18F, front + 0.1F, 0.42F, LENS_Y - HALF_H + 0.02F, back - 0.08F, SILVER_DARK, light);
        tess.draw();

        // The lenses, tinted: deeper at the top.
        float lensZ = (front + back) * 0.5F;
        EternityRenderTypes.translucent(WHITE, false);
        EternityRenderTypes.quads(b);
        for (int side = -1; side <= 1; side += 2) {
            fan(b, outline(side * LENS_X, LENS_Y, SILVER_RIM - 0.02F), side * LENS_X, LENS_Y, lensZ, light);
        }
        tess.draw();

        // The code running up them, and a glint now and then.
        EternityRenderTypes.glow(CODE);
        EternityRenderTypes.quads(b);
        float hw = HALF_W - SILVER_RIM - 0.25F, hh = HALF_H - SILVER_RIM - 0.05F;
        float flicker = 0.85F + 0.15F * MathHelper.sin(time * 0.37F + seed) * MathHelper.sin(time * 0.11F);
        for (int side = -1; side <= 1; side += 2) {
            float cx = side * LENS_X;
            float u0 = side < 0 ? 0F : 0.5F;
            scroll(b, cx - hw, LENS_Y - hh, cx + hw, LENS_Y + hh, lensZ - 0.03F, u0, 0.36F, time * 0.006F + seed * 0.13F + side * 0.31F,
                    0.36F * flicker);
            scroll(b, cx - hw, LENS_Y - hh, cx + hw, LENS_Y + hh, lensZ - 0.015F, u0 + 0.2F, 0.24F, time * 0.0035F + seed * 0.07F + 0.5F,
                    0.16F * flicker);
        }
        tess.draw();
        EternityRenderTypes.glow(WHITE);
        EternityRenderTypes.quads(b);
        for (int side = -1; side <= 1; side += 2) {
            glint(b, side * LENS_X, hw, hh, lensZ - 0.04F, time + side * 9F + seed * 3F);
        }
        tess.draw();
        GlStateManager.popMatrix();
        EternityRenderTypes.reset();
        before.restore();
    }

    // ------------------------------------------------------------------ shapes

    /** A lens's outline, {@code inset} in from the outermost: a rounded rectangle, rounder below than above. */
    private static float[][] outline(float cx, float cy, float inset) {
        float hw = HALF_W - inset, hh = HALF_H - inset;
        float rt = Math.max(0.05F, TOP_R - inset * 0.5F), rb = Math.max(0.05F, BOTTOM_R - inset * 0.6F);
        float[][] corners = {{cx + hw - rt, cy - hh + rt, rt, -90F}, {cx + hw - rb, cy + hh - rb, rb, 0F}, {cx - hw + rb, cy + hh - rb, rb, 90F},
                {cx - hw + rt, cy - hh + rt, rt, 180F}};
        float[][] points = new float[4 * (CORNER_STEPS + 1)][];
        int k = 0;
        for (float[] c : corners) {
            for (int i = 0; i <= CORNER_STEPS; i++) {
                float a = (c[3] + 90F * i / CORNER_STEPS) * (float) (Math.PI / 180D);
                points[k++] = new float[]{c[0] + MathHelper.cos(a) * c[2], c[1] + MathHelper.sin(a) * c[2]};
            }
        }
        return points;
    }

    /** A rim between two outlines: its front, its back, and its outer and inner walls. */
    private static void ring(BufferBuilder vc, float[][] out, float[][] in, float z0, float z1, int colour, int light) {
        int count = out.length;
        int dark = darker(colour);
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            quad(vc, out[i][0], out[i][1], z0, out[j][0], out[j][1], z0, in[j][0], in[j][1], z0, in[i][0], in[i][1], z0, 0F, 0F, -1F, colour, light);
            quad(vc, in[i][0], in[i][1], z1, in[j][0], in[j][1], z1, out[j][0], out[j][1], z1, out[i][0], out[i][1], z1, 0F, 0F, 1F, dark, light);
            float ex = out[j][0] - out[i][0], ey = out[j][1] - out[i][1], len = MathHelper.sqrt(ex * ex + ey * ey) + 1.0E-4F;
            quad(vc, out[i][0], out[i][1], z0, out[i][0], out[i][1], z1, out[j][0], out[j][1], z1, out[j][0], out[j][1], z0, ey / len, -ex / len, 0F, colour, light);
            quad(vc, in[j][0], in[j][1], z0, in[j][0], in[j][1], z1, in[i][0], in[i][1], z1, in[i][0], in[i][1], z0, -ey / len, ex / len, 0F, dark, light);
        }
    }

    /** A lens filling an outline: blue, deeper and denser at its top (each triangle a quad with a doubled corner). */
    private static void fan(BufferBuilder vc, float[][] edge, float cx, float cy, float z, int light) {
        int count = edge.length;
        float top = cy - HALF_H, height = HALF_H * 2F;
        int cc = tint(0.5F);
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            int ci = tint((edge[i][1] - top) / height), cj = tint((edge[j][1] - top) / height);
            vertex(vc, cx, cy, z, 0.5F, 0.5F, cc, light, 0F, 0F, -1F);
            vertex(vc, edge[i][0], edge[i][1], z, 0.5F, 0.5F, ci, light, 0F, 0F, -1F);
            vertex(vc, edge[j][0], edge[j][1], z, 0.5F, 0.5F, cj, light, 0F, 0F, -1F);
            vertex(vc, edge[j][0], edge[j][1], z, 0.5F, 0.5F, cj, light, 0F, 0F, -1F);
        }
    }

    private static int tint(float down) {
        down = MathHelper.clamp(down, 0F, 1F);
        int a = (int) lerp(down, 165F, 95F);
        int r = (int) lerp(down, 40F, 140F), g = (int) lerp(down, 86F, 196F), b = (int) lerp(down, 200F, 255F);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /**
     * Code scrolling up a rectangle, {@code span} of the texture's width across it, offset by {@code offset} of its
     * height; split in two where the texture runs out and starts again (it doesn't wrap by itself).
     */
    private static void scroll(BufferBuilder vc, float x0, float y0, float x1, float y1, float z, float u0, float span, float offset, float brightness) {
        float u1 = u0 + span;
        // The texture is twice as tall as wide: as much of its height as keeps the glyphs square.
        float vSpan = (y1 - y0) / (x1 - x0) * span * 0.5F;
        float v0 = offset - (float) Math.floor(offset);
        int c = grey(brightness);
        if (v0 + vSpan <= 1F) {
            rect(vc, x0, y0, x1, y1, z, u0, v0, u1, v0 + vSpan, c);
        } else {
            float cut = y0 + (y1 - y0) * (1F - v0) / vSpan;
            rect(vc, x0, y0, x1, cut, z, u0, v0, u1, 1F, c);
            rect(vc, x0, cut, x1, y1, z, u0, 0F, u1, v0 + vSpan - 1F, c);
        }
    }

    /** Now and then a glint passing across the lens, slanted, gone as fast as it came. */
    private static void glint(BufferBuilder vc, float cx, float hw, float hh, float z, float time) {
        float cycle = time % 90F;
        if (cycle < 0F) {
            cycle += 90F;
        }
        if (cycle > 14F) {
            return;
        }
        float t = cycle / 14F;
        float x = cx - hw - 0.6F + (hw * 2F + 1.2F) * t;
        float a = MathHelper.sin(t * (float) Math.PI) * 0.5F;
        int c = grey(a);
        // A slanted band of white light.
        float slant = 0.5F, w = 0.18F;
        float xa = MathHelper.clamp(x - slant, cx - hw, cx + hw), xb = MathHelper.clamp(x + slant, cx - hw, cx + hw);
        if (xb - xa < 0.05F) {
            return;
        }
        vertex(vc, MathHelper.clamp(x + slant - w, cx - hw, cx + hw), -hh + LENS_Y, z, 0.01F, 0.01F, c, FULL, 0F, 0F, -1F);
        vertex(vc, MathHelper.clamp(x - slant - w, cx - hw, cx + hw), hh + LENS_Y, z, 0.01F, 0.01F, c, FULL, 0F, 0F, -1F);
        vertex(vc, MathHelper.clamp(x - slant + w, cx - hw, cx + hw), hh + LENS_Y, z, 0.01F, 0.01F, c, FULL, 0F, 0F, -1F);
        vertex(vc, MathHelper.clamp(x + slant + w, cx - hw, cx + hw), -hh + LENS_Y, z, 0.01F, 0.01F, c, FULL, 0F, 0F, -1F);
    }

    private static void rect(BufferBuilder vc, float x0, float y0, float x1, float y1, float z, float u0, float v0, float u1, float v1, int colour) {
        // The texture's top is the top of the lens; the code moves up as v grows.
        vertex(vc, x0, y0, z, u0, v0, colour, FULL, 0F, 0F, -1F);
        vertex(vc, x0, y1, z, u0, v1, colour, FULL, 0F, 0F, -1F);
        vertex(vc, x1, y1, z, u1, v1, colour, FULL, 0F, 0F, -1F);
        vertex(vc, x1, y0, z, u1, v0, colour, FULL, 0F, 0F, -1F);
    }

    // ------------------------------------------------------------------ the shared helpers (now in EternityRenderTypes)

    static void box(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1, int colour, int light) {
        EternityRenderTypes.box(b, x0, y0, z0, x1, y1, z1, colour, light);
    }

    static void quad(BufferBuilder b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                     float dx, float dy, float dz, float nx, float ny, float nz, int colour, int light) {
        EternityRenderTypes.quad(b, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz, colour, light);
    }

    static void vertex(BufferBuilder b, float x, float y, float z, float u, float v, int argb, int light, float nx, float ny, float nz) {
        EternityRenderTypes.vertex(b, x, y, z, u, v, argb, light, nx, ny, nz);
    }

    static int darker(int argb) {
        return EternityRenderTypes.darker(argb);
    }

    static int grey(float brightness) {
        int v = (int) (MathHelper.clamp(brightness, 0F, 1F) * 255F);
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}
