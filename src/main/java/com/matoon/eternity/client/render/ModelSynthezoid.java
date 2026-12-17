package com.matoon.eternity.client.render;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.State;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityGauntlet;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.vecmath.Matrix4f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A synthezoid's body, built from {@link SynthezoidParts} on the biped's bones (so held items, armour, and the stones of
 * a player living in it all sit where they should), with elbows and knees of its own and a cape in four segments. Each
 * of the three bodies is its own set of boxes, sculpted after the films' designs:
 * <ul>
 * <li><b>Vision</b>: a block's head, its face painted, the ridge of the grey plate down its crown and the empty
 * setting in its forehead a stone is drawn into; the pectorals standing out of the trunk; the gold yoke: a strap over
 * each shoulder, chevrons down to the emblem on the sternum, its diamond and its stem; the belt and its buckle; the
 * shoulders; flared gauntlets; boots and their toes; the cape, its mantle over the shoulders.</li>
 * <li><b>White Vision</b>: the same body, with a heavier yoke, pauldrons and bracers.</li>
 * <li><b>Ultron</b>: a skull under a heavy brow, cheekbones, the jaw and its lips, a crest and fins back over the
 * head, vents at the ears; overlapping chest plates over a core lit red, the red strip down the sternum, a segmented
 * abdomen, pelvis and codpiece; ringed pauldrons, thin plated limbs, claws, knee caps and plated feet.</li>
 * </ul>
 * Fighting, every frame its pose is built from scratch out of its synced state and how far into it it is, as Adam
 * Warlock's is: keyframes eased into one another, anticipation before each blow and follow-through after, and it
 * blends out of whatever pose it was last drawn in whenever its state changes. Calm, it floats upright, or stands, and
 * walks with bending knees.
 */
@SideOnly(Side.CLIENT)
public class ModelSynthezoid extends ModelBiped {

    public static final int CAPE = EntitySynthezoid.CAPE;

    // The pose, as one array so it can be blended and kept on the entity.
    static final int HEAD_X = 0, HEAD_Y = 1, HEAD_Z = 2, BODY_X = 3, BODY_Y = 4, BODY_Z = 5, RA_X = 6, RA_Y = 7, RA_Z = 8,
            LA_X = 9, LA_Y = 10, LA_Z = 11, RL_X = 12, RL_Y = 13, RL_Z = 14, LL_X = 15, LL_Y = 16, LL_Z = 17, DROP = 18, LEAN = 19,
            RE = 20, LE = 21, RK = 22, LK = 23, N = 24;
    /** How many ticks it takes to blend out of one pose into the next. */
    private static final float BLEND = 6F;
    private static final float DEG_TO_RAD = (float) Math.PI / 180F;

    /** The biped's bones under 1.20's names. */
    public final ModelRenderer head, hat, body, rightArm, leftArm, rightLeg, leftLeg;
    public final ModelRenderer rightFore, leftFore, rightShin, leftShin;
    private final ModelRenderer[] cape = new ModelRenderer[CAPE];
    private final ModelRenderer hatch, socket, mount;
    /** Its gauntlets (hidden under an Infinity Gauntlet held over them), and where its legs hang either side. */
    private final List<ModelRenderer> gloves = new ArrayList<>();
    /** Which of them is on its right hand. */
    private final List<Boolean> gloveRight = new ArrayList<>();
    private final float legX;
    /** Each box, and which bodies it belongs to. */
    private final List<ModelRenderer> parts = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private final float[] pose = new float[N];
    /** Every bone and box by name. */
    private final Map<String, ModelRenderer> named;
    private final Map<String, SynthezoidParts.Box> specs = new HashMap<>();
    /** Its boxes with light in a glow texture, for {@link RenderSynthezoid}'s glow to draw only those. */
    final GlowMask glowMask;
    private Variant variant;
    /** Whether its brow is bare ({@link #bareBrow}). */
    private boolean bare;
    /** Whether it is drawn as New Vision ({@link #setLook}). */
    private boolean nova;
    /** Its cape is drawn as cloth ({@link SynthCape}), not as these boxes (the cradle's model keeps them). */
    public boolean cloth;
    /** Posed for a first-person arm: as it hangs, no flight pose. */
    public boolean firstPerson;
    /** Whether the one living in it flies, laid out along their flight ({@link #disguised}); for the renderer. */
    public float flightLean;

    public ModelSynthezoid() {
        super(0F, 0F, SynthezoidParts.SHEET, SynthezoidParts.SHEET);
        head = bipedHead;
        hat = bipedHeadwear;
        body = bipedBody;
        rightArm = bipedRightArm;
        leftArm = bipedLeftArm;
        rightLeg = bipedRightLeg;
        leftLeg = bipedLeftLeg;
        Map<String, ModelRenderer> preset = new HashMap<>();
        preset.put("head", head);
        preset.put("hat", hat);
        preset.put("body", body);
        preset.put("right_arm", rightArm);
        preset.put("left_arm", leftArm);
        preset.put("right_leg", rightLeg);
        preset.put("left_leg", leftLeg);
        SynthezoidParts spec = SynthezoidParts.get();
        named = build(this, spec, preset);
        rightFore = named.get("right_fore");
        leftFore = named.get("left_fore");
        rightShin = named.get("right_shin");
        leftShin = named.get("left_shin");
        for (int i = 0; i < CAPE; i++) {
            cape[i] = named.get("cape" + i);
        }
        hatch = named.get("hatch");
        ModelRenderer socketPart = null;
        for (SynthezoidParts.Box box : spec.boxes) {
            ModelRenderer part = named.get(box.id);
            parts.add(part);
            specs.put(box.id, box);
            bodies.add(box.bodies);
            if (box.id.equals("socket")) {
                socketPart = part;
            } else if (box.id.startsWith("f_glove")) {
                gloves.add(part);
                gloveRight.add(box.id.endsWith("_r"));
            }
        }
        socket = socketPart;
        mount = named.get("h_mount");
        legX = Math.abs(spec.bones.get("right_leg").px());
        glowMask = new GlowMask(parts, spec.boxes);
        setVariant(Variant.VISION);
    }

    /**
     * Builds a parts list's bones and boxes onto {@code model} (its texture size set to the sheet's first): bones whose
     * parent is {@code root} are taken from {@code preset} by name when there (their own boxes cleared) or made, the rest
     * hung under their parents; each box is a part of its own on its bone, turned about its pivot if it has one. Every
     * bone and box by name.
     */
    public static Map<String, ModelRenderer> build(ModelBase model, SynthezoidParts spec, Map<String, ModelRenderer> preset) {
        model.textureWidth = SynthezoidParts.SHEET;
        model.textureHeight = SynthezoidParts.SHEET;
        Map<String, ModelRenderer> named = new LinkedHashMap<>();
        for (SynthezoidParts.Bone bone : spec.bones.values()) {
            ModelRenderer part = preset.get(bone.name());
            if (part == null) {
                part = new ModelRenderer(model, bone.name());
            } else {
                part.cubeList.clear();
                if (part.childModels != null) {
                    part.childModels.clear();
                }
            }
            part.setTextureSize(SynthezoidParts.SHEET, SynthezoidParts.SHEET);
            part.setRotationPoint(bone.px(), bone.py(), bone.pz());
            part.rotateAngleX = bone.rx() * DEG_TO_RAD;
            part.rotateAngleY = bone.ry() * DEG_TO_RAD;
            part.rotateAngleZ = bone.rz() * DEG_TO_RAD;
            ModelRenderer parent = named.get(bone.parent());
            if (parent != null) {
                parent.addChild(part);
            }
            named.put(bone.name(), part);
        }
        for (SynthezoidParts.Box box : spec.boxes) {
            ModelRenderer part = new ModelRenderer(model, box.id);
            part.setTextureSize(SynthezoidParts.SHEET, SynthezoidParts.SHEET);
            part.setTextureOffset(box.u, box.v);
            part.addBox(box.x, box.y, box.z, box.w, box.h, box.d, box.inflate);
            if (box.turned) {
                part.setRotationPoint(box.px, box.py, box.pz);
                part.rotateAngleX = box.rx * DEG_TO_RAD;
                part.rotateAngleY = box.ry * DEG_TO_RAD;
                part.rotateAngleZ = box.rz * DEG_TO_RAD;
            }
            named.get(box.bone).addChild(part);
            named.put(box.id, part);
        }
        return named;
    }

    /** Which body to show. */
    public void setVariant(Variant variant) {
        setLook(variant, false);
    }

