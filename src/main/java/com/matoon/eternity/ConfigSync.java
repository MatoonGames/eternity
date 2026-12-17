package com.matoon.eternity;

import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgConfig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;

/**
 * The server decides how its world plays. Every setting but those in {@code client} is sent to whoever joins, and
 * stands in for their own while they are there; their own come back when they leave. Single player and a LAN game's
 * host share the one set of settings with their own server, so nothing is sent in or swapped there.
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class ConfigSync {

    /** The player's own settings, kept while a server's stand in for them; null while their own are in use. */
    private static NBTTagCompound own;

    private ConfigSync() {
    }

    /** Every server-decided setting, section by section. */
    public static NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        try {
            for (Field f : EternityConfig.class.getFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || "client".equals(f.getName())) {
                    continue;
                }
                if (!put(tag, f, f.get(null))) {
                    NBTTagCompound section = new NBTTagCompound();
                    Object value = f.get(null);
                    for (Field g : f.getType().getFields()) {
                        if (!Modifier.isStatic(g.getModifiers())) {
                            put(section, g, g.get(value));
                        }
                    }
                    tag.setTag(f.getName(), section);
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return tag;
    }

    /** Sets every setting the tag holds; anything it lacks (an older or newer server) keeps its value. */
    private static void read(NBTTagCompound tag) {
        try {
            for (Field f : EternityConfig.class.getFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || !tag.hasKey(f.getName())) {
                    continue;
                }
                if (!take(tag, f, null)) {
                    NBTTagCompound section = tag.getCompoundTag(f.getName());
                    Object value = f.get(null);
                    for (Field g : f.getType().getFields()) {
                        if (!Modifier.isStatic(g.getModifiers()) && section.hasKey(g.getName())) {
                            take(section, g, value);
                        }
                    }
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean put(NBTTagCompound tag, Field f, Object v) {
        Class<?> t = f.getType();
        String k = f.getName();
        if (t == boolean.class) {
            tag.setBoolean(k, (Boolean) v);
        } else if (t == int.class) {
            tag.setInteger(k, (Integer) v);
        } else if (t == double.class) {
            tag.setDouble(k, (Double) v);
        } else if (t == float.class) {
            tag.setFloat(k, (Float) v);
        } else if (t == String.class) {
            tag.setString(k, (String) v);
        } else if (t.isEnum()) {
            tag.setString(k, ((Enum<?>) v).name());
        } else if (t == int[].class) {
            tag.setIntArray(k, (int[]) v);
        } else if (t == double[].class) {
            NBTTagList list = new NBTTagList();
            for (double d : (double[]) v) {
                list.appendTag(new NBTTagDouble(d));
            }
            tag.setTag(k, list);
        } else if (t == String[].class) {
            NBTTagList list = new NBTTagList();
            for (String s : (String[]) v) {
                list.appendTag(new NBTTagString(s));
            }
            tag.setTag(k, list);
        } else {
            return false;
        }
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean take(NBTTagCompound tag, Field f, Object owner) throws IllegalAccessException {
        Class<?> t = f.getType();
        String k = f.getName();
        if (t == boolean.class) {
            f.setBoolean(owner, tag.getBoolean(k));
        } else if (t == int.class) {
            f.setInt(owner, tag.getInteger(k));
        } else if (t == double.class) {
            f.setDouble(owner, tag.getDouble(k));
        } else if (t == float.class) {
            f.setFloat(owner, tag.getFloat(k));
        } else if (t == String.class) {
            f.set(owner, tag.getString(k));
        } else if (t.isEnum()) {
            try {
                f.set(owner, Enum.valueOf((Class) t, tag.getString(k)));
            } catch (IllegalArgumentException ignored) {
                // A value this side doesn't know: keep its own.
            }
        } else if (t == int[].class) {
            f.set(owner, tag.getIntArray(k).clone());
        } else if (t == double[].class) {
            NBTTagList list = tag.getTagList(k, Constants.NBT.TAG_DOUBLE);
            double[] out = new double[list.tagCount()];
            for (int i = 0; i < out.length; i++) {
                out[i] = list.getDoubleAt(i);
            }
            f.set(owner, out);
        } else if (t == String[].class) {
            NBTTagList list = tag.getTagList(k, Constants.NBT.TAG_STRING);
            String[] out = new String[list.tagCount()];
            for (int i = 0; i < out.length; i++) {
                out[i] = list.getStringTagAt(i);
            }
            f.set(owner, out);
        } else {
            return false;
        }
        return true;
    }

    /** A server's settings arrive: they stand in for the player's own until {@link #useOwn}. */
    public static void useServer(NBTTagCompound tag) {
        if (own == null) {
            own = write();
        }
        read(tag);
    }

    /** Back to the player's own settings, after leaving a server. */
    public static void useOwn() {
        if (own != null) {
            read(own);
            own = null;
        }
    }

    public static boolean onServer() {
        return own != null;
    }

    /**
     * The settings were changed in the mod's config screen. Forge writes whatever the fields hold back to the file, so
     * the server's values are taken out first, or they would become the player's own; then they go back in.
     */
    static void synced(Runnable sync) {
        NBTTagCompound server = onServer() ? write() : null;
        useOwn();
        sync.run();
        if (server != null) {
            useServer(server);
        } else {
            sendToAll();
        }
    }

    /** Reads the settings file again, for operators who changed it while the server runs, and sends it out. */
    @SuppressWarnings("unchecked")
    public static void reload() throws ReflectiveOperationException {
        Field configs = ConfigManager.class.getDeclaredField("CONFIGS");
        configs.setAccessible(true);
        Configuration cfg = ((Map<String, Configuration>) configs.get(null))
                .get(new File(Loader.instance().getConfigDir(), Eternity.MODID + ".cfg").getAbsolutePath());
        if (cfg != null) {
            cfg.load();
        }
        ConfigManager.load(Eternity.MODID, Config.Type.INSTANCE);
        sendToAll();
    }

    /** To everyone on this side's server, if it runs one (a LAN game's guests). */
    private static void sendToAll() {
        if (net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance() != null) {
            EternityNetwork.sendToAll(new MsgConfig(write()));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EternityNetwork.send(new MsgConfig(write()), (EntityPlayerMP) event.player);
        }
    }
}
