package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * One of the parts the synthezoid machines are built from (the Cradle, the Chamber, the Terminal, the Link Glasses and
 * the Neural Transfer Device): Vibranium Plating, a Neural Lattice, a Holographic Lens, Synthetic Tissue. They do
 * nothing on their own; their tooltip says what they go into.
 */
public class ItemSynthPart extends Item {

    private final EnumRarity rarity;
    private final String[] lines;

    public ItemSynthPart(String name, EnumRarity rarity, String... lines) {
        this.rarity = rarity;
        this.lines = lines;
        setRegistryName(Eternity.MODID, name);
        setTranslationKey(Eternity.MODID + "." + name);
        setCreativeTab(EternityTab.INSTANCE);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return rarity;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        for (String line : lines) {
            tooltip.add(TextFormatting.GRAY + line);
        }
    }
}
