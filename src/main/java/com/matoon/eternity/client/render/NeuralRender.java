package com.matoon.eternity.client.render;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.item.EternityItems;
import com.matoon.eternity.item.ItemNeuralTransfer;
import com.matoon.eternity.soul.client.ClientSouls;
import lucraft.mods.lucraftcore.util.events.RenderModelEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.matoon.eternity.item.ItemNeuralTransfer.BOOT;
import static com.matoon.eternity.item.ItemNeuralTransfer.EJECT;
import static com.matoon.eternity.item.ItemNeuralTransfer.LOWERED;
import static com.matoon.eternity.item.ItemNeuralTransfer.RAISED;
import static com.matoon.eternity.item.ItemNeuralTransfer.READY;
import static com.matoon.eternity.item.ItemNeuralTransfer.SEATED;
import static com.matoon.eternity.item.ItemNeuralTransfer.SLIDE;

/**
 * The neural transfer device as worn: a crown of dark vibranium, built from blocks on the head like the Link Glasses
 * ({@link GlassesRender}), so it sits right on every skin.
 * <ul>
 * <li>A band round the back of the head at the temples, trimmed in silver along both edges, a channel of light along
 * its middle; a spine at the back, finned, with a lit slit.</li>
 * <li>On the off-hand temple, a contact: a plate, a silver bezel, a lens of light.</li>
 * <li>On the main-hand side, the chip housing: a shell with a window in it, silver-rimmed, and a hatch at its front.
 * Through the window you see the chip in its bay, lit contacts behind it; a row of pips under the window fills as the
 * copy goes; a light on top tells its state.</li>
 * <li>Forward from both, arms round to a thin silver bar across the brow, and in the middle of it the sensor, a gem of
 * light in a silver mount.</li>
 * <li>A rail over the top from temple to housing, three contacts on it, a channel of light along it.</li>
 * </ul>
 * Asleep it glows faintly, breathing. A chip slotted in: the hatch opens, the chip slides in from the hand, the hatch
 * shuts. It wakes: light runs out from the housing along every channel, white, then settles blue. Copying, pulses run
 * along the channels from the brow sensor and the contacts into the housing, a scan sweeps the bay and the pips fill.
 * Done, the hatch opens, the chip pops out and everything flashes once.
 * <p>
 * The reach that puts the chip in: the main arm comes up to the housing holding the chip ({@link #onPose}, posed
 * through Lucraft's model hook), pushes it in, and goes back down; first person, {@code client.gui.NeuralHud} draws
 * the same.
 */
@SideOnly(Side.CLIENT)
public final class NeuralRender {

    /** A white texel, tinted per vertex (the Link Glasses' own). */
    private static final ResourceLocation WHITE = new ResourceLocation(Eternity.MODID, "textures/models/synth_glasses.png");

    private static final int VIB = 0xFF2F2C3B, VIB_LIT = 0xFF48445A, SILVER = 0xFFC4CBD3, SILVER_DARK = 0xFF7E868F, INK = 0xFF07090D;
    private static final int GLOW = 0xFF5EC8FF;

    private static boolean added;

    private NeuralRender() {
    }

    /** On every renderer with a person's head, and on the players' (both skins); and the reach's pose. Once, at init. */
    public static void addLayers() {
        if (added) {
            return;
        }
        added = true;
        GlassesRender.addToBipeds(Layer::new);
        MinecraftForge.EVENT_BUS.register(NeuralRender.class);
    }

    // ------------------------------------------------------------------ the reach

    /** How far up the hand is, 0 to 1, {@code a} ticks into the reach: up, held while the chip goes in, down. */
    public static float raise(float a) {
        if (a < 0F || a > LOWERED) {
            return 0F;
        }
        if (a < RAISED) {
            return ease(a / RAISED);
        }
        if (a < SEATED + 1) {
            return 1F;
        }
        return 1F - ease((a - SEATED - 1) / (LOWERED - SEATED - 1));
    }

    /** How hard the hand pushes the chip home, 0 to 1: a bump while it slides in. */
    public static float push(float a) {
        return a < SLIDE || a > SEATED + 2 ? 0F : MathHelper.sin((a - SLIDE) / (SEATED + 2 - SLIDE) * (float) Math.PI);
    }

