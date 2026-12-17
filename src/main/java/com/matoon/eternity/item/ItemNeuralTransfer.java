package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.IItemPropertyGetter;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The neural transfer device: a crown of vibranium worn round the head as a helmet. A band runs round the back to a
 * contact on each temple, a rail goes over the top, a sensor sits on the brow, and on the side of your main hand is a
 * housing with a window, where a chip goes. Wearing it, right-click a chip (a blank circuit, or a chip of ours): you
 * reach up and slot it in, the device wakes, and it copies your mind onto it ({@code soul.MindUploads}). Done, it
 * ejects the chip, a Mind Chip now, back to your hand. Take the device off before then and the chip stays in it:
 * right-click the device in your hand to pull it out.
 * <p>
 * Its state is on the stack, so everyone sees the same thing: the chip ({@value #CHIP}), when it went in
 * ({@value #INSERTED}, for the reach), when the upload's clock started ({@value #SINCE}), how long the upload takes
 * ({@value #TOTAL}, the server's setting) and when a finished chip came out ({@value #EJECTED}). World times, in ticks.
 * The {@code eternity:loaded} item property shows the chip in the window.
 */
public class ItemNeuralTransfer extends ItemArmor {

    /** Light, barely armour at all: it is a crown, not a helm. */
    public static final ArmorMaterial MATERIAL = EnumHelper.addArmorMaterial("ETERNITY_NEURAL_TRANSFER", Eternity.MODID + ":neural_transfer_device",
            15, new int[]{1, 1, 1, 1}, 12, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 0F);

    private static final String TEXTURE = Eternity.MODID + ":textures/models/armor/neural_transfer_device.png";

    public static final String CHIP = "Chip", INSERTED = "Inserted", SINCE = "Since", TOTAL = "Total", EJECTED = "Ejected";

    /**
     * The reach, in ticks from {@value #INSERTED}: the hand comes up ({@link #RAISED}), the chip leaves it for the slot
     * ({@link #SLIDE}) and is seated ({@link #SEATED}), and the hand goes back down ({@link #LOWERED}).
     */
    public static final int RAISED = 9, SLIDE = 11, SEATED = 15, LOWERED = 25;
    /** The upload, in ticks from {@value #SINCE}: the device wakes ({@link #BOOT}), then copies ({@link #READY} on). */
    public static final int BOOT = 17, READY = 30;
    /** How long a finished chip takes to come out. */
    public static final int EJECT = 12;
    /** Never: for a time that hasn't happened. */
    private static final long NEVER = Long.MIN_VALUE / 4;

    public ItemNeuralTransfer() {
        super(MATERIAL, 0, EntityEquipmentSlot.HEAD);
        setRegistryName(Eternity.MODID, "neural_transfer_device");
        setTranslationKey(Eternity.MODID + ".neural_transfer_device");
        setMaxStackSize(1);
        setCreativeTab(EternityTab.INSTANCE);
        addPropertyOverride(new ResourceLocation(Eternity.MODID, "loaded"), new IItemPropertyGetter() {
            @SideOnly(Side.CLIENT)
            @Override
            public float apply(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase entity) {
                return loaded(stack) ? 1F : 0F;
            }
        });
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.RARE;
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return TEXTURE;
    }

    // ------------------------------------------------------------------ the chip in it

    /** The chip in it, or empty. */
    public static ItemStack chip(ItemStack device) {
        NBTTagCompound tag = device.getTagCompound();
        return tag != null && tag.hasKey(CHIP) ? new ItemStack(tag.getCompoundTag(CHIP)) : ItemStack.EMPTY;
    }

    public static boolean loaded(ItemStack device) {
        NBTTagCompound tag = device.getTagCompound();
        return tag != null && tag.hasKey(CHIP);
    }

    /** A chip slotted in at {@code now}: the reach plays, then the upload's clock starts. */
    public static void insert(ItemStack device, ItemStack chip, long now, int total) {
        if (!device.hasTagCompound()) {
            device.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound tag = device.getTagCompound();
        ItemStack one = chip.copy();
        one.setCount(1);
        tag.setTag(CHIP, one.writeToNBT(new NBTTagCompound()));
        tag.setLong(INSERTED, now);
        tag.setLong(SINCE, now);
        tag.setInteger(TOTAL, total);
        tag.removeTag(EJECTED);
    }

    /** Put back on after coming off part way: it wakes again and starts over, without the reach. */
    public static void restart(ItemStack device, long now) {
        if (device.hasTagCompound()) {
            device.getTagCompound().setLong(SINCE, now - BOOT);
        }
    }

    /** The chip taken out, and returned; {@code finished} if it came out by itself, done. */
    public static ItemStack take(ItemStack device, long now, boolean finished) {
        ItemStack chip = chip(device);
        NBTTagCompound tag = device.getTagCompound();
        if (tag != null) {
            for (String key : new String[]{CHIP, INSERTED, SINCE, TOTAL, EJECTED}) {
                tag.removeTag(key);
            }
            if (finished) {
                tag.setLong(EJECTED, now);
            }
        }
        return chip;
    }

    public static long since(ItemStack device) {
        return time(device, SINCE);
    }

    public static long inserted(ItemStack device) {
        return time(device, INSERTED);
    }

    public static long ejected(ItemStack device) {
        return time(device, EJECTED);
    }

    private static long time(ItemStack device, String key) {
        NBTTagCompound tag = device.getTagCompound();
        return tag != null && tag.hasKey(key) ? tag.getLong(key) : NEVER;
    }

    public static int total(ItemStack device) {
        NBTTagCompound tag = device.getTagCompound();
        return Math.max(1, tag == null ? 1 : tag.getInteger(TOTAL));
    }

    /** How far the copy is, 0 to 1, at {@code time} (world ticks, partial on the client). */
    public static float progress(ItemStack device, double time) {
        return (float) Math.max(0D, Math.min(1D, (time - since(device) - READY) / total(device)));
    }

    /** The device on their head (the helmet slot); empty if none. */
    public static ItemStack worn(EntityLivingBase entity) {
        ItemStack head = entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        return head.getItem() instanceof ItemNeuralTransfer ? head : ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ in the hand

    /** In the hand with a chip in it, a right-click pulls the chip out; without one, it goes on as any helmet does. */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack device = player.getHeldItem(hand);
        if (!loaded(device)) {
            return super.onItemRightClick(world, player, hand);
        }
        if (!world.isRemote) {
            ItemStack chip = take(device, world.getTotalWorldTime(), false);
            if (!player.inventory.addItemStackToInventory(chip)) {
                player.dropItem(chip, false);
            }
            double eye = player.posY + player.getEyeHeight();
            world.playSound(null, player.posX, eye, player.posZ, SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.PLAYERS, 0.5F, 1.9F);
            world.playSound(null, player.posX, eye, player.posZ, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.5F, 0.8F);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, device);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        ItemStack chip = chip(stack);
        if (!chip.isEmpty()) {
            tooltip.add(TextFormatting.GRAY + "Holds a " + TextFormatting.AQUA + chip.getDisplayName());
            tooltip.add(TextFormatting.DARK_GRAY + "Right-click to take it out.");
            return;
        }
        tooltip.add(TextFormatting.GRAY + "Wear it and right-click an Advanced Circuit");
        tooltip.add(TextFormatting.GRAY + "to copy your mind onto it.");
    }
}
