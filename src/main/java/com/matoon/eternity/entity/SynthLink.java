package com.matoon.eternity.entity;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.block.TileSynthChamber;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.item.ItemSynthGlasses;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthMenu;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The link between a player's glasses ({@link ItemSynthGlasses}) and every synthezoid that answers to them, however
 * many. It remembers each one (where it was last, how it was) in the overworld's {@code eternity_synths}, so those out
 * of range still show, and acts for the screen ({@code client.gui.GuiSynthControl}): calling them back, telling them
 * to stay or follow, shutting them down. A dimension is kept as its number, written as a string ({@code "Dim"}).
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class SynthLink extends WorldSavedData {

    private static final String NAME = "eternity_synths";

    /** The last of each synthezoid seen: by its UUID. */
    private final Map<UUID, NBTTagCompound> known = new LinkedHashMap<>();

    public static final int OPEN = 0, RECALL = 1, RECALL_ALL = 2, SHUT_DOWN = 3, STAY = 4, FOLLOW = 5, FORGET = 6, PROJECT = 7, RENAME = 8, DOCK = 9, WAKE = 10;
    /** How long a name may be. */
    public static final int NAME_LENGTH = 24;

    public SynthLink() {
        super(NAME);
    }

    public SynthLink(String name) {
        super(name);
    }

    /** Whether there is a server with an overworld to keep the roster in. */
    private static boolean live() {
        return FMLCommonHandler.instance().getMinecraftServerInstance() != null && DimensionManager.getWorld(0) != null;
    }

    public static SynthLink get() {
        World overworld = DimensionManager.getWorld(0);
        MapStorage storage = overworld.getMapStorage();
        SynthLink data = (SynthLink) storage.getOrLoadData(SynthLink.class, NAME);
        if (data == null) {
            data = new SynthLink();
            storage.setData(NAME, data);
        }
        return data;
    }

    /** What it is now, written down: called every few seconds by every synthezoid, and as it unloads. */
    public static void remember(EntitySynthezoid synth) {
        if (synth.world.isRemote || !live()) {
            return;
        }
        SynthLink link = get();
        UUID controller = synth.getOwnerId();
        if (controller == null) {
            if (link.known.remove(synth.getUniqueID()) != null) {
                link.markDirty();
            }
            return;
        }
        NBTTagCompound t = new NBTTagCompound();
        t.setUniqueId("Controller", controller);
        t.setString("Variant", synth.getVariant().name());
        t.setFloat("Health", synth.getHealth());
        t.setFloat("Max", synth.getMaxHealth());
        t.setDouble("X", synth.posX);
        t.setDouble("Y", synth.posY);
        t.setDouble("Z", synth.posZ);
        t.setString("Dim", String.valueOf(synth.dimension));
        t.setBoolean("Offline", synth.isOffline());
        if (synth.hasCustomName()) {
            t.setString("Name", synth.getCustomNameTag());
        }
        BlockPos chamber = synth.dockedIn();
        if (chamber != null) {
            // Asleep in its chamber: where, since when, and how much it has to mend.
            t.setLong("Chamber", chamber.toLong());
            t.setLong("Since", synth.world.getTotalWorldTime());
        }
        link.known.put(synth.getUniqueID(), t);
        link.markDirty();
    }

    /** Gone for good: dead, blown apart. */
    public static void forget(EntitySynthezoid synth) {
        if (!synth.world.isRemote && live() && get().known.remove(synth.getUniqueID()) != null) {
            get().markDirty();
        }
    }

    /** Whether they wear the glasses (the helmet slot; there is no Curios here). */
    public static boolean wearsGlasses(EntityPlayerMP player) {
        return player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof ItemSynthGlasses;
    }

    /** How many answer to them. */
    public static int count(UUID controller) {
        if (!live()) {
            return 0;
        }
        int n = 0;
        for (NBTTagCompound t : get().known.values()) {
            if (t.hasUniqueId("Controller") && controller.equals(t.getUniqueId("Controller"))) {
                n++;
            }
        }
        return n;
    }

    /** The glasses' power: opens the link. */
    public static void open(EntityPlayerMP player) {
        open(player, -1);
    }

    /** A slot of the glasses' power: opens the link on the {@code slot}th of them (from 0; -1 for none in particular). */
    public static void open(EntityPlayerMP player, int slot) {
        if (!wearsGlasses(player)) {
            player.sendStatusMessage(red("You need the glasses on."), true);
            return;
        }
        MsgSynthMenu menu = menu(player, true);
        menu.focus = slot;
        EternityNetwork.send(menu, player);
    }

    /** Every second, while they wear the glasses, who answers to them: for the slots on the bar. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP
                && event.player.ticksExisted % 20 == 7 && wearsGlasses((EntityPlayerMP) event.player)) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            EternityNetwork.send(menu(player, false), player);
        }
    }

    private static List<EntitySynthezoid> loaded() {
        List<EntitySynthezoid> out = new ArrayList<>();
        for (WorldServer world : DimensionManager.getWorlds()) {
            for (Entity e : new ArrayList<>(world.loadedEntityList)) {
                if (e instanceof EntitySynthezoid && !e.isDead) {
                    out.add((EntitySynthezoid) e);
                }
            }
        }
        return out;
    }

    /**
     * Every synthezoid that answers to them: live where it is loaded, as last seen where it isn't. In the order they
     * were first linked, so each keeps its place, on the bar's slots as in the window.
     */
    public static MsgSynthMenu menu(EntityPlayerMP player, boolean open) {
        Map<UUID, EntitySynthezoid> live = new HashMap<>();
        for (EntitySynthezoid synth : loaded()) {
            if (player.getUniqueID().equals(synth.getOwnerId())) {
                live.put(synth.getUniqueID(), synth);
            }
        }
        for (EntitySynthezoid synth : live.values()) {
            remember(synth);
        }
        List<MsgSynthMenu.Entry> entries = new ArrayList<>();
        for (Map.Entry<UUID, NBTTagCompound> k : get().known.entrySet()) {
            NBTTagCompound t = k.getValue();
            if (!t.hasUniqueId("Controller") || !player.getUniqueID().equals(t.getUniqueId("Controller"))) {
                continue;
            }
            EntitySynthezoid synth = live.get(k.getKey());
            if (synth != null) {
                entries.add(entry(synth, player));
            } else {
                MsgSynthMenu.Entry e = new MsgSynthMenu.Entry();
                e.id = k.getKey();
                e.entityId = -1;
                e.variant = t.getString("Variant");
                e.health = t.getFloat("Health");
                e.maxHealth = t.getFloat("Max");
                e.x = t.getDouble("X");
                e.y = t.getDouble("Y");
                e.z = t.getDouble("Z");
                e.dim = t.getString("Dim");
                e.state = t.getBoolean("Offline") ? EntitySynthezoid.State.OFFLINE.ordinal() : EntitySynthezoid.State.IDLE.ordinal();
                e.loaded = false;
                e.name = t.getString("Name");
                if (t.hasKey("Chamber")) {
                    BlockPos at = BlockPos.fromLong(t.getLong("Chamber"));
                    e.docked = true;
                    e.charge = TileSynthChamber.charge(e.health, e.maxHealth, t.getLong("Since"), player.world.getTotalWorldTime());
                    e.x = at.getX() + 0.5D;
                    e.y = at.getY();
                    e.z = at.getZ() + 0.5D;
                }
                entries.add(e);
            }
        }
        return new MsgSynthMenu(open, entries);
    }

    private static MsgSynthMenu.Entry entry(EntitySynthezoid synth, EntityPlayerMP player) {
        MsgSynthMenu.Entry e = new MsgSynthMenu.Entry();
        e.id = synth.getUniqueID();
        e.entityId = synth.world == player.world ? synth.getEntityId() : -1;
        e.variant = synth.getVariant().name();
        e.health = synth.getHealth();
        e.maxHealth = synth.getMaxHealth();
        e.armor = synth.getTotalArmorValue();
        e.state = synth.getState().ordinal();
        e.staying = synth.isStaying();
        e.hasChip = synth.hasChip();
        e.stone = synth.getStone().isEmpty() ? "" : String.valueOf(synth.getStone().getItem().getRegistryName());
        e.mind = ItemMindChip.ownerName(synth.getMind());
        e.program = synth.programName();
        e.target = synth.getAttackTarget() == null ? "" : synth.getAttackTarget().getDisplayName().getUnformattedText();
        e.x = synth.posX;
        e.y = synth.posY;
        e.z = synth.posZ;
        e.dim = String.valueOf(synth.dimension);
        e.loaded = true;
        e.name = synth.hasCustomName() ? synth.getCustomNameTag() : "";
        e.projecting = synth.isProjecting();
        return e;
    }

    /** What the screen asks of one of them, or of all. */
    public static void act(EntityPlayerMP player, int action, @Nullable UUID id, String text) {
        if (!wearsGlasses(player)) {
            return;
        }
        if (action == WAKE && id != null) {
            wake(player, id);
            EternityNetwork.send(menu(player, false), player);
            return;
        }
        if (action == FORGET && id != null) {
            NBTTagCompound t = get().known.get(id);
            if (t != null && t.hasUniqueId("Controller") && player.getUniqueID().equals(t.getUniqueId("Controller"))) {
                get().known.remove(id);
                get().markDirty();
            }
        }
        for (EntitySynthezoid synth : loaded()) {
            if (!player.getUniqueID().equals(synth.getOwnerId())) {
                continue;
            }
            if (action == RECALL_ALL) {
                if (synth.world == player.world) {
                    synth.recall();
                }
                continue;
            }
            if (!synth.getUniqueID().equals(id)) {
                continue;
            }
            switch (action) {
                case RECALL:
                    if (synth.world == player.world) {
                        synth.recall();
                    } else {
                        player.sendStatusMessage(red("Too far: it is in another world."), true);
                    }
                    break;
                case SHUT_DOWN:
                    synth.shutDown();
                    break;
                case DOCK:
                    dock(player, synth);
                    break;
                case STAY:
                    synth.setStaying(true);
                    break;
                case FOLLOW:
                    synth.setStaying(false);
                    break;
                case PROJECT:
                    if (synth.isOffline()) {
                        player.sendStatusMessage(red("It is shut down."), true);
                    } else {
                        synth.setProjecting(!synth.isProjecting());
                    }
                    break;
                case RENAME: {
                    String name = text.trim();
                    if (name.length() > NAME_LENGTH) {
                        name = name.substring(0, NAME_LENGTH);
                    }
                    synth.setCustomNameTag(name);
                    remember(synth);
                    break;
                }
                default:
                    break;
            }
        }
        if (action != OPEN) {
            EternityNetwork.send(menu(player, false), player);
        }
    }

    /**
     * Wakes one asleep in its chamber, wherever the chamber is in their world (its chunk is loaded for it): it powers on
     * and comes to them.
     */
    private static void wake(EntityPlayerMP player, UUID id) {
        NBTTagCompound t = get().known.get(id);
        if (t == null || !t.hasKey("Chamber") || !t.hasUniqueId("Controller") || !player.getUniqueID().equals(t.getUniqueId("Controller"))) {
            return;
        }
        if (!t.getString("Dim").equals(String.valueOf(player.dimension))) {
            player.sendStatusMessage(red("Too far: its chamber is in another world."), true);
            return;
        }
        World world = player.world;
        BlockPos pos = BlockPos.fromLong(t.getLong("Chamber"));
        world.getChunk(pos);
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileSynthChamber && id.equals(((TileSynthChamber) tile).sleeperId())) {
            ((TileSynthChamber) tile).release(player);
        } else {
            // Its chamber is gone, and it with it.
            t.removeTag("Chamber");
            get().markDirty();
            player.sendStatusMessage(red("No answer: its chamber is gone."), true);
        }
    }

    /** Sends one to the nearest free chamber near it. */
    private static void dock(EntityPlayerMP player, EntitySynthezoid synth) {
        TileSynthChamber chamber = TileSynthChamber.nearestFree(synth.world, synth.getPositionVector(), 96.0D);
        if (chamber == null) {
            player.sendStatusMessage(red("No free chamber near it."), true);
        } else if (!synth.sendToChamber(chamber.getPos())) {
            player.sendStatusMessage(red("It can't go now."), true);
        }
    }

    private static TextComponentString red(String text) {
        TextComponentString c = new TextComponentString(text);
        c.getStyle().setColor(TextFormatting.RED);
        return c;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        known.clear();
        NBTTagList list = tag.getTagList("Synths", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            if (t.hasUniqueId("Id")) {
                known.put(t.getUniqueId("Id"), t);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<UUID, NBTTagCompound> k : known.entrySet()) {
            NBTTagCompound t = k.getValue().copy();
            t.setUniqueId("Id", k.getKey());
            list.appendTag(t);
        }
        tag.setTag("Synths", list);
        return tag;
    }
}