    /** Ticks into the reach on this device, at this moment; past the end if there is none. */
    public static float reach(EntityLivingBase entity, ItemStack device) {
        return (float) (time(entity) - ItemNeuralTransfer.inserted(device));
    }

    private static double time(EntityLivingBase entity) {
        return entity.world.getTotalWorldTime() + Minecraft.getMinecraft().getRenderPartialTicks();
    }

    /**
     * A player's model, posed: reaching up to the housing with a chip, if they are. Lucraft fires this from the end of
     * {@code ModelBiped.setRotationAngles} (before {@code ModelPlayer} copies the arms to the sleeves; the sleeve is
     * copied here too all the same). Its {@code partialTicks} field carries the model's ageInTicks; a first-person arm
     * is posed with none at all, and {@code NeuralHud} draws that reach itself.
     */
    @SubscribeEvent(receiveCanceled = true)
    public static void onPose(RenderModelEvent.SetRotationAngels e) {
        if (!(e.model instanceof ModelPlayer) || !(e.getEntity() instanceof EntityLivingBase)) {
            return;
        }
        pose((ModelPlayer) e.model, (EntityLivingBase) e.getEntity(), e.partialTicks);
    }

    /** {@link #onPose}'s work: the main arm up to the housing, a little out from it; pushing, back toward the slot. */
    public static void pose(ModelPlayer model, EntityLivingBase entity, float ageInTicks) {
        if (ageInTicks == 0F) {
            return;
        }
        ItemStack device = ItemNeuralTransfer.worn(entity);
        if (!ItemNeuralTransfer.loaded(device)) {
            return;
        }
        float a = reach(entity, device), k = raise(a);
        if (k <= 0F) {
            return;
        }
        boolean right = entity.getPrimaryHand() == EnumHandSide.RIGHT;
        ModelRenderer arm = right ? model.bipedRightArm : model.bipedLeftArm;
        float side = right ? 1F : -1F;
        arm.rotateAngleX = lerp(k, arm.rotateAngleX, -2.45F - 0.3F * push(a));
        arm.rotateAngleY = lerp(k, arm.rotateAngleY, side * -0.1F);
        arm.rotateAngleZ = lerp(k, arm.rotateAngleZ, side * -0.14F);
        ModelBase.copyModelAngles(arm, right ? model.bipedRightArmwear : model.bipedLeftArmwear);
    }

    // ------------------------------------------------------------------ worn

    static class Layer implements LayerRenderer<EntityLivingBase> {

        private final RenderLivingBase<?> parent;

        Layer(RenderLivingBase<?> parent) {
            this.parent = parent;
        }

        @Override
        public void doRenderLayer(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                                  float netHeadYaw, float headPitch, float scale) {
            ModelBase main = GlassesRender.liveModel(entity, parent);
            if (entity.isInvisible() || !(main instanceof ModelBiped)) {
                return;
            }
            ModelBiped model = (ModelBiped) main;
            EntityLivingBase owner = entity;
            EntityPlayer wearer = ClientSouls.wearer(entity);
            if (wearer != null) {
                owner = wearer;
            }
            ItemStack device = ItemNeuralTransfer.worn(owner);
            if (device.isEmpty()) {
                return;
            }
            int light = EternityRenderTypes.currentLight();
            boolean right = owner.getPrimaryHand() == EnumHandSide.RIGHT;
            float reach = reach(owner, device);
            if (ItemNeuralTransfer.loaded(device) && reach < SLIDE && raise(reach) > 0F) {
                held(entity, model, ItemNeuralTransfer.chip(device), right);
            }
            if (model.bipedHead.showModel && !model.bipedHead.isHidden) {
                // In front of the hat layer a player's skin (and a zombie's) has; a synthezoid's head has none.
                float skin = model instanceof ModelSynthezoid ? 4.15F : 4.5F;
                GlStateManager.pushMatrix();
                GlassesRender.toHead(entity, model);
                draw(light, skin, device, time(owner), right, entity);
                GlStateManager.popMatrix();
            }
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }

