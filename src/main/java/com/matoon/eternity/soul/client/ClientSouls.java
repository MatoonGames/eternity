package com.matoon.eternity.soul.client;

import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.network.MsgSynthBody;
import com.matoon.eternity.soul.Bodies;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The synthezoid bodies people live in, as this client has been told of them ({@link MsgSynthBody}, filed in
 * {@link Bodies#CLIENT}): each drawn as a synthezoid of its own (its "disguise", never in the world) posed as the player.
 * The synthezoid-only part of 1.20's souls: no ghosts, no undead bodies, no Soul Stone regrowth.
 */
@SideOnly(Side.CLIENT)
public final class ClientSouls {

    private static final Map<UUID, Soul> SOULS = new HashMap<>();
    /** Whose each disguise is. */
    private static final Map<EntityLivingBase, UUID> WEARERS = new IdentityHashMap<>();

    private ClientSouls() {
    }

    public static final class Soul {
        /** The body's look: its save, as the server keeps it on them. */
        public NBTTagCompound look = new NBTTagCompound();
        @Nullable
        EntitySynthezoid disguise;
    }

    /** What the server says of someone's body (already filed in {@link Bodies#CLIENT} by its handler). */
    public static void receive(MsgSynthBody message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.world == null) {
            return;
        }
        if (!message.inSynth) {
            Soul s = SOULS.remove(message.player);
            if (s != null && s.disguise != null) {
                WEARERS.remove(s.disguise);
            }
        } else {
            refresh(message.player, message.look);
        }
        EntityPlayer player = minecraft.world.getPlayerEntityByUUID(message.player);
        if (player != null) {
            // A synthezoid's name is theirs while they live in it (SynthPlayer.onNameFormat).
            player.refreshDisplayName();
        }
    }

    /** Their soul, its disguise remade if the look has changed. */
    @Nullable
    private static Soul refresh(UUID player, @Nullable NBTTagCompound look) {
        if (look == null) {
            Soul s = SOULS.remove(player);
            if (s != null && s.disguise != null) {
                WEARERS.remove(s.disguise);
            }
            return null;
        }
        Soul s = SOULS.computeIfAbsent(player, k -> new Soul());
        if (s.look != look && !s.look.equals(look)) {
            if (s.disguise != null) {
                WEARERS.remove(s.disguise);
                s.disguise = null;
            }
        }
        s.look = look;
        return s;
    }

    public static void clear() {
        SOULS.clear();
        WEARERS.clear();
    }

    /** Someone's soul, if they live in a synthezoid. */
    @Nullable
    public static Soul get(UUID player) {
        return refresh(player, Bodies.CLIENT.get(player));
    }

    @Nullable
    public static Soul self() {
        EntityPlayer player = Minecraft.getMinecraft().player;
        return player == null ? null : get(player.getUniqueID());
    }

    // ------------------------------------------------------------------ the disguise

    /** The synthezoid a player is drawn as, made as their body looked, or null if they are in their own. */
    @Nullable
    public static EntityLivingBase disguise(EntityPlayer player) {
        Soul s = get(player.getUniqueID());
        if (s == null) {
            return null;
        }
        if (s.disguise != null && s.disguise.world == player.world) {
            return s.disguise;
        }
        EntitySynthezoid synth = new EntitySynthezoid(player.world);
        try {
            synth.readEntityFromNBT(s.look);
        } catch (RuntimeException ignored) {
            // A look it can't wear: it is drawn as a plain one.
        }
        synth.setVariant(SynthPlayer.variant(s.look));
        synth.setNoAI(true);
        synth.settleSize();
        if (s.disguise != null) {
            WEARERS.remove(s.disguise);
        }
        s.disguise = synth;
        WEARERS.put(synth, player.getUniqueID());
        return synth;
    }

    /** The player a synthezoid being drawn is the disguise of, or null if it is one of its own. */
    @Nullable
    public static EntityPlayer wearer(Entity entity) {
        if (!(entity instanceof EntityLivingBase) || entity.isAddedToWorld() || Minecraft.getMinecraft().world == null) {
            return null;
        }
        UUID id = WEARERS.get(entity);
        return id == null ? null : Minecraft.getMinecraft().world.getPlayerEntityByUUID(id);
    }

    /** The disguise, standing as the player stands, moving as they move, holding and wearing what they do. */
    public static void pose(EntityLivingBase d, EntityPlayer p) {
        d.setPosition(p.posX, p.posY, p.posZ);
        d.prevPosX = p.prevPosX;
        d.prevPosY = p.prevPosY;
        d.prevPosZ = p.prevPosZ;
        d.lastTickPosX = p.lastTickPosX;
        d.lastTickPosY = p.lastTickPosY;
        d.lastTickPosZ = p.lastTickPosZ;
        d.rotationYaw = p.rotationYaw;
        d.prevRotationYaw = p.prevRotationYaw;
        d.rotationPitch = p.rotationPitch;
        d.prevRotationPitch = p.prevRotationPitch;
        d.renderYawOffset = p.renderYawOffset;
        d.prevRenderYawOffset = p.prevRenderYawOffset;
        d.rotationYawHead = p.rotationYawHead;
        d.prevRotationYawHead = p.prevRotationYawHead;
        d.ticksExisted = p.ticksExisted;
        d.isSwingInProgress = p.isSwingInProgress;
        d.swingProgressInt = p.swingProgressInt;
        d.swingingHand = p.swingingHand;
        d.swingProgress = p.swingProgress;
        d.prevSwingProgress = p.prevSwingProgress;
        d.limbSwing = p.limbSwing;
        d.limbSwingAmount = p.limbSwingAmount;
        d.prevLimbSwingAmount = p.prevLimbSwingAmount;
        d.hurtTime = p.hurtTime;
        d.maxHurtTime = p.maxHurtTime;
        d.deathTime = p.deathTime;
        d.onGround = p.onGround;
        d.setSneaking(p.isSneaking());
        d.setSprinting(p.isSprinting());
        d.setInvisible(p.isInvisible());
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack want = p.getItemStackFromSlot(slot);
            if (!ItemStack.areItemStacksEqual(d.getItemStackFromSlot(slot), want)) {
                d.setItemStackToSlot(slot, want.copy());
            }
        }
        if (d instanceof EntitySynthezoid) {
            // Its stone is the one they wear on their brow (the socket, or a helmet): set in its brow, its light.
            ((EntitySynthezoid) d).wornStone = SynthPlayer.stoneStack(p);
            ((EntitySynthezoid) d).setLeftHanded(p.getPrimaryHand() == net.minecraft.util.EnumHandSide.LEFT);
        }
        if (p != Minecraft.getMinecraft().getRenderViewEntity()) {
            String name = p.getDisplayName().getFormattedText();
            if (!name.equals(d.getCustomNameTag())) {
                d.setCustomNameTag(name);
            }
            d.setAlwaysRenderNameTag(!p.isSneaking());
        } else {
            d.setAlwaysRenderNameTag(false);
        }
    }
}
