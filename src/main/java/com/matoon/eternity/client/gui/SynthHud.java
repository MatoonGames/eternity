package com.matoon.eternity.client.gui;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.soul.Bodies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Locale;
import java.util.Random;

import static com.matoon.eternity.client.gui.SynthUi.*;

/**
 * Living in a synthezoid, the hearts and the armour above the hotbar give way to its own two bars, under a gem in the
 * stone's light (or the body's own, with none):
 * <ul>
 * <li><b>Integrity</b>: its health, in twenty plates. Running to its new value rather than jumping; a blow leaves a
 * white ghost of what was lost that holds a moment, then drains; mending sends a bright wave along it. Cold white
 * whole, amber below half, red below a quarter, and then it flickers, the frame shakes and the label blinks.
 * Absorption lies over its end in gold.</li>
 * <li><b>Power</b>: its energy ({@code SynthEnergy}), in the stone's light. Light runs along it as it fills; firing, it
 * flashes and drops; full (always, on a stone), it breathes; low, its label blinks red, and failing it reads FAIL.</li>
 * </ul>
 * A sheen sweeps over both every few seconds. It doesn't eat, so the hunger bar goes too. And {@link #onVignette}: what
 * they feel of their own density, seen from inside.
 */
@SideOnly(Side.CLIENT)
public final class SynthHud {

    public static final SynthHud INSTANCE = new SynthHud();

    private static final int SEGMENTS = 20;

    private final Random random = new Random();
    private long lastFrame, lastShift;
    private float shownHealth = -1F, ghost, ghostHold, shownPower = -1F, healWave = -1F, hitFlash;
    /** How far out of phase, and how dense, they look from inside, easing as they change (0 to 1). */
    private float phase, dense;
    private int seenId = Integer.MIN_VALUE;

    private SynthHud() {
    }

    // ------------------------------------------------------------------ out of phase, or dense

