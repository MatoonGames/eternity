package com.matoon.eternity.soul;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthEnergy;
import com.matoon.eternity.entity.SynthPlayer;
import com.matoon.eternity.entity.SynthSfx;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.item.ItemNeuralTransfer;
import com.matoon.eternity.world.Teleport;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketTitle;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minds copied and minds woken. Wearing the neural transfer device ({@link ItemNeuralTransfer}), right-click a chip and
 * it goes into the device; over {@code synthezoids.uploadSeconds} the device copies your mind onto it, then ejects it
 * to your hand as your Mind Chip ({@link ItemMindChip}).
 * <p>
 * A synthezoid built round someone's Mind Chip holds their mind. If they die while one is loaded, they don't: they wake
 * in it instead, wherever it is ({@code synthezoids.wakeInSynthezoid}), and live in its body ({@link Bodies}): flying,
 * unbreathing, with its stone in their brow. Dying in it, the body falls apart, and they wake in the next synthezoid
 * holding their mind, the nearest first; with none left they die as they would have.
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class MindUploads {

    public static final MindUploads INSTANCE = new MindUploads();

    /** Every loaded synthezoid that holds someone's mind, by whose. */
    private static final Map<UUID, Set<EntitySynthezoid>> SYNTHS = new ConcurrentHashMap<>();
    /** The upload each player's device is in the middle of: when its clock started, as on the device. */
    private static final Map<UUID, Long> UPLOADS = new ConcurrentHashMap<>();

    /** The look's keys that made the synthezoid that one mob in that one place, left off when someone wakes in it. */
    private static final String[] PLACE = {"Pos", "Motion", "Rotation", "UUIDMost", "UUIDLeast", "Passengers", "Leash", "Attributes",
            "ActiveEffects", "HandItems", "ArmorItems", "HandDropChances", "ArmorDropChances", "Health", "HurtTime", "HurtByTimestamp",
            "DeathTime", "FallDistance", "Fire", "Air", "OnGround", "Dimension", "PortalCooldown", "Invulnerable", "CustomName",
            "CustomNameVisible", "ForgeData", "ForgeCaps", "Tags", "Team", "AbsorptionAmount", "FallFlying", "Leashed", "PersistenceRequired",
            "CanPickUpLoot", "LeftHanded", "NoAI"};

    private MindUploads() {
    }

    public static void reset() {
        SYNTHS.clear();
        UPLOADS.clear();
    }

    public static void track(EntitySynthezoid synth) {
        UUID owner = synth.getMindId();
        if (owner != null) {
            SYNTHS.computeIfAbsent(owner, k -> ConcurrentHashMap.newKeySet()).add(synth);
        }
    }

    public static void untrack(EntitySynthezoid synth) {
        // Wherever it is: its chip may have changed since it was tracked.
        for (Set<EntitySynthezoid> set : SYNTHS.values()) {
            set.remove(synth);
        }
    }

    private static int uploadTicks() {
        return EternityConfig.synthezoids.uploadSeconds * 20;
    }

    // ------------------------------------------------------------------ copying a mind

    /** Right-clicking a chip with the device on: it goes into the device, and the reach plays. */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        EntityPlayer player = event.getEntityPlayer();
        ItemStack held = event.getItemStack();
        if (!ItemMindChip.isBrain(held) || player.isSpectator() || player instanceof FakePlayer || !com.matoon.eternity.EternityConfig.synthezoids.enabled) {
            return;
        }
        ItemStack device = ItemNeuralTransfer.worn(player);
        if (device.isEmpty() || ItemNeuralTransfer.loaded(device)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.util.EnumActionResult.SUCCESS);
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        long now = player.world.getTotalWorldTime();
        ItemNeuralTransfer.insert(device, held.splitStack(1), now, uploadTicks());
        UPLOADS.put(player.getUniqueID(), now);
        player.world.playSound(null, player.posX, player.posY + player.getEyeHeight(), player.posZ, SoundEvents.ITEM_ARMOR_EQUIP_IRON,
                SoundCategory.PLAYERS, 0.6F, 1.5F);
    }

    /** A device with a chip in it, on someone's head: the reach's sounds, then the device waking, then the copy. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP) || event.player instanceof FakePlayer) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        UUID id = player.getUniqueID();
        WorldServer world = player.getServerWorld();
        long now = world.getTotalWorldTime();
        ItemStack device = player.isEntityAlive() && !player.isSpectator() ? ItemNeuralTransfer.worn(player) : ItemStack.EMPTY;
        if (!ItemNeuralTransfer.loaded(device)) {
            Long was = UPLOADS.remove(id);
            if (was != null && now - was > ItemNeuralTransfer.READY) {
                player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Neural transfer interrupted"), true);
                world.playSound(null, player.posX, player.posY, player.posZ, SynthSfx.DEACTIVATE, SoundCategory.PLAYERS, 0.8F, 1.4F);
            }
            return;
        }
        long since = ItemNeuralTransfer.since(device);
        Long seen = UPLOADS.get(id);
        if (seen == null || seen != since) {
            // Put back on (or still on after the server came back): it wakes again and starts over.
            if (now - ItemNeuralTransfer.inserted(device) > ItemNeuralTransfer.LOWERED) {
                ItemNeuralTransfer.restart(device, now);
                since = ItemNeuralTransfer.since(device);
            }
            UPLOADS.put(id, since);
        }
        long reach = now - ItemNeuralTransfer.inserted(device), t = now - since;
        double hx = player.posX, hy = player.posY + player.getEyeHeight(), hz = player.posZ;
        if (reach == 4) {
            world.playSound(null, hx, hy, hz, SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.PLAYERS, 0.35F, 2.0F);
        } else if (reach == ItemNeuralTransfer.SEATED) {
            world.playSound(null, hx, hy, hz, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.PLAYERS, 0.5F, 1.8F);
            world.playSound(null, hx, hy, hz, SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.PLAYERS, 0.6F, 1.6F);
        }
        if (t == ItemNeuralTransfer.BOOT) {
            world.playSound(null, hx, hy, hz, SynthSfx.ACTIVATE, SoundCategory.PLAYERS, 0.7F, 1.7F);
        } else if (t == ItemNeuralTransfer.READY) {
            world.playSound(null, hx, hy, hz, SynthSfx.SELECT, SoundCategory.PLAYERS, 0.5F, 1.9F);
        }
        long done = t - ItemNeuralTransfer.READY;
        if (done <= 0) {
            return;
        }
        if (done % 40 == 0) {
            world.playSound(null, hx, hy, hz, SynthSfx.AMBIENT, SoundCategory.PLAYERS, 0.3F, 1.8F);
        }
        if (done < ItemNeuralTransfer.total(device)) {
            return;
        }
        // Done: the chip comes out, a Mind Chip, to the hand that put it in.
        UPLOADS.remove(id);
        ItemStack chip = ItemMindChip.withMind(ItemNeuralTransfer.take(device, now, true), player);
        if (player.getHeldItemMainhand().isEmpty()) {
            player.setHeldItem(EnumHand.MAIN_HAND, chip);
        } else {
            give(player, chip);
        }
        world.spawnParticle(EnumParticleTypes.END_ROD, hx, hy + 0.1D, hz, 24, 0.3D, 0.25D, 0.3D, 0.06D);
        world.playSound(null, hx, hy, hz, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.PLAYERS, 0.4F, 1.8F);
        world.playSound(null, hx, hy, hz, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7F, 1.6F);
        world.playSound(null, hx, hy, hz, SynthSfx.CONDUIT, SoundCategory.PLAYERS, 1.0F, 1.2F);
        player.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 80, 0, false, false));
        player.sendMessage(new TextComponentString(TextFormatting.DARK_AQUA + "Your mind is on the chip now. Set it in a synthezoid in the "
                + "Regeneration Cradle and it is yours; die while it lives, and you wake in it."));
    }

    private static void give(EntityPlayerMP player, ItemStack stack) {
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.dropItem(stack, false);
        }
    }

    // ------------------------------------------------------------------ waking in a synthezoid

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP) || event.getEntityLiving() instanceof FakePlayer) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
        NBTTagCompound look = Bodies.look(player);
        if (look != null) {
            // The body they were living in falls apart, and they are out of it.
            fallApart(player, look);
            Bodies.leave(player);
        }
        EntitySynthezoid next = EternityConfig.synthezoids.wakeInSynthezoid ? nearest(player) : null;
        if (next == null) {
            return;
        }
        event.setCanceled(true);
        wake(player, next);
    }

    /** The loaded synthezoid holding their mind nearest them: in their own dimension first, then any. */
    @Nullable
    private static EntitySynthezoid nearest(EntityPlayerMP player) {
        Set<EntitySynthezoid> set = SYNTHS.get(player.getUniqueID());
        if (set == null) {
            return null;
        }
        EntitySynthezoid best = null;
        double bestScore = Double.MAX_VALUE;
        for (EntitySynthezoid synth : set) {
            if (!synth.isEntityAlive() || synth.isDead) {
                continue;
            }
            double score = synth.getDistanceSq(player) + (synth.world == player.world ? 0.0D : 1.0E12D);
            if (score < bestScore) {
                bestScore = score;
                best = synth;
            }
        }
        return best;
    }

    /** A synthezoid body dying: its circuit, its brow's stone, its cells and part of its body fall where it was. */
    public static void fallApart(EntityPlayerMP player, NBTTagCompound look) {
        World world = player.world;
        Vec3d at = player.getPositionVector();
        for (String key : new String[]{"Chip", "Brain", SynthPlayer.BROW}) {
            if (look.getCompoundTag(key).hasKey("id")) {
                drop(world, at, new ItemStack(look.getCompoundTag(key)));
            }
            look.removeTag(key);
        }
        for (ItemStack stack : EntitySynthezoid.remains(SynthPlayer.variant(look))) {
            drop(world, at, stack);
        }
        SynthEnergy.spill(player, look, world, at);
        if (world instanceof WorldServer) {
            ((WorldServer) world).spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, at.x, at.y + 1.0D, at.z, 40, 0.4D, 0.6D, 0.4D, 0.2D);
            ((WorldServer) world).spawnParticle(EnumParticleTypes.SMOKE_LARGE, at.x, at.y + 1.0D, at.z, 15, 0.3D, 0.5D, 0.3D, 0.02D);
        }
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_IRONGOLEM_DEATH, SoundCategory.PLAYERS, 1.2F, 1.2F);
    }

    private static void drop(World world, Vec3d at, ItemStack stack) {
        if (!stack.isEmpty()) {
            EntityItem item = new EntityItem(world, at.x, at.y + 0.5D, at.z, stack);
            item.setDefaultPickupDelay();
            world.spawnEntity(item);
        }
    }

    /** The synthezoid's own save, less what made it that one mob in that one place: enough to draw it again as it was. */
    public static NBTTagCompound captureLook(EntitySynthezoid synth) {
        NBTTagCompound look = new NBTTagCompound();
        synth.writeToNBT(look);
        for (String key : PLACE) {
            look.removeTag(key);
        }
        return look;
    }

    /** They wake in it: its body is theirs, and its stone goes to their brow. */
    public static void wake(EntityPlayerMP player, EntitySynthezoid synth) {
        ItemStack stone = synth.takeStone();
        NBTTagCompound look = captureLook(synth);
        // Its name stays theirs to answer to: what they are called while they live in it.
        String title = synth.getVariant().title;
        look.setString(SynthPlayer.NAME, synth.hasCustomName() ? synth.getCustomNameTag() : title);
        int dim = synth.dimension;
        double x = synth.posX, y = synth.posY, z = synth.posZ;
        float yaw = synth.rotationYaw;
        synth.setDead();

        player.clearActivePotions();
        player.extinguish();
        player.setAir(300);
        player.fallDistance = 0F;
        player.motionX = player.motionY = player.motionZ = 0D;
        player.setHealth(1F);
        if (player.dimension != dim) {
            Teleport.player(player, dim, x, y, z, false);
        }
        player.connection.setPlayerLocation(x, y, z, yaw, player.rotationPitch);
        Bodies.enter(player, look);
        player.setHealth(player.getMaxHealth());
        player.addPotionEffect(new PotionEffect(MobEffects.RESISTANCE, 60, 4, false, false));
        if (!stone.isEmpty() && !SynthPlayer.setBrow(player, stone)) {
            give(player, stone);
        }

        WorldServer world = player.getServerWorld();
        world.spawnParticle(EnumParticleTypes.END_ROD, x, y + 1.0D, z, 40, 0.4D, 0.6D, 0.4D, 0.05D);
        world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, x, y + 1.0D, z, 30, 0.4D, 0.6D, 0.4D, 0.1D);
        world.playSound(null, x, y, z, SynthSfx.ACTIVATE, SoundCategory.PLAYERS, 1.5F, 1.2F);
        world.playSound(null, x, y, z, SynthSfx.CONDUIT, SoundCategory.PLAYERS, 1.0F, 1.0F);

        player.connection.sendPacket(new SPacketTitle(5, 60, 20));
        player.connection.sendPacket(new SPacketTitle(SPacketTitle.Type.SUBTITLE,
                new TextComponentString(TextFormatting.GRAY + "your mind wakes in " + TextFormatting.AQUA + title)));
        player.connection.sendPacket(new SPacketTitle(SPacketTitle.Type.TITLE, new TextComponentString(TextFormatting.AQUA + "ONLINE")));
        player.sendMessage(new TextComponentString(TextFormatting.DARK_AQUA + "You die, and wake in " + TextFormatting.AQUA + title
                + TextFormatting.DARK_AQUA + ", who held your mind."));
        for (String line : Bodies.traits()) {
            player.sendMessage(new TextComponentString(TextFormatting.GRAY + "  - " + line));
        }
        Bodies.sync(player, Bodies.FX_UPLOADED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UPLOADS.remove(event.player.getUniqueID());
    }
}