    /** Which body to show, and whether as New Vision: Vision's boxes and its own besides (body N: the raised collar). */
    public void setLook(Variant variant, boolean nova) {
        if (this.variant == variant && this.nova == nova) {
            return;
        }
        this.variant = variant;
        this.nova = nova;
        char key = key(variant);
        for (int i = 0; i < parts.size(); i++) {
            String b = bodies.get(i);
            parts.get(i).showModel = b.indexOf(key) >= 0 || nova && b.indexOf('N') >= 0;
        }
        for (ModelRenderer c : cape) {
            c.showModel = true;
        }
    }

    public Variant getVariant() {
        return variant;
    }

    /** A box's line in the parts list, by its id. */
    public SynthezoidParts.Box spec(String id) {
        return specs.get(id);
    }

    // ------------------------------------------------------------------ drawing

    /** Drawn as 1.20 draws it: no lift for a crouch (its bones carry it), the hat over the head. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
        renderPose(scale);
    }

    /** Draws it as it was last posed, without posing it again. */
    public void renderPose(float scale) {
        head.render(scale);
        body.render(scale);
        rightArm.render(scale);
        leftArm.render(scale);
        rightLeg.render(scale);
        leftLeg.render(scale);
        hat.render(scale);
    }

    // ------------------------------------------------------------------ posing

    /** The bones where they stand at rest, before anything poses them (the model is shared by every synthezoid drawn). */
    private void restPositions() {
        head.setRotationPoint(0F, 0F, 0F);
        body.setRotationPoint(0F, 0F, 0F);
        rightArm.setRotationPoint(-5F, 2F, 0F);
        leftArm.setRotationPoint(5F, 2F, 0F);
        rightLeg.setRotationPoint(-legX, 12F, 0.1F);
        leftLeg.setRotationPoint(legX, 12F, 0.1F);
        head.rotateAngleZ = 0F;
        body.rotateAngleX = body.rotateAngleY = body.rotateAngleZ = 0F;
    }

    /**
     * Worn by someone living in it ({@link com.matoon.eternity.soul.client.ClientSouls#disguise}): it moves as a player
     * does, not as a synthezoid fights. That copy of it is never ticked, so nothing of the fight's poses (its state, its
     * blending, its springs) can be trusted on it; it stands, walks, swings and crouches as the player under it, its arms
     * and legs straight at the elbow and the knee, its cape swept back as they move, the back of its head shut. Flying
     * (the synthezoid's hero flight), it is laid out along the way they go, a fist leading.
     */
    private void disguised(EntitySynthezoid entity, EntityPlayer wearer, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                           float headPitch, float scale) {
        setLook(RenderSynthezoid.shape(entity), RenderSynthezoid.drawnNew(entity));
        isSneak = entity.isSneaking();
        restPositions();
        rightLeg.rotateAngleY = leftLeg.rotateAngleY = rightLeg.rotateAngleZ = leftLeg.rotateAngleZ = 0F;
        rightArmPose = entity.getHeldItemMainhand().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        leftArmPose = entity.getHeldItemOffhand().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
        if (wearer.getPrimaryHand() == EnumHandSide.LEFT) {
            ArmPose a = rightArmPose;
            rightArmPose = leftArmPose;
            leftArmPose = a;
        }
        super.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
        rightLeg.rotationPointX = -legX;
        leftLeg.rotationPointX = legX;
        if (isSneak) {
            // 1.20's crouch, which lowers the bones themselves (this body isn't drawn a step lower as a player is).
            body.rotationPointY = 3.2F;
            head.rotationPointY = 4.2F;
            rightLeg.rotationPointY = leftLeg.rotationPointY = 12.2F;
            rightLeg.rotationPointZ = leftLeg.rotationPointZ = 4F;
            // The biped hangs its arms from where its shoulders stood upright, a pixel ahead of a body leaning forward,
            // and on this one's broad shoulders and gauntlets they stick out: hung from the shoulders as they lean, and
            // swung with the body, a little forward of it, as a crouch carries them.
            float lean = body.rotateAngleX;
            float sy = body.rotationPointY + 2F * MathHelper.cos(lean), sz = body.rotationPointZ + 2F * MathHelper.sin(lean);
            rightArm.rotationPointY = leftArm.rotationPointY = sy;
            rightArm.rotationPointZ = leftArm.rotationPointZ = sz;
            rightArm.rotateAngleX += lean - 0.4F - 0.12F;
            leftArm.rotateAngleX += lean - 0.4F - 0.12F;
            rightArm.rotateAngleZ = Math.max(rightArm.rotateAngleZ, 0.06F);
            leftArm.rotateAngleZ = Math.min(leftArm.rotateAngleZ, -0.06F);
        }
        zero(rightFore);
        zero(leftFore);
        zero(rightShin);
        zero(leftShin);
        hatch.showModel = true;
        hatch.rotateAngleX = 0F;
        socket.showModel = false;
        // An Infinity Gauntlet in a hand: the synthezoid's own gauntlet on that hand would show through it.
        EnumHandSide main = wearer.getPrimaryHand();
        boolean rightCovered = false, leftCovered = false;
        if (wearer.getHeldItemMainhand().getItem() instanceof ItemInfinityGauntlet) {
            rightCovered = main == EnumHandSide.RIGHT;
            leftCovered = !rightCovered;
        }
        if (wearer.getHeldItemOffhand().getItem() instanceof ItemInfinityGauntlet) {
            rightCovered |= main != EnumHandSide.RIGHT;
            leftCovered |= main == EnumHandSide.RIGHT;
        }
        for (int i = 0; i < gloves.size(); i++) {
            boolean covered = gloveRight.get(i) ? rightCovered : leftCovered;
            gloves.get(i).showModel = !covered && variant != Variant.ULTRON;
        }
        // The cape, swept back by how fast they go.
        double vx = wearer.posX - wearer.prevPosX, vz = wearer.posZ - wearer.prevPosZ;
        float speed = (float) Math.sqrt(vx * vx + vz * vz);
        boolean flying = com.matoon.eternity.ability.SynthAbilities.flying(wearer) || wearer.capabilities.isFlying;
        float sweep = MathHelper.clamp(speed * 4F, 0F, 1.1F) + (flying ? 0.25F : 0F);
        float sway = MathHelper.sin(ageInTicks * 0.09F) * 0.04F;
        for (int i = 0; i < CAPE; i++) {
            cape[i].rotateAngleX = i == 0 ? 0.05F + sweep * 0.9F + sway : sweep * 0.12F + sway * 0.5F;
        }
        if (isSneak) {
            cape[0].rotateAngleX += 0.4F;
        }
        // Flying fast, as hero flight lays a player out (Lucraft's pose, which only its own flight class gets): the
        // head up to see ahead, one fist leading, the other arm and the legs trailing straight.
        flightLean = 0F;
        if (!firstPerson && com.matoon.eternity.ability.SynthAbilities.flying(wearer) && !wearer.onGround) {
            double vy = wearer.posY - wearer.prevPosY;
            float fly = MathHelper.clamp((float) Math.sqrt(vx * vx + vy * vy + vz * vz), 0F, 1F);
            if (fly > 0.05F) {
                flightLean = fly;
                float rotation = fly * (90F + wearer.rotationPitch);
                head.rotateAngleX -= rotation * DEG_TO_RAD;
                boolean leftLeads = main == EnumHandSide.LEFT;
                ModelRenderer lead = leftLeads ? leftArm : rightArm, trail = leftLeads ? rightArm : leftArm;
                lead.rotateAngleX = (float) Math.PI;
                lead.rotateAngleY = 0F;
                trail.rotateAngleX = 0F;
                rightLeg.rotateAngleX = leftLeg.rotateAngleX = 0F;
                for (int i = 0; i < CAPE; i++) {
                    cape[i].rotateAngleX = i == 0 ? 1.25F + sway : 0.08F + sway * 0.5F;
                }
            }
        }
        copyModelAngles(head, hat);
    }

