package com.matoon.eternity.soul.client;

import com.matoon.eternity.client.render.ModelSynthezoid;
import com.matoon.eternity.client.render.ProjectionSkins;
import com.matoon.eternity.client.render.RenderSynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A player living in a synthezoid, drawn as it ({@link ClientSouls#disguise}): the player's own render is cancelled
 * and the synthezoid's drawn in its place, posed as them. In first person their empty hand is the body's arm; while
 * the body wears its human projection, the projected face's arm ({@link #projectedArm}), unless that face is their own,
 * which vanilla draws.
 * <p>
 * The synthezoid-only part of 1.20's SoulRender: the regrowth and the Palladium power layers have no place here (1.12's
 * stones are worn in the brow, which the synthezoid's own renderer draws).
 */
@SideOnly(Side.CLIENT)
public final class SoulRender {

    public static final SoulRender INSTANCE = new SoulRender();

    private SoulRender() {
    }

    /** Leaving a world: no one is known to live in anything. */
    @SubscribeEvent
    public void onDisconnect(net.minecraftforge.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(ClientSouls::clear);
    }

    // ------------------------------------------------------------------ seen from outside

    /** The player, drawn as their body. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        EntityPlayer player = event.getEntityPlayer();
        EntityLivingBase disguise = ClientSouls.disguise(player);
        if (disguise == null) {
            return;
        }
        event.setCanceled(true);
        float pt = event.getPartialRenderTick();
        ClientSouls.pose(disguise, player);
        Render<EntityLivingBase> renderer = Minecraft.getMinecraft().getRenderManager().getEntityRenderObject(disguise);
        if (renderer != null) {
            float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * pt;
            renderer.doRender(disguise, event.getX(), event.getY(), event.getZ(), yaw, pt);
        }
        // A cancelled Pre gets no Post, but other mods (Galacticraft) push a matrix in Pre and pop it in Post: without
        // this, the stack grows a step every frame until GL overflows and everything drawn after goes wrong.
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new RenderPlayerEvent.Post(player, event.getRenderer(), pt,
                event.getX(), event.getY(), event.getZ()));
    }

    // ------------------------------------------------------------------ in first person

    /**
     * An empty main hand: the body's arm; or, while it projects a face, that face's arm (their own face's is vanilla's).
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onRenderHand(RenderSpecificHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        AbstractClientPlayer player = mc.player;
        if (player == null || event.getHand() != EnumHand.MAIN_HAND || !event.getItemStack().isEmpty() || player.isInvisible()) {
            return;
        }
        EntityLivingBase disguise = ClientSouls.disguise(player);
        if (!(disguise instanceof EntitySynthezoid)) {
            return;
        }
        EntitySynthezoid synth = (EntitySynthezoid) disguise;
        EnumHandSide side = player.getPrimaryHand();
        if (synth.isProjecting()) {
            ProjectionSkins.Skin skin = RenderSynthezoid.skinOf(synth, player);
            boolean ownSlim = "slim".equals(player.getSkinType());
            if (skin.texture().equals(player.getLocationSkin()) && skin.slim() == ownSlim) {
                return;
            }
            event.setCanceled(true);
            GlStateManager.pushMatrix();
            armTransform(event.getEquipProgress(), event.getSwingProgress(), side);
            projectedArm(player, skin, side);
            GlStateManager.popMatrix();
            return;
        }
        event.setCanceled(true);
        GlStateManager.pushMatrix();
        armTransform(event.getEquipProgress(), event.getSwingProgress(), side);
        disguiseArm(player, synth, side);
        GlStateManager.popMatrix();
    }

    /** Vanilla's first-person arm placement (ItemRenderer.renderArmFirstPerson), up to drawing the arm. */
    private static void armTransform(float equip, float swing, EnumHandSide side) {
        boolean right = side != EnumHandSide.LEFT;
        float f = right ? 1.0F : -1.0F;
        float f1 = MathHelper.sqrt(swing);
        float f2 = -0.3F * MathHelper.sin(f1 * (float) Math.PI);
        float f3 = 0.4F * MathHelper.sin(f1 * ((float) Math.PI * 2F));
        float f4 = -0.4F * MathHelper.sin(swing * (float) Math.PI);
        GlStateManager.translate(f * (f2 + 0.64000005F), f3 + -0.6F + equip * -0.6F, f4 + -0.71999997F);
        GlStateManager.rotate(f * 45.0F, 0.0F, 1.0F, 0.0F);
        float f5 = MathHelper.sin(swing * swing * (float) Math.PI);
        float f6 = MathHelper.sin(f1 * (float) Math.PI);
        GlStateManager.rotate(f * f6 * 70.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(f * f5 * -20.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.translate(f * -1.0F, 3.6F, 3.5F);
        GlStateManager.rotate(f * 120.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(200.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(f * -135.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(f * 5.6F, 0.0F, 0.0F);
    }

    /**
     * The arm of whoever a synthezoid body projects as: vanilla's first-person arm (arm and sleeve, straight out) on the
     * player model of that skin's build, in that skin.
     */
    private static void projectedArm(AbstractClientPlayer player, ProjectionSkins.Skin skin, EnumHandSide side) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderPlayer renderer = mc.getRenderManager().getSkinMap().get(skin.slim() ? "slim" : "default");
        if (renderer == null) {
            return;
        }
        ModelPlayer model = renderer.getMainModel();
        boolean right = side == EnumHandSide.RIGHT;
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F);
        GlStateManager.enableBlend();
        mc.getTextureManager().bindTexture(skin.texture());
        model.swingProgress = 0.0F;
        model.isSneak = false;
        model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, player);
        ModelRenderer limb = right ? model.bipedRightArm : model.bipedLeftArm;
        ModelRenderer sleeve = right ? model.bipedRightArmwear : model.bipedLeftArmwear;
        boolean limbShown = limb.showModel, sleeveShown = sleeve.showModel;
        limb.showModel = true;
        sleeve.showModel = player.isWearing(right ? EnumPlayerModelParts.RIGHT_SLEEVE : EnumPlayerModelParts.LEFT_SLEEVE);
        limb.rotateAngleX = 0.0F;
        limb.render(0.0625F);
        sleeve.rotateAngleX = 0.0F;
        sleeve.render(0.0625F);
        limb.showModel = limbShown;
        sleeve.showModel = sleeveShown;
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
    }

    /** The body's arm, hanging straight, in its skin. */
    private static void disguiseArm(AbstractClientPlayer player, EntitySynthezoid disguise, EnumHandSide side) {
        Minecraft mc = Minecraft.getMinecraft();
        Render<EntityLivingBase> render = mc.getRenderManager().getEntityRenderObject(disguise);
        if (!(render instanceof RenderLivingBase) || !(((RenderLivingBase<?>) render).getMainModel() instanceof ModelSynthezoid)) {
            return;
        }
        ModelSynthezoid model = (ModelSynthezoid) ((RenderLivingBase<?>) render).getMainModel();
        ClientSouls.pose(disguise, player);
        model.swingProgress = 0.0F;
        model.isSneak = false;
        model.isChild = false;
        // Hanging straight: not the flight pose, the arm turned up through the hand.
        model.firstPerson = true;
        try {
            model.setRotationAngles(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F, disguise);
        } finally {
            model.firstPerson = false;
        }
        ModelRenderer part = side == EnumHandSide.RIGHT ? model.rightArm : model.leftArm;
        part.rotateAngleX = 0.0F;
        part.rotateAngleY = 0.0F;
        part.rotateAngleZ = 0.0F;
        GlStateManager.disableCull();
        GlStateManager.color(1F, 1F, 1F);
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();
        mc.getTextureManager().bindTexture(RenderSynthezoid.skin(disguise));
        part.render(0.0625F);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
    }
}