    /** The chip in the hand reaching up with it, held as any item is (as vanilla's held-item layer holds it). */
    private static void held(EntityLivingBase entity, ModelBiped model, ItemStack chip, boolean right) {
        if (chip.isEmpty()) {
            return;
        }
        GlStateManager.pushMatrix();
        if (model.isChild) {
            GlStateManager.translate(0F, 0.75F, 0F);
            GlStateManager.scale(0.5F, 0.5F, 0.5F);
        }
        if (GlassesRender.sneakLift(entity, model)) {
            GlStateManager.translate(0F, 0.2F, 0F);
        }
        model.postRenderArm(0.0625F, right ? EnumHandSide.RIGHT : EnumHandSide.LEFT);
        GlStateManager.rotate(-90F, 1F, 0F, 0F);
        GlStateManager.rotate(180F, 0F, 1F, 0F);
        GlStateManager.translate((right ? 1F : -1F) / 16F, 0.125F, -0.625F);
        Minecraft.getMinecraft().getItemRenderer().renderItemSide(entity, chip,
                right ? ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND : ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND, !right);
        GlStateManager.popMatrix();
    }

    /** What the device is doing, worked out once a frame: how lit each part is. */
    private static final class State {
        /** Light everywhere, before pulses: asleep, waking, copying. */
        float base;
        /** Copying: pulses run, the scan sweeps. */
        boolean copying;
        /** Waking: how far the light has run out from the housing, in pixels along the channels. */
        float wake = -1F;
        /** A flash over everything (seated, done), 0 to 1. */
        float flash;
        float progress, time;

        /** How lit a point is, {@code d} pixels along the channels from the brow sensor. */
        float at(float d) {
            float b = base;
            if (wake >= 0F) {
                // From the housing (far end) back toward the brow.
                float from = 26F - d;
                b = Math.max(b, MathHelper.clamp((wake - from) / 3F, 0F, 1F) * 0.7F);
                float front = 1F - MathHelper.clamp(Math.abs(wake - from) / 2.5F, 0F, 1F);
                b += front * 0.9F;
            }
            if (copying) {
                for (int k = 0; k < 3; k++) {
                    float p = (time * 0.55F + k * 9F) % 27F - 1F;
                    float off = d - p;
                    b += 0.75F * (float) Math.exp(-off * off / 1.4F);
                }
            }
            return b + flash;
        }
    }

    /**
     * The device, the GL matrix in a head's space (as its box is drawn), the skin {@code skin} pixels out from the
     * middle. {@code time} is world ticks (partial); {@code light} packed (block | sky << 16).
     */
    public static void draw(int light, float skin, ItemStack device, double time, boolean right, EntityLivingBase entity) {
        boolean loaded = ItemNeuralTransfer.loaded(device);
        float since = (float) (time - ItemNeuralTransfer.since(device)), reach = (float) (time - ItemNeuralTransfer.inserted(device));
        float ejected = (float) (time - ItemNeuralTransfer.ejected(device));
        float t = (float) (time % 24000D);

        State s = new State();
        s.time = t;
        if (!loaded) {
            s.base = 0.22F + 0.07F * MathHelper.sin(t * 0.09F);
            s.flash = ejected >= 0F && ejected < EJECT * 3 ? 1F - ejected / (EJECT * 3) : 0F;
        } else if (since < BOOT) {
            s.base = 0.06F;
            s.flash = reach >= SEATED && reach < SEATED + 6 ? 0.5F * (1F - (reach - SEATED) / 6F) : 0F;
        } else if (since < READY) {
            s.base = 0.06F;
            s.wake = (since - BOOT) / (READY - BOOT) * 32F;
        } else {
            s.copying = true;
            s.progress = ItemNeuralTransfer.progress(device, time);
            s.base = 0.42F + 0.05F * MathHelper.sin(t * 0.3F);
        }
        float hatch;
        if (loaded) {
            hatch = Math.max(MathHelper.clamp((reach - 3F) / 3F, 0F, 1F) - MathHelper.clamp((reach - SEATED + 1F) / 3F, 0F, 1F), 0F);
        } else {
            hatch = ejected >= 0F && ejected < EJECT + 4
                    ? Math.min(MathHelper.clamp(ejected / 2F, 0F, 1F), 1F - MathHelper.clamp((ejected - EJECT) / 4F, 0F, 1F)) : 0F;
        }

        GlSnapshot before = GlSnapshot.take();
        GlStateManager.pushMatrix();
        GlStateManager.scale(1F / 16F, 1F / 16F, 1F / 16F);
        // A synthezoid's head is a little smaller than a player's with its hat: everything comes in with it.
        if (skin != 4.5F) {
            GlStateManager.scale(skin / 4.5F, skin / 4.5F, skin / 4.5F);
        }
        Tessellator tess = Tessellator.getInstance();
        Draw d = new Draw(tess.getBuffer(), right ? -1F : 1F, light);

        Minecraft.getMinecraft().getTextureManager().bindTexture(WHITE);
        GlStateManager.enableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F, 1F);
        EternityRenderTypes.quads(d.vc);
        shell(d, hatch);
        tess.draw();

