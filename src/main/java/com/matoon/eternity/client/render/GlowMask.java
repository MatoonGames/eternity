package com.matoon.eternity.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which of a parts-built model's boxes ({@link SynthezoidParts}) have any light in a glow texture. A glow pass adds its
 * texture's colour over what is drawn ({@link EternityRenderTypes#glow}), so a box whose patch of it is black adds
 * nothing: it is skipped, not drawn as darkness. Most of a body's boxes have no light in them at all.
 * <p>
 * Worked out once per texture from the texture as the resources give it; the renderers holding a mask are rebuilt on a
 * resource reload, and the mask with them.
 */
@SideOnly(Side.CLIENT)
public final class GlowMask {

    private final List<ModelRenderer> parts;
    private final List<SynthezoidParts.Box> boxes;
    private final Map<ResourceLocation, boolean[]> lit = new HashMap<>();

    public GlowMask(List<ModelRenderer> parts, List<SynthezoidParts.Box> boxes) {
        this.parts = parts;
        this.boxes = boxes;
    }

    /** Each box's part in a model built from {@code spec} ({@link ModelSynthezoid#build}), in the spec's order. */
    public static List<ModelRenderer> parts(Map<String, ModelRenderer> named, SynthezoidParts spec) {
        List<ModelRenderer> parts = new ArrayList<>();
        for (SynthezoidParts.Box box : spec.boxes) {
            parts.add(named.get(box.id));
        }
        return parts;
    }

    /** Skips the boxes dark in {@code texture} until {@link #restore}. */
    public void hideDark(ResourceLocation texture) {
        boolean[] mask = lit.computeIfAbsent(texture, this::scan);
        for (int i = 0; i < parts.size(); i++) {
            parts.get(i).isHidden = !mask[i];
        }
    }

    public void restore() {
        for (ModelRenderer part : parts) {
            part.isHidden = false;
        }
    }

    private boolean[] scan(ResourceLocation texture) {
        boolean[] mask = new boolean[boxes.size()];
        try (IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(texture)) {
            BufferedImage image = TextureUtil.readBufferedImage(resource.getInputStream());
            float scale = image.getWidth() / (float) SynthezoidParts.SHEET;
            for (int i = 0; i < boxes.size(); i++) {
                SynthezoidParts.Box box = boxes.get(i);
                // A box's faces lie in its unfolded net, (2d + 2w) by (d + h) from its corner; a texel round it too,
                // for what a face's very edge might sample.
                mask[i] = anyLight(image, (int) Math.floor(box.u * scale) - 1, (int) Math.floor(box.v * scale) - 1,
                        (int) Math.ceil((box.u + 2 * (box.d + box.w)) * scale) + 1, (int) Math.ceil((box.v + box.d + box.h) * scale) + 1);
            }
        } catch (Exception e) {
            // Unreadable: every box drawn, as before.
            java.util.Arrays.fill(mask, true);
        }
        return mask;
    }

    private static boolean anyLight(BufferedImage image, int x0, int y0, int x1, int y1) {
        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(image.getWidth(), x1);
        y1 = Math.min(image.getHeight(), y1);
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                if ((image.getRGB(x, y) & 0x00FFFFFF) != 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
