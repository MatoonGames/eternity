package com.matoon.eternity.client.gui;

import com.matoon.eternity.Eternity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The guide's 3D pictures: a being stood turning on its pedestal, or an item spinning in the air,
 * drawn live into the guide, and photographed onto a clear background for the HTML file. A
 * model is named like {@code eternity:norse setLook=9}: the entity, then setters to call on it.
 */
@SideOnly(Side.CLIENT)
final class GuideModels {

    private static final Map<String, Entity> entities = new HashMap<>();
    private static final Set<String> broken = new HashSet<>();

    private GuideModels() {
    }

    /** The entity a model names, made once; null if it can't be made or drawn. */
    static Entity entity(String spec) {
        if (spec == null || spec.isEmpty() || broken.contains(spec)) {
            return null;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return null;
        }
        Entity e = entities.get(spec);
        if (e != null && e.world == mc.world) {
            return e;
        }
        try {
            String[] parts = spec.trim().split("\\s+");
            e = EntityList.createEntityByIDFromName(new ResourceLocation(parts[0]), mc.world);
            if (e == null) {
                broken.add(spec);
                return null;
            }
            for (int i = 1; i < parts.length; i++) {
                int eq = parts[i].indexOf('=');
                if (eq > 0) {
                    call(e, parts[i].substring(0, eq), parts[i].substring(eq + 1));
                }
            }
            e.setPosition(mc.player.posX, mc.player.posY, mc.player.posZ);
            e.rotationYaw = e.prevRotationYaw = 0F;
            e.rotationPitch = e.prevRotationPitch = 0F;
            if (e instanceof EntityLivingBase) {
                EntityLivingBase l = (EntityLivingBase) e;
                l.renderYawOffset = l.prevRenderYawOffset = 0F;
                l.rotationYawHead = l.prevRotationYawHead = 0F;
            }
            entities.put(spec, e);
            return e;
        } catch (Throwable t) {
            Eternity.LOG.warn("Guide: could not make the model {}", spec, t);
            broken.add(spec);
            return null;
        }
    }

