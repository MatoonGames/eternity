package com.matoon.eternity.soul;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthBody;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.StartTracking;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A player living in a synthezoid's body (the slim, synthezoid-only 1.12 form of 1.20's {@code soul.Bodies} and
 * {@code Souls}: no ghosts, no undead). The body's look (the synthezoid's own save, less where it was, plus what living
 * in it adds: {@code SynthName}, {@code Phasing}, {@code Dense}, {@code Projecting}, {@code ProjectAs},
 * {@code HideArmor}, {@code HideProjectionArmor}, {@code ClassicLook}, {@code SolarWorn}, {@code Reserve},
 * {@code Cells}, {@code Brow} ...) is kept in the player's persisted NBT ({@value #TAG}), so it outlasts a relog and
 * goes with them; its presence is what being in one means.
 * <p>
 * The body's stats replace the player's ({@link SynthPlayer#STATS}); its powers come through
 * {@code ability.SynthAbilities}; its hitbox and eyes are a synthezoid's (0.6 x 1.95, set after vanilla sizes the player
 * each tick, on both sides). The clients are told through {@link MsgSynthBody}, kept in {@link #CLIENT}.
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class Bodies {

    /** In the player's persisted NBT: the look of the synthezoid they live in. */
    public static final String TAG = "EternitySynthBody";
    /** What a {@link MsgSynthBody} shows: nothing, or a mind waking in a synthezoid. */
    public static final byte FX_NONE = 0, FX_UPLOADED = 4;
    /** A synthezoid's size, standing; crouching it is {@link #CROUCH} of it. */
    public static final float WIDTH = 0.6F, HEIGHT = 1.95F, CROUCH = 1.5F / 1.8F;

    /** On the client: who lives in a synthezoid, and how it looks. */
    public static final Map<UUID, NBTTagCompound> CLIENT = new ConcurrentHashMap<>();

    // The body's stats, as modifiers on the player's own: health, armour, toughness, attack (1.20's ids).
    private static final IAttribute[] STATS = {SharedMonsterAttributes.MAX_HEALTH, SharedMonsterAttributes.ARMOR,
            SharedMonsterAttributes.ARMOR_TOUGHNESS, SharedMonsterAttributes.ATTACK_DAMAGE};
    private static final double[] PLAYER = {20.0D, 0.0D, 0.0D, 1.0D};
    private static final UUID[] IDS = {UUID.fromString("0b5e1a8e-3c21-4f7a-9a61-5f2d8c1e7a01"), UUID.fromString("0b5e1a8e-3c21-4f7a-9a61-5f2d8c1e7a02"),
            UUID.fromString("0b5e1a8e-3c21-4f7a-9a61-5f2d8c1e7a03"), UUID.fromString("0b5e1a8e-3c21-4f7a-9a61-5f2d8c1e7a04")};

    private Bodies() {
    }

    // ------------------------------------------------------------------ who is in one

    private static NBTTagCompound persisted(EntityPlayer player) {
        NBTTagCompound entity = player.getEntityData();
        if (!entity.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) {
            entity.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return entity.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    /** Whether they live in a synthezoid. Either side (the client by what it was last told). */
    public static boolean inSynth(@Nullable Entity entity) {
        return look(entity) != null;
    }

    /** The look of the synthezoid they live in (the live tag: changes to it are kept), or null. Either side. */
    @Nullable
    public static NBTTagCompound look(@Nullable Entity entity) {
        if (!(entity instanceof EntityPlayer)) {
            return null;
        }
        if (entity.world != null && entity.world.isRemote) {
            return CLIENT.get(entity.getUniqueID());
        }
        NBTTagCompound data = persisted((EntityPlayer) entity);
        return data.hasKey(TAG, 10) ? data.getCompoundTag(TAG) : null;
    }

    /** They take the body: its look becomes theirs, its stats and powers with it. */
    public static void enter(EntityPlayerMP player, NBTTagCompound look) {
        persisted(player).setTag(TAG, look);
        refresh(player);
    }

    /** They leave the body (alive or dead), and are their own again. */
    public static void leave(EntityPlayerMP player) {
        if (persisted(player).hasKey(TAG)) {
            SynthEnergy.forget(player);
            persisted(player).removeTag(TAG);
        }
        refresh(player);
    }

    // ------------------------------------------------------------------ telling the clients

    /** Their body, to them and everyone who can see them. */
    public static void sync(EntityPlayerMP player, byte fx) {
        MsgSynthBody message = message(player, fx);
        EternityNetwork.send(message, player);
        EternityNetwork.CHANNEL.sendToAllTracking(message, player);
    }

    private static MsgSynthBody message(EntityPlayerMP player, byte fx) {
        NBTTagCompound look = look(player);
        return new MsgSynthBody(player.getUniqueID(), player.getEntityId(), look != null, look == null ? new NBTTagCompound() : look, fx);
    }

    /** On the client: what the server says of someone's body. */
    public static void received(MsgSynthBody message) {
        if (message.inSynth) {
            CLIENT.put(message.player, message.look);
        } else {
            CLIENT.remove(message.player);
        }
    }

    // ------------------------------------------------------------------ the body's stats

    /** Their body's stats and powers in place of their own, or their own back. */
    public static void refresh(EntityPlayerMP player) {
        boolean synth = inSynth(player);
        for (int i = 0; i < STATS.length; i++) {
            set(player, STATS[i], IDS[i], synth ? SynthPlayer.STATS[i] - PLAYER[i] : 0.0D);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        SynthPlayer.powers(player, synth);
        player.refreshDisplayName();
        sync(player, FX_NONE);
    }

    private static void set(EntityPlayerMP player, IAttribute attribute, UUID id, double amount) {
        IAttributeInstance inst = player.getEntityAttribute(attribute);
        if (inst == null) {
            return;
        }
        AttributeModifier current = inst.getModifier(id);
        if (current != null && current.getAmount() == amount) {
            return;
        }
        if (current != null) {
            inst.removeModifier(id);
        }
        if (amount != 0.0D) {
            inst.applyModifier(new AttributeModifier(id, "eternity.body", amount, 0).setSaved(false));
        }
    }

    /** What the body brings, to tell them as they wake in it. */
    public static List<String> traits() {
        List<String> out = new ArrayList<>();
        out.add("A synthetic body: vibranium, not flesh");
        out.add("You fly, and never need to breathe or eat");
        out.add("A stone set in your brow lends you its powers (wear it, or set it from your power menu)");
        return out;
    }

    // ------------------------------------------------------------------ the events

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        EntityPlayer player = event.player;
        if (!inSynth(player)) {
            if (player.eyeHeight != player.getDefaultEyeHeight() && !player.isPlayerSleeping()) {
                player.eyeHeight = player.getDefaultEyeHeight();
            }
            return;
        }
        size(player);
        if (player instanceof EntityPlayerMP && !(player instanceof FakePlayer) && player.isEntityAlive()) {
            EntityPlayerMP server = (EntityPlayerMP) player;
            // A synthezoid doesn't breathe.
            server.setAir(300);
            SynthPlayer.tick(server);
        }
    }

    /**
     * A synthezoid's size: vanilla has just sized the player (EntityPlayer#updateSize ends in the post-tick event), so it
     * is set again here, where nothing moves them before the next tick sizes them again.
     */
    private static void size(EntityPlayer player) {
        if (player.isPlayerSleeping() || player.isElytraFlying()) {
            return;
        }
        float height = player.isSneaking() ? HEIGHT * CROUCH : HEIGHT;
        if (player.height != height || player.width != WIDTH) {
            AxisAlignedBB box = player.getEntityBoundingBox();
            AxisAlignedBB grown = new AxisAlignedBB(box.minX, box.minY, box.minZ, box.minX + WIDTH, box.minY + height, box.minZ + WIDTH);
            if (!player.world.collidesWithAnyBlock(grown) || player.noClip) {
                // As Entity#setSize does it, from the box's corner.
                player.width = WIDTH;
                player.height = height;
                player.setEntityBoundingBox(grown);
            }
        }
        // EntityPlayer#getEyeHeight takes 0.08 off crouching itself.
        player.eyeHeight = HEIGHT * 0.88F;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            refresh((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            SynthEnergy.forget((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            refresh((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            refresh((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(StartTracking event) {
        if (event.getTarget() instanceof EntityPlayerMP && event.getEntityPlayer() instanceof EntityPlayerMP && inSynth(event.getTarget())) {
            EternityNetwork.send(message((EntityPlayerMP) event.getTarget(), FX_NONE), (EntityPlayerMP) event.getEntityPlayer());
        }
    }

    /** Every blow a synthezoid strikes draws on its power. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        Entity source = event.getSource().getTrueSource();
        if (source instanceof EntityPlayerMP && event.getSource().getImmediateSource() == source && inSynth(source)) {
            SynthEnergy.drain((EntityPlayerMP) source, SynthEnergy.MELEE);
        }
    }
}
