package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.State;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.item.EternityItems;
import com.matoon.eternity.item.ItemSolarGem;
import com.matoon.eternity.soul.client.ClientSouls;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;
import javax.vecmath.Vector3f;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A synthezoid as everyone sees it: Vision crimson and green-grey with his gold yoke and cape, White Vision drained to
 * pearl, Ultron gunmetal with red light behind his eyes and in his chest. What lights from within burns brighter as its
 * power rises. In flight it leans into the way it goes and banks through its turns, as Warlock does, and in a dash or
 * a fall it leaves afterimages of itself behind. Out of phase it is a pale ghost of itself with light running through
 * it; made dense its skin turns to dark metal from the crown down and its light sinks to its deep colour. A stone set
 * in its brow is drawn there. Wearing its human projection it is drawn as the one whose mind is on its chip, in their
 * own skin ({@link ProjectionSkins}): the face builds over it as a hologram in its light, shivering, then sets solid as
 * the body thins to a shell and goes; now and then, for a moment, the body shows through. Its light, beams and blows
 * are drawn by {@link SynthFx}.
 */
@SideOnly(Side.CLIENT)
public class RenderSynthezoid extends RenderLiving<EntitySynthezoid> {

    private static final ResourceLocation[] SKINS = new ResourceLocation[Variant.values().length];
    private static final ResourceLocation[] GLOWS = new ResourceLocation[Variant.values().length];

    static {
        for (Variant v : Variant.values()) {
            String name = v.name().toLowerCase(java.util.Locale.ROOT);
            SKINS[v.ordinal()] = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_" + name + ".png");
            GLOWS[v.ordinal()] = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_" + name + "_glow.png");
        }
    }

    /** Circuitry, slid over a body as its light runs through it. */
    public static final ResourceLocation WIRE = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_wire.png");

    /** Its middle, in blocks above its feet: where it turns about when it leans or banks. */
    private static final float CENTRE = 1.0F;
    private static final float SCALE = 0.0625F;

    /** The human it projects, wide-armed or slim, as its skin is; drawn with its own armour and held items. */
    private final ModelPlayer wide, slim;
    private final Human human;

    public RenderSynthezoid(RenderManager manager) {
        super(manager, new ModelSynthezoid(), 0.45F);
        model().cloth = true;
        // Someone living in it can hide what they wear on it (SynthPlayer.HIDE_ARMOR).
        addLayer(new LayerBipedArmor(this) {
            @Override
            protected void initArmor() {
                // Armour follows the body as it is posed (its fight poses), not the biped's own walk.
                modelLeggings = new Follow(0.5F, model());
                modelArmor = new Follow(1.0F, model());
            }

            @Override
            public void doRenderLayer(net.minecraft.entity.EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks,
                                      float ageInTicks, float netHeadYaw, float headPitch, float scale) {
                if (armorShown((EntitySynthezoid) entity, SynthPlayer.HIDE_ARMOR)) {
                    super.doRenderLayer(entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, scale);
                }
            }
        });
        addLayer(new LayerHeldItem(this));
        addLayer(new Nova(this));
        addLayer(new Dense(this));
        addLayer(new Glow(this));
        addLayer(new Phase(this));
        addLayer(new Stone(this));
        addLayer(new Projection(this));
        wide = new ModelPlayer(0F, false);
        slim = new ModelPlayer(0F, true);
        human = new Human(manager);
    }

    ModelSynthezoid model() {
        return (ModelSynthezoid) mainModel;
    }

    /** An armour model that takes its pose from the body it is worn on, and draws as the body does (no lift for a crouch). */
    private static final class Follow extends ModelBiped {
        private final ModelBiped from;

        Follow(float size, ModelBiped from) {
            super(size);
            this.from = from;
        }

        @Override
        public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale,
                                      net.minecraft.entity.Entity entity) {
            copyModelAngles(from.bipedHead, bipedHead);
            copyModelAngles(from.bipedHead, bipedHeadwear);
            copyModelAngles(from.bipedBody, bipedBody);
            copyModelAngles(from.bipedRightArm, bipedRightArm);
            copyModelAngles(from.bipedLeftArm, bipedLeftArm);
            copyModelAngles(from.bipedRightLeg, bipedRightLeg);
            copyModelAngles(from.bipedLeftLeg, bipedLeftLeg);
        }

