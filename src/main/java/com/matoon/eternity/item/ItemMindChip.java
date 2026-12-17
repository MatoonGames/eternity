package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.entity.SynthProgram;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * A circuit with something on it. Copied there by the neural transfer device ({@code soul.MindUploads}), a
 * <b>Mind Chip</b> holds someone's mind: set in a synthezoid it makes that synthezoid theirs, and if they die while it
 * lives, they wake in it. Written at the Synthezoid Terminal, a <b>Programmed Chip</b> holds a program
 * ({@link SynthProgram}) and the name of whoever wrote it, whose the synthezoid is; a <b>Programmed Mind Chip</b> holds
 * both a mind and a program. It looks like the circuit it was, lit by what it holds.
 */
public class ItemMindChip extends Item {

    /** Lucraft's Advanced Circuit: a blank one takes a mind or a program, and a synthezoid built round one has its own. */
    public static final ResourceLocation CIRCUIT = new ResourceLocation("lucraftcore", "advanced_circuit");

    private static final String OWNER = "MindOf", OWNER_NAME = "MindOfName", OPERATOR = "Operator", OPERATOR_NAME = "OperatorName",
            PROGRAM = "Program";

    public ItemMindChip() {
        setRegistryName(Eternity.MODID, "mind_chip");
        setTranslationKey(Eternity.MODID + ".mind_chip");
        setMaxStackSize(1);
        setCreativeTab(EternityTab.INSTANCE);
    }

    private static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    private static ItemStack one(ItemStack stack) {
        ItemStack out = stack.copy();
        out.setCount(1);
        return out;
    }

    /** A chip holding this player's mind. */
    public static ItemStack of(EntityPlayer player) {
        ItemStack stack = new ItemStack(EternityItems.MIND_CHIP);
        NBTTagCompound tag = tag(stack);
        tag.setUniqueId(OWNER, player.getUniqueID());
        tag.setString(OWNER_NAME, player.getGameProfile().getName());
        return stack;
    }

    /**
     * A chip, or a blank circuit, with this player's mind copied onto it: a circuit becomes their Mind Chip, a chip of
     * ours keeps its program and takes their mind over whoever's it held.
     */
    public static ItemStack withMind(ItemStack chip, EntityPlayer player) {
        if (!is(chip)) {
            return of(player);
        }
        ItemStack out = one(chip);
        NBTTagCompound tag = tag(out);
        tag.setUniqueId(OWNER, player.getUniqueID());
        tag.setString(OWNER_NAME, player.getGameProfile().getName());
        return out;
    }

    /**
     * A chip, or a blank circuit, with a program written onto it by a player: a Mind Chip keeps its mind, a circuit
     * becomes a Programmed Chip. An empty program wipes what was written.
     */
    public static ItemStack program(ItemStack chip, SynthProgram program, EntityPlayer by) {
        ItemStack out = is(chip) ? one(chip) : new ItemStack(EternityItems.MIND_CHIP);
        NBTTagCompound tag = tag(out);
        if (program.isEmpty()) {
            tag.removeTag(PROGRAM);
            if (owner(out) == null) {
                tag.removeTag(OPERATOR + "Most");
                tag.removeTag(OPERATOR + "Least");
                tag.removeTag(OPERATOR_NAME);
            }
        } else {
            tag.setTag(PROGRAM, program.save());
            tag.setUniqueId(OPERATOR, by.getUniqueID());
            tag.setString(OPERATOR_NAME, by.getGameProfile().getName());
        }
        return out;
    }

    public static boolean is(ItemStack stack) {
        return stack.getItem() instanceof ItemMindChip;
    }

    /** A blank circuit. */
    public static boolean isCircuit(ItemStack stack) {
        return !stack.isEmpty() && CIRCUIT.equals(stack.getItem().getRegistryName());
    }

    /** Anything a synthezoid can be built round, or woken with. */
    public static boolean isBrain(ItemStack stack) {
        return isCircuit(stack) || is(stack);
    }

    /** Whose mind the chip holds, or null for one that holds nobody's. */
    @Nullable
    public static UUID owner(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return is(stack) && tag != null && tag.hasUniqueId(OWNER) ? tag.getUniqueId(OWNER) : null;
    }

    public static String ownerName(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? "" : tag.getString(OWNER_NAME);
    }

    /** Whoever programmed it, or null. */
    @Nullable
    public static UUID operator(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return is(stack) && tag != null && tag.hasUniqueId(OPERATOR) ? tag.getUniqueId(OPERATOR) : null;
    }

    public static String operatorName(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? "" : tag.getString(OPERATOR_NAME);
    }

    /** Whose a synthezoid built round it is: the mind's, or failing that its programmer's; null for nobody's. */
    @Nullable
    public static UUID controller(ItemStack stack) {
        UUID owner = owner(stack);
        return owner != null ? owner : operator(stack);
    }

    /** The program on it; empty if none. */
    public static SynthProgram programOf(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return is(stack) && tag != null && tag.hasKey(PROGRAM) ? SynthProgram.load(tag.getCompoundTag(PROGRAM)) : new SynthProgram();
    }

    public static boolean isProgrammed(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return is(stack) && tag != null && tag.hasKey(PROGRAM);
    }

    @Override
    public String getTranslationKey(ItemStack stack) {
        boolean mind = owner(stack) != null, programmed = isProgrammed(stack);
        String base = super.getTranslationKey(stack);
        return mind && programmed ? base + ".programmed_mind" : programmed ? base + ".programmed" : base;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.EPIC;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        String name = ownerName(stack);
        if (!name.isEmpty()) {
            tooltip.add(TextFormatting.GRAY + "Holds the mind of " + TextFormatting.AQUA + name);
        }
        if (isProgrammed(stack)) {
            SynthProgram program = programOf(stack);
            String title = program.name.isEmpty() ? "Untitled" : program.name;
            tooltip.add(TextFormatting.GRAY + "Program: " + TextFormatting.BLUE + title + TextFormatting.DARK_GRAY + " (" + program.rules.size() + " rules)");
            if (name.isEmpty()) {
                tooltip.add(TextFormatting.GRAY + "Answers to " + operatorName(stack));
            }
        }
        if (name.isEmpty() && !isProgrammed(stack)) {
            tooltip.add(TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + "It holds nothing.");
            return;
        }
        tooltip.add(TextFormatting.DARK_PURPLE + "" + TextFormatting.ITALIC + "Set it in a synthezoid in the Regeneration Cradle,");
        tooltip.add(TextFormatting.DARK_PURPLE + "" + TextFormatting.ITALIC + "or in the head of one that is shut down.");
    }
}
