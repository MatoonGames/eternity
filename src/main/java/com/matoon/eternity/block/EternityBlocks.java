package com.matoon.eternity.block;

import com.matoon.eternity.Eternity;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class EternityBlocks {

    /** The Grandmaster's board. It has no item: nobody carries it but him. */
    public static final BlockBoard BOARD = new BlockBoard();
    /** A grave-stone of the oath's village. Carried, it remembers whose it is. */
    public static final BlockRuneStone RUNE_STONE = new BlockRuneStone();
    /** The barrow's doors. Nobody carries them. */
    public static final BlockBarrowSeal BARROW_SEAL = new BlockBarrowSeal();
    /** The plants the Gardener is seeding the inner worlds with. */
    public static final BlockStrangeBloom STRANGE_BLOOM = new BlockStrangeBloom();
    /** The hedge round his garden, once he knows. Nobody carries it. */
    public static final BlockGardenThorn GARDEN_THORN = new BlockGardenThorn();
    public static final BlockThornHusk THORN_HUSK = new BlockThornHusk();

    /** Warlock's home: the Sovereign station, and everything built into it. Nobody carries any of it. */
    public static final BlockSovereignHull SOVEREIGN_HULL = new BlockSovereignHull();
    public static final BlockSovereignLight SOVEREIGN_LIGHT = new BlockSovereignLight();
    public static final BlockSovereignGlass SOVEREIGN_GLASS = new BlockSovereignGlass();
    public static final BlockSovereignDoor SOVEREIGN_DOOR = new BlockSovereignDoor();
    public static final BlockSovereignFixture.Open COCOON = new BlockSovereignFixture.Open();
    public static final BlockSovereignFixture.Sealed COCOON_SEALED = new BlockSovereignFixture.Sealed();
    public static final BlockSovereignFixture.Vat VAT = new BlockSovereignFixture.Vat();
    public static final BlockSovereignFixture.Pod POD = new BlockSovereignFixture.Pod();
    public static final BlockSovereignFixture.Console CONSOLE = new BlockSovereignFixture.Console();

    /** Odin's Vault: its stone, its lights, the runes in its walls, its doors, braziers and steps. Nobody carries any of it. */
    public static final BlockVaultStone VAULT_STONE = new BlockVaultStone();
    public static final BlockVaultLight VAULT_LIGHT = new BlockVaultLight();
    public static final BlockVaultRunes VAULT_RUNES = new BlockVaultRunes();
    public static final BlockVaultGate VAULT_GATE = new BlockVaultGate();
    public static final BlockVaultBrazier VAULT_BRAZIER = new BlockVaultBrazier();
    public static final BlockVaultTread VAULT_TREAD = new BlockVaultTread();

    public static final ItemBlock RUNE_STONE_ITEM = new ItemBlock(RUNE_STONE);
    public static final ItemStrangeBloom STRANGE_BLOOM_ITEM = new ItemStrangeBloom(STRANGE_BLOOM);

    /** Synthezoids: where they are built, where they sleep and charge, and where their chips are programmed. */
    public static final BlockRegenerationCradle REGENERATION_CRADLE = new BlockRegenerationCradle();
    public static final BlockSynthChamber SYNTH_CHAMBER = new BlockSynthChamber();
    public static final BlockSynthTerminal SYNTH_TERMINAL = new BlockSynthTerminal();
    public static final ItemBlock REGENERATION_CRADLE_ITEM = rare(REGENERATION_CRADLE, EnumRarity.EPIC, 1);
    public static final ItemBlock SYNTH_CHAMBER_ITEM = rare(SYNTH_CHAMBER, EnumRarity.RARE, 16);
    public static final ItemBlock SYNTH_TERMINAL_ITEM = rare(SYNTH_TERMINAL, EnumRarity.RARE, 64);

    private EternityBlocks() {
    }

    /** An item for a block, of a rarity, stacking so far. */
    private static ItemBlock rare(Block block, EnumRarity rarity, int stack) {
        ItemBlock item = new ItemBlock(block) {
            @Override
            public EnumRarity getRarity(net.minecraft.item.ItemStack itemStack) {
                return rarity;
            }
        };
        item.setMaxStackSize(stack);
        return item;
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Block> event) {
        event.getRegistry().register(BOARD);
        event.getRegistry().register(RUNE_STONE);
        event.getRegistry().register(BARROW_SEAL);
        event.getRegistry().register(STRANGE_BLOOM);
        event.getRegistry().register(GARDEN_THORN);
        event.getRegistry().register(THORN_HUSK);
        event.getRegistry().registerAll(SOVEREIGN_HULL, SOVEREIGN_LIGHT, SOVEREIGN_GLASS, SOVEREIGN_DOOR, COCOON, COCOON_SEALED, VAT, POD, CONSOLE);
        event.getRegistry().registerAll(VAULT_STONE, VAULT_LIGHT, VAULT_RUNES, VAULT_GATE, VAULT_BRAZIER, VAULT_TREAD);
        event.getRegistry().registerAll(REGENERATION_CRADLE, SYNTH_CHAMBER, SYNTH_TERMINAL);
        GameRegistry.registerTileEntity(TileRuneStone.class, RUNE_STONE.getRegistryName());
        GameRegistry.registerTileEntity(TileRegenerationCradle.class, REGENERATION_CRADLE.getRegistryName());
        GameRegistry.registerTileEntity(TileSynthChamber.class, SYNTH_CHAMBER.getRegistryName());
        GameRegistry.registerTileEntity(TileSynthTerminal.class, SYNTH_TERMINAL.getRegistryName());
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        RUNE_STONE_ITEM.setRegistryName(RUNE_STONE.getRegistryName());
        event.getRegistry().register(RUNE_STONE_ITEM);
        STRANGE_BLOOM_ITEM.setRegistryName(STRANGE_BLOOM.getRegistryName());
        event.getRegistry().register(STRANGE_BLOOM_ITEM);
        for (ItemBlock item : new ItemBlock[]{REGENERATION_CRADLE_ITEM, SYNTH_CHAMBER_ITEM, SYNTH_TERMINAL_ITEM}) {
            item.setRegistryName(item.getBlock().getRegistryName());
            event.getRegistry().register(item);
        }
    }
}