    private static void zero(ModelRenderer part) {
        part.rotateAngleX = part.rotateAngleY = part.rotateAngleZ = 0F;
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scale,
                                  Entity e) {
        if (!(e instanceof EntitySynthezoid)) {
            super.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, e);
            return;
        }
        EntitySynthezoid entity = (EntitySynthezoid) e;
        EntityPlayer wearer = com.matoon.eternity.soul.client.ClientSouls.wearer(entity);
        setLook(RenderSynthezoid.shape(entity), RenderSynthezoid.drawnNew(entity));
        bareBrow(!(entity.getStone().getItem() instanceof ItemInfinityStone));
        for (ModelRenderer c : cape) {
            c.showModel = !cloth;
        }
        if (wearer != null) {
            disguised(entity, wearer, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
            return;
        }
        flightLean = 0F;
        for (ModelRenderer glove : gloves) {
            glove.showModel = variant != Variant.ULTRON;
        }
        isSneak = entity.isSneaking();
        float partial = ageInTicks - (int) ageInTicks;
        State state = entity.getState();
        float t = entity.stateAge + partial;
        float[] want = new float[N];

        if (state == State.IDLE) {
            boolean airborne = !entity.onGround;
            restPositions();
            rightArmPose = entity.getHeldItemMainhand().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
            leftArmPose = entity.getHeldItemOffhand().isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
            super.setRotationAngles(limbSwing, airborne ? 0F : limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
            read(want);
            if (airborne && swingProgress <= 0.0F) {
                hang(want, ageInTicks, RenderSynthezoid.shape(entity));
            } else {
                stand(want, ageInTicks);
            }
        } else {
            // The head follows its foe; everything else is the move's.
            want[HEAD_X] = headPitch * DEG_TO_RAD;
            want[HEAD_Y] = MathHelper.clamp(netHeadYaw, -50F, 50F) * DEG_TO_RAD * 0.6F;
            hang(want, ageInTicks, RenderSynthezoid.shape(entity));
            pose(entity, state, t, ageInTicks, headPitch, want);
        }

        // Out of whatever it was last drawn in, into this.
        if (entity.previousState != state || !entity.hasPoseFrom) {
            System.arraycopy(entity.hasPoseFrom ? entity.poseLast : want, 0, entity.poseFrom, 0, N);
            entity.hasPoseFrom = true;
            entity.previousState = state;
        }
        float b = smooth(t / BLEND);
        for (int i = 0; i < N; i++) {
            pose[i] = b >= 1F ? want[i] : entity.poseFrom[i] + (want[i] - entity.poseFrom[i]) * b;
        }
        System.arraycopy(pose, 0, entity.poseLast, 0, N);
        apply(pose);
        copyModelAngles(head, hat);
        // Shut down, the back of its head (the panel the hatch is) stands open on the chip socket.
        boolean open = state == State.OFFLINE || state == State.BOOT && t < 12F;
        hatch.showModel = true;
        socket.showModel = open;
        hatch.rotateAngleX = open ? -1.25F : 0F;

        // The cape, on its springs.
        float last = 0F;
        for (int i = 0; i < CAPE; i++) {
            float a = entity.prevCape[i] + (entity.cape[i] - entity.prevCape[i]) * partial;
            cape[i].rotateAngleX = i == 0 ? a : a - last;
            last = a;
        }
        if (isSneak) {
            cape[0].rotateAngleX += 0.4F;
        }
    }

    /**
     * Floating, calm: upright and easy, as Vision hangs in the air in his portraits. One leg a little lower than the
     * other, its knee softly bent, the arms a hand's breadth from the sides and loosely crooked, the chest up, breathing.
     * Ultron hangs looser, arms further out, claws half open.
     */
    private static void hang(float[] p, float age, Variant variant) {
        float breath = MathHelper.sin(age * 0.06F);
        float drift = MathHelper.sin(age * 0.037F);
        boolean ultron = variant == Variant.ULTRON;
        p[BODY_X] = -0.03F + breath * 0.012F;
        p[RL_X] = 0.05F + drift * 0.03F;
        p[RK] = 0.16F + drift * 0.03F;
        p[LL_X] = 0.14F - drift * 0.03F;
        p[LK] = 0.42F - drift * 0.04F;
        p[RL_Z] = 0.03F;
        p[LL_Z] = -0.02F;
        p[RA_X] = 0.06F + breath * 0.02F;
        p[LA_X] = 0.03F - breath * 0.02F;
        p[RA_Z] = ultron ? 0.22F : 0.1F;
        p[LA_Z] = ultron ? -0.22F : -0.1F;
        p[RE] = ultron ? -0.35F : -0.22F;
        p[LE] = ultron ? -0.3F : -0.17F;
    }

    /** Standing (or walking): the biped's own swing, knees and elbows that bend with it, and a breath. */
    private static void stand(float[] p, float age) {
        float breath = MathHelper.sin(age * 0.06F);
        p[RK] = MathHelper.clamp(p[RL_X] * 0.9F + 0.04F, 0F, 1.2F);
        p[LK] = MathHelper.clamp(p[LL_X] * 0.9F + 0.04F, 0F, 1.2F);
        p[RE] = -0.1F - Math.max(0F, -p[RA_X]) * 0.5F;
        p[LE] = -0.1F - Math.max(0F, -p[LA_X]) * 0.5F;
        p[RA_Z] += 0.05F;
        p[LA_Z] -= 0.05F;
        p[BODY_X] += breath * 0.01F;
    }

    /** Each fighting state's pose, t ticks into it. */
    private void pose(EntitySynthezoid e, State state, float t, float age, float headPitch, float[] p) {
        boolean ultron = variant == Variant.ULTRON, white = variant == Variant.WHITE_VISION;
        float tremble = MathHelper.sin(age * 1.9F);
        switch (state) {
            case HOVER: {
                // On guard in the air: fists up before it, one leg drawn up.
                float bob = MathHelper.sin(age * 0.09F);
                p[BODY_X] = 0.08F;
                p[RA_X] = -0.45F + bob * 0.03F;
                p[RE] = ultron ? -0.7F : -1.05F;
                p[RA_Z] = 0.18F;
                p[LA_X] = -0.3F - bob * 0.03F;
                p[LE] = ultron ? -0.8F : -1.2F;
                p[LA_Z] = -0.18F;
                p[RL_X] = 0.18F;
                p[RK] = 0.38F;
                p[LL_X] = -0.12F;
                p[LK] = 0.55F;
                break;
            }
            case STUDY: {
                float in = smooth(t / 10F);
                p[HEAD_Z] = 0.24F * in;
                if (white) {
                    // Hands clasped behind its back, head on one side, perfectly still.
                    p[RA_X] = 0.45F * in;
                    p[LA_X] = 0.45F * in;
                    p[RA_Y] = -0.5F * in;
                    p[LA_Y] = 0.5F * in;
                    p[RE] = -1.3F * in;
                    p[LE] = -1.3F * in;
                    p[RA_Z] = 0.05F;
                    p[LA_Z] = -0.05F;
                    p[BODY_X] = -0.06F * in;
                } else if (ultron) {
                    // Arms flung open, claws up: look at you.
                    p[RA_Z] = 0.2F + 0.75F * in;
                    p[LA_Z] = -0.2F - 0.75F * in;
                    p[RA_X] = -0.35F * in;
                    p[LA_X] = -0.35F * in;
                    p[RE] = -0.9F * in;
                    p[LE] = -0.9F * in;
                    p[BODY_X] = -0.12F * in;
                    p[HEAD_X] -= 0.15F * in;
                } else {
                    // A hand to its chin, the other arm across its body under the elbow.
                    p[RA_X] = -0.95F * in;
                    p[RA_Y] = -0.45F * in;
                    p[RE] = -2.1F * in;
                    p[RA_Z] = 0.05F;
                    p[LA_X] = -0.55F * in;
                    p[LA_Y] = 0.6F * in;
                    p[LE] = -1.35F * in;
                    p[BODY_Y] = 0.1F * in;
                    p[HEAD_X] += 0.12F * in;
                }
                break;
            }
            case WINDUP: {
                float in = smooth(t / 8F);
                p[BODY_X] = 0.45F * in;
                p[HEAD_X] = -0.35F * in + headPitch * DEG_TO_RAD * 0.4F;
                p[RA_X] = 0.85F * in + tremble * 0.03F * in;
                p[RE] = -1.4F * in;
                p[RA_Z] = 0.3F * in;
                p[LA_X] = -1.25F * in;
                p[LE] = -0.25F * in;
                p[LA_Z] = -0.1F;
                p[RL_X] = 0.35F * in;
                p[RK] = 0.7F * in;
                p[LL_X] = 0.75F * in;
                p[LK] = 0.95F * in;
                p[DROP] = 1.2F * in;
                p[LEAN] = -0.8F * in;
                break;
            }
            case DASH:
            case RUSH: {
                // Fist first along its flight (the renderer lays it out flat), the other arm back along its side.
                p[RA_X] = -3.0F;
                p[RE] = -0.05F;
                p[RA_Z] = 0.05F;
                p[LA_X] = 0.25F;
                p[LE] = -0.15F;
                p[LA_Z] = -0.12F;
                p[RL_X] = 0.08F;
                p[RK] = 0.12F;
                p[LL_X] = 0.25F;
                p[LK] = 0.45F;
                p[HEAD_X] = -1.1F;
                break;
            }
            case BACKHAND: {
                // Wound round, then the spin and the arm flung out straight with it, then settling.
                p[BODY_Y] = key(t, 0F, -0.9F, 3F, -1.3F, 6F, 0.95F, 10F, 0.6F, 16F, 0F);
                p[HEAD_Y] = -p[BODY_Y] * 0.7F;
                p[RA_Z] = key(t, 0F, 0.3F, 3F, 0.4F, 6F, 1.45F, 10F, 1.2F, 16F, 0.2F);
                p[RA_Y] = key(t, 0F, 0.8F, 6F, -0.3F, 12F, 0F);
                p[RA_X] = key(t, 0F, -0.3F, 6F, -0.15F, 14F, -0.3F);
                p[RE] = key(t, 0F, -1.6F, 4F, -1.2F, 6F, -0.05F, 12F, -0.3F, 16F, -0.8F);
                p[LA_X] = key(t, 0F, -0.6F, 6F, 0.3F, 14F, -0.3F);
                p[LE] = -0.9F;
                p[LA_Z] = -0.3F;
                p[RL_X] = key(t, 0F, 0.3F, 6F, -0.25F, 14F, 0.1F);
                p[RK] = key(t, 0F, 0.4F, 6F, 0.2F, 14F, 0.35F);
                p[LL_X] = key(t, 0F, 0.1F, 6F, 0.5F, 14F, 0.25F);
                p[LK] = key(t, 0F, 0.3F, 6F, 0.8F, 14F, 0.5F);
                p[BODY_X] = key(t, 0F, 0.2F, 6F, -0.1F, 14F, 0F);
                break;
            }
            case COMBO:
                combo(t, p);
                break;
            case RISE: {
                float climb = EntitySynthezoid.RISE_CLIMB;
                p[HEAD_X] = t < climb ? -0.4F : key(t, climb, -0.4F, climb + 4F, 0.7F);
                p[RA_Z] = 0.08F;
                p[LA_Z] = -0.08F;
                // Fists going up overhead, to lead the fall.
                float up = smooth((t - climb) / 8F);
                p[RA_X] = 0.1F - 3.15F * up;
                p[LA_X] = 0.1F - 3.15F * up;
                p[RE] = -0.6F * (1F - up) - 0.05F;
                p[LE] = -0.6F * (1F - up) - 0.05F;
                p[RL_X] = 0.05F;
                p[RK] = 0.1F;
                p[LL_X] = 0.12F;
                p[LK] = 0.25F;
                p[BODY_X] = 0.1F;
                break;
            }
            case DROP: {
                p[RA_X] = -3.05F;
                p[LA_X] = -3.05F;
                p[RE] = -0.05F;
                p[LE] = -0.05F;
                p[RA_Z] = 0.12F;
                p[LA_Z] = -0.12F;
                p[RL_X] = 0.05F;
                p[RK] = 0.08F;
                p[LL_X] = 0.12F;
                p[LK] = 0.2F;
                p[HEAD_X] = -1.0F;
                break;
            }
            case SLAM:
                kneel(p, smooth(t / 3F) * (1F - smooth((t - 18F) / 10F)));
                break;
            case CHARGE: {
                float in = smooth(t / EntitySynthezoid.CHARGE_TICKS);
                if (ultron && e.stone() == null) {
                    p[RA_X] = -1.5F * in;
                    p[LA_X] = -1.5F * in;
                    p[RA_Y] = -0.3F * in;
                    p[LA_Y] = 0.3F * in;
                    p[RE] = -0.2F * in;
                    p[LE] = -0.2F * in;
                } else {
                    p[RA_X] = 0.45F * in;
                    p[LA_X] = 0.45F * in;
                    p[RA_Z] = 0.15F + 0.85F * in;
                    p[LA_Z] = -0.15F - 0.85F * in;
                    p[RE] = -0.35F * in;
                    p[LE] = -0.35F * in;
                    p[HEAD_X] = -0.35F * in;
                }
                p[BODY_X] = -0.25F * in + tremble * 0.03F * in;
                p[RL_X] = 0.25F;
                p[RK] = 0.4F;
                p[LL_X] = -0.1F;
                p[LK] = 0.3F;
                break;
            }
            case BEAM: {
                if (ultron && e.stone() == null) {
                    p[RA_X] = -1.55F + tremble * 0.05F;
                    p[LA_X] = -1.55F - tremble * 0.05F;
                    p[RA_Y] = -0.3F;
                    p[LA_Y] = 0.3F;
                    p[RE] = -0.1F;
                    p[LE] = -0.1F;
                } else {
                    p[HEAD_X] = headPitch * DEG_TO_RAD - 0.1F + tremble * 0.03F;
                    p[RA_X] = 0.55F;
                    p[LA_X] = 0.55F;
                    p[RA_Z] = 1.1F + tremble * 0.04F;
                    p[LA_Z] = -1.1F - tremble * 0.04F;
                    p[RE] = -0.5F;
                    p[LE] = -0.5F;
                }
                p[BODY_X] = 0.1F;
                p[RL_X] = 0.35F;
                p[RK] = 0.5F;
                p[LL_X] = -0.25F;
                p[LK] = 0.2F;
                break;
            }
            case VOLLEY:
                volley(t, p);
                break;
            case SIGNATURE:
                signature(e, t, tremble, p);
                break;
            case HURL:
                hurl(t, p);
                break;
            case TECHNIQUE:
                technique(e, t, tremble, p);
                break;
            case EVADE: {
                float side = e.bodyRoll >= 0F ? 1F : -1F;
                p[BODY_Z] = -0.35F * side;
                p[RA_Z] = 0.75F;
                p[LA_Z] = -0.75F;
                p[RA_X] = -0.3F;
                p[LA_X] = -0.3F;
                p[RE] = -0.5F;
                p[LE] = -0.5F;
                p[RL_Z] = 0.2F;
                p[LL_Z] = -0.2F;
                p[RK] = 0.3F;
                p[LK] = 0.45F;
                break;
            }
            case STAGGER: {
                float hit = smooth(t / 4F) * (1F - smooth((t - 12F) / 18F));
                p[BODY_X] = -0.45F * hit;
                p[HEAD_X] = -0.5F * hit;
                p[RA_X] = -0.7F * hit;
                p[RA_Z] = 0.15F + 0.75F * hit;
                p[LA_X] = -0.5F * hit;
                p[LA_Z] = -0.15F - 0.75F * hit;
                p[RE] = -0.6F * hit;
                p[LE] = -0.4F * hit;
                p[RL_X] = -0.4F * hit;
                p[RK] = 0.5F * hit;
                p[LL_X] = 0.3F * hit;
                p[LK] = 0.7F * hit;
                break;
            }
            case DORMANT: {
                // Asleep on its feet in its chamber: upright, arms at its sides, its head a little bowed.
                p[BODY_X] = 0F;
                p[HEAD_X] = 0.18F;
                p[HEAD_Y] = 0F;
                p[RA_X] = 0.03F;
                p[LA_X] = 0.03F;
                p[RA_Z] = 0.07F;
                p[LA_Z] = -0.07F;
                p[RE] = -0.12F;
                p[LE] = -0.12F;
                p[RL_X] = 0F;
                p[LL_X] = 0F;
                p[RK] = 0F;
                p[LK] = 0F;
                break;
            }
            case OFFLINE: {
                // Slumped on both knees, head bowed, arms hanging dead.
                p[RL_X] = -0.15F;
                p[RK] = 1.55F;
                p[LL_X] = -0.15F;
                p[LK] = 1.55F;
                p[DROP] = 3.8F;
                p[LEAN] = -0.5F;
                p[BODY_X] = 0.55F;
                p[HEAD_X] = 0.8F;
                p[RA_X] = 0.1F;
                p[LA_X] = 0.15F;
                p[RA_Z] = 0.06F;
                p[LA_Z] = -0.06F;
                p[RE] = -0.15F;
                p[LE] = -0.1F;
                break;
            }
            case BOOT: {
                // A twitch or two, then it rises out of the slump.
                float rise = smooth((t - 14F) / (EntitySynthezoid.BOOT_TICKS - 14F));
                kneel(p, 1F - rise);
                float jerk = t < 14F ? (float) Math.pow(Math.max(0F, MathHelper.sin(t * 1.3F)), 8D) : 0F;
                p[HEAD_X] = 0.75F * (1F - rise) - 0.3F * jerk;
                p[RA_X] -= 0.4F * jerk;
                p[RE] -= 0.5F * jerk;
                break;
            }
            case EMERGE: {
                if (e.stateAge < EntitySynthezoid.EMERGE_LEAP) {
                    // Crouched where it woke, as Vision rose from the cradle.
                    float rise = MathHelper.clamp((t / EntitySynthezoid.EMERGE_LEAP - 0.55F) / 0.45F, 0.0F, 1.0F);
                    kneel(p, 1F - rise);
                    p[HEAD_X] += 0.3F * rise;
                }
                break;
            }
            default:
                break;
        }
    }

    /** Each stone's own power, as the body gives it ({@code EntitySynthezoid#signature}). */
    private static void signature(EntitySynthezoid e, float t, float tremble, float[] p) {
        EnumInfinityStone stone = e.stone();
        if (stone == null) {
            return;
        }
        float release = EntitySynthezoid.GRIP_RELEASE;
        switch (stone) {
            case POWER: {
                // Curled round the light gathering in it, shaking with it; then flung open as it lets it go.
                float blast = EntitySynthezoid.NOVA_BLAST;
                float curl = smooth(t / 10F) * (1F - smooth((t - blast + 2F) / 2F));
                float open = smooth((t - blast + 2F) / 3F) * (1F - smooth((t - blast - 10F) / 12F));
                p[BODY_X] = 0.45F * curl - 0.3F * open + tremble * 0.04F * curl;
                p[HEAD_X] = 0.5F * curl - 0.6F * open;
                p[RA_X] = -0.9F * curl + 0.35F * open;
                p[LA_X] = -0.9F * curl + 0.35F * open;
                p[RA_Y] = -0.6F * curl;
                p[LA_Y] = 0.6F * curl;
                p[RE] = -1.6F * curl - 0.1F * open;
                p[LE] = -1.6F * curl - 0.1F * open;
                p[RA_Z] = 0.1F + 1.45F * open;
                p[LA_Z] = -0.1F - 1.45F * open;
                p[RL_X] = -0.6F * curl + 0.1F * open;
                p[RK] = 1.2F * curl + 0.1F;
                p[LL_X] = -0.5F * curl + 0.25F * open;
                p[LK] = 1.3F * curl + 0.2F;
                p[RL_Z] = 0.3F * open;
                p[LL_Z] = -0.3F * open;
                break;
            }
            case SPACE: {
                // A palm down at the floor it opens under them; then, above them, both fists overhead and down.
                float o = EntitySynthezoid.RIFT_OPEN, s = EntitySynthezoid.RIFT_STRIKE;
                p[RA_X] = key(t, 0F, -0.2F, 6F, -1.25F, o, -1.25F, o + 3F, -3.0F, s - 1F, -3.05F, s + 1F, -0.8F, s + 12F, -0.3F);
                p[RE] = key(t, 0F, -0.4F, 6F, -0.05F, o + 3F, -0.1F, s + 1F, -0.2F, s + 12F, -0.5F);
                p[LA_X] = key(t, 0F, -0.3F, o, -0.3F, o + 3F, -3.0F, s - 1F, -3.05F, s + 1F, -0.8F, s + 12F, -0.3F);
                p[LE] = key(t, 0F, -0.9F, o, -0.9F, o + 3F, -0.1F, s + 1F, -0.2F, s + 12F, -0.6F);
                p[RA_Z] = 0.12F;
                p[LA_Z] = -0.12F;
                p[BODY_X] = key(t, 0F, 0.1F, 6F, 0.35F, o, 0.3F, o + 3F, -0.25F, s + 1F, 0.5F, s + 12F, 0.05F);
                p[HEAD_X] = key(t, 0F, 0F, 6F, 0.5F, o, 0.4F, o + 3F, 0.2F, s + 1F, 0.6F, s + 12F, 0F);
                p[RL_X] = 0.1F;
                p[RK] = 0.3F;
                p[LL_X] = key(t, 0F, 0.2F, s + 1F, 0.6F, s + 12F, 0.2F);
                p[LK] = key(t, 0F, 0.4F, s + 1F, 1.0F, s + 12F, 0.4F);
                break;
            }
            case TIME: {
                // One palm held up at them, keeping the moment still; the other fist, everywhere at once.
                float first = EntitySynthezoid.STASIS_FIRST, gap = EntitySynthezoid.STASIS_GAP, last = EntitySynthezoid.STASIS_LAST;
                float hold = smooth(t / 6F) * (1F - smooth((t - last + 2F) / 3F));
                float phase = ((t - first) % gap) / gap;
                float punch = t >= first && t < last - 4F ? (1F - phase) * (1F - phase) : 0F;
                float fin = smooth((t - last + 2F) / 2F) * (1F - smooth((t - last - 4F) / 8F));
                p[LA_X] = -1.55F * hold - 1.5F * fin;
                p[LE] = -0.05F - 0.3F * (1F - hold - fin);
                p[LA_Y] = 0.25F * hold;
                p[RA_X] = -0.6F * (1F - fin) - 1.0F * punch - 1.55F * fin;
                p[RE] = -1.4F * (1F - fin) + 1.35F * punch * (1F - fin) - 0.05F * fin;
                p[RA_Z] = 0.15F;
                p[LA_Z] = -0.1F;
                p[BODY_Y] = -0.3F * punch;
                p[BODY_X] = 0.15F + 0.25F * fin;
                p[RL_X] = 0.25F;
                p[RK] = 0.45F;
                p[LL_X] = -0.15F;
                p[LK] = 0.35F;
                break;
            }
            case REALITY: {
                // Both hands out at them, fingers spread and twisting the Aether tighter; then flung apart.
                float in = smooth(t / 6F) * (1F - smooth((t - release) / 3F));
                float burst = smooth((t - release) / 3F) * (1F - smooth((t - release - 6F) / 8F));
                float twist = MathHelper.sin(t * 0.3F) * 0.15F;
                p[RA_X] = -1.35F * in + tremble * 0.04F * in - 0.4F * burst;
                p[LA_X] = -1.35F * in - tremble * 0.04F * in - 0.4F * burst;
                p[RA_Y] = (-0.35F + twist) * in;
                p[LA_Y] = (0.35F + twist) * in;
                p[RE] = -0.3F * in - 0.2F;
                p[LE] = -0.3F * in - 0.2F;
                p[RA_Z] = 0.1F + 1.2F * burst;
                p[LA_Z] = -0.1F - 1.2F * burst;
                p[BODY_X] = -0.1F * in - 0.2F * burst;
                p[HEAD_X] = 0.15F * in - 0.3F * burst;
                p[RL_X] = 0.3F;
                p[RK] = 0.45F;
                p[LL_X] = -0.2F;
                p[LK] = 0.3F;
                break;
            }
            case SOUL: {
                // A hand clawed out at them, drawing; the other pulled in to its chest; then the last tear, back.
                float in = smooth(t / 6F);
                float tear = smooth((t - release) / 2F) * (1F - smooth((t - release - 6F) / 8F));
                p[RA_X] = (-1.5F + tremble * 0.05F) * in * (1F - tear) - 0.4F * tear;
                p[RE] = -0.25F * in * (1F - tear) - 1.6F * tear;
                p[RA_Y] = -0.15F * in;
                p[LA_X] = -0.6F * in;
                p[LE] = -1.8F * in;
                p[LA_Y] = 0.6F * in;
                p[RA_Z] = 0.1F;
                p[LA_Z] = -0.05F;
                p[HEAD_X] = -0.2F * in + 0.2F * tear;
                p[BODY_X] = -0.15F * in + 0.25F * tear;
                p[BODY_Y] = -0.2F * tear;
                p[RL_X] = 0.3F;
                p[RK] = 0.5F;
                p[LL_X] = -0.1F;
                p[LK] = 0.35F;
                break;
            }
            case MIND: {
                // Two fingers to its brow; the other hand lifting them by their mind; then flung down.
                float in = smooth(t / 6F);
                float lift = smooth(t / (release - 6F));
                float down = smooth((t - release + 5F) / 2F) * (1F - smooth((t - release + 2F) / 10F));
                p[RA_X] = -2.3F * in;
                p[RE] = -1.7F * in;
                p[RA_Y] = -0.45F * in;
                p[RA_Z] = 0.05F;
                p[LA_X] = (-1.0F - 1.2F * lift) * (1F - down) - 0.3F * down;
                p[LE] = -0.1F;
                p[LA_Z] = -0.15F;
                p[HEAD_X] = 0.15F * in - 0.2F * lift;
                p[BODY_X] = -0.05F - 0.1F * lift + 0.5F * down;
                p[RL_X] = 0.2F;
                p[RK] = 0.35F;
                p[LL_X] = -0.1F;
                p[LK] = 0.3F;
                break;
            }
            default:
                break;
        }
    }

    /** Each stone's lesser art, as the body gives it ({@code EntitySynthezoid#technique}). */
    private static void technique(EntitySynthezoid e, float t, float tremble, float[] p) {
        EnumInfinityStone stone = e.stone();
        if (stone == null) {
            return;
        }
        switch (stone) {
            case POWER: {
                // The fist drawn back, shaking with it, then thrown out straight, the whole body behind it.
                float w = EntitySynthezoid.POWERFIST_WIND;
                p[RA_X] = key(t, 0F, -0.2F, w - 2F, 0.9F, w, 0.9F, w + 2F, -1.65F, w + 14F, -1.6F, w + 24F, -0.4F)
                        + (t < w ? tremble * 0.05F : 0F);
                p[RE] = key(t, 0F, -0.6F, w - 2F, -1.6F, w, -1.6F, w + 2F, -0.05F, w + 14F, -0.1F, w + 24F, -0.8F);
                p[LA_X] = key(t, 0F, -0.5F, w, -0.9F, w + 2F, 0.4F, w + 24F, -0.3F);
                p[LE] = -0.9F;
                p[RA_Z] = 0.2F;
                p[LA_Z] = -0.2F;
                p[BODY_X] = key(t, 0F, 0.1F, w, 0.4F, w + 2F, 0.35F, w + 24F, 0.05F);
                p[BODY_Y] = key(t, 0F, 0F, w, 0.5F, w + 2F, -0.4F, w + 24F, 0F);
                p[HEAD_Y] = -p[BODY_Y] * 0.6F;
                p[RL_X] = 0.3F;
                p[RK] = 0.6F;
                p[LL_X] = key(t, 0F, 0.2F, w, -0.3F, w + 2F, 0.4F, w + 24F, 0.2F);
                p[LK] = 0.8F;
                break;
            }
            case SPACE: {
                // A fist thrown into a portal by each hand in turn.
                float first = EntitySynthezoid.PORTAL_FIRST, gap = EntitySynthezoid.PORTAL_GAP;
                int shot = (int) ((t - first) / gap);
                if (t < first) {
                    float in = smooth(t / first);
                    p[RA_X] = -0.7F * in;
                    p[LA_X] = -0.7F * in;
                    p[RE] = -1.3F * in;
                    p[LE] = -1.3F * in;
                } else if (shot < EntitySynthezoid.PORTAL_HITS) {
                    float phase = ((t - first) % gap) / gap;
                    boolean right = shot % 2 == 0;
                    p[right ? RA_X : LA_X] = -1.6F + 0.9F * phase;
                    p[right ? RE : LE] = -0.05F - 1.2F * phase;
                    p[right ? LA_X : RA_X] = -0.6F;
                    p[right ? LE : RE] = -1.3F;
                    p[BODY_Y] = (right ? -0.3F : 0.3F) * (1F - phase);
                    p[HEAD_Y] = -p[BODY_Y] * 0.6F;
                }
                p[RA_Z] = 0.15F;
                p[LA_Z] = -0.15F;
                p[BODY_X] = 0.15F;
                p[RL_X] = 0.25F;
                p[RK] = 0.45F;
                p[LL_X] = -0.15F;
                p[LK] = 0.35F;
                break;
            }
            case TIME: {
                // A hand reaching out, slow and sure, to touch them.
                float touch = EntitySynthezoid.DECAY_TOUCH, end = EntitySynthezoid.DECAY_TICKS;
                p[RA_X] = key(t, 0F, -0.4F, touch - 3F, -1.0F, touch, -1.6F, touch + 6F, -1.55F, end, -0.4F);
                p[RE] = key(t, 0F, -1.0F, touch, -0.05F, touch + 6F, -0.1F, end, -0.6F);
                p[RA_Y] = key(t, 0F, 0F, touch, -0.2F, end, 0F);
                p[RA_Z] = 0.1F;
                p[LA_X] = -0.3F;
                p[LE] = -0.8F;
                p[LA_Z] = -0.15F;
                p[BODY_X] = key(t, 0F, 0.1F, touch, 0.35F, end, 0.05F);
                p[HEAD_Z] = 0.15F;
                p[RL_X] = 0.2F;
                p[RK] = 0.4F;
                p[LL_X] = -0.1F;
                p[LK] = 0.3F;
                break;
            }
            case REALITY: {
                // Unseen, then a blow from overhead, out of nowhere.
                float s = EntitySynthezoid.MIRAGE_STRIKE;
                p[RA_X] = key(t, 0F, -0.3F, s - 4F, -2.6F, s, -0.6F, s + 10F, -0.3F);
                p[RE] = key(t, 0F, -0.8F, s - 4F, -1.6F, s, -0.05F, s + 10F, -0.6F);
                p[BODY_X] = key(t, 0F, 0.05F, s - 4F, -0.25F, s, 0.5F, s + 10F, 0.05F);
                p[RA_Z] = 0.15F;
                p[LA_X] = -0.4F;
                p[LE] = -0.9F;
                p[LA_Z] = -0.2F;
                p[RL_X] = 0.2F;
                p[RK] = 0.4F;
                p[LL_X] = key(t, 0F, 0.2F, s, 0.6F, s + 10F, 0.2F);
                p[LK] = key(t, 0F, 0.4F, s, 1.0F, s + 10F, 0.4F);
                break;
            }
            case SOUL: {
                // Arms open, head back, drawing it up; and its head snapping forward with each flame it throws.
                float first = EntitySynthezoid.LASH_FIRST, gap = EntitySynthezoid.LASH_GAP;
                float in = smooth(t / 6F);
                int shot = (int) ((t - first) / gap);
                float phase = ((t - first) % gap) / gap;
                float kick = t >= first && shot < EntitySynthezoid.LASH_SHOTS ? (1F - phase) * (1F - phase) : 0F;
                p[RA_X] = 0.4F * in - 1.2F * kick;
                p[LA_X] = 0.4F * in - 1.2F * kick;
                p[RA_Z] = 0.15F + 0.8F * in * (1F - kick);
                p[LA_Z] = -0.15F - 0.8F * in * (1F - kick);
                p[RE] = -0.35F;
                p[LE] = -0.35F;
                p[HEAD_X] = -0.3F * in + 0.3F * kick;
                p[BODY_X] = -0.2F * in + 0.2F * kick;
                p[RL_X] = 0.25F;
                p[RK] = 0.4F;
                p[LL_X] = -0.1F;
                p[LK] = 0.3F;
                break;
            }
            case MIND: {
                // Fingers to its temples, gathering; then both palms thrust out with it.
                float r = EntitySynthezoid.PSI_RELEASE;
                float in = smooth(t / 6F);
                float rel = smooth((t - r + 1F) / 2F) * (1F - smooth((t - r - 6F) / 8F));
                p[RA_X] = -2.3F * in * (1F - rel) - 1.55F * rel;
                p[LA_X] = -2.3F * in * (1F - rel) - 1.55F * rel;
                p[RE] = -1.7F * in * (1F - rel) - 0.05F * rel;
                p[LE] = -1.7F * in * (1F - rel) - 0.05F * rel;
                p[RA_Y] = -0.45F * in * (1F - rel) - 0.2F * rel;
                p[LA_Y] = 0.45F * in * (1F - rel) + 0.2F * rel;
                p[BODY_X] = -0.15F * in * (1F - rel) + 0.3F * rel + tremble * 0.02F * in * (1F - rel);
                p[HEAD_X] = 0.2F * in * (1F - rel) - 0.2F * rel;
                p[RL_X] = 0.25F;
                p[RK] = 0.4F;
                p[LL_X] = -0.15F;
                p[LK] = 0.3F;
                break;
            }
            default:
                break;
        }
    }

    /** Reaching in, both hands; then holding them up out before it; then the throw, its whole body behind it. */
    private static void hurl(float t, float[] p) {
        float g = EntitySynthezoid.HURL_GRAB, h = EntitySynthezoid.HURL_THROW;
        p[RA_X] = key(t, 0F, -0.6F, g, -1.5F, g + 4F, -2.4F, h - 3F, -2.6F, h + 1F, -0.5F, h + 10F, -0.4F);
        p[LA_X] = key(t, 0F, -0.6F, g, -1.5F, g + 4F, -2.4F, h - 3F, -2.6F, h + 1F, -0.5F, h + 10F, -0.4F);
        p[RE] = key(t, 0F, -1.0F, g, -0.3F, g + 4F, -0.4F, h + 1F, -0.1F, h + 10F, -0.6F);
        p[LE] = key(t, 0F, -1.0F, g, -0.3F, g + 4F, -0.4F, h + 1F, -0.1F, h + 10F, -0.6F);
        p[RA_Z] = key(t, 0F, 0.3F, g, 0.15F, h + 10F, 0.15F);
        p[LA_Z] = key(t, 0F, -0.3F, g, -0.15F, h + 10F, -0.15F);
        p[BODY_X] = key(t, 0F, 0.2F, g, 0.4F, g + 4F, -0.15F, h - 3F, -0.3F, h + 1F, 0.6F, h + 10F, 0.05F);
        p[HEAD_X] = key(t, 0F, 0F, g + 4F, -0.4F, h + 1F, 0.5F, h + 10F, 0F);
        p[RL_X] = key(t, 0F, 0.3F, g + 4F, 0.1F, h + 1F, -0.4F, h + 10F, 0.1F);
        p[RK] = key(t, 0F, 0.5F, g + 4F, 0.3F, h + 1F, 0.2F, h + 10F, 0.35F);
        p[LL_X] = key(t, 0F, 0.1F, g + 4F, 0.3F, h + 1F, 0.6F, h + 10F, 0.2F);
        p[LK] = key(t, 0F, 0.4F, g + 4F, 0.5F, h + 1F, 0.8F, h + 10F, 0.4F);
    }

    /** Palm, elbow, the phased uppercut, the leap after, and the density hammer. */
    private static void combo(float t, float[] p) {
        p[RA_X] = key(t, 0F, -0.3F, 3F, 0.2F, 6F, -1.6F, 9F, -0.6F, 15F, 0.4F, 19F, -2.7F, 23F, -2.6F, 27F, -3.0F, 31F, -0.7F, 37F, -0.3F);
        p[RE] = key(t, 0F, -1.1F, 3F, -1.7F, 6F, -0.05F, 9F, -0.9F, 15F, -1.9F, 19F, -0.4F, 27F, -0.5F, 31F, -0.1F, 37F, -0.6F);
        p[LA_X] = key(t, 0F, -0.4F, 9F, -0.6F, 12F, -1.0F, 15F, -0.5F, 19F, -0.3F, 27F, -3.0F, 31F, -0.7F, 37F, -0.3F);
        p[LE] = key(t, 0F, -1.2F, 9F, -1.3F, 12F, -2.3F, 15F, -1.2F, 27F, -0.5F, 31F, -0.1F, 37F, -0.6F);
        p[LA_Y] = key(t, 9F, 0F, 12F, 0.9F, 15F, 0.2F, 19F, 0F);
        p[RA_Z] = key(t, 0F, 0.2F, 19F, 0.1F, 27F, 0.25F, 31F, 0.1F);
        p[LA_Z] = key(t, 0F, -0.2F, 27F, -0.25F, 31F, -0.1F);
        p[BODY_Y] = key(t, 0F, 0F, 6F, -0.35F, 12F, 0.45F, 19F, -0.2F, 24F, 0F);
        p[BODY_X] = key(t, 0F, 0.05F, 17F, 0.2F, 19F, -0.25F, 27F, -0.3F, 31F, 0.55F, 38F, 0F);
        p[RL_X] = key(t, 0F, -0.3F, 17F, -0.35F, 19F, -0.6F, 24F, 0.5F, 31F, -0.2F, 38F, 0.05F);
        p[RK] = key(t, 0F, 0.35F, 17F, 0.6F, 19F, 0.2F, 24F, 1.0F, 31F, 0.4F, 38F, 0.2F);
        p[LL_X] = key(t, 0F, 0.3F, 19F, 0.2F, 24F, 0.8F, 31F, 0.4F, 38F, 0.2F);
        p[LK] = key(t, 0F, 0.4F, 19F, 0.3F, 24F, 1.1F, 31F, 0.6F, 38F, 0.3F);
        p[DROP] = key(t, 0F, 0.5F, 17F, 1.6F, 19F, 0F, 29F, 0F, 31F, 0.8F, 36F, 0F);
        p[HEAD_X] += key(t, 0F, 0F, 27F, -0.2F, 31F, 0.4F, 38F, 0F);
        p[HEAD_Y] -= p[BODY_Y] * 0.6F;
    }

    /** Ultron's palms in turn, each thrust out straight and kicked back as it fires. */
    private static void volley(float t, float[] p) {
        float gather = EntitySynthezoid.VOLLEY_GATHER, gap = EntitySynthezoid.VOLLEY_GAP;
        if (t < gather) {
            float in = smooth(t / gather);
            p[RA_X] = -0.7F * in;
            p[LA_X] = -0.7F * in;
            p[RA_Y] = -0.2F * in;
            p[LA_Y] = 0.2F * in;
            p[RE] = -0.9F * in;
            p[LE] = -0.9F * in;
            return;
        }
        int shot = (int) ((t - gather) / gap);
        float phase = ((t - gather) % gap) / gap;
        float kick = (1F - phase) * (1F - phase);
        boolean right = shot % 2 == 0;
        p[right ? RA_X : LA_X] = -1.6F + kick * 0.35F;
        p[right ? RE : LE] = -0.05F - kick * 0.5F;
        p[right ? LA_X : RA_X] = -0.5F;
        p[right ? LE : RE] = -1.3F;
        p[right ? RA_Y : LA_Y] = right ? -0.1F : 0.1F;
        p[BODY_Y] = (right ? -0.15F : 0.15F) * (1F - phase);
        p[RL_X] = 0.2F;
        p[RK] = 0.3F;
        p[LL_X] = -0.05F;
        p[LK] = 0.2F;
    }

    /** Down on one knee, a fist on the ground, the other forearm across the raised knee. */
    private static void kneel(float[] p, float c) {
        p[BODY_X] = 0.45F * c;
        p[HEAD_X] = -0.2F * c;
        p[RL_X] = -1.45F * c;
        p[RK] = 1.55F * c;
        p[LL_X] = 0.35F * c;
        p[LK] = 1.55F * c;
        p[RL_Z] = 0.08F;
        p[LL_Z] = -0.1F * c;
        p[RA_X] = -0.35F * c;
        p[RE] = -0.15F * c;
        p[RA_Z] = 0.2F;
        p[LA_X] = -0.95F * c;
        p[LE] = -1.05F * c;
        p[LA_Z] = -0.25F * c;
        p[DROP] = 4.2F * c;
        p[LEAN] = -1.0F * c;
    }

    /** The current parts into a pose. */
    private void read(float[] p) {
        p[HEAD_X] = head.rotateAngleX;
        p[HEAD_Y] = head.rotateAngleY;
        p[HEAD_Z] = head.rotateAngleZ;
        p[BODY_X] = body.rotateAngleX;
        p[BODY_Y] = body.rotateAngleY;
        p[BODY_Z] = body.rotateAngleZ;
        p[RA_X] = rightArm.rotateAngleX;
        p[RA_Y] = rightArm.rotateAngleY - body.rotateAngleY;
        p[RA_Z] = rightArm.rotateAngleZ;
        p[LA_X] = leftArm.rotateAngleX;
        p[LA_Y] = leftArm.rotateAngleY - body.rotateAngleY;
        p[LA_Z] = leftArm.rotateAngleZ;
        p[RL_X] = rightLeg.rotateAngleX;
        p[RL_Y] = rightLeg.rotateAngleY;
        p[RL_Z] = rightLeg.rotateAngleZ;
        p[LL_X] = leftLeg.rotateAngleX;
        p[LL_Y] = leftLeg.rotateAngleY;
        p[LL_Z] = leftLeg.rotateAngleZ;
        p[DROP] = isSneak ? 3.2F : 0F;
        p[LEAN] = 0F;
    }

    /** A pose onto the parts. */
    private void apply(float[] p) {
        head.rotateAngleX = p[HEAD_X];
        head.rotateAngleY = p[HEAD_Y];
        head.rotateAngleZ = p[HEAD_Z];
        body.rotateAngleX = p[BODY_X];
        body.rotateAngleY = p[BODY_Y];
        body.rotateAngleZ = p[BODY_Z];
        rightArm.rotateAngleX = p[RA_X];
        rightArm.rotateAngleY = p[RA_Y] + p[BODY_Y];
        rightArm.rotateAngleZ = p[RA_Z];
        leftArm.rotateAngleX = p[LA_X];
        leftArm.rotateAngleY = p[LA_Y] + p[BODY_Y];
        leftArm.rotateAngleZ = p[LA_Z];
        rightLeg.rotateAngleX = p[RL_X];
        rightLeg.rotateAngleY = p[RL_Y];
        rightLeg.rotateAngleZ = p[RL_Z];
        leftLeg.rotateAngleX = p[LL_X];
        leftLeg.rotateAngleY = p[LL_Y];
        leftLeg.rotateAngleZ = p[LL_Z];
        rightFore.rotateAngleX = p[RE];
        leftFore.rotateAngleX = p[LE];
        rightShin.rotateAngleX = p[RK];
        leftShin.rotateAngleX = p[LK];
        // The shoulders turn with the body's twist, and come down and forward with a crouch.
        float drop = p[DROP], lean = p[LEAN];
        float c = MathHelper.cos(p[BODY_Y]), s = MathHelper.sin(p[BODY_Y]);
        head.setRotationPoint(0F, drop, lean * 1.5F);
        body.setRotationPoint(0F, drop, lean);
        rightArm.setRotationPoint(-5F * c, 2F + drop, 5F * s + lean);
        leftArm.setRotationPoint(5F * c, 2F + drop, -5F * s + lean);
        rightLeg.setRotationPoint(-legX, 12F + drop * 0.35F, isSneak && drop > 0F ? 4F : 0.1F);
        leftLeg.setRotationPoint(legX, 12F + drop * 0.35F, isSneak && drop > 0F ? 4F : 0.1F);
    }

    /** Eased keyframes: pairs of (tick, value), held flat before the first and after the last. */
    static float key(float t, float... kv) {
        if (t <= kv[0]) {
            return kv[1];
        }
        for (int i = 2; i < kv.length; i += 2) {
            if (t <= kv[i]) {
                float a = kv[i - 2], b = kv[i];
                float f = smooth((t - a) / (b - a));
                return kv[i - 1] + (kv[i + 1] - kv[i - 1]) * f;
            }
        }
        return kv[kv.length - 1];
    }

    static float smooth(float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    // ------------------------------------------------------------------ for the cradle and the stone

    /** Laid out straight in the cradle, arms at its sides, the cape left off. */
    public void lying(Variant variant) {
        lying(variant, false);
    }

    /** Lying in the cradle as {@code variant}, or as New Vision. */
    public void lying(Variant variant, boolean nova) {
        this.variant = null;
        setLook(variant, nova);
        for (ModelRenderer c : cape) {
            c.showModel = false;
            c.rotateAngleX = 0F;
        }
        hatch.showModel = true;
        hatch.rotateAngleX = 0F;
        socket.showModel = false;
        for (ModelRenderer glove : gloves) {
            glove.showModel = variant != Variant.ULTRON;
        }
        float[] p = new float[N];
        p[RA_Z] = 0.05F;
        p[LA_Z] = -0.05F;
        p[RE] = -0.05F;
        p[LE] = -0.05F;
        isSneak = false;
        apply(p);
        copyModelAngles(head, hat);
        // The next body drawn upright must get its cape back.
        this.variant = null;
    }

    /** What {@link #visitShown} hands each shown box: where it is, its id, and the box (in pixels). */
    public interface Visitor {
        void visit(Matrix4f at, String id, ModelBox box);
    }

    /**
     * Each box shown now, with its pose (from {@code base}, in blocks: the box's pixels divided by 16 go through it), as
     * 1.20's {@code ModelPart.visit} gave them, hidden parts left out: the cradle traces its print over them.
     */
    public void visitShown(Matrix4f base, Visitor visitor) {
        for (ModelRenderer top : new ModelRenderer[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) {
            visit(top, base, visitor);
        }
    }

    private static void visit(ModelRenderer part, Matrix4f base, Visitor visitor) {
        if (!part.showModel || part.isHidden) {
            return;
        }
        Matrix4f at = pose(part, base);
        for (ModelBox box : part.cubeList) {
            visitor.visit(at, part.boxName, box);
        }
        if (part.childModels != null) {
            for (ModelRenderer child : part.childModels) {
                visit(child, at, visitor);
            }
        }
    }

    /** {@code base} carried through a part as {@link ModelRenderer#postRender} carries the GL matrix (in blocks). */
    public static Matrix4f pose(ModelRenderer part, Matrix4f base) {
        Matrix4f m = new Matrix4f(base);
        Matrix4f step = new Matrix4f();
        step.setIdentity();
        step.setTranslation(new javax.vecmath.Vector3f(part.rotationPointX / 16F, part.rotationPointY / 16F, part.rotationPointZ / 16F));
        m.mul(step);
        if (part.rotateAngleZ != 0F) {
            step.rotZ(part.rotateAngleZ);
            m.mul(step);
        }
        if (part.rotateAngleY != 0F) {
            step.rotY(part.rotateAngleY);
            m.mul(step);
        }
        if (part.rotateAngleX != 0F) {
            step.rotX(part.rotateAngleX);
            m.mul(step);
        }
        return m;
    }

    /**
     * Whether its brow is bare of a stone: the empty setting is hidden then, and {@link SynthCore} drawn where it was.
     * Ultron has neither.
     */
    public void bareBrow(boolean bare) {
        this.bare = bare;
        mount.showModel = !bare && variant != Variant.ULTRON;
    }

    /**
     * Draws it as {@code body} for a moment ({@code draw}), posed as it is now, then puts it back: another body's boxes
     * shown, and whatever this pose has hidden (a gauntlet's hand, the brow's setting) kept hidden where the two share
     * a box. For a change running over it from one look to the other ({@link RenderSynthezoid}'s Nova).
     */
    public void asBody(Variant body, boolean asNova, Runnable draw) {
        if (body == variant && asNova == nova) {
            draw.run();
            return;
        }
        Variant was = variant;
        char from = key(was), to = key(body);
        boolean[] shown = new boolean[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            shown[i] = parts.get(i).showModel;
            String b = bodies.get(i);
            boolean inTo = b.indexOf(to) >= 0 || asNova && b.indexOf('N') >= 0, inFrom = b.indexOf(from) >= 0 || nova && b.indexOf('N') >= 0;
            parts.get(i).showModel = inTo && (!inFrom || shown[i]);
        }
        variant = body;
        mount.showModel = !bare && body != Variant.ULTRON;
        try {
            draw.run();
        } finally {
            for (int i = 0; i < parts.size(); i++) {
                parts.get(i).showModel = shown[i];
            }
            variant = was;
        }
    }

    private static char key(Variant variant) {
        return variant == Variant.VISION ? 'V' : variant == Variant.WHITE_VISION ? 'W' : 'U';
    }

    /** Whether a core is drawn in its brow: bare, and not Ultron. */
    public boolean cored() {
        return variant != Variant.ULTRON && !mount.showModel;
    }

    /** Carries the GL matrix to the middle of its brow, in model space, for the stone set there. */
    public void toBrow() {
        head.postRender(0.0625F);
        GlStateManager.translate(0.0F, -5.3F / 16.0F, -4.3F / 16.0F);
    }

    /** {@link #toBrow} as a matrix from {@code base}. */
    public Matrix4f browMatrix(Matrix4f base) {
        Matrix4f m = pose(head, base);
        Matrix4f step = new Matrix4f();
        step.setIdentity();
        step.setTranslation(new javax.vecmath.Vector3f(0.0F, -5.3F / 16.0F, -4.3F / 16.0F));
        m.mul(step);
        return m;
    }

    /** Carries the GL matrix to the chip socket in the back of its head, in model space. */
    public void toNape() {
        head.postRender(0.0625F);
        GlStateManager.translate(0.0F, -5.0F / 16.0F, 3.1F / 16.0F);
    }
}
