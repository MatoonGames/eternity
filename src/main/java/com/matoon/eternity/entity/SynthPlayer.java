package com.matoon.eternity.entity;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.item.ItemSolarGem;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgSynthSelf;
import com.matoon.eternity.network.MsgTribunalFx;
import com.matoon.eternity.soul.Bodies;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.DamageSource;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Someone living in a synthezoid ({@link com.matoon.eternity.soul.MindUploads}): the body's powers, as Lucraft abilities
 * held as long as they are in it ({@code ability.SynthAbilities}). Its beam, from their brow where they look, as the
 * synthezoids' own (a moment's charge, then as long as it is held and there is power for it, {@link SynthEnergy}; the
 * Power Stone's unstable and far harder); their human projection, put on and dropped, in their own face or whoever's
 * they choose; flight; a vibranium body's health and armour ({@link #STATS}, and {@link SynthArmor} against common
 * weapons); and the name they answer to while they live in it ({@link #NAME}), theirs to change from their power menu.
 * <p>
 * Their brow: a stone (or the Solar Gem) worn as a helmet, or set in the brow socket the body keeps in its look
 * ({@link #BROW}), installed and taken out from the power menu ({@link MsgSynthSelf#INSTALL} / {@link MsgSynthSelf#EJECT}
 * with {@link MsgSynthSelf#BROW_BAY}).
 */
@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class SynthPlayer {

    /** In their body's look: the name they answer to, and whose face their projection wears (empty: their own). */
    public static final String NAME = "SynthName", PROJECT_AS = "ProjectAs";
    /** In their body's look: their armour hidden on the body they are drawn as, and on their human projection. */
    public static final String HIDE_ARMOR = "HideArmor", HIDE_PROJECTION_ARMOR = "HideProjectionArmor";
    /** Set when someone wearing the Solar Gem would rather keep their body's own look than New Vision's. */
    public static final String CLASSIC_LOOK = "ClassicLook";
    /** Set while the Solar Gem is in their brow, to know when it was put on. */
    public static final String SOLAR_WORN = "SolarWorn";
    /** Whether the human projection is up (the body's own state, as EntitySynthezoid's). */
    public static final String PROJECTING = "Projecting";
    /** In their body's look: the stone or gem set in the brow socket (an item stack's NBT). */
    public static final String BROW = "Brow";
    public static final int NAME_LENGTH = 24;
    /** Health, armour, toughness and attack: a vibranium body's, in place of the player's ({@link Bodies#refresh}). */
    public static final double[] STATS = {120.0D, 20.0D, 12.0D, 9.0D};
    private static final UUID KNOCKBACK = UUID.fromString("0b5e1a8e-3c21-4f7a-9a61-5f2d8c1e7a11");
    /** The charge before the beam, in ticks. */
    private static final int CHARGE = 8;
    /** A tap's burst, in ticks; how long the Power Stone's must burn to end in a blast. */
    private static final int MIN_FIRE = 6, POWER_BURST_AFTER = 12;

    /** Who is firing: the tick of it they are in (counting up from -CHARGE), and whether they still hold it (1). */
    private static final Map<UUID, int[]> FIRING = new HashMap<>();

    private SynthPlayer() {
    }

    public static boolean inSynth(EntityPlayer player) {
        return Bodies.inSynth(player);
    }

    /** Their powers follow their body: given with a synthezoid's, taken with it ({@link Bodies#refresh}). */
    public static void powers(EntityPlayerMP player, boolean synth) {
        if (!synth) {
            FIRING.remove(player.getUniqueID());
            SynthDensity.reset(player);
            player.removeTag(SynthEnergy.OFFLINE_TAG);
        }
        IAttributeInstance knockback = player.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.removeModifier(KNOCKBACK);
            if (synth) {
                knockback.applyModifier(new AttributeModifier(KNOCKBACK, "Synthezoid body", 0.8D, 0).setSaved(false));
            }
        }
        if (synth) {
            NBTTagCompound look = Bodies.look(player);
            if (look != null && look.getString(NAME).isEmpty()) {
                // Woken in it before it kept its name: it goes by its kind's.
                look.setString(NAME, variant(look).title);
            }
            sync(player, false);
        }
    }

    /** The body's kind, from its look. */
    public static EntitySynthezoid.Variant variant(NBTTagCompound look) {
        try {
            return EntitySynthezoid.Variant.valueOf(look.getString("Variant"));
        } catch (IllegalArgumentException e) {
            return EntitySynthezoid.Variant.VISION;
        }
    }

    // ------------------------------------------------------------------ power

    /** What they are, as their power menu and their HUD show it ({@link MsgSynthSelf}). */
    public static void sync(EntityPlayerMP player, boolean open) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return;
        }
        EnumInfinityStone stone = stone(player);
        ItemStack[] cells = new ItemStack[SynthEnergy.CELLS];
        long[] energy = SynthEnergy.readout(player, cells);
        MsgSynthSelf message = new MsgSynthSelf(energy, cells, look.getString(NAME), look.getString(PROJECT_AS),
                look.getBoolean(PROJECTING), stone != null ? stone.name() : solar(player) ? "SOLAR" : "", look.getString("Variant"),
                !look.getBoolean(HIDE_ARMOR), !look.getBoolean(HIDE_PROJECTION_ARMOR), !look.getBoolean(CLASSIC_LOOK));
        message.brow = browStack(look);
        message.open = open;
        EternityNetwork.send(message, player);
    }

    /** The menu ability: their power menu opens (a screen of its own in 1.12; the 1.20 powers-screen tab). */
    public static void openMenu(EntityPlayerMP player) {
        if (inSynth(player)) {
            sync(player, true);
        }
    }

    /** What they ask of themselves from their power menu. */
    public static void act(EntityPlayerMP player, int action, String text) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return;
        }
        String clean = ChatAllowedCharacters.filterAllowedCharacters(text).trim();
        if (clean.length() > NAME_LENGTH) {
            clean = clean.substring(0, NAME_LENGTH);
        }
        switch (action) {
            case MsgSynthSelf.RENAME:
                if (clean.isEmpty() || clean.equals(look.getString(NAME))) {
                    break;
                }
                look.setString(NAME, clean);
                player.refreshDisplayName();
                sound(player, SynthSfx.CHIME, 1F, 1.4F);
                Bodies.sync(player, Bodies.FX_NONE);
                break;
            case MsgSynthSelf.PROJECT_AS:
                // A player's name, as Minecraft allows them (the client looks up their face); empty, their own.
                if (!clean.matches("[A-Za-z0-9_]{0,16}") || clean.equalsIgnoreCase(player.getGameProfile().getName())) {
                    clean = clean.matches("[A-Za-z0-9_]{0,16}") ? "" : look.getString(PROJECT_AS);
                }
                if (clean.equals(look.getString(PROJECT_AS))) {
                    break;
                }
                look.setString(PROJECT_AS, clean);
                if (look.getBoolean(PROJECTING)) {
                    // The face changing over: the projection drops, and takes the new one.
                    Vec3d c = player.getPositionVector().add(0D, 1D, 0D);
                    fx(player, MsgTribunalFx.SYNTH_PROJECT, c, 1D, 0D, 0D, 20);
                }
                sound(player, SynthSfx.SELECT, 1F, 1.3F);
                Bodies.sync(player, Bodies.FX_NONE);
                break;
            case MsgSynthSelf.PROJECT:
                toggleProjection(player);
                break;
            case MsgSynthSelf.INSTALL: {
                int slot = number(text);
                ItemStack stack = slot >= 0 && slot < player.inventory.getSizeInventory() ? player.inventory.getStackInSlot(slot) : ItemStack.EMPTY;
                if (browGem(stack)) {
                    installBrow(player, slot);
                } else {
                    SynthEnergy.install(player, slot);
                }
                break;
            }
            case MsgSynthSelf.EJECT: {
                int bay = number(text);
                if (bay == MsgSynthSelf.BROW_BAY) {
                    ejectBrow(player);
                } else {
                    SynthEnergy.eject(player, bay);
                }
                break;
            }
            case MsgSynthSelf.ARMOR_BODY:
            case MsgSynthSelf.ARMOR_PROJECTION: {
                // What they wear, shown on the body they are drawn as, or on the face they project, or not.
                String key = action == MsgSynthSelf.ARMOR_BODY ? HIDE_ARMOR : HIDE_PROJECTION_ARMOR;
                look.setBoolean(key, !look.getBoolean(key));
                sound(player, SynthSfx.HEAVY_EQUIP, 0.6F, look.getBoolean(key) ? 0.8F : 1.2F);
                Bodies.sync(player, Bodies.FX_NONE);
                break;
            }
            case MsgSynthSelf.LOOK:
                // New Vision's look while the Solar Gem is in their brow, or their body's own.
                look.setBoolean(CLASSIC_LOOK, !look.getBoolean(CLASSIC_LOOK));
                if (solar(player)) {
                    restyle(player, !look.getBoolean(CLASSIC_LOOK));
                }
                Bodies.sync(player, Bodies.FX_NONE);
                break;
            default:
                break;
        }
        sync(player, false);
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Their name, wherever it is shown (over their head, in chat), is its name while they live in it. */
    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        String name = displayName(event.getEntityPlayer());
        if (name != null) {
            event.setDisplayname(name);
        }
    }

    /** What their name is shown as while they live in a synthezoid: its name. Either side. */
    @Nullable
    public static String displayName(EntityPlayer player) {
        NBTTagCompound look = Bodies.look(player);
        return look == null || look.getString(NAME).isEmpty() ? null : look.getString(NAME);
    }

    // ------------------------------------------------------------------ the brow socket

    /** The stack in the brow socket, from a look; empty if none. */
    public static ItemStack browStack(@Nullable NBTTagCompound look) {
        return look != null && look.hasKey(BROW, 10) ? new ItemStack(look.getCompoundTag(BROW)) : ItemStack.EMPTY;
    }

    /** Sets the stone or gem in that inventory slot in their brow socket (one already there comes back to them). */
    public static void installBrow(EntityPlayerMP player, int slot) {
        NBTTagCompound look = Bodies.look(player);
        ItemStack stack = player.inventory.getStackInSlot(slot);
        if (look == null || !browGem(stack)) {
            return;
        }
        ItemStack old = browStack(look);
        look.setTag(BROW, stack.splitStack(1).writeToNBT(new NBTTagCompound()));
        player.inventory.markDirty();
        if (!old.isEmpty() && !player.inventory.addItemStackToInventory(old)) {
            player.dropItem(old, false);
        }
        sound(player, SynthSfx.HEAVY_EQUIP, 1F, 1.3F);
        sound(player, SynthSfx.CHIME, 1.2F, 0.8F);
        Bodies.sync(player, Bodies.FX_NONE);
    }

    /** Sets a stone or gem straight into their brow socket (waking in a body with one); false if the socket is taken. */
    public static boolean setBrow(EntityPlayerMP player, ItemStack stone) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null || !browStack(look).isEmpty() || !browGem(stone)) {
            return false;
        }
        look.setTag(BROW, stone.writeToNBT(new NBTTagCompound()));
        Bodies.sync(player, Bodies.FX_NONE);
        return true;
    }

    /** Takes the stone or gem out of their brow socket, back to them. */
    public static void ejectBrow(EntityPlayerMP player) {
        NBTTagCompound look = Bodies.look(player);
        ItemStack old = browStack(look);
        if (old.isEmpty()) {
            return;
        }
        look.removeTag(BROW);
        if (!player.inventory.addItemStackToInventory(old)) {
            player.dropItem(old, false);
        }
        sound(player, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 1F, 0.8F);
        Bodies.sync(player, Bodies.FX_NONE);
    }

    // ------------------------------------------------------------------ the beam

    /** The beam ability's key going down: the charge begins. */
    public static void fire(EntityPlayerMP player) {
        int[] firing = FIRING.get(player.getUniqueID());
        if (firing != null) {
            firing[1] = 1;
            return;
        }
        if (!inSynth(player)) {
            return;
        }
        if (player.getTags().contains(SynthEnergy.OFFLINE_TAG) || !SynthEnergy.afford(player, SynthEnergy.BEAM_START)) {
            // Not enough in it: a sputter at the brow.
            sound(player, SynthSfx.DEACTIVATE, 0.8F, 1.8F);
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Not enough power"), true);
            return;
        }
        SynthEnergy.drain(player, SynthEnergy.BEAM_START);
        FIRING.put(player.getUniqueID(), new int[]{-CHARGE, 1});
        setProjecting(player, false);
        fx(player, MsgTribunalFx.SYNTH_CHARGE, brow(player), 1.6D, 0D, 0D, CHARGE);
        sound(player, SynthSfx.SELECT, 1.5F, 1.6F);
    }

    /** The key coming up: the beam stops (once a tap's burst of it has gone out). */
    public static void release(EntityPlayerMP player) {
        int[] firing = FIRING.get(player.getUniqueID());
        if (firing != null) {
            firing[1] = 0;
        }
    }

    /** Every tick in the body: power, density, the gem's look, and the beam if it is firing. */
    public static void tick(EntityPlayerMP player) {
        // It doesn't eat: never hungry, never fed (SynthArmor turns food away). It mends itself slowly instead, as a
        // full stomach would, but with nothing stored up to mend it fast.
        player.getFoodStats().setFoodLevel(20);
        player.getFoodStats().setFoodSaturationLevel(0F);
        SynthEnergy.tick(player);
        SynthDensity.tick(player);
        solarLook(player);
        if (SynthEnergy.flying(player)) {
            // Taking off is using it too: the face drops.
            reveal(player);
        }
        int[] firing = FIRING.get(player.getUniqueID());
        if (firing == null) {
            return;
        }
        EnumInfinityStone stone = stone(player);
        boolean power = stone == EnumInfinityStone.POWER;
        int t = ++firing[0];
        if (t <= 0) {
            return;
        }
        if (!player.isEntityAlive() || !inSynth(player)) {
            FIRING.remove(player.getUniqueID());
            return;
        }
        // Drawn on while it burns; let go of, or run dry, it stops.
        boolean dry = !SynthEnergy.drain(player, SynthEnergy.BEAM);
        boolean last = dry || firing[1] == 0 && t >= MIN_FIRE;
        if (dry) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Power spent"), true);
            sound(player, SynthSfx.DEACTIVATE, 1F, 1.2F);
        }
        Vec3d from = brow(player);
        Vec3d dir = player.getLookVec();
        if (power) {
            dir = SynthBeam.wander(dir, player.getRNG(), t);
        }
        SynthBeam.Hit hit = SynthBeam.trace(player.world, player, from, dir, e -> victim(player, e));
        Vec3d end = hit.end();
        // Its time on the wire (under UNSTABLE's bit) runs on past the swell, round and round, however long it is held.
        int phase = t < 1024 ? t : 512 + (t & 511);
        fx(player, MsgTribunalFx.SYNTH_BEAM, from, end.x, end.y, end.z, phase | (power ? MsgTribunalFx.UNSTABLE : 0));
        if (t == 1 && power) {
            sound(player, SoundEvents.ENTITY_LIGHTNING_IMPACT, 1.5F, 1.4F);
        }
        if (power && t % 3 == 0 && player.getRNG().nextInt(3) > 0) {
            sound(player, SoundEvents.ENTITY_LIGHTNING_IMPACT, 0.5F + player.getRNG().nextFloat() * 0.4F, 1.6F + player.getRNG().nextFloat() * 0.4F);
        }
        // What pours out of it pushes them back.
        Vec3d back = dir.scale(power ? -0.04D : -0.02D);
        player.addVelocity(back.x, back.y * 0.3D, back.z);
        player.velocityChanged = true;
        EntityLivingBase struck = hit.struck();
        if (t % 8 == 0 && struck == null && player.getRNG().nextInt(3) == 0) {
            SynthBeam.scorch(player.world, player, from, end);
        }
        if (t % 4 == 0 && struck != null) {
            burn(player, struck, 3.0F * SynthBeam.strength(stone, solar(player)));
            gift(player, struck, stone);
        }
        if (power && t % 4 == 2) {
            for (EntityLivingBase near : SynthBeam.near(player.world, player, from, end, 1.8D, e -> victim(player, e))) {
                if (near != struck) {
                    burn(player, near, 3.0F);
                    near.setFire(2);
                }
            }
        }
        if (last) {
            FIRING.remove(player.getUniqueID());
            if (power && t >= POWER_BURST_AFTER) {
                // The Power Stone's ends as it always does: in a blast where it was burning.
                fx(player, MsgTribunalFx.SYNTH_BURST, end, 4.5D, 0D, 0D, 18);
                player.world.newExplosion(player, end.x, end.y, end.z, 2.2F, false, false);
                sound(player, SoundEvents.ENTITY_LIGHTNING_THUNDER, 2F, 1.3F);
            }
        }
    }

    /** Whether they are pouring the beam (charging or burning). */
    public static boolean firing(EntityPlayer player) {
        return FIRING.containsKey(player.getUniqueID());
    }

    /** Anything living but themselves and what answers to them. */
    static boolean victim(EntityPlayerMP player, EntityLivingBase e) {
        if (e == player) {
            return false;
        }
        if (e instanceof EntitySynthezoid) {
            EntitySynthezoid synth = (EntitySynthezoid) e;
            if (player.getUniqueID().equals(synth.getOwnerId()) || player.getUniqueID().equals(synth.getMindId())) {
                return false;
            }
        }
        if (e instanceof IEntityOwnable && player.getUniqueID().equals(((IEntityOwnable) e).getOwnerId())) {
            return false;
        }
        if (e instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) e;
            return !p.isSpectator() && !p.isCreative() && player.canAttackPlayer(p);
        }
        return true;
    }

    private static void burn(EntityPlayerMP player, EntityLivingBase victim, float amount) {
        victim.hurtResistantTime = 0;
        victim.attackEntityFrom(DamageSource.causeIndirectMagicDamage(player, player), amount);
    }

    /** Each stone's gift, on every hit of the beam, as the synthezoids' own. */
    private static void gift(EntityPlayerMP player, EntityLivingBase victim, @Nullable EnumInfinityStone stone) {
        if (stone == null) {
            return;
        }
        switch (stone) {
            case TIME:
                victim.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 60, 3));
                break;
            case REALITY:
                victim.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 60, 0));
                victim.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 120, 0));
                break;
            case SOUL:
                player.heal(1.0F);
                break;
            case MIND:
                victim.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 100, 1));
                break;
            default:
                break;
        }
    }

    /** The stone in their brow (worn as a helmet, or in the brow socket). On either side. */
    @Nullable
    public static EnumInfinityStone stone(EntityPlayer player) {
        ItemStack stack = stoneStack(player);
        return stack.getItem() instanceof ItemInfinityStone ? ((ItemInfinityStone) stack.getItem()).getType() : null;
    }

    /** Whether the Solar Gem is what is set in their brow. On either side. */
    public static boolean solar(EntityPlayer player) {
        return ItemSolarGem.is(stoneStack(player));
    }

    /** Whether something can be set in a synthezoid's brow: an Infinity Stone, or the Solar Gem. */
    public static boolean browGem(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ItemInfinityStone || ItemSolarGem.is(stack));
    }

    /** That stone (or the Solar Gem): worn on the head first, else the brow socket's (empty if none). */
    public static ItemStack stoneStack(EntityPlayer player) {
        ItemStack helmet = player.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        if (browGem(helmet)) {
            return helmet;
        }
        return browStack(Bodies.look(player));
    }

    private static Vec3d brow(EntityPlayerMP player) {
        return player.getPositionEyes(1F).add(player.getLookVec().scale(0.3D)).add(0D, 0.1D, 0D);
    }

    // ------------------------------------------------------------------ the human projection

    /** The projection ability: puts their human face on, or drops it. */
    public static void toggleProjection(EntityPlayerMP player) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return;
        }
        boolean on = !look.getBoolean(PROJECTING);
        if (on && (SynthEnergy.flying(player) || SynthDensity.mode(player) != SynthDensity.Mode.SOLID)) {
            // Any of its powers in use shows what it is: the face only goes on over a body at rest.
            sound(player, SynthSfx.DEACTIVATE, 0.8F, 1.8F);
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + (SynthEnergy.flying(player) ? "Land first" : "Become solid first")), true);
            return;
        }
        setProjecting(player, on);
    }

    /** Any power used: the human face drops and the body shows. */
    public static void reveal(EntityPlayerMP player) {
        setProjecting(player, false);
    }

    private static void setProjecting(EntityPlayerMP player, boolean on) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null || look.getBoolean(PROJECTING) == on) {
            return;
        }
        // It is the body's own state (EntitySynthezoid "Projecting"): the body they are drawn as wears it.
        look.setBoolean(PROJECTING, on);
        Vec3d c = player.getPositionVector().add(0D, 1D, 0D);
        fx(player, MsgTribunalFx.SYNTH_PROJECT, c, on ? 1D : 0D, 0D, 0D, 20);
        sound(player, SynthSfx.SELECT, 1.2F, on ? 1.5F : 1.1F);
        sound(player, SynthSfx.CHIME, 2F, on ? 0.7F : 1.2F);
        Bodies.sync(player, Bodies.FX_NONE);
        sync(player, false);
    }

    /**
     * Putting the Solar Gem in their brow, they become New Vision, whatever look they last chose; taking it out, they are
     * their body again.
     */
    private static void solarLook(EntityPlayerMP player) {
        NBTTagCompound look = Bodies.look(player);
        if (look == null) {
            return;
        }
        boolean solar = solar(player);
        if (solar == look.getBoolean(SOLAR_WORN)) {
            return;
        }
        if (solar) {
            look.setBoolean(SOLAR_WORN, true);
            look.removeTag(CLASSIC_LOOK);
            restyle(player, true);
        } else {
            look.removeTag(SOLAR_WORN);
        }
        Bodies.sync(player, Bodies.FX_NONE);
        sync(player, false);
    }

    /** The look changing over, out of the gem: a burst of its gold light at the brow, the body charging or powering down. */
    private static void restyle(EntityPlayerMP player, boolean nova) {
        Vec3d c = player.getPositionEyes(1F).add(0D, 0.12D, 0D);
        EternityNetwork.sendAround(new MsgTribunalFx(MsgTribunalFx.SYNTH_BURST, c.x, c.y, c.z, nova ? 1.6D : 0.9D, 0D, 0D,
                EntitySynthezoid.SOLAR_PALETTE, 18), player.dimension, c.x, c.y, c.z, 128D);
        sound(player, nova ? SynthSfx.ACTIVATE : SynthSfx.DEACTIVATE, 1F, nova ? 1.25F : 1.1F);
        sound(player, SynthSfx.CHIME, 2F, nova ? 0.6F : 1.1F);
        if (nova) {
            sound(player, SynthSfx.ANCHOR, 0.7F, 1.4F);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void fx(EntityPlayerMP player, byte type, Vec3d at, double a, double b, double c, int time) {
        EternityNetwork.sendAround(new MsgTribunalFx(type, at.x, at.y, at.z, a, b, c, player.getEntityId(), time), player.dimension, at.x, at.y, at.z, 128D);
    }

    private static void sound(EntityPlayerMP player, SoundEvent sound, float volume, float pitch) {
        player.world.playSound(null, player.posX, player.posY + 1D, player.posZ, sound, SoundCategory.PLAYERS, volume, pitch);
    }
}
