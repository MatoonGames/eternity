package com.matoon.eternity.client.gui;

import com.matoon.eternity.item.ItemNeuralTransfer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Locale;

import static com.matoon.eternity.client.gui.SynthUi.*;
import static com.matoon.eternity.item.ItemNeuralTransfer.BOOT;
import static com.matoon.eternity.item.ItemNeuralTransfer.EJECT;
import static com.matoon.eternity.item.ItemNeuralTransfer.LOWERED;
import static com.matoon.eternity.item.ItemNeuralTransfer.RAISED;
import static com.matoon.eternity.item.ItemNeuralTransfer.READY;
import static com.matoon.eternity.item.ItemNeuralTransfer.SEATED;
import static com.matoon.eternity.item.ItemNeuralTransfer.SLIDE;

/**
 * The neural transfer device seen from inside it.
 * <ul>
 * <li>The reach, first person: your hand comes up into view holding the chip and goes on up out of sight toward the
 * side of your head; a click, and it comes back down empty ({@link #raise}).</li>
 * <li>Seated, the edges of the view flash. Waking, a scan line runs down the view and brackets close in on its
 * corners.</li>
 * <li>Copying, a readout at the top: the brackets, NEURAL TRANSFER, how far, twenty segments filling, and under them a
 * trace of your mind, its waves growing as more of it goes over.</li>
 * <li>Done, it reads MIND COPIED a moment, full, and fades.</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class NeuralHud {

    public static final NeuralHud INSTANCE = new NeuralHud();

    private static final int GLOW = 0xFF5EC8FF;
    /** How long MIND COPIED stays up, in ticks. */
    private static final int DONE = 50;

    private NeuralHud() {
    }

    // ------------------------------------------------------------------ the reach (1.20's NeuralRender timing)

    /** How far up the hand is, 0 to 1, {@code a} ticks into the reach. */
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
    public static float reach(EntityLivingBase entity, ItemStack device, float partialTicks) {
        return (float) (entity.world.getTotalWorldTime() + partialTicks - ItemNeuralTransfer.inserted(device));
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    @SubscribeEvent
    public void onRenderHand(RenderSpecificHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || event.getHand() != EnumHand.MAIN_HAND) {
            return;
        }
        ItemStack device = ItemNeuralTransfer.worn(player);
        if (!ItemNeuralTransfer.loaded(device)) {
            return;
        }
        float a = reach(player, device, event.getPartialTicks()), k = raise(a);
        if (k <= 0F) {
            return;
        }
        event.setCanceled(true);
        boolean right = player.getPrimaryHand() == EnumHandSide.RIGHT;
        float f = right ? 1F : -1F;
        GlStateManager.pushMatrix();
        // Tipped up and lifted, out past the top of the view toward the side of the head; pushing, a little further.
        float push = push(a);
        GlStateManager.rotate(32F * k, 1F, 0F, 0F);
        GlStateManager.translate(f * 0.12F * k, 0.72F * k + 0.06F * push, 0.08F * k);

        // The arm, as vanilla draws an empty hand.
        GlStateManager.pushMatrix();
        GlStateManager.translate(f * 0.64000005F, -0.6F, -0.71999997F);
        GlStateManager.rotate(f * 45F, 0F, 1F, 0F);
        GlStateManager.translate(f * -1F, 3.6F, 3.5F);
        GlStateManager.rotate(f * 120F, 0F, 0F, 1F);
        GlStateManager.rotate(200F, 1F, 0F, 0F);
        GlStateManager.rotate(f * -135F, 0F, 1F, 0F);
        GlStateManager.translate(f * 5.6F, 0F, 0F);
        Render<?> render = mc.getRenderManager().getEntityRenderObject(player);
        if (render instanceof RenderPlayer) {
            mc.getTextureManager().bindTexture(player.getLocationSkin());
            GlStateManager.disableCull();
            if (right) {
                ((RenderPlayer) render).renderRightArm(player);
            } else {
                ((RenderPlayer) render).renderLeftArm(player);
            }
            GlStateManager.enableCull();
        }
        GlStateManager.popMatrix();

        // The chip, where a held item sits, until it leaves the hand for the slot.
        if (a < SLIDE) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(f * 0.56F, -0.52F, -0.72F);
            mc.getItemRenderer().renderItemSide(player, ItemNeuralTransfer.chip(device),
                    right ? ItemCameraTransforms.TransformType.FIRST_PERSON_RIGHT_HAND : ItemCameraTransforms.TransformType.FIRST_PERSON_LEFT_HAND, !right);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }

    // ------------------------------------------------------------------ the view

    @SubscribeEvent
    public void onGui(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.gameSettings.hideGUI) {
            return;
        }
        ItemStack device = ItemNeuralTransfer.worn(player);
        if (device.isEmpty()) {
            return;
        }
        float pt = event.getPartialTicks();
        double now = player.world.getTotalWorldTime() + pt;
        ScaledResolution res = event.getResolution();
        int w = res.getScaledWidth(), h = res.getScaledHeight();
        float time = mc.ingameGUI.getUpdateCounter() + pt;
        begin();
        if (!ItemNeuralTransfer.loaded(device)) {
            float done = (float) (now - ItemNeuralTransfer.ejected(device));
            if (done >= 0F && done < DONE) {
                readout(w, 1F, true, Math.min(1F, (DONE - done) / 10F), time);
            }
            if (done >= 0F && done < EJECT) {
                frame(w, h, 0.5F * (1F - done / EJECT));
            }
        } else {
            float reach = reach(player, device, pt), since = (float) (now - ItemNeuralTransfer.since(device));
            if (reach >= SEATED && reach < SEATED + 8) {
                frame(w, h, 0.45F * (1F - (reach - SEATED) / 8F));
            }
            if (since >= BOOT && since < READY + 10) {
                wake(w, h, (since - BOOT) / (READY - BOOT));
            }
            if (since >= READY) {
                float in = MathHelper.clamp((since - READY) / 8F, 0F, 1F);
                readout(w, ItemNeuralTransfer.progress(device, now), false, in, time);
            }
        }
        end();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /** The edges of the view, lit: a few pixels of light fading inward. */
    private static void frame(int w, int h, float a) {
        for (int i = 0; i < 6; i++) {
            int c = alpha(lighten(GLOW, 0.4F), a * (1F - i / 6F));
            fill(i, i, w - i, i + 1, c);
            fill(i, h - i - 1, w - i, h - i, c);
            fill(i, i + 1, i + 1, h - i - 1, c);
            fill(w - i - 1, i + 1, w - i, h - i - 1, c);
        }
    }

    /** Waking: a scan line down the view, and brackets closing on its corners. {@code t} runs 0 to 1 and past. */
    private static void wake(int w, int h, float t) {
        if (t < 1F) {
            int y = (int) (t * h);
            for (int i = 0; i < 10; i++) {
                fill(0, y - i, w, y - i + 1, alpha(GLOW, 0.35F * (1F - i / 10F)));
            }
            fill(0, y, w, y + 1, alpha(WHITE, 0.6F));
        }
        float close = MathHelper.clamp(t, 0F, 1F), fade = 1F - MathHelper.clamp((t - 1F) / 0.8F, 0F, 1F);
        int inset = (int) lerp(close, 2F, 14F), arm = (int) lerp(close, 40F, 16F);
        brackets(inset, inset, w - inset * 2, h - inset * 2, arm, alpha(GLOW, 0.75F * fade));
    }

    /**
     * The readout at the top of the view: how far the copy is and a trace of the mind going over; {@code done}, MIND
     * COPIED. {@code in} fades it in (and out).
     */
    private static void readout(int w, float progress, boolean done, float in, float time) {
        int pw = 150, ph = 34, x = (w - pw) / 2, y = 6 - (int) ((1F - in) * 8F);
        int accent = done ? lighten(GLOW, 0.35F) : GLOW;
        cut(x, y, pw, ph, 5, 0, alpha(INK, 0.78F * in), alpha(INK, 0.55F * in));
        edge(x, y, pw, ph, 5, 0, alpha(accent, 0.45F * in));
        brackets(x - 3, y - 3, pw + 6, ph + 6, 5, alpha(accent, 0.8F * in));

        diamond(x + 9, y + 8, 2, alpha(accent, (0.6F + 0.4F * MathHelper.sin(time * 0.3F)) * in));
        small(done ? "MIND COPIED" : "NEURAL TRANSFER", x + 15, y + 5, alpha(done ? WHITE : accent, in));
        String pct = (int) (progress * 100F) + "%";
        small(pct.toUpperCase(Locale.ROOT), x + pw - 7 - smallWidth(pct), y + 5, alpha(WHITE, in));
        gauge(x + 7, y + 13, pw - 14, 3, progress, 20, alpha(accent, in), alpha(accent, 0.14F * in));

        // The mind going over: a trace of waves, louder the further along, quiet once it is all across.
        int baseY = y + 25;
        float amp = done ? 0.6F : 1.2F + 3.4F * progress;
        for (int i = 0; i < pw - 14; i++) {
            float u = i / (float) (pw - 14);
            float v = MathHelper.sin(u * 23F + time * 0.45F) * 0.6F + MathHelper.sin(u * 61F - time * 0.9F) * 0.3F + MathHelper.sin(u * 7F + time * 0.2F) * 0.4F;
            float edgeFade = Math.min(1F, Math.min(u, 1F - u) * 8F);
            int py = baseY + Math.round(v * amp * edgeFade);
            boolean over = u <= progress;
            fill(x + 7 + i, py, x + 8 + i, py + 1, alpha(over ? accent : 0xFF7A8794, (over ? 0.9F : 0.35F) * in));
        }
    }
}
