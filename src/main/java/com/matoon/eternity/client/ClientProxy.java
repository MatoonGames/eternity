package com.matoon.eternity.client;

import com.matoon.eternity.CommonProxy;
import com.matoon.eternity.Eternity;
import com.matoon.eternity.client.gui.GuiDestroyerArmor;
import com.matoon.eternity.client.render.CasketRenderer;
import com.matoon.eternity.client.render.EinherjarItemRenderer;
import com.matoon.eternity.client.render.RegulatorItemRenderer;
import com.matoon.eternity.client.render.RenderDestroyer;
import com.matoon.eternity.client.render.RenderGrandmaster;
import com.matoon.eternity.client.render.RenderNorse;
import com.matoon.eternity.client.render.RenderEinherjar;
import com.matoon.eternity.client.render.RenderAdamWarlock;
import com.matoon.eternity.client.render.RenderAstralRegulator;
import com.matoon.eternity.client.render.RenderChampion;
import com.matoon.eternity.client.render.RenderCosmicComet;
import com.matoon.eternity.client.render.RenderInBetweener;
import com.matoon.eternity.client.render.RenderEternity;
import com.matoon.eternity.client.render.RenderLivingTribunal;
import com.matoon.eternity.client.render.RenderOrderChaos;
import com.matoon.eternity.client.render.TesseractRenderer;
import com.matoon.eternity.entity.EntityAdamWarlock;
import com.matoon.eternity.entity.EntityAstralRegulator;
import com.matoon.eternity.entity.EntityChampion;
import com.matoon.eternity.entity.EntityCosmicComet;
import com.matoon.eternity.entity.EntityDestroyer;
import com.matoon.eternity.entity.EntityDraugr;
import com.matoon.eternity.entity.EntityDestroyerArmor;
import com.matoon.eternity.entity.EntityEinherjar;
import com.matoon.eternity.entity.EntityEternity;
import com.matoon.eternity.entity.EntityGrandmaster;
import com.matoon.eternity.entity.EntityInBetweener;
import com.matoon.eternity.entity.EntityLivingTribunal;
import com.matoon.eternity.entity.EntityNorse;
import com.matoon.eternity.entity.EntityOrderChaos;
import com.matoon.eternity.item.EternityItems;
import com.matoon.eternity.network.MsgComet;
import com.matoon.eternity.network.MsgGrandmaster;
import com.matoon.eternity.network.MsgInBetweener;
import com.matoon.eternity.network.MsgStory;
import com.matoon.eternity.network.MsgTribunal;
import com.matoon.eternity.network.MsgTribunalFx;
import com.matoon.eternity.stones.Stones;
import com.matoon.eternity.stones.client.StonesClient;
import com.matoon.eternity.stones.network.StoneMessage;
import lucraft.mods.heroesexpansion.items.HEItems;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = Eternity.MODID, value = Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        RenderingRegistry.registerEntityRenderingHandler(EntityEternity.class, RenderEternity::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityAstralRegulator.class, RenderAstralRegulator::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityCosmicComet.class, RenderCosmicComet::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityLivingTribunal.class, RenderLivingTribunal::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityInBetweener.class, RenderInBetweener::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityOrderChaos.class, RenderOrderChaos::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityAdamWarlock.class, RenderAdamWarlock::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityChampion.class, RenderChampion::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityEinherjar.class, RenderEinherjar::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityDestroyer.class, RenderDestroyer::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityDestroyerArmor.class, RenderDestroyer::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityGrandmaster.class, RenderGrandmaster::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityNorse.class, RenderNorse::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityDraugr.class, RenderNorse::new);
        RenderingRegistry.registerEntityRenderingHandler(com.matoon.eternity.entity.EntityMagus.class, com.matoon.eternity.client.render.RenderMagus::new);
        RenderingRegistry.registerEntityRenderingHandler(com.matoon.eternity.entity.EntityOdin.class, com.matoon.eternity.client.render.RenderOdin::new);
        RenderingRegistry.registerEntityRenderingHandler(com.matoon.eternity.entity.EntitySynthezoid.class, com.matoon.eternity.client.render.RenderSynthezoid::new);
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.matoon.eternity.block.TileRegenerationCradle.class,
                new com.matoon.eternity.client.render.RenderRegenerationCradle());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.matoon.eternity.block.TileSynthChamber.class,
                new com.matoon.eternity.client.render.RenderSynthChamber());
        EternityItems.ASTRAL_REGULATOR.setTileEntityItemStackRenderer(new RegulatorItemRenderer());
        EternityItems.CASKET.setTileEntityItemStackRenderer(CasketRenderer.INSTANCE);
        EinherjarItemRenderer gear = new EinherjarItemRenderer();
        for (Item item : EternityItems.EINHERJAR_GEAR) {
            item.setTileEntityItemStackRenderer(gear);
        }
        MinecraftForge.EVENT_BUS.register(EternityClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(RegulatorTooltip.INSTANCE);
        MinecraftForge.EVENT_BUS.register(CometClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(TribunalClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(NexusClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(InBetweenerClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(DialogueCamera.INSTANCE);
        MinecraftForge.EVENT_BUS.register(FightMusic.INSTANCE);
        MinecraftForge.EVENT_BUS.register(TesseractClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(WarlockClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(SynthClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.matoon.eternity.client.gui.SynthHud.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.matoon.eternity.soul.client.SoulRender.INSTANCE);
        MinecraftForge.EVENT_BUS.register(OdinClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(GauntletFightClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(ChampionClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(VaultClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(CasketClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(ArmorClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(GrandmasterClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(Cutscene.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.matoon.eternity.client.gui.SpeakerPanel.INSTANCE);
        MinecraftForge.EVENT_BUS.register(TitleCard.INSTANCE);
        MinecraftForge.EVENT_BUS.register(HealthHud.INSTANCE);
        MinecraftForge.EVENT_BUS.register(HealthSync.INSTANCE);
        MinecraftForge.EVENT_BUS.register(StoryClient.INSTANCE);
        MinecraftForge.EVENT_BUS.register(com.matoon.eternity.client.gui.StoryJournal.INSTANCE);
        com.matoon.eternity.client.gui.StoryJournal.INSTANCE.register();
        ArmorClient.INSTANCE.register();
        if (Stones.active()) {
            StonesClient.INSTANCE.register();
        }
        EternityItems.RELIC_TRACKER.addPropertyOverride(new ResourceLocation("angle"), new RelicTrackerAngle());
    }

    /** The renderers exist now: what is worn on a head goes on every biped's and on the players'. */
    @Override
    public void init() {
        com.matoon.eternity.client.render.GlassesRender.addLayers();
        com.matoon.eternity.client.render.NeuralRender.addLayers();
    }

    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(EternityItems.GUIDE_BOOK, 0,
                new ModelResourceLocation(EternityItems.GUIDE_BOOK.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(EternityItems.RELIC_TRACKER, 0,
                new ModelResourceLocation(EternityItems.RELIC_TRACKER.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(EternityItems.ASTRAL_REGULATOR, 0,
                new ModelResourceLocation(EternityItems.ASTRAL_REGULATOR.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(EternityItems.CASKET, 0,
                new ModelResourceLocation(EternityItems.CASKET.getRegistryName(), "inventory"));
        ModelLoader.setCustomModelResourceLocation(EternityItems.CHAMPION_TICKET, 0,
                new ModelResourceLocation(EternityItems.CHAMPION_TICKET.getRegistryName(), "inventory"));
        for (Item item : EternityItems.EINHERJAR_GEAR) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
        // Synthezoids: their items and machines' items (models/item/*.json).
        for (Item item : EternityItems.SYNTH_ITEMS) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
        for (Item item : new Item[]{com.matoon.eternity.block.EternityBlocks.REGENERATION_CRADLE_ITEM,
                com.matoon.eternity.block.EternityBlocks.SYNTH_CHAMBER_ITEM, com.matoon.eternity.block.EternityBlocks.SYNTH_TERMINAL_ITEM}) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }
        ModelLoader.setCustomModelResourceLocation(com.matoon.eternity.block.EternityBlocks.RUNE_STONE_ITEM, 0,
                new ModelResourceLocation(com.matoon.eternity.block.EternityBlocks.RUNE_STONE_ITEM.getRegistryName(), "inventory"));
        for (int i = 0; i < com.matoon.eternity.block.BlockStrangeBloom.KINDS.length; i++) {
            ModelLoader.setCustomModelResourceLocation(com.matoon.eternity.block.EternityBlocks.STRANGE_BLOOM_ITEM, i,
                    new ModelResourceLocation(new net.minecraft.util.ResourceLocation(Eternity.MODID,
                            "strange_bloom_" + com.matoon.eternity.block.BlockStrangeBloom.KINDS[i]), "inventory"));
        }
    }

    /**
     * HeroesExpansion's Tesseract is drawn by ours, with its own display transforms. Last, so it
     * lands after HeroesExpansion registers its own model and renderer for it.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void replaceTesseract(ModelRegistryEvent event) {
        HEItems.TESSERACT.setTileEntityItemStackRenderer(new TesseractRenderer());
        ModelLoader.setCustomModelResourceLocation(HEItems.TESSERACT, 0,
                new ModelResourceLocation(new ResourceLocation(Eternity.MODID, "tesseract"), "inventory"));
    }

    /** Packets arrive on the network thread; everything visual happens on the client thread. */
    @Override
    public void receive(IMessage message) {
        if (message instanceof com.matoon.eternity.network.MsgSynthBody) {
            // Already on the client thread (its own handler): the body its player is drawn as follows.
            com.matoon.eternity.soul.client.ClientSouls.receive((com.matoon.eternity.network.MsgSynthBody) message);
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgSynthMenu) {
            Minecraft.getMinecraft().addScheduledTask(() -> com.matoon.eternity.client.gui.GuiSynthControl.receive((com.matoon.eternity.network.MsgSynthMenu) message));
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgConfig) {
            Minecraft.getMinecraft().addScheduledTask(() -> ClientSettings.receive((com.matoon.eternity.network.MsgConfig) message));
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgOpenGuide) {
            Minecraft.getMinecraft().addScheduledTask(() -> com.matoon.eternity.client.gui.GuiGuide.open(((com.matoon.eternity.network.MsgOpenGuide) message).page));
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgSynthSelf) {
            Minecraft.getMinecraft().addScheduledTask(() -> com.matoon.eternity.client.gui.SynthSelf.receive((com.matoon.eternity.network.MsgSynthSelf) message));
            return;
        }
        if (message instanceof StoneMessage) {
            Minecraft.getMinecraft().addScheduledTask(() -> StonesClient.INSTANCE.handle((StoneMessage) message));
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgGauntletFight) {
            Minecraft.getMinecraft().addScheduledTask(() -> GauntletFightClient.INSTANCE.receive((com.matoon.eternity.network.MsgGauntletFight) message));
            return;
        }
        if (message instanceof com.matoon.eternity.network.MsgFellowship) {
            Minecraft.getMinecraft().addScheduledTask(() -> com.matoon.eternity.client.gui.GuiFellowship.receive((com.matoon.eternity.network.MsgFellowship) message));
            return;
        }
        if (message instanceof MsgStory) {
            Minecraft.getMinecraft().addScheduledTask(() -> StoryClient.INSTANCE.handle((MsgStory) message));
            return;
        }
        if (message instanceof MsgGrandmaster) {
            Minecraft.getMinecraft().addScheduledTask(() -> GrandmasterClient.INSTANCE.handle((MsgGrandmaster) message));
            return;
        }
        if (message instanceof MsgTribunal) {
            Minecraft.getMinecraft().addScheduledTask(() -> TribunalClient.INSTANCE.handle((MsgTribunal) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.SYNTH_CHARGE) {
            Minecraft.getMinecraft().addScheduledTask(() -> SynthClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.ODIN_BIFROST) {
            Minecraft.getMinecraft().addScheduledTask(() -> OdinClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.MAGUS_IMPACT) {
            Minecraft.getMinecraft().addScheduledTask(() -> WarlockClient.INSTANCE.magus((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.VAULT_STATE) {
            Minecraft.getMinecraft().addScheduledTask(() -> VaultClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.CHAMPION_IMPACT) {
            Minecraft.getMinecraft().addScheduledTask(() -> ChampionClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx && ((MsgTribunalFx) message).type >= MsgTribunalFx.WARLOCK_BOOM) {
            Minecraft.getMinecraft().addScheduledTask(() -> WarlockClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgTribunalFx) {
            Minecraft.getMinecraft().addScheduledTask(() -> TribunalClient.INSTANCE.effect((MsgTribunalFx) message));
        } else if (message instanceof MsgInBetweener) {
            Minecraft.getMinecraft().addScheduledTask(() -> InBetweenerClient.INSTANCE.handle((MsgInBetweener) message));
        } else if (message instanceof MsgComet) {
            Minecraft.getMinecraft().addScheduledTask(() -> CometClient.INSTANCE.handle((MsgComet) message));
        } else {
            Minecraft.getMinecraft().addScheduledTask(() -> EternityClient.INSTANCE.handle(message));
        }
    }

    @Override
    public boolean tamarataBroken() {
        return ChampionClient.INSTANCE.broken();
    }

    @Override
    public boolean nearHedge(net.minecraft.entity.Entity entity) {
        return StoryClient.INSTANCE.nearHedge(entity);
    }

    @Override
    public Object armorMenu(EntityPlayer player, EntityDestroyerArmor armor) {
        return new GuiDestroyerArmor(player.inventory, armor);
    }

    @Override
    public Object machineMenu(net.minecraft.inventory.Container container) {
        if (container instanceof com.matoon.eternity.inventory.ContainerRegenerationCradle) {
            return new com.matoon.eternity.client.gui.GuiRegenerationCradle((com.matoon.eternity.inventory.ContainerRegenerationCradle) container);
        }
        return container instanceof com.matoon.eternity.inventory.ContainerSynthTerminal
                ? new com.matoon.eternity.client.gui.GuiSynthTerminal((com.matoon.eternity.inventory.ContainerSynthTerminal) container) : null;
    }
}
