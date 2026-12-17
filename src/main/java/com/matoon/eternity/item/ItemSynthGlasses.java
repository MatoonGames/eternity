package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.ability.SynthAbilities;
import lucraft.mods.lucraftcore.superpowers.abilities.Ability;
import lucraft.mods.lucraftcore.superpowers.abilities.supplier.IAbilityProvider;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Link glasses: E.D.I.T.H.-style frames with blue lenses, code running in them, worn as a helmet. While worn they give
 * the ability {@code synth_link} (through {@link SynthAbilities}' context, this item as its provider), which opens the
 * link to every synthezoid that answers to you ({@code entity.SynthLink}), the way the Mind Stone's opens a mind.
 */
public class ItemSynthGlasses extends ItemArmor implements IAbilityProvider {

    /** Barely armour: they are glasses. */
    public static final ArmorMaterial MATERIAL = EnumHelper.addArmorMaterial("ETERNITY_SYNTH_GLASSES", Eternity.MODID + ":synth_glasses",
            12, new int[]{1, 1, 1, 1}, 10, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 0F);

    private static final String TEXTURE = Eternity.MODID + ":textures/models/armor/synth_glasses.png";

    public ItemSynthGlasses() {
        super(MATERIAL, 0, EntityEquipmentSlot.HEAD);
        setRegistryName(Eternity.MODID, "synth_glasses");
        setTranslationKey(Eternity.MODID + ".synth_glasses");
        setMaxStackSize(1);
        setCreativeTab(EternityTab.INSTANCE);
    }

    /** Whether they are on this one's head. */
    public static boolean worn(EntityLivingBase entity) {
        return entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof ItemSynthGlasses;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.RARE;
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return TEXTURE;
    }

    @Override
    public Ability.AbilityMap addDefaultAbilities(EntityLivingBase entity, Ability.AbilityMap abilities, Ability.EnumAbilityContext context) {
        abilities.put("synth_link", new SynthAbilities.Link(entity));
        return abilities;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + "Worn, a power links you to every synthezoid");
        tooltip.add(TextFormatting.GRAY + "that answers to you.");
    }
}