    /**
     * What they feel of their own density, seen from inside (in third person they see the body): out of phase, cold light
     * at the edges of their sight and lines of it drifting up; dense, their sight closing in dark and heavy as steel.
     * Each change sweeps a line of light across the screen as it runs over the body: down for the metal, up for the phase.
     * Drawn under the rest of the HUD (before the helmet overlay; the vignette only draws with fancy graphics).
     */
    @SubscribeEvent
    public void onVignette(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HELMET) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = Minecraft.getSystemTime();
        float step = lastShift == 0L ? 0F : Math.min(0.1F, (now - lastShift) / 1000F) * 2.5F;
        lastShift = now;
        boolean in = mc.player != null && Bodies.inSynth(mc.player);
        phase = approach(phase, in && SynthSelf.phased() ? 1F : 0F, step);
        dense = approach(dense, in && SynthSelf.dense() ? 1F : 0F, step);
        if (!in || mc.getRenderViewEntity() != mc.player || mc.gameSettings.thirdPersonView != 0 || phase <= 0.001F && dense <= 0.001F) {
            return;
        }
        EntitySynthezoid body = SynthSelf.body();
        ScaledResolution res = event.getResolution();
        int w = res.getScaledWidth(), h = res.getScaledHeight();
        float time = (mc.player.ticksExisted + event.getPartialTicks()) / 20F;
        int light = body == null ? 0xFFFFCC4C : palette(body.palette());
        begin();
        if (phase > 0.001F) {
            float p = phase;
            edges(w, h, Math.max(w, h) / 5, 0xFF9FD8FF, 0.28F * p);
            for (int i = 0; i < 6; i++) {
                float y = h - ((time * 18F + i * h / 6F) % h);
                fill(0, (int) y, w, (int) y + 1, alpha(0xFFCFF4FF, 0.06F * p));
            }
            if (p < 0.999F) {
                int y = Math.round(h * (1F - p));
                gradient(0, y, w, y + 6, alpha(0xFFCFF4FF, 0.5F * MathHelper.sin(p * (float) Math.PI)), 0x00CFF4FF);
            }
        }
        if (dense > 0.001F) {
            float d = dense;
            edges(w, h, Math.max(w, h) / 4, 0xFF0E1014, 0.55F * d);
            edges(w, h, Math.max(w, h) / 14, 0xFF2C3038, 0.35F * d);
            if (d < 0.999F) {
                // The metal running down over them, its edge alight.
                int y = Math.round(h * d);
                gradient(0, y - 8, w, y, 0x00000000, alpha(light, 0.55F * MathHelper.sin(d * (float) Math.PI)));
                fill(0, y, w, y + 1, alpha(0xFFFFFFFF, 0.6F * MathHelper.sin(d * (float) Math.PI)));
            }
        }
        end();
    }

    private static float approach(float from, float to, float step) {
        return from < to ? Math.min(to, from + step) : Math.max(to, from - step);
    }

    /** A colour thickening toward every edge of the screen, {@code depth} in. */
    private static void edges(int w, int h, int depth, int rgb, float alpha) {
        int solid = alpha(rgb, alpha), clear = rgb & 0xFFFFFF;
        gradient(0, 0, w, depth, solid, clear);
        gradient(0, h - depth, w, h, clear, solid);
        // Sideways: in strips, since a gradient only runs down.
        int steps = 12;
        for (int i = 0; i < steps; i++) {
            int x0 = depth * i / steps, x1 = depth * (i + 1) / steps;
            int c = alpha(rgb, alpha * (1F - (i + 0.5F) / steps));
            fill(x0, 0, x1, h, c);
            fill(w - x1, 0, w - x0, h, c);
        }
    }

    // ------------------------------------------------------------------ the bars

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onOverlay(RenderGameOverlayEvent.Pre event) {
        RenderGameOverlayEvent.ElementType type = event.getType();
        boolean health = type == RenderGameOverlayEvent.ElementType.HEALTH;
        if (!health && type != RenderGameOverlayEvent.ElementType.ARMOR && type != RenderGameOverlayEvent.ElementType.FOOD) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || !Bodies.inSynth(player) || mc.getRenderViewEntity() != player || mc.gameSettings.hideGUI) {
            return;
        }
        event.setCanceled(true);
        if (!health || mc.playerController == null || !mc.playerController.shouldDrawHUD()) {
            return;
        }
        EntitySynthezoid body = SynthSelf.body();
        ScaledResolution res = event.getResolution();
        int left = res.getScaledWidth() / 2 - 91;
        int bottom = res.getScaledHeight() - GuiIngameForge.left_height + 9;
        GuiIngameForge.left_height += 20;
        begin();
        draw(mc, player, body, left, bottom, event.getPartialTicks());
        end();
        mc.getTextureManager().bindTexture(net.minecraft.client.gui.Gui.ICONS);
    }

    private void draw(Minecraft mc, EntityPlayer player, EntitySynthezoid body, int left, int bottom, float pt) {
        long nowNs = System.nanoTime();
        float dt = lastFrame == 0L ? 0F : Math.min(0.1F, (nowNs - lastFrame) / 1e9F);
        lastFrame = nowNs;
        float time = mc.ingameGUI.getUpdateCounter() + pt;

        float max = Math.max(1F, player.getMaxHealth()), hp = MathHelper.clamp(player.getHealth() / max, 0F, 1F);
        float absorb = MathHelper.clamp(player.getAbsorptionAmount() / max, 0F, 1F);
        float power = SynthSelf.share();
        if (player.getEntityId() != seenId || shownHealth < 0F) {
            seenId = player.getEntityId();
            shownHealth = ghost = hp;
            shownPower = power;
            ghostHold = 0F;
        }
        // A blow: the ghost stays where it was a moment, then drains after; the frame flashes.
        if (hp < shownHealth - 0.002F) {
            if (ghostHold <= 0F) {
                ghost = Math.max(ghost, shownHealth);
            }
            ghostHold = 0.45F;
            hitFlash = 1F;
        } else if (hp > shownHealth + 0.01F && healWave < 0F) {
            healWave = 0F;
        }
        float ease = 1F - (float) Math.exp(-dt * 10D);
        shownHealth += (hp - shownHealth) * ease;
        shownPower += (power - shownPower) * (1F - (float) Math.exp(-dt * 7D));
        if (ghostHold > 0F) {
            ghostHold -= dt;
        } else {
            ghost = Math.max(shownHealth, ghost - dt * 0.6F);
        }
        hitFlash = Math.max(0F, hitFlash - dt * 3F);
        if (healWave >= 0F) {
            healWave += dt * 1.6F;
            if (healWave > 1.3F) {
                healWave = -1F;
            }
        }

        int stone = body == null ? palette(0) : palette(body.palette());
        int deep = darken(stone, 0.45F), core = lighten(stone, 0.75F);
        boolean critical = shownHealth < 0.25F;
        // Low, the whole of it shakes now and then.
        int jx = 0, jy = 0;
        if (critical && (int) (time * 0.5F) % 7 == 0) {
            random.setSeed((long) (time * 3F));
            jx = random.nextInt(3) - 1;
            jy = random.nextInt(2);
        }
        int x = left + jx, top = bottom - 20 + jy;
        int frame = mix(alpha(stone, 0.55F), 0xFFFF4040, hitFlash);

        // The gem, in the stone's light, breathing.
        float breathe = 0.5F + 0.5F * MathHelper.sin(time * 0.1F);
        int gx = x + 8, gy = top + 10;
        diamond(gx, gy, 8, 0xC0080B0F);
        diamond(gx, gy, 7, alpha(deep, 0.9F));
        diamond(gx, gy, 5, mix(stone, core, 0.2F * breathe));
        diamond(gx, gy, 2, alpha(core, 0.75F + 0.25F * breathe));
        fill(gx - 2, gy - 4, gx, gy - 3, 0xA0FFFFFF);
        if (SynthSelf.projecting) {
            // Wearing their human face: a ring round the gem.
            ellipse(gx, gy, 10, 10, alpha(0xFFCFF4FF, 0.35F + 0.25F * breathe));
        }

        int bx = x + 19, bw = 72;
        // The label, and what is left of it.
        int hpColour = healthColour(shownHealth);
        boolean blink = critical && (time % 16F) < 8F;
        small(critical ? "INTEGRITY LOW" : "INTEGRITY", bx, top, blink ? 0xFFFF5050 : lighten(hpColour, 0.3F));
        String pct = percent(shownHealth);
        small(pct, bx + bw - smallWidth(pct), top, 0xFFF2FBFF);

        // Integrity: a dark tray, the ghost, the plates, absorption, the wave, the sheen.
        int iy = top + 7, ih = 5;
        cut(bx - 1, iy - 1, bw + 2, ih + 2, 2, 2, 0xD0050709, 0xD0080B0F);
        edge(bx - 1, iy - 1, bw + 2, ih + 2, 2, 2, frame);
        plates(bx + 1, iy + 1, bw - 2, ih - 2, ghost, 0xFFFFFFFF, 0.55F, -1F);
        plates(bx + 1, iy + 1, bw - 2, ih - 2, shownHealth, hpColour, critical ? 0.65F + 0.35F * flicker(time) : 1F, healWave);
        if (absorb > 0F) {
            int aw = Math.max(2, (int) ((bw - 2) * absorb));
            for (int i = 0; i < aw; i++) {
                if ((i + (int) (time * 0.5F)) % 3 != 0) {
                    fill(bx + bw - 1 - aw + i, iy + 1, bx + bw - aw + i, iy + ih - 1, 0xC0FFD84A);
                }
            }
        }

        // Power: its own row, thinner, in the stone's light, light running along it as it fills.
        int ix = bx, iw = bw;
        int rowY = iy + ih + 2;
        boolean low = !SynthSelf.limitless() && (SynthSelf.failing > 0 || shownPower < 0.2F);
        String pwr = SynthSelf.failing > 0 ? "FAIL" : "PWR";
        small(pwr, bx, rowY, low && (time % 12F) < 6F ? 0xFFFF5050 : lighten(stone, 0.35F));
        int label = smallWidth("FAIL") + 3;
        int py = rowY + 1, ph = 4;
        bx += label;
        bw -= label;
        cut(bx - 1, py - 1, bw + 2, ph + 2, 0, 2, 0xD0050709, 0xD0080B0F);
        edge(bx - 1, py - 1, bw + 2, ph + 2, 0, 2, alpha(stone, 0.4F));
        int fill = (int) ((bw - 2) * shownPower);
        long spent = mc.world == null ? 1000L : mc.world.getTotalWorldTime() - SynthSelf.spentAt;
        float flash = spent < 8L ? 1F - spent / 8F : 0F;
        boolean full = shownPower > 0.995F;
        int powerColour = mix(stone, core, flash * 0.8F + (full ? 0.18F * breathe : 0F));
        if (fill > 0) {
            gradient(bx + 1, py + 1, bx + 1 + fill, py + ph - 1, lighten(powerColour, 0.25F), mix(powerColour, deep, 0.35F));
            if (!full) {
                // Chevrons of light running toward the end as it fills.
                for (int k = 0; k < 4; k++) {
                    int at = bx + 1 + (int) (((time * 0.9F + k * 17F) % Math.max(1F, fill)));
                    fill(at, py + 1, at + 1, py + ph - 1, alpha(core, 0.6F));
                }
                fill(bx + fill, py, bx + fill + 1, py + ph, 0xFFFFFFFF);
            }
        }
        if (flash > 0F) {
            edge(bx - 1, py - 1, bw + 2, ph + 2, 0, 2, alpha(0xFFFFFFFF, flash));
        }

        // The sheen, every few seconds, over both.
        float sweep = (time % 120F) / 22F;
        if (sweep < 1F) {
            sheen(ix, iy, iw, ih, sweep);
            sheen(bx, py, bw, ph, sweep);
        }
        // A tick under the tray every quarter.
        for (int q = 1; q < 4; q++) {
            int tx = ix + q * iw / 4;
            fill(tx, iy + ih + 1, tx + 1, iy + ih + 2, alpha(stone, 0.5F));
        }
    }

    /** A soft slanted band of light, {@code sweep} of the way across a bar. */
    private static void sheen(int x, int y, int w, int h, float sweep) {
        int sx = x - 6 + (int) ((w + 12) * sweep);
        for (int k = 0; k < 4; k++) {
            float a = (1F - k / 4F) * 0.35F;
            for (int row = 1; row < h - 1; row++) {
                int col = sx - k - row;
                if (col > x && col < x + w - 1) {
                    fill(col, y + row, col + 1, y + row + 1, alpha(0xFFFFFFFF, a));
                }
            }
        }
    }

    /**
     * {@link #SEGMENTS} plates across a bar, lit as far as {@code share}, the last one partly; a wave of light passing
     * along them while {@code wave} runs from 0 to 1.
     */
    private static void plates(int x, int y, int w, int h, float share, int colour, float alpha, float wave) {
        float f = MathHelper.clamp(share, 0F, 1F) * SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            float part = MathHelper.clamp(f - i, 0F, 1F);
            if (part <= 0F) {
                break;
            }
            int sx = x + i * w / SEGMENTS, ex = x + (i + 1) * w / SEGMENTS - 1;
            int end = sx + Math.max(1, (int) ((ex - sx) * part));
            int c = colour;
            if (wave >= 0F) {
                float d = Math.abs(i / (float) SEGMENTS - wave);
                c = mix(c, 0xFFE8FFF0, Math.max(0F, 1F - d * 6F) * 0.8F);
            }
            gradient(sx, y, end, y + h, alpha(lighten(c, 0.25F), alpha), alpha(darken(c, 0.25F), alpha));
            fill(sx, y, end, y + 1, alpha(0xFFFFFFFF, 0.22F * alpha));
        }
    }

    private static int healthColour(float share) {
        if (share > 0.5F) {
            return mix(0xFFFFC060, 0xFFDDF4FF, (share - 0.5F) * 2F);
        }
        if (share > 0.25F) {
            return mix(0xFFFF4040, 0xFFFFC060, (share - 0.25F) * 4F);
        }
        return 0xFFFF3A3A;
    }

    private static float flicker(float time) {
        return MathHelper.sin(time * 1.7F) * MathHelper.sin(time * 0.53F) > 0.3F ? 0F : 1F;
    }

    static String percent(float share) {
        return String.format(Locale.ROOT, "%d%%", Math.round(share * 100F));
    }
}
