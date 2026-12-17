package com.matoon.eternity.item;

import com.matoon.eternity.Eternity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class EternityItems {

    public static final ItemGuideBook GUIDE_BOOK = new ItemGuideBook();
    public static final ItemRelicTracker RELIC_TRACKER = new ItemRelicTracker();
    public static final ItemAstralRegulator ASTRAL_REGULATOR = new ItemAstralRegulator();
    public static final ItemCasket CASKET = new ItemCasket();
    public static final ItemChampionTicket CHAMPION_TICKET = new ItemChampionTicket();
    public static final ItemEinherjarArmor EINHERJAR_HELM = new ItemEinherjarArmor("einherjar_helm", EntityEquipmentSlot.HEAD);
    public static final ItemEinherjarArmor EINHERJAR_CUIRASS = new ItemEinherjarArmor("einherjar_cuirass", EntityEquipmentSlot.CHEST);
    public static final ItemEinherjarArmor EINHERJAR_GREAVES = new ItemEinherjarArmor("einherjar_greaves", EntityEquipmentSlot.LEGS);
    public static final ItemEinherjarArmor EINHERJAR_BOOTS = new ItemEinherjarArmor("einherjar_boots", EntityEquipmentSlot.FEET);
    public static final ItemEinherjarSpear EINHERJAR_SPEAR = new ItemEinherjarSpear();
    public static final ItemEinherjarShield EINHERJAR_SHIELD = new ItemEinherjarShield();

    /** Everything an Einherjar carries, drawn by one renderer. */
    public static final Item[] EINHERJAR_GEAR = {EINHERJAR_HELM, EINHERJAR_CUIRASS, EINHERJAR_GREAVES, EINHERJAR_BOOTS, EINHERJAR_SPEAR, EINHERJAR_SHIELD};

    /** Synthezoids: the device that copies a mind, the chip it copies it onto, the glasses that link them, the gem. */
    public static final ItemNeuralTransfer NEURAL_TRANSFER = new ItemNeuralTransfer();
    public static final ItemMindChip MIND_CHIP = new ItemMindChip();
    public static final ItemSynthGlasses SYNTH_GLASSES = new ItemSynthGlasses();
    public static final ItemSolarGem SOLAR_GEM = new ItemSolarGem();
    /** What the synthezoid machines are built from. */
    public static final ItemSynthPart VIBRANIUM_PLATING = new ItemSynthPart("vibranium_plating", EnumRarity.COMMON,
            "The shell of every synthezoid machine.");
    public static final ItemSynthPart NEURAL_LATTICE = new ItemSynthPart("neural_lattice", EnumRarity.UNCOMMON,
            "Paths for a copied mind to run on.", "The heart of the Cradle, the Terminal,", "the Link Glasses and the Neural Transfer Device.");
    public static final ItemSynthPart HOLOGRAPHIC_LENS = new ItemSynthPart("holographic_lens", EnumRarity.UNCOMMON,
            "For the Terminal's screen and the Link Glasses.");
    public static final ItemSynthPart SYNTHETIC_TISSUE = new ItemSynthPart("synthetic_tissue", EnumRarity.UNCOMMON,
            "Flesh woven with vibranium,", "for the Cradle to print bodies from.");

    /** Every synthezoid item, in the creative tab's order. */
    public static final Item[] SYNTH_ITEMS = {NEURAL_TRANSFER, MIND_CHIP, SYNTH_GLASSES, SOLAR_GEM, VIBRANIUM_PLATING, NEURAL_LATTICE,
            HOLOGRAPHIC_LENS, SYNTHETIC_TISSUE};

    /** The Relic Tracker's name before it learned to find Regulators too. */
    private static final ResourceLocation STONE_FINDER = new ResourceLocation(Eternity.MODID, "stone_finder");

    private EternityItems() {
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> event) {
        event.getRegistry().register(GUIDE_BOOK);
        event.getRegistry().register(RELIC_TRACKER);
        event.getRegistry().register(ASTRAL_REGULATOR);
        event.getRegistry().register(CASKET);
        event.getRegistry().register(CHAMPION_TICKET);
        event.getRegistry().registerAll(EINHERJAR_GEAR);
        event.getRegistry().registerAll(SYNTH_ITEMS);
    }

    /** Stone Finders in older worlds become Relic Trackers. */
    @SubscribeEvent
    public static void remap(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> mapping : event.getAllMappings()) {
            if (mapping.key.equals(STONE_FINDER)) {
                mapping.remap(RELIC_TRACKER);
            }
        }
    }
}