        EternityRenderTypes.glow(WHITE);
        EternityRenderTypes.quads(d.vc);
        lights(d, s, loaded, since, ejected);
        tess.draw();
        EternityRenderTypes.reset();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16 & 0xFFFF);

        // The chip in its bay, behind the window: sliding in from the hand, seated, or popping out done.
        ItemStack chip = loaded ? ItemNeuralTransfer.chip(device) : ItemStack.EMPTY;
        float z = -0.6F;
        if (loaded && reach < SEATED) {
            z = reach < SLIDE ? Float.NaN : lerp(ease((reach - SLIDE) / (SEATED - SLIDE)), -4.4F, -0.6F);
        }
        if (!loaded && ejected >= 0F && ejected < EJECT) {
            chip = new ItemStack(EternityItems.MIND_CHIP);
            z = lerp(ease(ejected / EJECT), -0.6F, -5.2F);
        }
        if (!chip.isEmpty() && !Float.isNaN(z)) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(d.mirror * 5.15F, -6.15F, z);
            GlStateManager.rotate(90F, 0F, 1F, 0F);
            GlStateManager.scale(1.5F, -1.5F, -1.5F);
            Minecraft.getMinecraft().getRenderItem().renderItem(chip, ItemCameraTransforms.TransformType.FIXED);
            GlStateManager.popMatrix();
            GlStateManager.disableCull();
        }

        // The window over it, tinted, last.
        EternityRenderTypes.translucent(WHITE, false);
        EternityRenderTypes.quads(d.vc);
        d.glass(5.74F, -6.98F, -5.32F, -2.62F, 0.98F);
        tess.draw();
        GlStateManager.popMatrix();
        EternityRenderTypes.reset();
        before.restore();
    }

    // ------------------------------------------------------------------ the shell

    /** Everything solid. Built for the housing on +x; {@link Draw} mirrors it to the main hand's side. */
    private static void shell(Draw d, float hatch) {
        // The band round the back, at the temples, and its trims.
        d.box(-5.05F, -6.4F, -2.2F, -4.55F, -5.4F, 3.7F, VIB);
        d.box(4.55F, -6.4F, 1.5F, 5.05F, -5.4F, 3.7F, VIB);
        d.box(-3.7F, -6.4F, 4.55F, 3.7F, -5.4F, 5.05F, VIB);
        for (int x = -1; x <= 1; x += 2) {
            d.box(Math.min(x * 3.6F, x * 4.8F), -6.4F, 3.6F, Math.max(x * 3.6F, x * 4.8F), -5.4F, 4.8F, VIB);
        }
        for (float y : new float[]{-6.4F, -5.55F}) {
            d.box(-5.11F, y, -2.2F, -5.05F, y + 0.15F, 3.6F, SILVER);
            d.box(5.05F, y, 1.6F, 5.11F, y + 0.15F, 3.6F, SILVER);
            d.box(-3.6F, y, 5.05F, 3.6F, y + 0.15F, 5.11F, SILVER);
        }
        // The spine at the back, and its fins.
        d.box(-1.2F, -7.4F, 5.05F, 1.2F, -4.6F, 5.4F, VIB_LIT);
        for (float y : new float[]{-7.05F, -6.15F, -5.25F}) {
            d.box(-1.45F, y, 5.4F, 1.45F, y + 0.3F, 5.6F, SILVER_DARK);
        }

        // The contact on the off-hand temple: a plate and a bezel, their corners cut, a dark face for its lens.
        d.box(-5.25F, -7.0F, -2.95F, -4.55F, -4.8F, -1.25F, VIB_LIT);
        d.box(-5.25F, -6.75F, -3.2F, -4.55F, -5.05F, -1.0F, VIB_LIT);
        d.box(-5.5F, -6.7F, -2.7F, -5.25F, -5.1F, -1.5F, SILVER);
        d.box(-5.5F, -6.5F, -2.9F, -5.25F, -5.3F, -1.3F, SILVER);
        d.box(-5.56F, -6.5F, -2.7F, -5.5F, -5.3F, -1.5F, INK);

        // The housing: a back wall, a shell round the window, a silver rim, the hatch over its front.
        d.box(4.55F, -7.6F, -2.8F, 4.75F, -4.4F, 1.6F, VIB);
        d.box(4.75F, -7.6F, -2.8F, 5.75F, -7.0F, 1.6F, VIB);
        d.box(4.75F, -5.3F, -2.8F, 5.75F, -4.4F, 1.6F, VIB);
        d.box(4.75F, -7.0F, 1.0F, 5.75F, -5.3F, 1.6F, VIB);
        d.box(5.75F, -7.6F, -2.8F, 5.82F, -7.45F, 1.6F, SILVER);
        d.box(5.75F, -4.55F, -2.8F, 5.82F, -4.4F, 1.6F, SILVER);
        d.box(5.75F, -7.12F, -2.8F, 5.8F, -6.98F, 1.0F, SILVER_DARK);
        d.box(5.75F, -5.32F, -2.8F, 5.8F, -5.18F, 1.0F, SILVER_DARK);
        d.box(5.75F, -7.12F, 0.88F, 5.8F, -5.18F, 1.02F, SILVER_DARK);
        // The bay's floor, dark, where the chip lies.
        d.box(4.75F, -7.0F, -2.62F, 4.8F, -5.3F, 1.0F, INK);
        // The hatch slides up and out to open.
        float up = hatch * 1.75F, out = hatch * 0.12F;
        d.box(4.78F, -7.0F - up, -2.95F - out, 5.72F, -5.3F - up, -2.75F - out, SILVER);
        d.box(5.05F, -6.3F - up, -3.0F - out, 5.45F, -6.0F - up, -2.95F - out, SILVER_DARK);

        // Arms forward to the brow bar.
        for (int x = -1; x <= 1; x += 2) {
            float a = x * 4.55F, b = x * 4.95F;
            d.box(Math.min(a, b), -6.65F, -4.1F, Math.max(a, b), -6.15F, x > 0 ? -2.8F : -3.2F, VIB);
            d.box(Math.min(x * 3.9F, x * 4.8F), -6.65F, -4.85F, Math.max(x * 3.9F, x * 4.8F), -6.15F, -3.95F, VIB);
        }
        d.box(-3.95F, -6.55F, -4.9F, 3.95F, -6.25F, -4.55F, SILVER);
        // The sensor's mount, its fins and its bezel.
        d.box(-1.0F, -7.25F, -5.15F, 1.0F, -5.85F, -4.55F, VIB_LIT);
        for (int x = -1; x <= 1; x += 2) {
            d.box(Math.min(x * 1.0F, x * 1.55F), -6.8F, -5.0F, Math.max(x * 1.0F, x * 1.55F), -6.3F, -4.6F, SILVER_DARK);
        }
        d.box(-0.78F, -7.02F, -5.25F, 0.78F, -6.08F, -5.15F, SILVER);

        // The rail over the top, and its contacts.
        d.box(-4.95F, -8.1F, -0.9F, -4.55F, -6.4F, -0.1F, VIB);
        d.box(4.55F, -8.1F, -0.9F, 4.95F, -7.6F, -0.1F, VIB);
        for (int x = -1; x <= 1; x += 2) {
            d.box(Math.min(x * 3.9F, x * 4.95F), -8.95F, -0.9F, Math.max(x * 3.9F, x * 4.95F), -7.95F, -0.1F, VIB);
        }
        d.box(-3.95F, -8.95F, -0.9F, 3.95F, -8.55F, -0.1F, VIB);
        for (float x : new float[]{-2.2F, 0F, 2.2F}) {
            d.box(x - 0.35F, -9.15F, -0.75F, x + 0.35F, -8.95F, -0.25F, SILVER);
        }
        // The housing's state light, on top at the front.
        d.box(5.15F, -7.75F, -2.65F, 5.55F, -7.6F, -2.2F, SILVER_DARK);
    }

    // ------------------------------------------------------------------ the lights

    private static void lights(Draw d, State s, boolean loaded, float since, float ejected) {
        // The band's channel: off side forward to back, round the back, the main side back to the housing.
        for (float z = -2.2F; z < 3.6F; z += 0.5F) {
            float z1 = Math.min(3.6F, z + 0.5F);
            d.faceX(-5.12F, -5.98F, -5.82F, z, z1, s.at(6.5F + z + 2.2F));
        }
        for (float x = -3.6F; x < 3.6F; x += 0.5F) {
            float x1 = Math.min(3.6F, x + 0.5F);
            d.faceZ(5.12F, x, x1, -5.98F, -5.82F, s.at(13.5F + x + 3.6F));
        }
        for (float z = 3.6F; z > 1.6F; z -= 0.5F) {
            float z0 = Math.max(1.6F, z - 0.5F);
            d.faceX(5.12F, -5.98F, -5.82F, z0, z, s.at(21.5F + 3.6F - z));
        }
        // Along the top of the rail, from the contact over to the housing; and the contacts' tips.
        for (float x = -3.9F; x < 3.9F; x += 0.5F) {
            float x1 = Math.min(3.9F, x + 0.5F);
            d.faceY(-9.0F, x, x1, -0.56F, -0.44F, s.at(14F + x + 3.9F) * 0.9F);
        }
        for (float x : new float[]{-2.2F, 0F, 2.2F}) {
            d.faceY(-9.2F, x - 0.15F, x + 0.15F, -0.65F, -0.35F, s.at(16F + x) + 0.15F);
        }
        // The spine's slit.
        d.faceZ(5.45F, -0.14F, 0.14F, -7.15F, -4.85F, s.at(17.5F) * 0.9F);
        // The off-hand contact's lens: a square of light, a brighter dot.
        d.faceX(-5.6F, -6.32F, -5.48F, -2.52F, -1.68F, s.at(9F) * 0.85F);
        d.faceX(-5.63F, -6.02F, -5.78F, -2.22F, -1.98F, s.at(9F) + 0.3F);
        // The brow sensor: a diamond, its heart bright.
        float gem = s.at(0F) + (s.copying ? 0.25F + 0.2F * MathHelper.sin(s.time * 0.9F) : 0F);
        d.diamond(-5.3F, 0F, -6.55F, 0.42F, gem * 0.8F);
        d.diamond(-5.33F, 0F, -6.55F, 0.2F, gem + 0.3F);

        // In the bay: contacts behind the chip, and the scan sweeping across while it copies.
        float bay = loaded && since >= 0F ? s.at(25F) : s.base * 0.5F;
        for (int i = 0; i < 4; i++) {
            float y = -6.75F + i * 0.4F;
            d.faceX(4.84F, y, y + 0.12F, -1.6F, 0.4F, bay * 0.55F);
        }
        if (s.copying) {
            float sweep = -2.5F + (s.time * 0.16F % 1F) * 3.4F;
            d.faceX(4.87F, -6.98F, -5.32F, sweep, sweep + 0.14F, 0.9F);
            d.faceX(5.7F, -6.98F, -5.32F, sweep - 0.05F, sweep + 0.19F, 0.35F);
        }
        // The pips under the window, filling as it copies.
        for (int i = 0; i < 8; i++) {
            float z = -2.5F + i * 0.45F;
            float lit;
            if (s.copying) {
                float part = MathHelper.clamp(s.progress * 8F - i, 0F, 1F);
                lit = part >= 1F ? 0.85F : part > 0F ? 0.4F + 0.5F * (0.5F + 0.5F * MathHelper.sin(s.time * 0.8F)) : 0.08F;
            } else {
                lit = Math.max(0.06F, s.flash + (s.wake >= 0F ? MathHelper.clamp(s.wake / 32F * 8F - i, 0F, 1F) * 0.6F : 0F));
            }
            d.faceX(5.79F, -4.98F, -4.76F, z, z + 0.3F, lit);
        }
        // The state light: slow while asleep, quick while copying, a burst on waking.
        float led;
        if (!loaded) {
            led = 0.25F + 0.25F * MathHelper.sin(s.time * 0.12F) + s.flash;
        } else if (s.copying) {
            led = (int) (s.time / 3F) % 2 == 0 ? 1F : 0.35F;
        } else {
            led = s.wake >= 0F ? 1.2F : 0.15F;
        }
        d.faceY(-7.8F, 5.2F, 5.5F, -2.6F, -2.25F, led);
    }

    // ------------------------------------------------------------------ drawing

    /** Draws in the device's own space: mirrored across the head when the housing goes on the left. */
    private static final class Draw {
        final BufferBuilder vc;
        final float mirror;
        final int light;

        Draw(BufferBuilder vc, float mirror, int light) {
            this.vc = vc;
            this.mirror = mirror;
            this.light = light;
        }

        void box(float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
            float a = x0 * mirror, b = x1 * mirror;
            EternityRenderTypes.box(vc, Math.min(a, b), y0, z0, Math.max(a, b), y1, z1, colour, light);
        }

        /** Light on the plane x = {@code x}, both ways round. */
        void faceX(float x, float y0, float y1, float z0, float z1, float bright) {
            x *= mirror;
            glow(x, y0, z0, x, y1, z0, x, y1, z1, x, y0, z1, bright);
        }

        void faceZ(float z, float x0, float x1, float y0, float y1, float bright) {
            x0 *= mirror;
            x1 *= mirror;
            glow(x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z, bright);
        }

        void faceY(float y, float x0, float x1, float z0, float z1, float bright) {
            x0 *= mirror;
            x1 *= mirror;
            glow(x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0, bright);
        }

        /** A diamond of light facing forward, on the plane z = {@code z}. */
        void diamond(float z, float cx, float cy, float r, float bright) {
            glow(cx, cy - r, z, cx - r, cy, z, cx, cy + r, z, cx + r, cy, z, bright);
        }

        private void glow(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                          float bright) {
            int c = lit(bright);
            if ((c & 0xFFFFFF) == 0) {
                return;
            }
            int full = EternityRenderTypes.FULL_BRIGHT;
            EternityRenderTypes.quad(vc, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, 0F, 0F, -1F, c, full);
            EternityRenderTypes.quad(vc, dx, dy, dz, cx, cy, cz, bx, by, bz, ax, ay, az, 0F, 0F, 1F, c, full);
        }

        /** The window: blue glass, darker at the top, on the plane x = {@code x}. */
        void glass(float x, float y0, float y1, float z0, float z1) {
            x *= mirror;
            int top = 0x70204A80, bottom = 0x4A5EA8E0;
            float nx = Math.signum(x);
            EternityRenderTypes.vertex(vc, x, y0, z0, 0.5F, 0.5F, top, light, nx, 0F, 0F);
            EternityRenderTypes.vertex(vc, x, y1, z0, 0.5F, 0.5F, bottom, light, nx, 0F, 0F);
            EternityRenderTypes.vertex(vc, x, y1, z1, 0.5F, 0.5F, bottom, light, nx, 0F, 0F);
            EternityRenderTypes.vertex(vc, x, y0, z1, 0.5F, 0.5F, top, light, nx, 0F, 0F);
        }
    }

    /** Light, as drawn additively: dark to the device's blue, then on to white past full. */
    private static int lit(float bright) {
        bright = MathHelper.clamp(bright, 0F, 1.6F);
        int r = GLOW >> 16 & 255, g = GLOW >> 8 & 255, b = GLOW & 255;
        if (bright <= 1F) {
            return 0xFF000000 | (int) (r * bright) << 16 | (int) (g * bright) << 8 | (int) (b * bright);
        }
        float w = (bright - 1F) / 0.6F;
        return 0xFF000000 | (int) lerp(w, r, 255) << 16 | (int) lerp(w, g, 255) << 8 | (int) lerp(w, b, 255);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}