        @Override
        public void render(net.minecraft.entity.Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                           float headPitch, float scale) {
            setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
            bipedHead.render(scale);
            bipedBody.render(scale);
            bipedRightArm.render(scale);
            bipedLeftArm.render(scale);
            bipedRightLeg.render(scale);
            bipedLeftLeg.render(scale);
            bipedHeadwear.render(scale);
        }
    }

    public static ResourceLocation skin(Variant variant) {
        return SKINS[variant.ordinal()];
    }

    public static ResourceLocation glow(Variant variant) {
        return GLOWS[variant.ordinal()];
    }

    /** New Vision: Vision's body painted as the comics draw him (tools/VisionSkin.java, NewVision). */
    public static final ResourceLocation NEW_VISION_SKIN = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_new_vision.png"),
            NEW_VISION_GLOW = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_new_vision_glow.png");

    /**
     * Whether it is drawn as New Vision: whatever body it is, with the Solar Gem in its brow, unless someone living in it
     * keeps their body's own look ({@link SynthPlayer#CLASSIC_LOOK}, from the Identity page).
     */
    public static boolean newVision(EntitySynthezoid entity) {
        return entity.solar() && armorShown(entity, SynthPlayer.CLASSIC_LOOK);
    }

    /** Whether it is drawn whole as New Vision now: the change to it ({@link Nova}) has run all over it. */
    public static boolean drawnNew(EntitySynthezoid entity) {
        return shift(entity).nova >= 0.999F;
    }

    /** The body whose boxes it is drawn with: Vision's as New Vision, else its own. */
    public static Variant shape(EntitySynthezoid entity) {
        return drawnNew(entity) ? Variant.VISION : entity.getVariant();
    }

    /** Its skin as it is drawn now. */
    public static ResourceLocation skin(EntitySynthezoid entity) {
        return drawnNew(entity) ? NEW_VISION_SKIN : skin(entity.getVariant());
    }

    public static ResourceLocation glow(EntitySynthezoid entity) {
        return drawnNew(entity) ? NEW_VISION_GLOW : glow(entity.getVariant());
    }

    @Override
    protected ResourceLocation getEntityTexture(EntitySynthezoid entity) {
        return skin(entity);
    }

    /**
     * Out of phase, it is drawn as the faint ghost vanilla draws the invisible as, with {@link Phase} over it. While it
     * changes to New Vision or back, {@link Nova} draws it, each look only on its own side of the change; drawn whole
     * here too, the old look's boxes would show through where the bodies differ.
     */
    @Override
    protected void renderModel(EntitySynthezoid entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch,
                               float scale) {
        float n = shift(entity).nova;
        if (n > 0.001F && n < 0.999F && isVisible(entity)) {
            return;
        }
        if (!isVisible(entity) && !entity.isInvisible()) {
            // Out of phase. Vanilla's ghost of the unseen writes no depth, so everything drawn over it after (its shell,
            // its light) would show its back faces and every box behind another; 1.20's (itemEntityTranslucentCull)
            // keeps depth and its back faces culled, so they lie on its front alone. Drawn as 1.20 draws it.
            bindEntityTexture(entity);
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003F);
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.color(1F, 1F, 1F, 0.15F);
            mainModel.render(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.disableCull();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.disableBlend();
            return;
        }
        super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
    }

    @Override
    protected boolean isVisible(EntitySynthezoid entity) {
        return shift(entity).phase < 0.5F && super.isVisible(entity);
    }

    /** Leaning into its flight and banking through its turns, both about its middle. */
    @Override
    protected void applyRotations(EntitySynthezoid entity, float ageInTicks, float rotationYaw, float partialTicks) {
        super.applyRotations(entity, ageInTicks, rotationYaw, partialTicks);
        float pitch = entity.prevBodyPitch + (entity.bodyPitch - entity.prevBodyPitch) * partialTicks;
        float roll = entity.prevBodyRoll + (entity.bodyRoll - entity.prevBodyRoll) * partialTicks;
        if (Math.abs(pitch) > 0.01F || Math.abs(roll) > 0.01F) {
            GlStateManager.translate(0.0F, CENTRE, 0.0F);
            GlStateManager.rotate(-pitch, 1F, 0F, 0F);
            GlStateManager.rotate(roll, 0F, 0F, 1F);
            GlStateManager.translate(0.0F, -CENTRE, 0.0F);
        }
        // Someone living in it flies laid out along the way they go, as hero flight lays a player out.
        // Lucraft turns a player in model space (flipped by scale(-1, -1, 1), about its origin 1.501 up); this is before
        // that flip, so the same turn is the other way round, about the same point.
        float tilt = flightTilt(entity);
        if (tilt != 0F) {
            GlStateManager.translate(0.0F, 1.501F, 0.0F);
            GlStateManager.rotate(-tilt, 1F, 0F, 0F);
            GlStateManager.translate(0.0F, -1.501F, 0.0F);
        }
    }

    /** How far forward someone flying in it is laid (degrees), as Lucraft's hero flight turns a player. */
    private static float flightTilt(EntitySynthezoid entity) {
        EntityPlayer wearer = ClientSouls.wearer(entity);
        if (wearer == null || wearer.onGround || !com.matoon.eternity.ability.SynthAbilities.flying(wearer)) {
            return 0F;
        }
        double dx = wearer.posX - wearer.prevPosX, dy = wearer.posY - wearer.prevPosY, dz = wearer.posZ - wearer.prevPosZ;
        float speed = MathHelper.clamp((float) Math.sqrt(dx * dx + dy * dy + dz * dz), 0F, 1F);
        return speed > 0.05F ? speed * (90F + wearer.rotationPitch) : 0F;
    }

    @Override
    public void doRender(EntitySynthezoid entity, double x, double y, double z, float entityYaw, float partialTicks) {
        float projected = projection(entity, partialTicks);
        double bob = bob(entity, partialTicks);
        if (projected < 0.5F) {
            super.doRender(entity, x, y + bob, z, entityYaw, partialTicks);
            Matrix4f posed = posed(entity, partialTicks);
            // Where the stone was just drawn, for the light round it (SynthFx's anchor) to sit on it exactly.
            Point3f at = new Point3f();
            model().browMatrix(posed).transform(at);
            entity.browDrawn = new net.minecraft.util.math.Vec3d(lerp(partialTicks, entity.lastTickPosX, entity.posX) + at.x,
                    lerp(partialTicks, entity.lastTickPosY, entity.posY) + at.y + bob, lerp(partialTicks, entity.lastTickPosZ, entity.posZ) + at.z);
            entity.browDrawnAt = entity.ticksExisted + partialTicks;
            if ((shape(entity).caped || shift(entity).nova > 0.001F) && !entity.isInvisible()) {
                // Its cape, cloth of its own, drawn from the body as it was just posed.
                EntityPlayer wearer = ClientSouls.wearer(entity);
                float fade = 1F - projected * 2F;
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, y + bob, z);
                SynthCape.render(wearer != null ? wearer.getUniqueID() : entity.getUniqueID(), entity, bodyMatrix(posed), entity.getBrightnessForRender(), fade);
                GlStateManager.popMatrix();
            }
        } else {
            // Most of the way into its human face: the body only a shell of light, going.
            float shell = (1F - projected) * 2F * 0.55F + glitch(entity, partialTicks) * 0.35F;
            if (shell > 0.01F) {
                float[] col = SynthFx.palette(entity.palette())[1];
                GlSnapshot before = GlSnapshot.take();
                EternityRenderTypes.translucent(skin(entity), true);
                GlStateManager.depthMask(false);
                GlStateManager.color(col[0], col[1], col[2], shell);
                drawModel(entity, model(), x, y + bob, z, partialTicks, 0F, null);
                EternityRenderTypes.reset();
                before.restore();
            }
            renderName(entity, x, y + bob, z);
        }
        if (projected > 0F) {
            human(entity, projected, x, y + bob, z, partialTicks);
        }
        if (!entity.isInvisible() && projected < 0.5F) {
            afterimages(entity, x, y, z, partialTicks);
        }
    }

    private static double lerp(float t, double a, double b) {
        return a + (b - a) * t;
    }

    /** Hanging in the air, calm, it bobs (not someone living in it: they move as they fly). */
    private static double bob(EntitySynthezoid entity, float partialTicks) {
        State state = entity.getState();
        boolean worn = ClientSouls.wearer(entity) != null;
        if (!worn && !entity.onGround && (state == State.HOVER || state == State.IDLE || state == State.STUDY)) {
            return MathHelper.sin((entity.ticksExisted + partialTicks) * 0.08F) * 0.06D;
        }
        return 0D;
    }

    /**
     * The model's frame, as it was just drawn: from its feet (in the world's axes, not the camera's), as
     * RenderLivingBase puts the model there.
     */
    Matrix4f posed(EntitySynthezoid entity, float partialTicks) {
        float bodyYaw = interpolateRotation(entity.prevRenderYawOffset, entity.renderYawOffset, partialTicks);
        float pitch = entity.prevBodyPitch + (entity.bodyPitch - entity.prevBodyPitch) * partialTicks;
        float roll = entity.prevBodyRoll + (entity.bodyRoll - entity.prevBodyRoll) * partialTicks;
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        Matrix4f step = new Matrix4f();
        step.rotY((180F - bodyYaw) * (float) Math.PI / 180F);
        m.mul(step);
        if (Math.abs(pitch) > 0.01F || Math.abs(roll) > 0.01F) {
            translate(m, 0F, CENTRE, 0F);
            step.rotX(-pitch * (float) Math.PI / 180F);
            m.mul(step);
            step.rotZ(roll * (float) Math.PI / 180F);
            m.mul(step);
            translate(m, 0F, -CENTRE, 0F);
        }
        float tilt = flightTilt(entity);
        if (tilt != 0F) {
            // As applyRotations lays it out: the same way round, about the same point, or the cape flies off the body.
            translate(m, 0F, 1.501F, 0F);
            step.rotX(-tilt * (float) Math.PI / 180F);
            m.mul(step);
            translate(m, 0F, -1.501F, 0F);
        }
        step.setIdentity();
        step.m00 = -1F;
        step.m11 = -1F;
        m.mul(step);
        translate(m, 0F, -1.501F, 0F);
        return m;
    }

    private static void translate(Matrix4f m, float x, float y, float z) {
        Matrix4f t = new Matrix4f();
        t.setIdentity();
        t.setTranslation(new Vector3f(x, y, z));
        m.mul(t);
    }

    /** Its body, as it was just drawn: from {@link #posed} to the body bone, as the model turns it. */
    private Matrix4f bodyMatrix(Matrix4f posed) {
        return ModelSynthezoid.pose(model().body, posed);
    }

    /** Whether armour is drawn on it: always, unless someone living in it has hidden it ({@code key} in their look). */
    static boolean armorShown(EntitySynthezoid entity, String key) {
        EntityPlayer wearer = ClientSouls.wearer(entity);
        if (wearer == null) {
            return true;
        }
        ClientSouls.Soul soul = ClientSouls.get(wearer.getUniqueID());
        return soul == null || !soul.look.getBoolean(key);
    }

    // ------------------------------------------------------------------ the human projection

    /** How long putting the projection on, or dropping it, takes. */
    private static final float SHIFT = 20F;
    /** For each synthezoid seen (or body someone lives in): whether it was projecting, and when that last changed. */
    private static final Map<UUID, long[]> SHIFTS = new HashMap<>();

    /** How far into its human face it is: 0 itself, 1 the face whole, between while it changes. */
    static float projection(EntitySynthezoid entity, float partialTicks) {
        long now = entity.world.getTotalWorldTime();
        boolean on = entity.isProjecting();
        // Someone's body is remade whenever its look changes: keyed by them instead.
        EntityPlayer wearer = ClientSouls.wearer(entity);
        long[] s = SHIFTS.computeIfAbsent(wearer != null ? wearer.getUniqueID() : entity.getUniqueID(), k -> new long[]{on ? 1L : 0L, now - 1000L});
        if ((s[0] == 1L) != on) {
            s[0] = on ? 1L : 0L;
            s[1] = now;
        }
        float t = MathHelper.clamp((now - s[1] + partialTicks) / SHIFT, 0F, 1F);
        t = t * t * (3F - 2F * t);
        return on ? t : 1F - t;
    }

    /** Every so often, for a moment, the projection slips and the body shows through. */
    private static float glitch(EntitySynthezoid entity, float partialTicks) {
        if (!entity.isProjecting()) {
            return 0F;
        }
        float t = entity.ticksExisted + partialTicks + entity.getEntityId() * 37;
        float cycle = t % 140F;
        return cycle < 5F ? MathHelper.sin(cycle / 5F * (float) Math.PI) : 0F;
    }

    /**
     * The human: first a hologram of it in the body's light, shivering, scaled a little over the body as it builds;
     * then, past the middle, solid, the hologram fading off it.
     */
    private void human(EntitySynthezoid entity, float projected, double x, double y, double z, float partialTicks) {
        EntityPlayer wearer = ClientSouls.wearer(entity);
        ProjectionSkins.Skin skin = skinOf(entity, wearer);
        ModelPlayer model = skin.slim() ? slim : wide;
        float[] col = SynthFx.palette(entity.palette())[1];
        float age = entity.ticksExisted + partialTicks;
        float solid = MathHelper.clamp((projected - 0.4F) / 0.45F, 0F, 1F);
        GlSnapshot before = GlSnapshot.take();
        if (solid > 0.01F) {
            // What it holds in its hands, once it is mostly there; and its armour too once solid, unless hidden there.
            boolean armour = solid >= 0.95F && armorShown(entity, SynthPlayer.HIDE_PROJECTION_ARMOR);
            boolean items = solid >= 0.6F;
            if (solid >= 0.999F) {
                bindTexture(skin.texture());
                GlStateManager.enableAlpha();
            } else {
                EternityRenderTypes.translucent(skin.texture(), false);
            }
            GlStateManager.color(1F, 1F, 1F, solid);
            drawModel(entity, model, x, y, z, partialTicks, 0F, items ? (limbPos, limbSpeed, ageInTicks, netHeadYaw, headPitch) -> {
                EternityRenderTypes.reset();
                human.as(model);
                if (armour) {
                    human.armour.doRenderLayer(entity, limbPos, limbSpeed, partialTicks, ageInTicks, netHeadYaw, headPitch, SCALE);
                }
                human.items.doRenderLayer(entity, limbPos, limbSpeed, partialTicks, ageInTicks, netHeadYaw, headPitch, SCALE);
            } : null);
            EternityRenderTypes.reset();
        }
        float holo = MathHelper.sin(projected * (float) Math.PI) * 0.75F + glitch(entity, partialTicks) * 0.4F;
        if (holo > 0.01F) {
            // Shivering, as a picture not yet settled.
            float j = 0.04F * (1F - solid);
            double sx = MathHelper.sin(age * 3.7F) * j, sz = MathHelper.cos(age * 2.9F) * j;
            EternityRenderTypes.translucent(skin.texture(), true);
            GlStateManager.depthMask(false);
            GlStateManager.color(col[0], col[1], col[2], holo * 0.7F);
            drawModel(entity, model, x + sx, y, z + sz, partialTicks, 0.04F * (1F - solid), null);
            float u = age * 0.02F;
            EternityRenderTypes.swirl(WIRE, u, u * 0.6F);
            GlStateManager.color(col[0] * holo, col[1] * holo, col[2] * holo, 1F);
            drawModel(entity, model, x + sx, y, z + sz, partialTicks, 0.06F, null);
            EternityRenderTypes.reset();
        }
        before.restore();
    }

    /**
     * Whose face it projects: the one whose mind is on its chip; someone living in it, their own, or whoever's they
     * chose ({@link SynthPlayer#PROJECT_AS}).
     */
    public static ProjectionSkins.Skin skinOf(EntitySynthezoid entity, @Nullable EntityPlayer wearer) {
        ProjectionSkins.Skin own = ProjectionSkins.of(wearer != null ? wearer.getUniqueID() : entity.mindSeen(), entity.getUniqueID());
        if (wearer != null) {
            ClientSouls.Soul soul = ClientSouls.get(wearer.getUniqueID());
            String as = soul == null ? "" : soul.look.getString(SynthPlayer.PROJECT_AS);
            if (!as.isEmpty()) {
                return ProjectionSkins.byName(as, own);
            }
        }
        return own;
    }

    /** What is drawn on a model once it is posed (its armour), in its space. */
    private interface OnModel {
        void draw(float limbPos, float limbSpeed, float ageInTicks, float netHeadYaw, float headPitch);
    }

    /**
     * A model drawn where and as the entity stands, as RenderLivingBase draws its own, a little larger by grow, with the
     * GL state (texture, colour, blending) as the caller set it; and then whatever goes on it.
     */
    private void drawModel(EntitySynthezoid entity, ModelBase model, double x, double y, double z, float partialTicks, float grow, @Nullable OnModel then) {
        GlStateManager.pushMatrix();
        float bodyYaw = interpolateRotation(entity.prevRenderYawOffset, entity.renderYawOffset, partialTicks);
        float headYaw = interpolateRotation(entity.prevRotationYawHead, entity.rotationYawHead, partialTicks);
        float age = entity.ticksExisted + partialTicks;
        GlStateManager.translate(x, y, z);
        applyRotations(entity, age, bodyYaw, partialTicks);
        GlStateManager.enableRescaleNormal();
        GlStateManager.scale(-1.0F, -1.0F, 1.0F);
        GlStateManager.translate(0.0F, -1.501F, 0.0F);
        if (grow > 0F) {
            GlStateManager.translate(0.0F, 0.75F, 0.0F);
            GlStateManager.scale(1F + grow, 1F + grow * 0.5F, 1F + grow);
            GlStateManager.translate(0.0F, -0.75F, 0.0F);
        }
        float limbSpeed = Math.min(1.0F, entity.prevLimbSwingAmount + (entity.limbSwingAmount - entity.prevLimbSwingAmount) * partialTicks);
        float limbPos = entity.limbSwing - entity.limbSwingAmount * (1.0F - partialTicks);
        float pitch = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partialTicks;
        // What RenderLivingBase sets on its own model each frame: left alone, a model is drawn as a child.
        model.isChild = false;
        model.isRiding = false;
        model.swingProgress = entity.getSwingProgress(partialTicks);
        if (model instanceof ModelBiped && model != mainModel) {
            ModelBiped biped = (ModelBiped) model;
            biped.isSneak = entity.isSneaking();
            biped.rightArmPose = entity.getHeldItemMainhand().isEmpty() ? ModelBiped.ArmPose.EMPTY : ModelBiped.ArmPose.ITEM;
            biped.leftArmPose = entity.getHeldItemOffhand().isEmpty() ? ModelBiped.ArmPose.EMPTY : ModelBiped.ArmPose.ITEM;
        }
        GlStateManager.disableCull();
        model.setLivingAnimations(entity, limbPos, limbSpeed, partialTicks);
        model.render(entity, limbPos, limbSpeed, age, headYaw - bodyYaw, pitch, SCALE);
        if (then != null) {
            then.draw(limbPos, limbSpeed, age, headYaw - bodyYaw, pitch);
        }
        GlStateManager.enableCull();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
    }

    /** What goes on the human projection: armour and held items, on its own player model. */
    private static final class Human extends RenderLivingBase<EntitySynthezoid> {
        final LayerBipedArmor armour;
        final LayerHeldItem items;

        Human(RenderManager manager) {
            super(manager, new ModelPlayer(0F, false), 0F);
            armour = new LayerBipedArmor(this);
            items = new LayerHeldItem(this);
        }

        void as(ModelPlayer model) {
            mainModel = model;
        }

        @Override
        protected ResourceLocation getEntityTexture(EntitySynthezoid entity) {
            return skin(entity.getVariant());
        }
    }

    /** A layer that puts the GL state back as it found it. */
    abstract static class Layer implements LayerRenderer<EntitySynthezoid> {
        final RenderSynthezoid renderer;

        Layer(RenderSynthezoid renderer) {
            this.renderer = renderer;
        }

        ModelSynthezoid model() {
            return renderer.model();
        }

        @Override
        public final void doRenderLayer(EntitySynthezoid entity, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                                        float netHeadYaw, float headPitch, float scale) {
            GlSnapshot before = GlSnapshot.take();
            GlStateManager.pushMatrix();
            try {
                draw(entity, partialTicks, ageInTicks);
            } finally {
                GlStateManager.popMatrix();
                EternityRenderTypes.reset();
                before.restore();
            }
        }

        abstract void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks);

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }

    /** While the human face builds over it, the body runs with its light. */
    static class Projection extends Layer {

        Projection(RenderSynthezoid renderer) {
            super(renderer);
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            float p = projection(entity, partialTicks);
            if (p <= 0F || entity.isInvisible()) {
                return;
            }
            float strength = Math.min(1F, p * 2.5F);
            float[] col = SynthFx.palette(entity.palette())[1];
            float u = ageInTicks * 0.02F;
            EternityRenderTypes.swirl(WIRE, u, u * 0.6F);
            GlStateManager.color(col[0] * strength, col[1] * strength, col[2] * strength, 1.0F);
            model().renderPose(SCALE);
        }
    }

    /** Echoes of it where it was a moment ago, fading fast: pale out of phase, dark made dense, its own light otherwise. */
    private void afterimages(EntitySynthezoid entity, double x, double y, double z, float partialTicks) {
        if (entity.trailCount < 3) {
            return;
        }
        double bx = lerp(partialTicks, entity.lastTickPosX, entity.posX), by = lerp(partialTicks, entity.lastTickPosY, entity.posY),
                bz = lerp(partialTicks, entity.lastTickPosZ, entity.posZ);
        float[][] col = SynthFx.palette(entity.palette());
        float[] tint = entity.isPhasing() ? SynthFx.ICE : entity.isDense() ? col[2] : col[1];
        GlSnapshot before = GlSnapshot.take();
        EternityRenderTypes.translucent(skin(entity), true);
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        for (int k = 1; k <= 7 && k < entity.trailCount; k += 2) {
            double[] h = entity.trail[k];
            float heat = (float) h[5];
            if (heat < 0.05F) {
                continue;
            }
            float alpha = heat * 0.32F * (1F - (k - 1) / 8F);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + h[0] - bx, y + h[1] - by, z + h[2] - bz);
            GlStateManager.rotate(180.0F - (float) h[3], 0F, 1F, 0F);
            GlStateManager.translate(0.0F, CENTRE, 0.0F);
            GlStateManager.rotate(-(float) h[4], 1F, 0F, 0F);
            GlStateManager.translate(0.0F, -CENTRE, 0.0F);
            GlStateManager.scale(-1.0F, -1.0F, 1.0F);
            GlStateManager.translate(0.0F, -1.501F, 0.0F);
            GlStateManager.color(tint[0], tint[1], tint[2], alpha);
            model().renderPose(SCALE);
            GlStateManager.popMatrix();
        }
        EternityRenderTypes.reset();
        before.restore();
    }

    /** Eyes, circuitry and Ultron's core, lit from within, brighter as its power rises; its deep colour while dense. */
    static class Glow extends Layer {

        Glow(RenderSynthezoid renderer) {
            super(renderer);
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            if (entity.isInvisible() || entity.isOffline()) {
                return;
            }
            if (entity.getState() == State.BOOT && (entity.stateAge < 14 ? Math.floorMod(entity.stateAge * 7919 + entity.getEntityId() * 31, 3) != 0
                    : entity.stateAge < 24 && Math.floorMod(entity.stateAge * 7919 + entity.getEntityId(), 4) == 0)) {
                // Flickering on.
                return;
            }
            float power = entity.prevPower + (entity.power - entity.prevPower) * partialTicks;
            float b = MathHelper.clamp(0.55F + 0.45F * power + 0.08F * MathHelper.sin(ageInTicks * 0.12F), 0F, 1F);
            if (entity.getState() == State.DORMANT) {
                // Asleep in its chamber: barely lit, breathing slowly.
                b = 0.12F + 0.08F * MathHelper.sin(ageInTicks * 0.05F);
            }
            float r = b, g = b, bl = b;
            if (entity.countdown() > 0) {
                // Counting down: a red glare, beating faster.
                float beat = 0.5F + 0.5F * MathHelper.sin(ageInTicks * (0.5F + 2.5F * (1F - entity.countdown() / (float) EntitySynthezoid.DESTRUCT_TICKS)));
                r = 1F;
                g = 0.1F + 0.2F * beat;
                bl = 0.08F;
            } else {
                float dense = shift(entity).dense;
                if (dense > 0F) {
                    float[] deep = SynthFx.palette(entity.palette())[2];
                    r += (deep[0] - r) * dense;
                    g += (deep[1] - g) * dense;
                    bl += (deep[2] - bl) * dense;
                }
            }
            ResourceLocation texture = glow(entity);
            EternityRenderTypes.glow(texture);
            GlStateManager.color(r, g, bl, 1.0F);
            // Only the boxes with light in them: the rest would add nothing.
            model().glowMask.hideDark(texture);
            try {
                float n = shift(entity).nova;
                if (n > 0.001F && n < 0.999F) {
                    // Changing to New Vision or back: its own light only beyond where the change has reached (New Vision's has none).
                    float reach = Nova.reach(n);
                    EternityRenderTypes.slab(CROWN - 2F, Nova.GEM_Y - reach);
                    model().renderPose(SCALE);
                    EternityRenderTypes.slab(Nova.GEM_Y + reach, SOLES + 2F);
                    model().renderPose(SCALE);
                } else {
                    model().renderPose(SCALE);
                }
            } finally {
                model().glowMask.restore();
            }
        }
    }

    // ------------------------------------------------------------------ density

    /** The top of its head and the soles of its feet, in model space (y down): where a change of density runs between. */
    private static final float CROWN = -0.62F, SOLES = 1.56F;

    /**
     * How dense it is drawn, and how far out of phase, each 0 to 1: eased toward what it is, so a change runs over it
     * rather than snapping. Kept by whose body it is (a player's, for the copy they are drawn as, which is made anew
     * whenever their look changes), against the clock, since that copy is never ticked.
     */
    public static final class Shift {
        public float dense, phase;
        /** How far it has turned New Vision (0 its own look, 1 New Vision's), and which way it is going. */
        public float nova;
        boolean rising;
        long last;
    }

    private static final Map<UUID, Shift> DENSITIES = new HashMap<>();

    public static Shift shift(EntitySynthezoid entity) {
        EntityPlayer wearer = ClientSouls.wearer(entity);
        UUID key = wearer != null ? wearer.getUniqueID() : entity.getUniqueID();
        long now = System.nanoTime();
        Shift s = DENSITIES.get(key);
        if (s == null) {
            if (DENSITIES.size() > 256) {
                DENSITIES.values().removeIf(old -> now - old.last > 10_000_000_000L);
            }
            s = new Shift();
            s.dense = entity.isDense() ? 1F : 0F;
            s.phase = entity.isPhasing() ? 1F : 0F;
            s.last = now;
            s.nova = newVision(entity) ? 1F : 0F;
            DENSITIES.put(key, s);
            return s;
        }
        float dt = Math.min(0.1F, (now - s.last) / 1.0E9F);
        s.last = now;
        // Someone choosing it takes it slowly enough to watch; a synthezoid mid-fight, in a blink.
        boolean slow = wearer != null;
        float in = slow ? 1F / 0.9F : 1F / 0.3F, out = slow ? 1F / 0.55F : 1F / 0.25F, phase = slow ? 1F / 0.4F : 1F / 0.2F;
        s.dense = entity.isDense() ? Math.min(1F, s.dense + dt * in) : Math.max(0F, s.dense - dt * out);
        s.phase = entity.isPhasing() ? Math.min(1F, s.phase + dt * phase) : Math.max(0F, s.phase - dt * phase);
        // New Vision's look spreading out of the gem (Nova), slowly enough to watch; drawn back into it a little faster.
        s.rising = newVision(entity);
        s.nova = s.rising ? Math.min(1F, s.nova + dt / (slow ? 2.6F : 1.6F)) : Math.max(0F, s.nova - dt / (slow ? 1.8F : 1.2F));
        return s;
    }

    /** Where a change running down it from its crown has got to, at {@code amount} of the way, in model space. */
    private static float front(float amount) {
        float e = amount < 0.5F ? 2F * amount * amount : 1F - (float) Math.pow(-2F * amount + 2F, 2) / 2F;
        return CROWN + (SOLES - CROWN) * e;
    }

    /**
     * Turning New Vision, the Solar Gem just set in its brow: the gem flares, then the new look spreads out of it, up
     * over the crown and down the body, Vision's boxes in New Vision's skin laid over its own. A seam of gold fire runs
     * at each edge with a softer glow trailing it, gold circuitry races ahead of it over the old skin, and sparks come
     * off it. Going back to its own look, it draws in to the gem the same way. When it has run all over, the body is
     * simply drawn as New Vision ({@link #drawnNew}).
     */
    static class Nova extends Layer {

        /** The gem, in model space (y down), and how far the change must reach from it to have covered every part. */
        static final float GEM_Y = -0.33F, REACH = 2.05F;
        /** How much of the change the gem spends flaring before anything spreads. */
        private static final float CHARGE = 0.12F;

        private final java.util.Random rand = new java.util.Random();

        Nova(RenderSynthezoid renderer) {
            super(renderer);
        }

        /** How far from the gem it has spread, at {@code n} of the way. */
        static float reach(float n) {
            float e = MathHelper.clamp((n - CHARGE) / (1F - CHARGE), 0F, 1F);
            e = e < 0.5F ? 2F * e * e : 1F - (float) Math.pow(-2F * e + 2F, 2) / 2F;
            return REACH * e;
        }

        /** Where its lower edge has got to, in model space (y down). */
        static float front(float n) {
            return GEM_Y + reach(n);
        }

        /** How bright the gem flares as the change starts from it (or, going back, ends in it). */
        static float flare(EntitySynthezoid entity) {
            Shift s = shift(entity);
            float n = s.nova;
            if (n <= 0.001F || n >= 0.999F) {
                return 0F;
            }
            float f = n < CHARGE ? n / CHARGE : Math.max(0F, 1F - (n - CHARGE) / 0.3F);
            return s.rising ? f : 0.6F * f;
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            Shift s = shift(entity);
            float n = s.nova;
            if (n <= 0.001F || n >= 0.999F || entity.isInvisible() || s.phase > 0.5F) {
                return;
            }
            ModelSynthezoid model = model();
            float r = reach(n);
            float top = GEM_Y - r, bottom = GEM_Y + r;
            // Its own look, its own body's boxes, only beyond where the change has reached (the body's own pass draws
            // nothing meanwhile: renderModel), so nothing of one body shows on the other's side of it.
            renderer.bindTexture(skin(entity.getVariant()));
            GlStateManager.color(1F, 1F, 1F, 1F);
            EternityRenderTypes.slab(CROWN - 2F, top);
            model.renderPose(SCALE);
            EternityRenderTypes.slab(bottom, SOLES + 2F);
            model.renderPose(SCALE);
            if (r > 0.001F) {
                // The new look, as far from the gem as it has spread.
                model.asBody(Variant.VISION, true, () -> {
                    renderer.bindTexture(NEW_VISION_SKIN);
                    EternityRenderTypes.slab(top, bottom);
                    model.renderPose(SCALE);
                });
            }
            EternityRenderTypes.unclip();
            float[][] gold = SynthFx.palette(EntitySynthezoid.SOLAR_PALETTE);
            // Hottest as it breaks out of the gem, still burning as it reaches the feet, gone as it settles.
            float heat = MathHelper.clamp(r / 0.2F, 0F, 1F) * (1F - MathHelper.clamp((n - 0.9F) / 0.09F, 0F, 1F));
            if (heat <= 0.01F) {
                return;
            }
            boolean upper = top > CROWN - 0.3F;
            // Its edges: a hot seam, a glow trailing it over the new skin.
            EternityRenderTypes.lightning();
            band(model, bottom - 0.05F, bottom, gold[0], 0.95F * heat);
            band(model, bottom - 0.32F, bottom - 0.05F, gold[1], 0.35F * heat);
            if (upper) {
                band(model, top, top + 0.05F, gold[0], 0.95F * heat);
                band(model, top + 0.05F, top + 0.32F, gold[1], 0.35F * heat);
            }
            // Gold circuitry racing ahead of it over the old skin, faintest farthest out.
            float w = ageInTicks * 0.05F;
            EternityRenderTypes.swirl(WIRE, w, w * 0.6F);
            band(model, bottom, bottom + 0.18F, scale(gold[1], heat), 1F);
            band(model, bottom + 0.18F, bottom + 0.42F, scale(gold[2], 0.5F * heat), 1F);
            if (upper) {
                band(model, top - 0.18F, top, scale(gold[1], heat), 1F);
            }
            sparks(entity, partialTicks, bottom, upper ? top : Float.NaN, heat);
        }

        private static void band(ModelSynthezoid model, float from, float to, float[] col, float alpha) {
            EternityRenderTypes.slab(from, to);
            GlStateManager.color(col[0], col[1], col[2], alpha);
            model.renderPose(SCALE);
            EternityRenderTypes.unclip();
        }

        private static float[] scale(float[] col, float by) {
            return new float[]{col[0] * by, col[1] * by, col[2] * by};
        }

        /** Gold sparks thrown off its edges, out into the world (not off a picture of it: a screen's has no place). */
        private void sparks(EntitySynthezoid entity, float partialTicks, float bottom, float top, float heat) {
            boolean worn = ClientSouls.wearer(entity) != null;
            if (!worn && !entity.isAddedToWorld() || Minecraft.getMinecraft().isGamePaused()) {
                return;
            }
            Matrix4f posed = renderer.posed(entity, partialTicks);
            double bx = lerp(partialTicks, entity.lastTickPosX, entity.posX), by = lerp(partialTicks, entity.lastTickPosY, entity.posY) + bob(entity, partialTicks),
                    bz = lerp(partialTicks, entity.lastTickPosZ, entity.posZ);
            for (float edge : new float[]{bottom, top}) {
                if (Float.isNaN(edge) || edge > SOLES || rand.nextFloat() > 0.55F * heat) {
                    continue;
                }
                Point3f at = new Point3f((rand.nextFloat() - 0.5F) * 0.6F, edge, (rand.nextFloat() - 0.5F) * 0.35F);
                posed.transform(at);
                double out = 0.04D;
                // Gold motes (1.20's wax-on sparks): a redstone mote takes its speed as its colour.
                entity.world.spawnParticle(EnumParticleTypes.REDSTONE, bx + at.x, by + at.y, bz + at.z, 1.0D, 0.8D, 0.2D);
                entity.world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, bx + at.x, by + at.y, bz + at.z,
                        (rand.nextDouble() - 0.5D) * out, (rand.nextDouble() - 0.5D) * out, (rand.nextDouble() - 0.5D) * out);
            }
        }
    }

    /**
     * Made dense, as Vision makes himself in the films: its skin turned to dark worked metal (burgundy steel on Vision,
     * pewter on White Vision: {@code tools/DenseSkin.java}), with light sliding over it as it moves. It doesn't change all
     * at once: the metal runs down it from the crown, a seam of its light burning at the edge where it is spreading,
     * and draws back up the same way when it lightens.
     */
    static class Dense extends Layer {

        private static final ResourceLocation[] METAL = new ResourceLocation[Variant.values().length];
        private static final ResourceLocation SHEEN = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_sheen.png");

        static {
            for (Variant v : Variant.values()) {
                METAL[v.ordinal()] = new ResourceLocation(Eternity.MODID, "textures/entity/synthezoid_" + v.name().toLowerCase(java.util.Locale.ROOT) + "_dense.png");
            }
        }

        Dense(RenderSynthezoid renderer) {
            super(renderer);
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            Shift s = shift(entity);
            float d = s.dense;
            if (d <= 0.001F || entity.isInvisible() || s.phase > 0.5F) {
                return;
            }
            ModelSynthezoid model = model();
            boolean whole = d >= 0.999F;
            float edge = whole ? SOLES + 2F : front(d);
            // The metal, as far down it as it has spread.
            renderer.bindTexture(METAL[shape(entity).ordinal()]);
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.color(1F, 1F, 1F, 1F);
            if (!whole) {
                EternityRenderTypes.slab(CROWN - 2F, edge);
            }
            model.renderPose(SCALE);
            // Light sliding over it: two broad bands and a hard one, drifting slowly as if it turned under a sky.
            float u = ageInTicks * 0.004F, glint = 0.32F + 0.06F * MathHelper.sin(ageInTicks * 0.05F);
            EternityRenderTypes.swirl(SHEEN, u, u * 0.5F);
            float[] cool = {0.78F, 0.84F, 0.95F};
            GlStateManager.color(cool[0] * glint, cool[1] * glint, cool[2] * glint, 1F);
            model.renderPose(SCALE);
            EternityRenderTypes.unclip();
            if (whole) {
                return;
            }
            // The edge where it is spreading: a hot seam of its light, a softer glow trailing above it, wire running in it.
            float[] col = SynthFx.palette(entity.palette())[1];
            float flare = MathHelper.sin(d * (float) Math.PI);
            EternityRenderTypes.lightning();
            EternityRenderTypes.slab(edge - 0.05F, edge);
            GlStateManager.color((col[0] + 1F) * 0.5F, (col[1] + 1F) * 0.5F, (col[2] + 1F) * 0.5F, 0.9F * flare + 0.1F);
            model.renderPose(SCALE);
            EternityRenderTypes.slab(edge - 0.28F, edge - 0.05F);
            GlStateManager.color(col[0], col[1], col[2], 0.3F * flare);
            model.renderPose(SCALE);
            float w = ageInTicks * 0.03F;
            EternityRenderTypes.swirl(WIRE, w, w * 0.6F);
            EternityRenderTypes.slab(edge - 0.4F, edge);
            GlStateManager.color(col[0] * flare, col[1] * flare, col[2] * flare, 1F);
            model.renderPose(SCALE);
        }
    }

    /**
     * Out of phase: a pale shell of it, a second one shivering against it, and the light running through. Going out of
     * phase or coming back, a band of cold light rises up through it.
     */
    static class Phase extends Layer {

        Phase(RenderSynthezoid renderer) {
            super(renderer);
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            float p = shift(entity).phase;
            if (p <= 0.001F || entity.isInvisible()) {
                return;
            }
            float[] ice = SynthFx.ICE;
            ModelSynthezoid model = model();
            EternityRenderTypes.translucent(skin(entity), true);
            // Emissive, as 1.20's entityTranslucentEmissive: lit by nothing, so pale all over (the layer puts lighting back).
            GlStateManager.disableLighting();
            GlStateManager.depthMask(false);
            GlStateManager.color(ice[0], ice[1], ice[2], 0.38F * p);
            model.renderPose(SCALE);
            GlStateManager.pushMatrix();
            float j = 0.035F * p;
            GlStateManager.translate(MathHelper.sin(ageInTicks * 3.1F) * j, MathHelper.cos(ageInTicks * 2.3F) * j * 0.5F, MathHelper.cos(ageInTicks * 2.7F) * j);
            GlStateManager.scale(1F + 0.03F * p, 1F + 0.01F * p, 1F + 0.03F * p);
            GlStateManager.color(ice[0], ice[1], ice[2], 0.16F * p);
            model.renderPose(SCALE);
            GlStateManager.popMatrix();
            float[] col = SynthFx.palette(entity.palette())[1];
            float u = ageInTicks * 0.012F;
            EternityRenderTypes.swirl(WIRE, u, u * 0.6F);
            GlStateManager.color(col[0] * 0.6F * p, col[1] * 0.6F * p, col[2] * 0.6F * p, 1.0F);
            model.renderPose(SCALE);
            if (p < 0.999F) {
                // The band rising up through it.
                float edge = SOLES + (CROWN - SOLES) * p, flare = MathHelper.sin(p * (float) Math.PI);
                EternityRenderTypes.lightning();
                EternityRenderTypes.slab(edge, edge + 0.06F);
                GlStateManager.color(ice[0], ice[1], ice[2], 0.85F * flare);
                model.renderPose(SCALE);
                EternityRenderTypes.slab(edge + 0.06F, edge + 0.4F);
                GlStateManager.color(ice[0], ice[1], ice[2], 0.25F * flare);
                model.renderPose(SCALE);
            }
        }
    }

    /** The stone set in its brow. */
    static class Stone extends Layer {

        Stone(RenderSynthezoid renderer) {
            super(renderer);
        }

        @Override
        void draw(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
            if (entity.isInvisible()) {
                return;
            }
            if (entity.isOffline() && entity.hasChip()) {
                // The chip, seated in the open back of its head.
                GlStateManager.pushMatrix();
                model().toNape();
                GlStateManager.scale(0.22F, -0.22F, -0.22F);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
                Minecraft.getMinecraft().getRenderItem().renderItem(new ItemStack(EternityItems.MIND_CHIP), ItemCameraTransforms.TransformType.FIXED);
                GlStateManager.popMatrix();
            }
            // (Someone living in it wears its stone themselves, in their brow: getStone is theirs.)
            ItemStack stone = entity.getStone();
            if (projection(entity, partialTicks) >= 0.5F) {
                return;
            }
            int light = entity.getBrightnessForRender();
            if (ItemSolarGem.is(stone)) {
                SolarCore.render(model(), light, ageInTicks, corePower(entity, partialTicks, ageInTicks), Nova.flare(entity));
            } else if (stone.getItem() instanceof ItemInfinityStone) {
                renderStone(model(), stone);
            } else if (model().cored()) {
                SynthCore.render(model(), entity.getVariant(), light, ageInTicks, corePower(entity, partialTicks, ageInTicks), 0F);
            }
        }
    }

    /**
     * How brightly the core in its brow burns, as its eyes do ({@link Glow}): dark shut down, faint and slow asleep,
     * flickering as it boots, brighter as its power rises.
     */
    public static float corePower(EntitySynthezoid entity, float partialTicks, float ageInTicks) {
        if (entity.isOffline()) {
            return 0.05F;
        }
        State state = entity.getState();
        if (state == State.DORMANT) {
            return 0.18F + 0.1F * MathHelper.sin(ageInTicks * 0.05F);
        }
        if (state == State.BOOT && entity.stateAge < 24) {
            return Math.floorMod(entity.stateAge * 7919 + entity.getEntityId() * 31, 3) != 0 ? 0.08F : 0.5F + entity.stateAge / 30F;
        }
        float power = entity.prevPower + (entity.power - entity.prevPower) * partialTicks;
        return 0.85F + 0.3F * power;
    }

    /** An Infinity Stone in the brow of a synthezoid model, posed as it is (the GL matrix at the model's root). */
    public static void renderStone(ModelSynthezoid model, ItemStack stone) {
        GlStateManager.pushMatrix();
        model.toBrow();
        GlStateManager.rotate(180.0F, 0F, 1F, 0F);
        // Turned on its point, as the setting is: a diamond, not a square.
        GlStateManager.rotate(45.0F, 0F, 0F, 1F);
        // Model space is upside down, as vanilla's head layer finds it.
        GlStateManager.scale(0.13F, -0.13F, -0.13F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        Minecraft.getMinecraft().getRenderItem().renderItem(stone, ItemCameraTransforms.TransformType.FIXED);
        GlStateManager.popMatrix();
    }
}
