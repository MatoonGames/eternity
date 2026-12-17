package com.matoon.eternity.client;

import com.matoon.eternity.ConfigSync;
import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.network.MsgConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The player's side of the settings: a server's standing in for their own ({@link ConfigSync}), and their ambience switch. */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = Eternity.MODID, value = Side.CLIENT)
public final class ClientSettings {

    private ClientSettings() {
    }

    /** A server's settings. Our own integrated server already shares ours, so only a remote server's are taken. */
    static void receive(MsgConfig message) {
        if (!Minecraft.getMinecraft().isIntegratedServerRunning()) {
            ConfigSync.useServer(message.tag);
        }
    }

    @SubscribeEvent
    public static void onLeave(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(ConfigSync::useOwn);
    }

    /** The mod's ambience, when the player has turned it off. Everything else of ours plays as it always does. */
    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (!EternityConfig.client.ambientSounds && isAmbience(event.getSound())) {
            event.setResultSound(null);
        }
    }

    public static boolean isAmbience(ISound sound) {
        return sound != null && sound.getCategory() == SoundCategory.AMBIENT && Eternity.MODID.equals(sound.getSoundLocation().getNamespace());
    }
}
