package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgOpenGuide;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Eternity Guide, bound: opening it opens the guide where it was left ({@code /eternity guide}). Everyone is
 * handed one the first time they come into a world.
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public class ItemGuideBook extends Item {

    /** Set on a player once they've been handed their copy, so dying or throwing it away doesn't bring another. */
    private static final String GIVEN = Eternity.MODID + ".guideGiven";

    public ItemGuideBook() {
        setRegistryName(Eternity.MODID, "guide_book");
        setTranslationKey(Eternity.MODID + ".guide_book");
        setMaxStackSize(1);
        setCreativeTab(EternityTab.INSTANCE);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.UNCOMMON;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.LIGHT_PURPLE + "Everything the mod holds, and how to find it.");
        tooltip.add(TextFormatting.GRAY + "Use: read");
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            EternityNetwork.send(new MsgOpenGuide(), (EntityPlayerMP) player);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!EternityConfig.guideBook || !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        NBTTagCompound kept = event.player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (kept.getBoolean(GIVEN)) {
            return;
        }
        kept.setBoolean(GIVEN, true);
        event.player.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, kept);
        ItemStack book = new ItemStack(EternityItems.GUIDE_BOOK);
        if (!event.player.inventory.addItemStackToInventory(book)) {
            event.player.dropItem(book, false);
        }
    }
}