    private static void call(Object target, String name, String value) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != 1) {
                continue;
            }
            Class<?> type = m.getParameterTypes()[0];
            Object arg;
            if (type == int.class) {
                arg = Integer.parseInt(value);
            } else if (type == float.class) {
                arg = Float.parseFloat(value);
            } else if (type == double.class) {
                arg = Double.parseDouble(value);
            } else if (type == boolean.class) {
                arg = Boolean.parseBoolean(value);
            } else if (type == byte.class) {
                arg = Byte.parseByte(value);
            } else if (type.isEnum()) {
                arg = null;
                for (Object c : type.getEnumConstants()) {
                    if (((Enum<?>) c).name().equalsIgnoreCase(value)) {
                        arg = c;
                    }
                }
                if (arg == null) {
                    continue;
                }
            } else if (type == String.class) {
                arg = value;
            } else {
                continue;
            }
            m.invoke(target, arg);
            return;
        }
    }

    /** Lets the models move: their own clocks, for renderers that animate on them. */
    static void tick() {
        for (Entity e : entities.values()) {
            e.ticksExisted++;
        }
    }

    /**
     * Draws a being standing with its feet at the bottom of the box, as large as fits, turned
     * to the yaw. Depth must be clear where it draws. Returns whether anything was drawn.
     */
    static boolean drawEntity(Entity e, float x0, float y0, float x1, float y1, float yaw, float partial) {
        if (e == null) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        float boxW = x1 - x0, boxH = y1 - y0;
        float h = Math.max(0.3F, e.height), w = Math.max(0.3F, e.width);
        float scale = Math.min(boxH * 0.8F / h, boxW * 0.62F / w);
        float cx = (x0 + x1) / 2F, feet = y1 - (boxH - h * scale) / 2F;
        // Some renderers leave the state as they like it (blending, colour, fog); put it all back after.
        com.matoon.eternity.client.render.GlSnapshot before = com.matoon.eternity.client.render.GlSnapshot.take();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableColorMaterial();
        GlStateManager.enableTexture2D();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, feet, 400F);
        GlStateManager.scale(-scale, scale, scale);
        GlStateManager.rotate(180F, 0F, 0F, 1F);
        GlStateManager.rotate(-8F, 1F, 0F, 0F);
        GlStateManager.rotate(yaw, 0F, 1F, 0F);
        RenderHelper.enableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        RenderManager rm = mc.getRenderManager();
        rm.setPlayerViewY(180F);
        rm.setRenderShadow(false);
        boolean ok = true;
        try {
            rm.renderEntity(e, 0D, 0D, 0D, 0F, partial, false);
        } catch (Throwable t) {
            Eternity.LOG.warn("Guide: could not draw {}", EntityList.getKey(e), t);
            ok = false;
        }
        rm.setRenderShadow(true);
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableDepth();
        before.restore();
        GlStateManager.disableFog();
        GlStateManager.color(1F, 1F, 1F, 1F);
        if (!ok) {
            entities.values().remove(e);
            broken.add(String.valueOf(EntityList.getKey(e)));
        }
        return ok;
    }

    /** Draws an item large, turning in the air, centred in the box. */
    static void drawItem(ItemStack stack, float x0, float y0, float x1, float y1, float yaw) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        float size = Math.min(x1 - x0, y1 - y0) * 0.78F;
        com.matoon.eternity.client.render.GlSnapshot before = com.matoon.eternity.client.render.GlSnapshot.take();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableBlend();
        GlStateManager.pushMatrix();
        GlStateManager.translate((x0 + x1) / 2F, (y0 + y1) / 2F, 400F);
        GlStateManager.scale(size, -size, size);
        GlStateManager.rotate(-12F, 1F, 0F, 0F);
        GlStateManager.rotate(yaw, 0F, 1F, 0F);
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.enableStandardItemLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        try {
            mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.FIXED);
        } catch (Throwable ignored) {
            // A modded item that won't draw this way; leave the space empty.
        }
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableDepth();
        before.restore();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /**
     * A picture of the model (or the item) on a clear background, as a PNG data URI for the HTML
     * file: drawn twice, over black and over white, so glows and edges keep their softness.
     */
    static String photograph(String spec, ItemStack item, int size) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity e = entity(spec);
        if (e == null && item.isEmpty()) {
            return null;
        }
        Framebuffer fb = new Framebuffer(size, size, true);
        int[][] passes = new int[2][];
        try {
            for (int pass = 0; pass < 2; pass++) {
                fb.bindFramebuffer(true);
                float bg = pass;
                GlStateManager.clearColor(bg, bg, bg, 1F);
                GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.pushMatrix();
                GlStateManager.loadIdentity();
                GlStateManager.ortho(0D, size, size, 0D, 1000D, 3000D);
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                GlStateManager.pushMatrix();
                GlStateManager.loadIdentity();
                GlStateManager.translate(0F, 0F, -2000F);
                if (e != null) {
                    drawEntity(e, 0, 0, size, size, 25F, 1F);
                } else {
                    drawItem(item, 0, 0, size, size, 30F);
                }
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.popMatrix();
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                GlStateManager.popMatrix();
                ByteBuffer buf = BufferUtils.createByteBuffer(size * size * 4);
                GL11.glReadPixels(0, 0, size, size, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                int[] px = new int[size * size];
                for (int i = 0; i < px.length; i++) {
                    px[i] = (buf.get(i * 4) & 255) << 16 | (buf.get(i * 4 + 1) & 255) << 8 | (buf.get(i * 4 + 2) & 255);
                }
                passes[pass] = px;
            }
        } finally {
            fb.deleteFramebuffer();
            mc.getFramebuffer().bindFramebuffer(true);
            GlStateManager.clearColor(0F, 0F, 0F, 0F);
        }
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        boolean any = false;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int i = (size - 1 - y) * size + x;
                int b = passes[0][i], w = passes[1][i];
                int a = 255 - Math.max(0, Math.min(255, ((w >> 16 & 255) - (b >> 16 & 255) + (w >> 8 & 255) - (b >> 8 & 255) + (w & 255) - (b & 255)) / 3));
                int argb = 0;
                if (a > 2) {
                    any = true;
                    int r = Math.min(255, (b >> 16 & 255) * 255 / a), g = Math.min(255, (b >> 8 & 255) * 255 / a), bl = Math.min(255, (b & 255) * 255 / a);
                    argb = a << 24 | r << 16 | g << 8 | bl;
                }
                img.setRGB(x, y, argb);
            }
        }
        if (!any) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception ex) {
            return null;
        }
    }
}
