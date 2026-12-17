package com.matoon.eternity.client.render;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The face a synthezoid projects: the skin of whoever's mind is on its chip. From the player list while they are on the
 * server; otherwise looked up once (off the render thread) and kept. With no mind, or until the lookup is back, a
 * default skin chosen by the synthezoid's own id.
 */
@SideOnly(Side.CLIENT)
public final class ProjectionSkins {

    /** A skin, and whether it is drawn on the slim arms. */
    public static final class Skin {
        private final ResourceLocation texture;
        private final boolean slim;

        public Skin(ResourceLocation texture, boolean slim) {
            this.texture = texture;
            this.slim = slim;
        }

        public ResourceLocation texture() {
            return texture;
        }

        public boolean slim() {
            return slim;
        }
    }

    private static final Map<UUID, Skin> FETCHED = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> ASKED = new ConcurrentHashMap<>();
    private static final Map<String, Skin> NAMED = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> ASKED_NAMES = new ConcurrentHashMap<>();
    private static final ExecutorService LOOKUPS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Eternity projection skins");
        t.setDaemon(true);
        return t;
    });

    private ProjectionSkins() {
    }

    public static Skin of(@Nullable UUID mind, UUID self) {
        if (mind != null) {
            Minecraft mc = Minecraft.getMinecraft();
            NetworkPlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mind);
            if (info != null && info.hasLocationSkin()) {
                return new Skin(info.getLocationSkin(), "slim".equals(info.getSkinType()));
            }
            Skin fetched = FETCHED.get(mind);
            if (fetched != null) {
                return fetched;
            }
            fetch(mind);
        }
        UUID by = mind != null ? mind : self;
        return new Skin(DefaultPlayerSkin.getDefaultSkin(by), "slim".equals(DefaultPlayerSkin.getSkinType(by)));
    }

    /**
     * A player's face by their name, as someone living in a synthezoid can choose to project: from the player list, else
     * looked up once by name (Minecraft's own profile cache, as skulls are) and kept; until then, {@code fallback}.
     */
    public static Skin byName(String name, Skin fallback) {
        Minecraft mc = Minecraft.getMinecraft();
        NetworkPlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(name);
        if (info != null && info.hasLocationSkin()) {
            return new Skin(info.getLocationSkin(), "slim".equals(info.getSkinType()));
        }
        String key = name.toLowerCase(java.util.Locale.ROOT);
        Skin fetched = NAMED.get(key);
        if (fetched != null) {
            return fetched;
        }
        if (ASKED_NAMES.putIfAbsent(key, Boolean.TRUE) == null) {
            LOOKUPS.execute(() -> {
                try {
                    GameProfile profile = TileEntitySkull.updateGameProfile(new GameProfile(null, name));
                    if (profile != null && profile.getId() != null) {
                        load(profile, skin -> NAMED.put(key, skin));
                    }
                } catch (RuntimeException ignored) {
                    // Offline, or no such player: the fallback stays.
                }
            });
        }
        return fallback;
    }

    private static void fetch(UUID mind) {
        if (ASKED.putIfAbsent(mind, Boolean.TRUE) != null) {
            return;
        }
        LOOKUPS.execute(() -> {
            try {
                GameProfile profile = Minecraft.getMinecraft().getSessionService().fillProfileProperties(new GameProfile(mind, null), false);
                load(profile, skin -> FETCHED.put(mind, skin));
            } catch (RuntimeException ignored) {
                // Offline: the default skin stays.
            }
        });
    }

    /** Registers a filled profile's skin texture (back on the client thread, as the texture manager needs). */
    private static void load(GameProfile profile, java.util.function.Consumer<Skin> done) {
        Minecraft mc = Minecraft.getMinecraft();
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> textures = mc.getSkinManager().loadSkinFromCache(profile);
        MinecraftProfileTexture skin = textures.get(MinecraftProfileTexture.Type.SKIN);
        if (skin == null) {
            return;
        }
        mc.addScheduledTask(() -> {
            ResourceLocation location = mc.getSkinManager().loadSkin(skin, MinecraftProfileTexture.Type.SKIN, (SkinManager.SkinAvailableCallback) null);
            done.accept(new Skin(location, "slim".equals(skin.getMetadata("model"))));
        });
    }
}
