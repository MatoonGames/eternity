package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.block.BlockRegenerationCradle;
import com.matoon.eternity.block.TileRegenerationCradle;
import com.matoon.eternity.block.TileRegenerationCradle.Stage;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import com.matoon.eternity.item.ItemSolarGem;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;
import javax.vecmath.Vector3f;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Regeneration Cradle, as in the Avengers' lab. A deep gunmetal tub on a stepped plinth: ribbed walls with rails
 * along their tops and an emitter on each rail, a padded bed with light in its seams, a cowl at the head with a crown
 * of emitters bowed over where the head lies, a console at the foot. Rows of teal lights run down the inside of both
 * walls. A ribbed gantry arch rides the rails: the printer.
 * <p>
 * Building ({@link Stage}), the lights ripple on from foot to head; the gantry sweeps the length of the bed and the
 * body is printed line by line behind its scan ({@link CradlePrint}): every part's edges, then its circuitry, each line
 * crawling out from a white-hot pen that the arch's and rails' lasers hold on, the scan's plane burning where it cuts
 * each part and a shell of teal light filling in behind it. It sweeps back laying the muscle, red fibres running down
 * every limb, and forward again laying the skin, the circuits flaring as it closes over them and staying faintly lit
 * beneath. Each layer is cut exactly at the scan (a GL clip plane), never faded in. Then it parks over the head, the
 * crown fires into the brow, and a web of orange fire grows out from there across the skull as the mind comes alive,
 * the stone igniting in the brow and the body twitching. Last the cradle vents: the lights flash white and dry ice
 * pours over its walls ({@code TileRegenerationCradle} spawns the fog). A teal haze hangs in the tub throughout.
 * <p>
 * Drawn by the foot's tile alone (the block itself draws nothing). The frame is a 256x256 model built from
 * {@code regeneration_cradle.parts}; every light is drawn with Warlock's soft primitives ({@link WarlockFx}),
 * camera-relative, and only within {@link #LIGHT_RANGE}.
 */
@SideOnly(Side.CLIENT)
public class RenderRegenerationCradle extends TileEntitySpecialRenderer<TileRegenerationCradle> {

    static final ResourceLocation TEXTURE = new ResourceLocation(Eternity.MODID, "textures/entity/regeneration_cradle.png");
    static final ResourceLocation GLOW = new ResourceLocation(Eternity.MODID, "textures/entity/regeneration_cradle_glow.png");
    /** A teal lattice over the body's boxes, for the light it is first built of (and a phasing synthezoid). */
    public static final ResourceLocation WIRE = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_wire.png");
    static final ResourceLocation MUSCLE = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_muscle.png");

    // The palette: the lab's teal, its hot white heart, the mind's orange fire and its gold core, the flare's blue.
    static final float[] TEAL = {0.25F, 1F, 0.88F}, TEAL_DEEP = {0.05F, 0.55F, 0.6F}, ICE = {0.85F, 1F, 1F},
            NEURAL = {1F, 0.55F, 0.12F}, NEURAL_HOT = {1F, 0.85F, 0.45F}, FLARE = {0.45F, 0.7F, 1F};

    // Where things are, in pixels in the cradle's own space (regeneration_cradle.parts): x across, y down from the
    // floor, z from the foot (-8) to the head (24).
    /** How far off its light is still drawn, in blocks. */
    private static final double LIGHT_RANGE = 48.0D;
    /** The bed's top. */
    private static final float BED = -5.0F;
    /** The rows of lights down the inside of the walls, one on each terrace: how far out, how high. */
    private static final float[][] LIGHT_ROWS = {{6.2F, -5.6F}, {7.0F, -8.4F}, {7.5F, -11.2F}};
    /** The gantry's emitter bar, under its crown, and the arch it hangs from (centre height, radius). */
    private static final float GANTRY_BAR = -19.4F, ARCH_Y = -13.0F, ARCH_R = 7.1F;
    /** The rail emitters, three a side (their lenses' z). */
    private static final float[] EMITTER_Z = {-3.0F, 5.0F, 13.0F};
    /** The crown's emitters, under the hood over the head. */
    private static final float[] CROWN_X = {-4.0F, -2.0F, 0.0F, 2.0F, 4.0F};

    /** How the body lies: its scale, and where its parts fall along the bed (z, pixels), feet first. */
    private static final float BODY_SCALE = 0.78F, BODY_Y = -6.56F;
    /** Where the print's cut runs from and to along the bed: just past the soles and the crown. */
    private static final float CUT_FOOT = -7.0F, CUT_HEAD = 22.0F;
    /** The muscle's red, for its fibres and the cut it is laid at. */
    static final float[] FLESH = {1F, 0.32F, 0.24F}, FLESH_HOT = {1F, 0.8F, 0.7F};
    private static final float PX = 0.0625F;

    /** The frame's model: its parts list's bones and boxes, the two top bones being the frame and the gantry. */
    private static final class CradleModel extends ModelBase {
        final Map<String, ModelRenderer> named;

        CradleModel() {
            named = ModelSynthezoid.build(this, SynthezoidParts.cradle(), Collections.<String, ModelRenderer>emptyMap());
        }
    }

    private final ModelRenderer frame, gantry;
    /** The frame's and gantry's boxes with light in their seams. */
    private final GlowMask glowMask;
    private final ModelSynthezoid body;

    /** The neural web: branches over the head, in its own model space, each point with the time it lights. */
    private static final List<float[][]> WEB = web();

    public RenderRegenerationCradle() {
        CradleModel model = new CradleModel();
        frame = model.named.get("frame");
        gantry = model.named.get("gantry");
        glowMask = new GlowMask(GlowMask.parts(model.named, SynthezoidParts.cradle()), SynthezoidParts.cradle().boxes);
        body = new ModelSynthezoid();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(TileRegenerationCradle tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (tile.getWorld() == null) {
            return;
        }
        IBlockState state = tile.getWorld().getBlockState(tile.getPos());
        if (!(state.getBlock() instanceof BlockRegenerationCradle) || state.getValue(BlockRegenerationCradle.HEAD)) {
            return;
        }
        EnumFacing facing = state.getValue(BlockRegenerationCradle.FACING);
        float time = tile.getWorld().getTotalWorldTime() + partialTicks;
        float p = tile.isBuilding() ? MathHelper.clamp((tile.getProgress() + partialTicks) / TileRegenerationCradle.total(), 0.0F, 1.0F) : -1.0F;
        Look look = new Look(p, time);
        int light = EternityRenderTypes.currentLight();

        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5D, y, z + 0.5D);
        GlStateManager.rotate(-facing.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
        // Model space: y down, z from the foot to the head.
        GlStateManager.scale(-1.0F, -1.0F, 1.0F);
        GlStateManager.enableRescaleNormal();

        solid(TEXTURE, light);
        frame.render(PX);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, look.gantry / 16.0F);
        gantry.render(PX);
        GlStateManager.popMatrix();

        // Only the boxes with light in their seams: the rest would add nothing.
        EternityRenderTypes.glow(GLOW);
        glowMask.hideDark(GLOW);
        try {
            GlStateManager.color(look.seams, look.seams, look.seams, 1.0F);
            frame.render(PX);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, 0.0F, look.gantry / 16.0F);
            GlStateManager.color(look.bar, look.bar, look.bar, 1.0F);
            gantry.render(PX);
            GlStateManager.popMatrix();
        } finally {
            glowMask.restore();
        }
        EternityRenderTypes.reset();

        if (p >= 0.0F) {
            body(tile, look, light);
        }
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();

        // Its light, only near enough to see it, over what is drawn.
        double dx = x + 0.5D, dy = y + 0.5D, dz = z + 0.5D;
        if (dx * dx + dy * dy + dz * dz < LIGHT_RANGE * LIGHT_RANGE) {
            Matrix4f cradle = identity();
            translate(cradle, (float) (x + 0.5D), (float) y, (float) (z + 0.5D));
            rotY(cradle, -facing.getHorizontalAngle() * (float) Math.PI / 180.0F);
            scale(cradle, -1.0F, -1.0F, 1.0F);
            light(tile, cradle, look);
        }
        EternityRenderTypes.reset();
        before.restore();
    }

    /** Solid, lit as the world round it is, both sides of every face. */
    private void solid(ResourceLocation texture, int light) {
        bindTexture(texture);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        GlStateManager.depthMask(true);
        GlStateManager.disableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
    }

    /** Built with the Solar Gem in its brow, any body comes out of the cradle as New Vision. */
    private static boolean newVision(TileRegenerationCradle tile) {
        return ItemSolarGem.is(tile.getBuildStone());
    }

    /** The body whose boxes it is printed as. */
    private static Variant shape(TileRegenerationCradle tile) {
        return newVision(tile) ? Variant.VISION : tile.getVariant();
    }

    private static ResourceLocation skin(TileRegenerationCradle tile) {
        return newVision(tile) ? RenderSynthezoid.NEW_VISION_SKIN : RenderSynthezoid.skin(tile.getVariant());
    }

    private static boolean stone(TileRegenerationCradle tile) {
        return tile.getBuildStone().getItem() instanceof ItemInfinityStone;
    }

    /** How everything looks this frame, worked out once from how far along the build is. */
    private static final class Look {
        final float p, time;
        final Stage stage;
        /** Where along its stage the build is, 0 to 1. */
        final float t;
        /** The gantry's z, and where its scan falls. */
        final float gantry;
        /** How bright the static seams and the gantry's bar burn. */
        final float seams, bar;
        /** The haze in the tub. */
        final float haze;
        /**
         * Where the print is cut along the bed (pixels): the scan, fanning from the gantry's bar, reaches past the
         * rails' ends, so it covers the whole body from heel to crown though the gantry itself stops short of the cowl.
         */
        final float cut;

        Look(float p, float time) {
            this.p = p;
            this.time = time;
            if (p < 0.0F) {
                stage = null;
                t = 0.0F;
                gantry = -5.5F;
                cut = -7.0F;
                seams = 0.35F + 0.08F * MathHelper.sin(time * 0.05F);
                bar = 0.25F;
                haze = 0.0F;
                return;
            }
            stage = Stage.at(p);
            t = stage.local(p);
            gantry = TileRegenerationCradle.gantry(p);
            cut = lerp((gantry + 5.5F) / 21.5F, CUT_FOOT, CUT_HEAD);
            float flash = stage == Stage.VENT ? 1.0F - t : 0.0F;
            seams = stage == Stage.BOOT ? 0.35F + 0.65F * t : 0.85F + 0.15F * MathHelper.sin(time * 0.3F) + flash;
            bar = stage == Stage.BOOT ? 0.25F + 0.75F * t : stage == Stage.VENT ? 1.0F - 0.75F * t : 0.9F + 0.1F * MathHelper.sin(time * 0.9F);
            haze = stage == Stage.BOOT ? t : stage == Stage.VENT ? 1.0F + 1.5F * MathHelper.sin(t * (float) Math.PI) : 1.0F;
        }

        /** The scan's line, while the gantry is printing. */
        boolean scanning() {
            return stage == Stage.LATTICE || stage == Stage.MUSCLE || stage == Stage.SKIN;
        }
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ------------------------------------------------------------------ the body

    /** No cut ({@link #parts}), the part headward of the scan cut away, or the part footward of it. */
    private static final int WHOLE = 0, CUT_HEADWARD = 1, CUT_FOOTWARD = -1;

    /**
     * The body, its layers each laid exactly where the scan has passed: the light it is first printed as up the bed,
     * then the muscle back down it, then the skin up it again (each cut at the scan's plane by a GL clip plane;
     * {@link #print} draws the lines over them). GL matrix in the cradle's space.
     */
    private void body(TileRegenerationCradle tile, Look look, int light) {
        Variant variant = shape(tile);
        Stage stage = look.stage;
        body.lying(variant, newVision(tile));
        twitch(look);
        boolean stone = stone(tile), solar = ItemSolarGem.is(tile.getBuildStone());
        // Built without a stone, its brow takes the core when its mind is lit; until then it is left smooth.
        body.bareBrow(!stone);
        ResourceLocation skinTex = skin(tile), glowTex = newVision(tile) ? RenderSynthezoid.NEW_VISION_GLOW : RenderSynthezoid.glow(variant);
        float u = look.time * 0.004F;
        float w = 0.42F + 0.1F * MathHelper.sin(look.time * 0.4F);
        float cut = look.cut;
        switch (stage) {
            case BOOT:
                break;
            case LATTICE:
            case MUSCLE:
                if (stage == Stage.MUSCLE) {
                    solid(MUSCLE, light);
                    parts(CUT_FOOTWARD, cut);
                }
                // The light it is printed in, where the lattice is drawn and the muscle not yet laid.
                EternityRenderTypes.swirl(WIRE, u, u * 0.5F);
                GlStateManager.color(TEAL[0] * w, TEAL[1] * w, TEAL[2] * w, 1.0F);
                parts(CUT_HEADWARD, cut);
                EternityRenderTypes.reset();
                break;
            case SKIN:
                solid(MUSCLE, light);
                parts(CUT_FOOTWARD, cut);
                solid(skinTex, light);
                parts(CUT_HEADWARD, cut);
                glow(glowTex, CUT_HEADWARD, cut);
                break;
            default:
                solid(skinTex, light);
                parts(WHOLE, cut);
                glow(glowTex, WHOLE, cut);
                break;
        }
        if (stone && stage.ordinal() >= Stage.MIND.ordinal() && (stage != Stage.MIND || look.t > 0.45F)) {
            solid(skinTex, light);
            GlStateManager.pushMatrix();
            toBody();
            RenderSynthezoid.renderStone(body, tile.getBuildStone());
            GlStateManager.popMatrix();
        } else if ((solar || body.cored()) && stage.ordinal() >= Stage.MIND.ordinal()) {
            // Dark as the web of fire grows over the skull, then lit as the stone would ignite, in a flash.
            float t = stage == Stage.MIND ? look.t : 1F;
            float ignite = MathHelper.clamp((t - 0.45F) / 0.08F, 0F, 1F);
            float flash = t > 0.45F ? (1F - ignite) * 0.9F : 0F;
            GlStateManager.pushMatrix();
            toBody();
            if (solar) {
                SolarCore.render(body, light, look.time, 0.04F + 0.96F * ignite, flash);
            } else {
                SynthCore.render(body, variant, light, look.time, 0.04F + 0.96F * ignite, flash);
            }
            GlStateManager.popMatrix();
        }
        EternityRenderTypes.reset();
    }

    /** The body's light (only its boxes with any), over what was just drawn. */
    private void glow(ResourceLocation texture, int side, float cut) {
        EternityRenderTypes.glow(texture);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        body.glowMask.hideDark(texture);
        try {
            parts(side, cut);
        } finally {
            body.glowMask.restore();
        }
        EternityRenderTypes.reset();
    }

    /**
     * The body's six parts as posed, in whatever state is set, cut at the scan ({@code cut}, pixels along the bed)
     * on the given side. The plane is given in the cradle's space, where the GL matrix is now.
     */
    private void parts(int side, float cut) {
        if (side == CUT_HEADWARD) {
            // Keep z <= cut.
            EternityRenderTypes.clip(0, 0.0D, 0.0D, -1.0D, cut / 16.0D);
        } else if (side == CUT_FOOTWARD) {
            // Keep z >= cut.
            EternityRenderTypes.clip(0, 0.0D, 0.0D, 1.0D, -cut / 16.0D);
        }
        GlStateManager.pushMatrix();
        toBody();
        body.head.render(PX);
        body.body.render(PX);
        body.rightArm.render(PX);
        body.leftArm.render(PX);
        body.rightLeg.render(PX);
        body.leftLeg.render(PX);
        GlStateManager.popMatrix();
        EternityRenderTypes.unclip();
    }

    /** From the cradle's space to the lying body's model space, on the GL matrix. */
    private static void toBody() {
        GlStateManager.translate(0.0F, BODY_Y / 16.0F, 8.0F / 16.0F);
        GlStateManager.scale(BODY_SCALE, BODY_SCALE, BODY_SCALE);
        GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.translate(0.0F, -8.0F / 16.0F, 0.0F);
    }

    /** The same, as a matrix on the cradle's own. */
    private static Matrix4f toBody(Matrix4f cradle) {
        Matrix4f m = new Matrix4f(cradle);
        translate(m, 0.0F, BODY_Y / 16.0F, 8.0F / 16.0F);
        scale(m, BODY_SCALE, BODY_SCALE, BODY_SCALE);
        rotX(m, -(float) Math.PI / 2.0F);
        translate(m, 0.0F, -8.0F / 16.0F, 0.0F);
        return m;
    }

    /** As the mind takes, the body jerks: a hand, the head, the shoulders. */
    private void twitch(Look look) {
        if (look.stage != Stage.MIND || look.t < 0.55F) {
            return;
        }
        float s = (look.t - 0.55F) / 0.45F;
        float jerk = (float) Math.pow(Math.max(0.0F, MathHelper.sin(look.time * 0.9F)), 12.0D) * (1.0F - s * 0.6F);
        float jerk2 = (float) Math.pow(Math.max(0.0F, MathHelper.sin(look.time * 0.63F + 1.7F)), 14.0D);
        body.rightArm.rotateAngleZ += 0.35F * jerk;
        body.rightArm.rotateAngleX -= 0.15F * jerk;
        body.leftArm.rotateAngleZ -= 0.2F * jerk2;
        body.head.rotateAngleY += 0.25F * jerk2 - 0.12F * jerk;
        body.rightLeg.rotateAngleX -= 0.1F * jerk2;
    }

    // ------------------------------------------------------------------ matrices (javax.vecmath, column vectors as GL)

    private static Matrix4f identity() {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        return m;
    }

    private static void translate(Matrix4f m, float x, float y, float z) {
        Matrix4f step = identity();
        step.setTranslation(new Vector3f(x, y, z));
        m.mul(step);
    }

    private static void scale(Matrix4f m, float x, float y, float z) {
        Matrix4f step = identity();
        step.m00 = x;
        step.m11 = y;
        step.m22 = z;
        m.mul(step);
    }

    private static void rotX(Matrix4f m, float radians) {
        Matrix4f step = new Matrix4f();
        step.rotX(radians);
        m.mul(step);
    }

    private static void rotY(Matrix4f m, float radians) {
        Matrix4f step = new Matrix4f();
        step.rotY(radians);
        m.mul(step);
    }

    // ------------------------------------------------------------------ the light

    /** Everything that glows, camera-relative ({@code cradle} maps the cradle's space onto the camera's). */
    private void light(TileRegenerationCradle tile, Matrix4f cradle, Look look) {
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        WarlockFx.additive();

        wallLights(cradle, look);
        if (look.stage != null) {
            haze(cradle, look);
            if (look.scanning()) {
                curtain(cradle, look);
            }
            print(tile, cradle, look);
            if (look.stage == Stage.MIND) {
                mind(tile, cradle, look);
            }
        }
        // The gantry's bar.
        float bar = look.bar;
        Vec3d l = at(cradle, -4.8F, GANTRY_BAR + 0.1F, look.gantry), r = at(cradle, 4.8F, GANTRY_BAR + 0.1F, look.gantry);
        WarlockFx.strip(l, r, 0.035D, TEAL, 0.5F * bar);
        WarlockFx.glow(l.add(r).scale(0.5D), 0.35D, TEAL, 0.25F * bar);

        GlStateManager.depthMask(true);
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** A point in the cradle's space (pixels), camera-relative. */
    private static Vec3d at(Matrix4f m, float x, float y, float z) {
        Point3f v = new Point3f(x / 16.0F, y / 16.0F, z / 16.0F);
        m.transform(v);
        return new Vec3d(v.x, v.y, v.z);
    }

    /**
     * The lights down the inside of the walls, as the lab's: a row on each of the three terraces a side, each light a
     * hot point in a soft halo. Booting they come on from the foot to the head; while the gantry prints they swell as
     * it passes; at the mind they burn amber about the head; venting they flash white.
     * <p>
     * There are a hundred and two of them, three glows each (one each, idle), and every cradle in sight draws them
     * every frame: each glow is one quad of {@link ProcTex#glow}'s soft spot, and all of them go in one draw.
     */
    private static void wallLights(Matrix4f m, Look look) {
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(ProcTex.glow().getGlTextureId());
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int side = -1; side <= 1; side += 2) {
            for (int row = 0; row < LIGHT_ROWS.length; row++) {
                float out = LIGHT_ROWS[row][0], y = LIGHT_ROWS[row][1];
                for (int i = 0; i < 17; i++) {
                    float z = -6.0F + i * 1.65F;
                    float b;
                    float[] col = TEAL;
                    if (look.stage == null) {
                        b = 0.16F + 0.06F * MathHelper.sin(look.time * 0.05F + i * 0.4F + row);
                    } else if (look.stage == Stage.BOOT) {
                        float on = (z + 8.0F) / 32.0F + row * 0.05F;
                        b = look.t * 1.2F > on ? 1.0F - 0.45F * MathHelper.clamp((look.t * 1.2F - on) * 6.0F, 0.0F, 1.0F) : 0.04F;
                    } else {
                        float d = (z - look.gantry) / 4.0F;
                        b = 0.5F + 0.6F * (float) Math.exp(-d * d) + 0.07F * MathHelper.sin(look.time * 0.2F + i + row * 2);
                        if (look.stage == Stage.MIND && z > 13.0F) {
                            col = NEURAL;
                        }
                        if (look.stage == Stage.VENT) {
                            col = ICE;
                            b += 1.0F - look.t;
                        }
                    }
                    Vec3d c = at(m, side * out, y, z);
                    if (look.stage == null) {
                        // Idle, dim: one soft point each is all that shows.
                        sprite(buffer, c, 0.12D, col, 0.6F * b);
                        continue;
                    }
                    sprite(buffer, c, 0.035D + 0.02D * b, ICE, Math.min(1.0F, b));
                    sprite(buffer, c, 0.1D + 0.04D * b, col, 0.55F * b);
                    // The halo, soft and wide, as a lens catches a point of light.
                    sprite(buffer, c, 0.28D + 0.08D * b, col, 0.09F * b);
                }
            }
        }
        tessellator.draw();
        GlStateManager.disableTexture2D();
    }

    /**
     * A soft spot of light facing the camera, as {@link WarlockFx#glow} draws one, but as a single quad of the glow
     * texture (bound, and the buffer begun as textured quads). The texture's spot falls off faster than glow's fan does,
     * so it is drawn half as wide again: about as much light, a little softer.
     */
    private static void sprite(BufferBuilder buffer, Vec3d c, double radius, float[] col, float alpha) {
        double dist = c.length();
        alpha = Math.min(1.0F, alpha * WarlockFx.nearFade(dist));
        if (alpha <= 0.003F || dist < 1.0E-4D) {
            return;
        }
        Vec3d[] b = WarlockFx.basis(c.scale(1.0D / dist));
        Vec3d u = b[0].scale(radius * 1.5D), v = b[1].scale(radius * 1.5D);
        buffer.pos(c.x - u.x - v.x, c.y - u.y - v.y, c.z - u.z - v.z).tex(0, 0).color(col[0], col[1], col[2], alpha).endVertex();
        buffer.pos(c.x + u.x - v.x, c.y + u.y - v.y, c.z + u.z - v.z).tex(1, 0).color(col[0], col[1], col[2], alpha).endVertex();
        buffer.pos(c.x + u.x + v.x, c.y + u.y + v.y, c.z + u.z + v.z).tex(1, 1).color(col[0], col[1], col[2], alpha).endVertex();
        buffer.pos(c.x - u.x + v.x, c.y - u.y + v.y, c.z - u.z + v.z).tex(0, 1).color(col[0], col[1], col[2], alpha).endVertex();
    }

    /**
     * Teal haze hanging in the tub, thickest near the bed and drifting; shafts of the walls' light rising faintly through
     * it. Venting, it turns to white fog and boils up out of the tub.
     */
    private static void haze(Matrix4f m, Look look) {
        float density = look.haze;
        boolean vent = look.stage == Stage.VENT;
        float[] col = vent ? ICE : TEAL;
        for (int layer = 0; layer < 6; layer++) {
            float y = BED - 0.8F - layer * 1.5F - (vent ? look.t * 5.0F * layer / 5.0F : 0.0F);
            float drift = MathHelper.sin(look.time * 0.025F + layer * 1.9F);
            float a = (0.075F - layer * 0.01F) * density * (0.8F + 0.2F * drift);
            float cz = 7.5F + drift * 1.5F;
            softRect(at(m, drift * 0.6F, y, cz), at(m, 6.5F, y, cz).subtract(at(m, 0.0F, y, cz)),
                    at(m, 0.0F, y, 21.5F).subtract(at(m, 0.0F, y, cz)), col, a);
        }
        if (vent) {
            return;
        }
        // Shafts of light rising off the walls.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 6; i++) {
                float z = -4.0F + i * 4.6F + MathHelper.sin(look.time * 0.02F + i) * 0.6F;
                float a = 0.05F * density * (0.6F + 0.4F * MathHelper.sin(look.time * 0.07F + i * 1.3F + side));
                Vec3d base = at(m, side * 6.0F, -6.0F, z), top = at(m, side * 4.5F, -16.0F, z + 0.5F);
                WarlockFx.strip(base, top, 0.16D, 0.04D, TEAL, TEAL, a, 0.0F);
            }
        }
    }

    /** The colour a stage prints in: the light's teal, the muscle's red, the skin's white-teal. */
    private static float[] printColour(Stage stage) {
        return stage == Stage.MUSCLE ? FLESH : stage == Stage.SKIN ? ICE : TEAL;
    }

    /** The gantry's curtain of light, fanning from its bar down to where the print is cut across the body. */
    private static void curtain(Matrix4f m, Look look) {
        float[] col = printColour(look.stage);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= 8; i++) {
            float x = -5.0F + i * 1.25F;
            float edge = 1.0F - Math.abs(x) / 6.0F;
            Vec3d top = at(m, x, GANTRY_BAR + 0.2F, look.gantry), low = at(m, x * 1.15F, BED - 0.5F, look.cut);
            buffer.pos(top.x, top.y, top.z).color(col[0], col[1], col[2], 0.22F * edge).endVertex();
            buffer.pos(low.x, low.y, low.z).color(col[0], col[1], col[2], 0.04F * edge).endVertex();
        }
        tessellator.draw();
    }

    /**
     * The print ({@link CradlePrint}): every line of the body crawling out behind the scan from a white-hot pen, the
     * scan's plane glowing where it cuts each part, and the gantry's and the rails' emitters each holding a laser on
     * a pen as it draws. Sweeping up it draws the edges and the circuitry, sweeping back the muscle's fibres; as the
     * skin closes the circuits flare once and settle, faint, beneath it. As the mind takes, a wave of fire runs out of
     * the head along every circuit and packets of it keep running down them.
     */
    private void print(TileRegenerationCradle tile, final Matrix4f m, final Look look) {
        Stage stage = look.stage;
        if (stage == Stage.BOOT) {
            return;
        }
        // Every box shown, posed as the body lies this frame.
        body.lying(shape(tile), newVision(tile));
        twitch(look);
        final List<CradlePrint.Box> boxes = new ArrayList<>();
        body.visitShown(toBody(identity()), (at, id, cube) -> {
            Matrix4f bed = new Matrix4f(at);
            scale(bed, 1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
            Matrix4f camera = new Matrix4f(m);
            camera.mul(bed);
            SynthezoidParts.Box spec = body.spec(id);
            boxes.add(new CradlePrint.Box(cube, spec == null ? 0.0F : spec.inflate, bed, camera));
        });

        // How far each sweep has gone, along the bed the way it runs (+inf done, -inf not begun).
        int s = stage.ordinal();
        float inf = Float.POSITIVE_INFINITY;
        final float cut = look.cut;
        float lattice = s < Stage.LATTICE.ordinal() ? -inf : stage == Stage.LATTICE ? cut : inf;
        final float muscle = s < Stage.MUSCLE.ordinal() ? -inf : stage == Stage.MUSCLE ? -cut : inf;
        final float skin = s < Stage.SKIN.ordinal() ? -inf : stage == Stage.SKIN ? cut : inf;
        // The edges go once the mind is in; everything goes as it vents.
        final float vent = stage == Stage.VENT ? 1.0F - look.t : 1.0F;
        final float edges = s < Stage.MIND.ordinal() ? 1.0F : stage == Stage.MIND ? 1.0F - ease(look.t * 2.0F) : 0.0F;
        final boolean skinning = stage == Stage.SKIN;
        CradlePrint.Shade edgeShade = bz -> (1.0F - 0.5F * CradlePrint.covered(bz, muscle, -1.0F))
                * (1.0F - 0.92F * CradlePrint.covered(bz, skin, 1.0F)) * edges;
        // Under the skin the circuits stay faintly lit, after a flare as it closes over them.
        CradlePrint.Shade circuitShade = bz -> {
            float under = CradlePrint.covered(bz, skin, 1.0F);
            float flare = skinning ? under * 2.2F * (float) Math.exp(-Math.max(0.0F, cut - bz) / 2.5F) : 0.0F;
            return (1.0F - 0.3F * CradlePrint.covered(bz, muscle, -1.0F)) * (1.0F - 0.62F * under + flare) * vent;
        };
        CradlePrint.Shade fibreShade = bz -> 1.0F - CradlePrint.covered(bz, skin, 1.0F);
        // The mind's wave, running from the crown down the body.
        float growth = stage == Stage.MIND ? MathHelper.clamp((look.t - 0.12F) / 0.6F, 0.0F, 1.0F) : stage == Stage.VENT ? 1.0F : 0.0F;
        float wave = CUT_HEAD - growth * 32.0F;

        CradlePrint.Batch batch = new CradlePrint.Batch();
        CradlePrint.Placed placed = new CradlePrint.Placed();
        List<float[]> pens = new ArrayList<>(), cuts = new ArrayList<>();
        float[] printCol = printColour(stage);
        batch.begin();
        for (CradlePrint.Box box : boxes) {
            for (CradlePrint.Trace trace : CradlePrint.traces(box.cube(), box.inflate())) {
                placed.place(box, trace);
                float[] pen;
                if (trace.kind == CradlePrint.EDGE) {
                    pen = edges <= 0.0F ? null : CradlePrint.trace(batch, trace, placed, lattice, 1.0F, 0.0042F, TEAL, ICE, 0.5F, edgeShade);
                } else if (trace.kind == CradlePrint.FIBRE) {
                    pen = s > Stage.SKIN.ordinal() ? null
                            : CradlePrint.trace(batch, trace, placed, muscle, -1.0F, 0.0038F, FLESH, FLESH_HOT, 0.45F, fibreShade);
                } else {
                    boolean circuit = trace.kind == CradlePrint.CIRCUIT;
                    float[] col = TEAL;
                    if (growth > 0.0F && placed.bz[0] > wave) {
                        // Reached by the mind: fire as it arrives, a warm glow after.
                        float age = placed.bz[0] - wave;
                        col = CradlePrint.mix(TEAL, NEURAL, 0.35F + 0.65F * (float) Math.exp(-age / 4.0F));
                        if (circuit) {
                            packet(batch, trace, placed, look);
                        }
                    }
                    pen = CradlePrint.trace(batch, trace, placed, lattice, 1.0F, circuit ? 0.005F : 0.0038F, col, ICE,
                            circuit ? 0.7F : 0.38F, circuitShade);
                }
                if (pen != null) {
                    pens.add(pen);
                }
            }
            if (look.scanning()) {
                List<float[]> rim = CradlePrint.slice(box, cut);
                if (rim != null) {
                    slice(batch, rim, printCol, look);
                    cuts.add(rim.get(0));
                }
            }
        }
        if (look.scanning()) {
            lasers(batch, m, look, pens.isEmpty() ? cuts : pens, printCol);
        }
        batch.draw();
    }

    /** Where the scan cuts a part: its outline burning, the cut face lit over. */
    private static void slice(CradlePrint.Batch batch, List<float[]> rim, float[] col, Look look) {
        float[] c = new float[3];
        for (float[] p : rim) {
            c[0] += p[0] / rim.size();
            c[1] += p[1] / rim.size();
            c[2] += p[2] / rim.size();
        }
        float flick = 0.85F + 0.15F * MathHelper.sin(look.time * 1.1F + c[0] * 40.0F);
        batch.fan(c, rim, col, 0.2F * flick, 0.09F * flick);
        for (int i = 0; i < rim.size(); i++) {
            float[] a = rim.get(i), b = rim.get((i + 1) % rim.size());
            batch.line(a[0], a[1], a[2], b[0], b[1], b[2], 0.005F, ICE, 0.8F * flick, ICE, 0.8F * flick);
            batch.line(a[0], a[1], a[2], b[0], b[1], b[2], 0.022F, col, 0.22F * flick, col, 0.22F * flick);
        }
    }

    /** A packet of the mind's fire running down a circuit, a short tail behind it. */
    private static void packet(CradlePrint.Batch batch, CradlePrint.Trace trace, CradlePrint.Placed at, Look look) {
        float length = trace.length();
        if (length < 0.5F) {
            return;
        }
        float head = (look.time * 0.025F + trace.seed) % 1.0F * (length + 2.0F) - 1.0F;
        if (head < 0.0F || head - 0.9F > length) {
            return;
        }
        float[] a = along(trace, at, head - 0.9F), b = along(trace, at, head);
        batch.line(a[0], a[1], a[2], b[0], b[1], b[2], 0.006F, NEURAL, 0.0F, NEURAL_HOT, 0.9F);
        batch.dot(b[0], b[1], b[2], 0.02F, NEURAL_HOT, 0.8F);
    }

    /** The point a distance along a placed trace (pixels, held to its ends), on the camera. */
    private static float[] along(CradlePrint.Trace trace, CradlePrint.Placed at, float d) {
        d = MathHelper.clamp(d, 0.0F, trace.length());
        int k = 1;
        while (k < at.n - 1 && d > trace.arc[k]) {
            k++;
        }
        float f = MathHelper.clamp((d - trace.arc[k - 1]) / Math.max(1.0E-4F, trace.arc[k] - trace.arc[k - 1]), 0.0F, 1.0F);
        int i0 = (k - 1) * 3, i1 = k * 3;
        return new float[]{lerp(f, at.cam[i0], at.cam[i1]), lerp(f, at.cam[i0 + 1], at.cam[i1 + 1]), lerp(f, at.cam[i0 + 2], at.cam[i1 + 2])};
    }

    /** Where on the arch its own emitters sit: four along its inside, between its ribs. */
    private static Vec3d archEmitter(Matrix4f m, int i, float z) {
        double a = Math.toRadians(-54.0D + i * 36.0D);
        return at(m, (float) (Math.sin(a) * ARCH_R), (float) (ARCH_Y - Math.cos(a) * ARCH_R), z);
    }

    /**
     * The lasers: from the arch's emitters and the rails', two each, every one held on a pen as it draws (or, with
     * none drawing, on the cut), moving on to another every few ticks; a spark where each lands.
     */
    private static void lasers(CradlePrint.Batch batch, Matrix4f m, Look look, List<float[]> targets, float[] col) {
        if (targets.isEmpty()) {
            return;
        }
        List<Vec3d> sources = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            sources.add(archEmitter(m, i, look.gantry));
        }
        for (int side = -1; side <= 1; side += 2) {
            for (float ez : EMITTER_Z) {
                sources.add(at(m, side * 8.2F, -14.0F, ez));
            }
        }
        for (int i = 0; i < sources.size(); i++) {
            Vec3d from = sources.get(i);
            float fx = (float) from.x, fy = (float) from.y, fz = (float) from.z;
            for (int k = 0; k < 2; k++) {
                int j = i * 2 + k;
                int hold = (int) ((look.time + j * 2.3F) / 7.0F);
                float[] to = targets.get(Math.floorMod(hold * 7919 + j * 104729, targets.size()));
                float flick = 0.7F + 0.3F * MathHelper.sin(look.time * 2.3F + j * 1.7F);
                batch.line(fx, fy, fz, to[0], to[1], to[2], 0.0045F, col, 0.25F * flick, ICE, 0.7F * flick);
                batch.line(fx, fy, fz, to[0], to[1], to[2], 0.02F, col, 0.05F * flick, col, 0.14F * flick);
                batch.dot(to[0], to[1], to[2], 0.035F, ICE, 0.7F * flick);
            }
            batch.dot(fx, fy, fz, 0.06F, ICE, 0.9F);
            batch.dot(fx, fy, fz, 0.2F, col, 0.3F);
        }
    }

    /**
     * The mind lighting: the crown's beams converge on the brow, and from there a web of fire grows over the skull,
     * white-hot at its heart and orange at its edges, branch by branch, its tips sparking; the brow burns; a blue flare
     * streaks across the head as in the films; and the stone ignites.
     */
    private static void mind(TileRegenerationCradle tile, Matrix4f m, Look look) {
        float t = look.t;
        Matrix4f head = toBody(m);
        Vec3d brow = at(head, 0.0F, -5.3F, -4.3F);
        float charge = MathHelper.clamp(t * 3.0F, 0.0F, 1.0F);
        // The crown fires.
        for (int i = 0; i < CROWN_X.length; i++) {
            Vec3d from = at(m, CROWN_X[i], -18.0F, 16.6F);
            float flick = 0.7F + 0.3F * MathHelper.sin(look.time * 1.7F + i * 2.1F);
            WarlockFx.strip(from, brow, 0.015D, NEURAL_HOT, 0.55F * charge * flick);
            WarlockFx.strip(from, brow, 0.05D, NEURAL, 0.2F * charge * flick);
            WarlockFx.glow(from, 0.09D, NEURAL_HOT, 0.8F * charge);
        }
        // The web.
        float growth = MathHelper.clamp((t - 0.12F) / 0.6F, 0.0F, 1.0F);
        for (float[][] branch : WEB) {
            for (int k = 1; k < branch.length; k++) {
                float[] p0 = branch[k - 1], p1 = branch[k];
                if (p1[3] > growth) {
                    break;
                }
                float age = growth - p1[3];
                float flick = 0.6F + 0.4F * MathHelper.sin(look.time * 1.3F + p1[3] * 40.0F);
                float a = Math.min(1.0F, 0.35F + age * 3.0F) * flick;
                Vec3d a0 = at(head, p0[0], p0[1], p0[2]), a1 = at(head, p1[0], p1[1], p1[2]);
                double w = 0.012D * (1.0D - p1[3] * 0.6D);
                // Hot near the brow, cooling to orange along the branch.
                float[] core = p1[3] < 0.25F ? WarlockFx.WHITE : NEURAL_HOT;
                WarlockFx.strip(a0, a1, w, core, a);
                WarlockFx.strip(a0, a1, w * 3.5D, NEURAL, a * 0.35F);
                boolean tip = k == branch.length - 1 || branch[k + 1][3] > growth;
                if (tip) {
                    WarlockFx.glow(a1, 0.05D, NEURAL_HOT, 0.9F * flick);
                }
            }
        }
        // The brow burns.
        float core = charge * (0.8F + 0.2F * MathHelper.sin(look.time * 2.0F));
        WarlockFx.glow(brow, 0.12D + 0.1D * growth, WarlockFx.WHITE, core);
        WarlockFx.glow(brow, 0.5D + 0.35D * growth, NEURAL, 0.35F * core);
        WarlockFx.star(brow, 0.04D, 0.35D + 0.3D * growth, 7, tile.getPos().toLong(), look.time * 0.02F, NEURAL_HOT, 0.6F * core);
        // The blue flare across the top of the head: an anamorphic streak and a small hot point.
        if (growth > 0.2F) {
            float f = MathHelper.clamp((growth - 0.2F) * 3.0F, 0.0F, 1.0F) * (0.75F + 0.25F * MathHelper.sin(look.time * 0.9F));
            Vec3d crown = at(head, 1.5F, -8.6F, -2.5F);
            Vec3d across = at(m, 1.0F, 0.0F, 0.0F).subtract(at(m, 0.0F, 0.0F, 0.0F)).normalize();
            WarlockFx.strip(crown, crown.add(across.scale(0.75D)), 0.02D, 0.005D, FLARE, FLARE, 0.8F * f, 0.0F);
            WarlockFx.strip(crown, crown.subtract(across.scale(0.75D)), 0.02D, 0.005D, FLARE, FLARE, 0.8F * f, 0.0F);
            WarlockFx.glow(crown, 0.07D, ICE, 0.9F * f);
            WarlockFx.glow(crown, 0.22D, FLARE, 0.4F * f);
        }
        // The stone (or the core in its place) ignites, with a flare.
        if ((stone(tile) || ItemSolarGem.is(tile.getBuildStone()) || tile.getVariant() != Variant.ULTRON) && t > 0.45F) {
            float ignite = MathHelper.clamp((t - 0.45F) / 0.08F, 0.0F, 1.0F);
            float burst = (1.0F - ignite) * MathHelper.clamp((t - 0.45F) * 40.0F, 0.0F, 1.0F);
            WarlockFx.glow(brow, 0.6D + 1.2D * burst, FLARE, 0.25F + 0.6F * burst);
            WarlockFx.strip(brow.add(-0.9D * (0.5D + burst), 0.0D, 0.0D), brow.add(0.9D * (0.5D + burst), 0.0D, 0.0D), 0.02D, FLARE, 0.5F * ignite);
        }
    }

    /** A soft rectangle of light: bright in the middle, fading to nothing at its edges. */
    private static void softRect(Vec3d c, Vec3d u, Vec3d v, float[] col, float alpha) {
        if (alpha <= 0.003F) {
            return;
        }
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(c.x, c.y, c.z).color(col[0], col[1], col[2], alpha).endVertex();
        for (int i = 0; i <= 16; i++) {
            double a = Math.PI * 2.0D * i / 16.0D;
            double cu = Math.cos(a), cv = Math.sin(a);
            // A rounded rectangle's rim.
            double k = 1.0D / Math.max(Math.abs(cu), Math.abs(cv));
            k = k + (1.0D - k) * 0.35D;
            Vec3d e = c.add(u.scale(cu * k)).add(v.scale(cv * k));
            buffer.pos(e.x, e.y, e.z).color(col[0], col[1], col[2], 0.0F).endVertex();
        }
        tessellator.draw();
    }

    // ------------------------------------------------------------------ the neural web

    /**
     * Branches over the head's surface from the brow, each point {x, y, z, when it lights (0 to 1)}, in the head's
     * model space: grown once, by a seeded walk over a sphere pushed out onto the head's box.
     */
    private static List<float[][]> web() {
        List<float[][]> out = new ArrayList<>();
        Random rand = new Random(1963L);
        Vector3f centre = new Vector3f(0.0F, -4.0F, 0.0F);
        Vector3f brow = new Vector3f(0.0F, -6.0F, -4.0F);
        brow.sub(centre);
        brow.normalize();
        for (int b = 0; b < 9; b++) {
            grow(out, rand, centre, brow, (float) (b * Math.PI * 2.0D / 9.0D + rand.nextFloat() * 0.4F), 0.0F, 12 + rand.nextInt(6), 0);
        }
        return out;
    }

    private static Vector3f scaled(Vector3f v, float by) {
        Vector3f out = new Vector3f(v);
        out.scale(by);
        return out;
    }

    private static void grow(List<float[][]> out, Random rand, Vector3f centre, Vector3f from, float heading, float born, int steps, int depth) {
        List<float[]> points = new ArrayList<>();
        Vector3f dir = new Vector3f(from);
        // A tangent to set off along.
        Vector3f side = new Vector3f();
        side.cross(dir, new Vector3f(0.0F, 1.0F, 0.0F));
        if (side.lengthSquared() < 1.0E-4F) {
            side.set(1.0F, 0.0F, 0.0F);
        }
        side.normalize();
        Vector3f up = new Vector3f();
        up.cross(side, dir);
        up.normalize();
        Vector3f move = scaled(side, (float) Math.cos(heading));
        move.add(scaled(up, (float) Math.sin(heading)));
        float when = born;
        points.add(onHead(centre, dir, when));
        for (int i = 0; i < steps; i++) {
            move.add(new Vector3f((rand.nextFloat() - 0.5F) * 0.8F, (rand.nextFloat() - 0.5F) * 0.8F, (rand.nextFloat() - 0.5F) * 0.8F));
            // Keep it on the surface.
            move.sub(scaled(dir, move.dot(dir)));
            move.normalize();
            dir.add(scaled(move, 0.22F));
            dir.normalize();
            when += 0.035F + rand.nextFloat() * 0.02F;
            points.add(onHead(centre, dir, Math.min(1.0F, when)));
            if (depth < 2 && i > 2 && rand.nextFloat() < 0.18F) {
                grow(out, rand, centre, dir, rand.nextFloat() * (float) Math.PI * 2.0F, when, steps / 2 + rand.nextInt(3), depth + 1);
            }
        }
        out.add(points.toArray(new float[0][]));
    }

    /** A direction from the head's middle, out to just above the head's surface. */
    private static float[] onHead(Vector3f centre, Vector3f dir, float when) {
        float k = 4.25F / Math.max(Math.abs(dir.x), Math.max(Math.abs(dir.y), Math.abs(dir.z)));
        return new float[]{centre.x + dir.x * k, centre.y + dir.y * k, centre.z + dir.z * k, when};
    }

    @Override
    public boolean isGlobalRenderer(TileRegenerationCradle tile) {
        // Its bounds (TileRegenerationCradle#getRenderBoundingBox) cover all of it: culled like anything else.
        return false;
    }
}
