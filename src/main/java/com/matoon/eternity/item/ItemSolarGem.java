package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Solar Gem: the golden jewel set in Vision's brow before the Mind Stone was, a small faceted triangle of gold that
 * drinks the sun. Worn on the head by someone living in a synthezoid (or set in their brow socket from the power menu),
 * or set in a body in the Regeneration Cradle, it sits in the brow the way a stone does: it powers the body without
 * end, and its beam and the rest of its light burn gold. Whatever the body, it is drawn as New Vision while the gem is
 * in it, unless someone living in it keeps their own look. It has none of a stone's own powers.
 */
public class ItemSolarGem extends Item {

    public ItemSolarGem() {
        setRegistryName(Eternity.MODID, "solar_gem");
        setTranslationKey(Eternity.MODID + ".solar_gem");
        setMaxStackSize(1);
        setCreativeTab(EternityTab.INSTANCE);
    }

    public static boolean is(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemSolarGem;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.EPIC;
    }

    @Nullable
    @Override
    public EntityEquipmentSlot getEquipmentSlot(ItemStack stack) {
        return EntityEquipmentSlot.HEAD;
    }

    @Override
    public boolean isValidArmor(ItemStack stack, EntityEquipmentSlot armorType, Entity entity) {
        return armorType == EntityEquipmentSlot.HEAD;
    }

    /** Right-clicked, it goes on the head as a helmet would. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty()) {
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }
        player.setItemStackToSlot(EntityEquipmentSlot.HEAD, stack.copy());
        stack.setCount(0);
        world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ITEM_ARMOR_EQUIP_GOLD, SoundCategory.PLAYERS, 1F, 1.6F);
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return false;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GOLD + "Set in a synthezoid's brow, it powers");
        tooltip.add(TextFormatting.GOLD + "the body without end, and its light burns gold.");
        tooltip.add(TextFormatting.GOLD + "It makes the body New Vision.");
        tooltip.add(TextFormatting.GRAY + "Wear it on your head while in a synthezoid,");
        tooltip.add(TextFormatting.GRAY + "or set it in the Regeneration Cradle.");
    }
}
