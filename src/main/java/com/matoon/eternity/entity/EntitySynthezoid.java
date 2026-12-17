package com.matoon.eternity.entity;

import com.google.common.base.Optional;
import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.EternitySounds;
import com.matoon.eternity.block.TileSynthChamber;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.network.EternityNetwork;
import com.matoon.eternity.network.MsgTribunalFx;
import com.matoon.eternity.soul.MindUploads;
import lucraft.mods.lucraftcore.infinity.EnumInfinityStone;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAIWanderAvoidWaterFlying;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.ai.EntityMoveHelper;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathNavigateFlying;
import net.minecraft.pathfinding.PathNavigateGround;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * A synthezoid, built in the Regeneration Cradle ({@code block.TileRegenerationCradle}) in one of three bodies: Vision,
 * White Vision, or Ultron's. Out of a fight it flies about its business: following its mind's owner, or, a rogue,
 * keeping away from people. It never strikes first.
 * <p>
 * Struck (or its owner struck), it fights the way Adam Warlock does ({@link EntityAdamWarlock}): every move
 * choreographed, flown by hand rather than walked by the pathfinder, with wind-ups, follow-through and a moment's hold
 * on every blow that lands. Vision's bodies fight with their density. The <b>phase strike</b>: out of phase, they
 * pass straight through their foe, come back into phase behind it, and spin into a backhand, two or three times over.
 * The <b>combo</b>: a palm, an elbow, a fist that passes through a guard and solidifies under the chin, and a hammer
 * made heavy as a mountain. The <b>density drop</b>: up out of reach, the ground marked, then down like a meteor, and a
 * moment on one knee after. Struck, they may slip out of phase and counter. Ultron's body can't phase; it fires blasts
 * from its palms in volleys instead. An Infinity Stone in the brow (the head slot) adds the beam, from the brow (from
 * the palms, for Ultron), in the stone's colour, with the stone's gift on every hit: Power burns harder and bursts,
 * Space steps its bearer through space, Time slows and mends, Reality blinds, Soul drains, Mind weakens and keeps its
 * bearer out of phase; and, once in a while, the stone's own power ({@link #signature}). Any of them can seize its foe,
 * carry it up and hurl it down. A stone puts more behind every blow. White Vision, cold and exact, favours the phase
 * strike; Vision is balanced; Ultron is brute force. Enough damage at once and any of them reels.
 * <p>
 * Built round a Mind Chip it is that mind's, a lasting ally: it follows them, defends them, and stays where they tell it
 * (use it). If they die while it lives they wake in it ({@code soul.MindUploads}). Built round a blank circuit
 * ({@code lucraftcore:advanced_circuit}) it has a mind of its own: it keeps away from people, fights back, and can be
 * hunted; the Relic Tracker finds the stone in it. Either way it gives up its stone, its circuit and part of its body
 * when it dies.
 */
public class EntitySynthezoid extends EntityCreature {

    public enum Variant {
        VISION("Vision", true, () -> Items.GOLD_INGOT, 8, TextFormatting.RED, TextFormatting.GOLD),
        WHITE_VISION("White Vision", true, () -> Items.QUARTZ, 8, TextFormatting.WHITE, TextFormatting.GRAY),
        ULTRON("Ultron", false, () -> Items.DIAMOND, 4, TextFormatting.DARK_RED, TextFormatting.RED);

        public final String title;
        /** Vision's cape and gold yoke, and the power to phase; Ultron has none of them. */
        public final boolean caped;
        private final Supplier<Item> material;
        public final int materialCost;
        final TextFormatting nameColour, voiceColour;

        Variant(String title, boolean caped, Supplier<Item> material, int materialCost, TextFormatting nameColour, TextFormatting voiceColour) {
            this.title = title;
            this.caped = caped;
            this.material = material;
            this.materialCost = materialCost;
            this.nameColour = nameColour;
            this.voiceColour = voiceColour;
        }

        /** What the body takes besides vibranium. */
        public Item material() {
            return material.get();
        }

        public static Variant byId(int id) {
            Variant[] all = values();
            return all[MathHelper.clamp(id, 0, all.length - 1)];
        }
    }

    /** What it is doing: synced, and every pose it is drawn in is worked out from it. */
    public enum State {
        IDLE, EMERGE, HOVER, STUDY, WINDUP, DASH, BACKHAND, COMBO, RISE, DROP, SLAM, CHARGE, BEAM, VOLLEY, EVADE, STAGGER,
        /** Flying back to its owner, fast, out of phase if it can be. */
        RUSH,
        /** Shut down: limp, dark, its head panel open, until a chip is put in it. */
        OFFLINE,
        /** Powering back on. */
        BOOT,
        /** Using what only its stone can do (which, {@link EntitySynthezoid#stone}). */
        SIGNATURE,
        /** Seizing its foe, carrying it up, and hurling it down. */
        HURL,
        /** Its stone's second art (a lesser one, more often): {@link EntitySynthezoid#technique}. */
        TECHNIQUE,
        /** Asleep on its feet in its chamber, charging ({@code block.TileSynthChamber}): only ever a picture of it, drawn there. */
        DORMANT;

        static State byId(int id) {
            State[] all = values();
            return all[MathHelper.clamp(id, 0, all.length - 1)];
        }
    }

    private enum Move {
        STUDY, PHASE, COMBO, DROP, BEAM, VOLLEY, SIGNATURE, HURL, TECHNIQUE
    }

    public static final int EMERGE_TICKS = 46, EMERGE_LEAP = 30;
    public static final int STUDY_TICKS = 44;
    public static final int WINDUP_TICKS = 16, WINDUP_CHAINED = 9, DASH_MAX = 24;
    public static final int BACKHAND_HIT = 6, BACKHAND_TICKS = 18;
    public static final int COMBO_PALM = 6, COMBO_ELBOW = 12, COMBO_UPPER = 19, COMBO_RISE = 23, COMBO_HAMMER = 31, COMBO_TICKS = 42;
    public static final int RISE_CLIMB = 14, RISE_TICKS = 26, SLAM_TICKS = 28;
    public static final int CHARGE_TICKS = 24, BEAM_FIRE = 36;
    public static final int VOLLEY_GATHER = 12, VOLLEY_GAP = 6;
    public static final int EVADE_TICKS = 10, STAGGER_TICKS = 30;
    public static final int BOOT_TICKS = 40, DESTRUCT_TICKS = 60;
    public static final int NOVA_BLAST = 24, NOVA_TICKS = 46;
    public static final int RIFT_OPEN = 12, RIFT_STRIKE = 18, RIFT_TICKS = 40;
    public static final int STASIS_FIRST = 10, STASIS_GAP = 5, STASIS_LAST = 42, STASIS_TICKS = 52;
    public static final int GRIP_RELEASE = 40, GRIP_TICKS = 48;
    public static final int HURL_GRAB = 9, HURL_THROW = 30, HURL_TICKS = 44;
    public static final int POWERFIST_WIND = 12, POWERFIST_TICKS = 38;
    public static final int PORTAL_FIRST = 8, PORTAL_GAP = 5, PORTAL_HITS = 6;
    public static final int DECAY_TOUCH = 14, DECAY_TICKS = 32;
    public static final int MIRAGE_STRIKE = 24, MIRAGE_TICKS = 38;
    public static final int LASH_FIRST = 10, LASH_GAP = 5, LASH_SHOTS = 5;
    public static final int PSI_RELEASE = 16, PSI_TICKS = 32;
    /** How far back the Time Stone can take it, in ticks. */
    private static final int HISTORY = 100;
    /** How long it waits between uses of its stone's own power. */
    private static final int SIGNATURE_COOLDOWN = 260;
    /** How many past positions the client keeps, for afterimages. */
    public static final int TRAIL = 10;
    public static final int CAPE = 4;

    private static final DataParameter<Byte> VARIANT = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BYTE);
    private static final DataParameter<Byte> STATE = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BYTE);
    private static final DataParameter<Boolean> PHASING = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BOOLEAN);
    private static final DataParameter<Boolean> DENSE = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BOOLEAN);
    private static final DataParameter<Optional<UUID>> OWNER = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.OPTIONAL_UNIQUE_ID);
    private static final DataParameter<Boolean> STAYING = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BOOLEAN);
    private static final DataParameter<Boolean> HAS_CHIP = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BOOLEAN);
    private static final DataParameter<Integer> COUNTDOWN = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.VARINT);
    /** Whose mind is on its chip (for the face it projects); and whether it wears that human face. */
    private static final DataParameter<Optional<UUID>> MIND = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.OPTIONAL_UNIQUE_ID);
    private static final DataParameter<Boolean> PROJECTING = EntityDataManager.createKey(EntitySynthezoid.class, DataSerializers.BOOLEAN);

    private static final ResourceLocation VIBRANIUM = new ResourceLocation("lucraftcore", "ingot_vibranium");

    private static final String[][] INTRO = {
            {"I'd rather not do this. But I will.", "Stand down. I won't ask again.", "You've made a mistake."},
            {"Threat identified. Engaging.", "Directive: neutralise.", "I do not know you. That is irrelevant."},
            {"There are no strings on me.", "Oh, you're going to love this.", "Everyone creates the thing they dread."}};
    private static final String[][] STUDY_LINES = {
            {"You're slower than you think.", "I can see every move before you make it.", "There's still time to stop.", "Your heart rate is elevated. Breathe."},
            {"Recalculating.", "Probability of your success: negligible.", "Your technique is inefficient.", "Scanning."},
            {"You're all puppets. Tangled in strings.", "I'm going to tear you apart from the inside.", "Look at you. So fragile.", "Is that the best you've got?"}};
    private static final String[][] LANDED = {
            {"I'm sorry.", "Stay down. Please.", "That was avoidable."},
            {"Inefficient.", "Predicted.", "Remain down."},
            {"Ha!", "Stay down, little thing.", "Strings. Cut."}};
    private static final String[][] SIGNATURE_LINES = {
            {"Forgive me. This is what the stone is for.", "I had hoped it wouldn't come to this.", "Let me show you what I carry."},
            {"Stone output: maximum.", "Applying the stone.", "This ends now."},
            {"Let me show you what this thing can really do.", "Now we're talking.", "Kneel."}};
    private static final String[][] HURT = {
            {"Interesting.", "That... hurt.", "You're stronger than I calculated."},
            {"Damage registered.", "Adapting.", "Unexpected."},
            {"Ow. Rude.", "Now that's annoying.", "You're making me angry."}};

    private static final String[][] RECALL = {
            {"You again. I had hoped we were finished.", "I remember you.", "We have unfinished business, you and I."},
            {"Identity confirmed: hostile on record.", "You are in my records.", "Previous engagement unresolved. Resuming."},
            {"Well, well. Look who came back.", "I never forget a face. Especially one I'm about to break.", "Oh, it's you. Good."}};
    private static final String[][] LOST = {
            {"Where did you go?", "Hiding won't end this.", "I'll be watching for you."},
            {"Visual contact lost. Searching.", "Target obscured. Sweeping.", "Last known position logged."},
            {"Run, then. I'll find you.", "Come out, come out...", "You can't hide from me forever."}};

    /** How far it chases whoever it is fighting, and how long out of its sight before it has lost them. */
    private static final double CHASE_RANGE = 96.0D;
    private static final int LOSE_TICKS = 600;
    /** How far off it knows someone it holds a grudge against. */
    private static final double SPOT_RANGE = 40.0D;
    /** How long it holds a blow against someone, in ticks: a rogue for three days, an owned one a few minutes. */
    private static final long GRUDGE_ROGUE = 24000L * 3L, GRUDGE_ALLY = 3600L;

    // ------------------------------------------------------------------ server state

    /** The circuit or Mind Chip inside it, given up when it dies. */
    ItemStack brain = ItemStack.EMPTY;
    private int stateTicks;
    private boolean fighting;
    /**
     * Whom it holds a blow against, and until when (game time): whoever struck it, and, with an owner, whoever their
     * owner fought. A rogue remembers for days; an owned one, its owner's fight, for a few minutes. Saved.
     */
    private final Map<UUID, Long> grudges = new HashMap<>();
    /** Its owner's last fight as of the last look, so each blow is answered once. */
    private int ownerHurtAt = Integer.MIN_VALUE, ownerHitAt = Integer.MIN_VALUE;
    /** How long it has gone without sight of whoever it is after, and where it saw them last. */
    private int unseen;
    @Nullable
    private Vec3d lastSeen;
    /** Lost them: looking round where it saw them last, this much longer. */
    private int searchTicks;
    private int cooldown;
    private Move lastMove = Move.STUDY;
    @Nullable
    private Move pendingMove;
    private int hitStop;
    private int lastSpoke = -1000;
    private float poise;
    private double orbit;
    private int passes;
    @Nullable
    private Vec3d launchAt, dashFrom, aim, mark;
    private Vec3d dir = new Vec3d(0D, 0D, 1D), evadeDir = Vec3d.ZERO;
    private double speed, travelled, distance;
    private boolean landed, launched;
    private int phaseTicks, phaseCooldown, blinkCooldown;
    private int signatureCooldown = 80;
    private int techniqueCooldown = 40, wardCooldown, rewindCooldown;
    /** The Reality Stone: unseen, its image left behind. */
    private boolean mirage;
    /** The Space Stone: what was fired at it, through a portal and on its way back. */
    private final List<Entity> returning = new ArrayList<>();
    /** The Time Stone: how it was, each of the last {@link #HISTORY} ticks. */
    private final float[] pastHealth = new float[HISTORY];
    private final Vec3d[] pastPos = new Vec3d[HISTORY];
    /** Hurling: whether it has hold of its foe. */
    private boolean holding;
    /** The Mind Stone: where it lifts its foe to. */
    @Nullable
    private Vec3d liftTo;
    private int nextBolt;
    private final List<Bolt> bolts = new ArrayList<>();
    /** How it gets about: flying (its pathfinder and controls by default), or walking beside an owner who walks. */
    private PathNavigate flyNav, groundNav;
    private EntityMoveHelper flyControl, walkControl;
    private boolean walking;
    /** Flying back to its owner: how fast, and whether to join whatever fight they are in when it gets there. */
    private double rushSpeed;
    private boolean assist;
    /**
     * The chamber it is making for, to sleep in and charge ({@link TileSynthChamber}); whether it is being put away in
     * it now; and, woken in it, the step outside it is walking out to and whether it then comes to its owner.
     */
    @Nullable
    private BlockPos chamber;
    private int chamberTicks;
    private double chamberBest;
    private int chamberStuck;
    private boolean entering;
    private boolean docking;
    @Nullable
    private Vec3d leaving;
    private boolean comeWhenUp;
    /** Knocked back by something that hits as Warlock does, flown off over a few ticks. */
    private Vec3d knock = Vec3d.ZERO;
    /** Its program, read off its chip, and its standing orders this half second. */
    @Nullable
    private SynthProgram program;
    private final List<SynthProgram.Block> ignoring = new ArrayList<>(), prioritising = new ArrayList<>();
    private int fleeTicks, poweredFor;
    private boolean bootedRan;

    /** A blast in flight. Clients draw it from where and how fast it left the palm. */
    private static final class Bolt {
        final int id;
        Vec3d pos;
        final Vec3d vel;
        int age;
        /** The Soul Stone's: it sets the soul alight and gives its life to whoever fired it. */
        boolean soul;

        Bolt(int id, Vec3d pos, Vec3d vel) {
            this.id = id;
            this.pos = pos;
            this.vel = vel;
        }
    }

    // ------------------------------------------------------------------ client state (how it moves, worked out where it is drawn)

    /** Client: ticks since the synced state last changed, and the state before. */
    public int stateAge;
    public State previousState = State.IDLE;
    /** Client: its velocity, smoothed, in blocks per tick. */
    public double velX, velY, velZ;
    /** Client: how far it leans into its flight and banks through turns, in degrees. */
    public float bodyPitch, prevBodyPitch, bodyRoll, prevBodyRoll;
    /** Client: how brightly what is in it burns, 0 to a little over 1. */
    public float power, prevPower;
    /** Client: each cape segment's angle back from the body, and how fast it swings. */
    public final float[] cape = new float[CAPE], prevCape = new float[CAPE], capeSpin = new float[CAPE];
    /** Client: where it has been, newest first: x, y, z, yaw, pitch, heat. */
    public final double[][] trail = new double[TRAIL][6];
    public int trailCount;
    /** Client: the pose it was in when its state last changed, which the model blends out of; and the pose last drawn. */
    public final float[] poseFrom = new float[24], poseLast = new float[24];
    public boolean hasPoseFrom;
    /** Client: where its brow was last drawn in the world (leaning, banking, head turned and all), and when, in ticks. */
    @Nullable
    public Vec3d browDrawn;
    public float browDrawnAt = -1F;

    public EntitySynthezoid(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        flyControl = new HoverFlyHelper(this);
        walkControl = new EntityMoveHelper(this);
        moveHelper = flyControl;
        flyNav = navigator;
        PathNavigateGround ground = new PathNavigateGround(this, world);
        ground.setCanSwim(true);
        ground.setEnterDoors(false);
        groundNav = ground;
        setNoGravity(true);
        enablePersistence();
        setDropChance(EntityEquipmentSlot.HEAD, 2.0F);
        experienceValue = 30;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.FLYING_SPEED);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(EternityConfig.synthezoids.health);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3D);
        getEntityAttribute(SharedMonsterAttributes.FLYING_SPEED).setBaseValue(0.65D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(9.0D);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.ARMOR_TOUGHNESS).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(0.8D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(48.0D);
    }

    /** A new synthezoid, as the cradle finishes it: its body, its mind (a Mind Chip or a plain circuit), its stone. */
    public static EntitySynthezoid build(World world, Variant variant, ItemStack brain, ItemStack stone) {
        EntitySynthezoid synth = new EntitySynthezoid(world);
        synth.setVariant(variant);
        synth.brain = brain.copy();
        synth.dataManager.set(OWNER, Optional.fromNullable(ItemMindChip.controller(brain)));
        synth.chipChanged();
        synth.setItemStackToSlot(EntityEquipmentSlot.HEAD, stone.copy());
        synth.setState(State.EMERGE);
        return synth;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(VARIANT, (byte) 0);
        dataManager.register(STATE, (byte) State.IDLE.ordinal());
        dataManager.register(PHASING, false);
        dataManager.register(DENSE, false);
        dataManager.register(OWNER, Optional.absent());
        dataManager.register(STAYING, false);
        dataManager.register(HAS_CHIP, true);
        dataManager.register(COUNTDOWN, 0);
        dataManager.register(MIND, Optional.absent());
        dataManager.register(PROJECTING, false);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(2, new FollowOwnerGoal());
        tasks.addTask(3, new KeepAwayGoal());
        tasks.addTask(5, new WanderGoal());
        tasks.addTask(6, new EntityAIWatchClosest(this, EntityPlayer.class, 12.0F) {
            @Override
            public boolean shouldExecute() {
                return calm() && super.shouldExecute();
            }
        });
        tasks.addTask(7, new EntityAILookIdle(this) {
            @Override
            public boolean shouldExecute() {
                return calm() && super.shouldExecute();
            }
        });
        // No target tasks: it never strikes first, and whom it answers it works out itself ({@link #pursue}).
    }

    @Override
    protected PathNavigate createNavigator(World world) {
        PathNavigateFlying navigation = new PathNavigateFlying(this, world);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        navigation.setCanEnterDoors(true);
        return navigation;
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (STATE.equals(key) && world.isRemote) {
            stateAge = 0;
        }
    }

    // ------------------------------------------------------------------ what it is

    public Variant getVariant() {
        return Variant.byId(dataManager.get(VARIANT));
    }

    public void setVariant(Variant variant) {
        dataManager.set(VARIANT, (byte) variant.ordinal());
    }

    public State getState() {
        return State.byId(dataManager.get(STATE));
    }

    private void setState(State state) {
        dataManager.set(STATE, (byte) state.ordinal());
        stateTicks = 0;
    }

    public boolean isPhasing() {
        return dataManager.get(PHASING);
    }

    private void setPhasing(boolean on) {
        dataManager.set(PHASING, on);
    }

    /** Made heavy: its density raised, for a blow or a fall. */
    public boolean isDense() {
        return dataManager.get(DENSE);
    }

    private void setDense(boolean on) {
        dataManager.set(DENSE, on);
    }

    /** Whose mind it holds, or null for a rogue. */
    @Nullable
    public UUID getOwnerId() {
        return dataManager.get(OWNER).orNull();
    }

    @Nullable
    public EntityPlayer getOwner() {
        UUID id = getOwnerId();
        return id == null ? null : world.getPlayerEntityByUUID(id);
    }

    public boolean isStaying() {
        return dataManager.get(STAYING);
    }

    public void setStaying(boolean stay) {
        dataManager.set(STAYING, stay);
        navigator.clearPath();
    }

    public ItemStack getMind() {
        return brain;
    }

    /**
     * Drawn as someone living in it (a copy never in the world): the stone set in their brow, which is its stone now.
     * Null on any synthezoid of its own.
     */
    @Nullable
    public ItemStack wornStone;

    /** The stone set in its brow, if any. */
    public ItemStack getStone() {
        return wornStone != null ? wornStone : getItemStackFromSlot(EntityEquipmentSlot.HEAD);
    }

    /** The stone a stack is (or holds, for the Tesseract and its kin), or null. */
    @Nullable
    public static EnumInfinityStone stoneOf(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemInfinityStone ? ((ItemInfinityStone) stack.getItem()).getType() : null;
    }

    @Nullable
    public EnumInfinityStone stone() {
        return stoneOf(getStone());
    }

    /** Whether the Solar Gem is set in its brow instead: no stone's powers, but its light, gold, and power without end. */
    public boolean solar() {
        return com.matoon.eternity.item.ItemSolarGem.is(getStone());
    }

    /** Whether anything is set in its brow, a stone or the Solar Gem. */
    public boolean gem() {
        return stone() != null || solar();
    }

    /** Takes its stone out of it (a player waking in it wears the stone themselves). */
    public ItemStack takeStone() {
        ItemStack stone = getStone();
        setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        return stone;
    }

    /** The Solar Gem's palette index: after the bodies' own and the six stones'. */
    public static final int SOLAR_PALETTE = Variant.values().length + 6;
    /** The Solar Gem's light, as one RGB. */
    public static final int SOLAR_COLOUR = 0xFFB52E;

    /** Whose light it is: its stone's (or the Solar Gem's), or failing that its body's own. The client's palette is in this order. */
    public int palette() {
        if (solar()) {
            return SOLAR_PALETTE;
        }
        EnumInfinityStone stone = stone();
        return stone == null ? getVariant().ordinal() : Variant.values().length + stone.ordinal();
    }

    /** Each stone's light, as one RGB. */
    public static int colour(@Nullable EnumInfinityStone stone) {
        if (stone == null) {
            return 0xFFD21F;
        }
        switch (stone) {
            case SPACE:
                return 0x3FA9FF;
            case SOUL:
                return 0xFF8C1A;
            case REALITY:
                return 0xE0202A;
            case TIME:
                return 0x2BE36A;
            case POWER:
                return 0xB33CFF;
            default:
                return 0xFFD21F;
        }
    }

    /** It has a beam: Ultron from his palms always, Vision's bodies from the brow with a stone set in it. */
    public boolean canBeam() {
        return getVariant() == Variant.ULTRON || gem();
    }

    @Override
    public String getName() {
        return hasCustomName() ? getCustomNameTag() : getVariant().title;
    }

    @Override
    public boolean isOnSameTeam(Entity other) {
        UUID owner = getOwnerId();
        if (owner != null && (owner.equals(other.getUniqueID())
                || other instanceof EntitySynthezoid && owner.equals(((EntitySynthezoid) other).getOwnerId()))) {
            return true;
        }
        return super.isOnSameTeam(other);
    }

    /** Out of a fight, going about its business: not climbing out of the cradle, flying home, shut down or booting. */
    private boolean calm() {
        State s = getState();
        return !fighting && s != State.EMERGE && s != State.RUSH && s != State.OFFLINE && s != State.BOOT && fleeTicks == 0 && searchTicks == 0 && chamber == null && leaving == null;
    }

    /** Whose mind is in it (who wakes in it if they die), unlike {@link #getOwnerId}, which may be its programmer. */
    @Nullable
    public UUID getMindId() {
        return ItemMindChip.owner(brain);
    }

    /** The chip in its head has changed: what is synced of it follows. */
    void chipChanged() {
        dataManager.set(HAS_CHIP, !brain.isEmpty());
        dataManager.set(MIND, Optional.fromNullable(ItemMindChip.owner(brain)));
    }

    /** Whose mind is on its chip, as its watchers know it (null for none). */
    @Nullable
    public UUID mindSeen() {
        return dataManager.get(MIND).orNull();
    }

    /** Whether it wears its human projection. */
    public boolean isProjecting() {
        return dataManager.get(PROJECTING);
    }

    /**
     * Puts on or drops its human projection: the face of whoever's mind is on its chip (or a stranger's, with none),
     * shimmering in or out of the light over its body.
     */
    public void setProjecting(boolean on) {
        if (on == isProjecting()) {
            return;
        }
        dataManager.set(PROJECTING, on);
        if (!world.isRemote) {
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_PROJECT, c.x, c.y, c.z, on ? 1D : 0D, 0, 0, getEntityId(), 20);
            sound(SoundEvents.BLOCK_NOTE_CHIME, 1.2F, on ? 1.5F : 1.1F);
            sound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 2F, on ? 0.7F : 1.2F);
        }
    }

    /** Whether a chip is in its head (synced, for the open panel). */
    public boolean hasChip() {
        return dataManager.get(HAS_CHIP);
    }

    public boolean isOffline() {
        return getState() == State.OFFLINE;
    }

    /** Ticks left before it blows itself apart; 0 if it isn't going to. */
    public int countdown() {
        return dataManager.get(COUNTDOWN);
    }

    /** Its program's name, or empty. */
    public String programName() {
        SynthProgram p = program();
        return p.isEmpty() ? "" : p.name.isEmpty() ? "Untitled" : p.name;
    }

    private SynthProgram program() {
        if (program == null) {
            program = ItemMindChip.programOf(brain);
        }
        return program;
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void onUpdate() {
        noClip = isPhasing();
        super.onUpdate();
        if (fighting || getState() != State.IDLE) {
            renderYawOffset = rotationYaw;
            prevRenderYawOffset = prevRotationYaw;
        }
        if (world.isRemote) {
            stateAge++;
            clientTick();
        }
    }

    @Override
    public void onLivingUpdate() {
        if (!world.isRemote) {
            serverTick();
            // Flying, the air carries it at its flying pace rather than vanilla's crawl.
            jumpMovementFactor = walking ? 0.02F : Math.max(0.02F, getAIMoveSpeed() * 0.05F);
        }
        super.onLivingUpdate();
    }

    private void serverTick() {
        sendBack();
        if (hitStop > 0) {
            // The moment a blow lands, everything holds still for it.
            hitStop--;
            motionX = motionY = motionZ = 0D;
            return;
        }
        stateTicks++;
        poise = Math.max(0F, poise - 0.25F);
        if (phaseCooldown > 0) {
            phaseCooldown--;
        }
        if (blinkCooldown > 0) {
            blinkCooldown--;
        }
        if (signatureCooldown > 0) {
            signatureCooldown--;
        }
        if (techniqueCooldown > 0) {
            techniqueCooldown--;
        }
        if (wardCooldown > 0) {
            wardCooldown--;
        }
        if (rewindCooldown > 0) {
            rewindCooldown--;
        }
        pastHealth[ticksExisted % HISTORY] = getHealth();
        pastPos[ticksExisted % HISTORY] = getPositionVector();
        if (mirage && getState() != State.TECHNIQUE) {
            mirage = false;
            setInvisible(false);
        }
        if (stone() == EnumInfinityStone.TIME && ticksExisted % 40 == 0 && getHealth() < getMaxHealth()) {
            heal(1.0F);
        }
        if (knock.lengthSquared() > 1.0E-3D) {
            moveBy(knock);
            knock = knock.scale(0.6D);
        }
        if (countdown() > 0 && selfDestructing()) {
            return;
        }
        State current = getState();
        if (current == State.OFFLINE) {
            offline();
            return;
        }
        if (current == State.BOOT) {
            booting();
            return;
        }
        if (current == State.EMERGE) {
            emerging();
            return;
        }
        poweredFor++;
        if (ticksExisted % 100 == 0) {
            SynthLink.remember(this);
        }
        if (ticksExisted % 10 == 0) {
            runProgram();
        }
        if (fleeTicks > 0) {
            fleeTicks--;
            setAttackTarget(null);
            fleeing();
            if (fleeTicks > 0) {
                return;
            }
        }
        if (current == State.RUSH) {
            rushing();
            return;
        }
        pursue();
        EntityLivingBase target = getAttackTarget();
        boolean now = target != null && target.isEntityAlive() && target.world == world && target.getDistanceSq(this) < CHASE_RANGE * CHASE_RANGE
                && !(target instanceof EntityPlayer && (((EntityPlayer) target).isSpectator() || ((EntityPlayer) target).isCreative()));
        if (now != fighting) {
            fighting = now;
            if (now) {
                navigator.clearPath();
                chamber = null;
                leaving = null;
                noClip = false;
                // No disguise in a fight.
                setProjecting(false);
                orbit = Math.atan2(posZ - target.posZ, posX - target.posX);
                hover(18);
                say(INTRO);
            } else {
                setAttackTarget(null);
                bolts.clear();
                setPhasing(false);
                setDense(false);
                setState(State.IDLE);
                moveHelper.setMoveTo(posX, posY, posZ, 0.0D);
            }
        }
        if (!fighting) {
            settle();
            calmTick();
            return;
        }
        motionX = motionY = motionZ = 0D;
        tickBolts();
        switch (getState()) {
            case HOVER:
            case IDLE:
                hovering(target);
                break;
            case STUDY:
                studying(target);
                break;
            case WINDUP:
                windup(target);
                break;
            case DASH:
                dash(target);
                break;
            case BACKHAND:
                backhand(target);
                break;
            case COMBO:
                combo(target);
                break;
            case RISE:
                rising(target);
                break;
            case DROP:
                dropping();
                break;
            case SLAM:
                slammed(target);
                break;
            case CHARGE:
                charging(target);
                break;
            case BEAM:
                beam(target);
                break;
            case VOLLEY:
                volley(target);
                break;
            case EVADE:
                evading();
                break;
            case STAGGER:
                staggered(target);
                break;
            case SIGNATURE:
                signature(target);
                break;
            case HURL:
                hurl(target);
                break;
            case TECHNIQUE:
                technique(target);
                break;
            default:
                hover(20);
                break;
        }
    }

    /**
     * Out of a fight. Following an owner who walks, it lands and walks a few blocks off them, never on top of them; when
     * they fly, or it is left far behind, it flies, and from far enough it flies back fast, out of phase if its body
     * can phase ({@link #startRush}). It never teleports. Also the Mind Stone's phasing, when keeping away takes it
     * through a wall.
     */
    private void calmTick() {
        if (isPhasing()) {
            // Out of phase with no reason to be (a wall kept away through, or a fight broken off mid-move): solid
            // again as soon as it is clear of everything, rising out of whatever it is in.
            if (phaseTicks > 0) {
                phaseTicks--;
            }
            if (phaseTicks == 0) {
                if (clear(getEntityBoundingBox())) {
                    setPhasing(false);
                    phaseCooldown = 80;
                } else {
                    moveBy(new Vec3d(0D, 0.25D, 0D));
                }
            }
        }
        if (isDense()) {
            // Left dense by whoever lived in it (SynthDensity), or a move broken off: light again.
            setDense(false);
        }
        if (stepOut() || toChamber()) {
            return;
        }
        if (searching()) {
            return;
        }
        EntityPlayer owner = getOwner();
        boolean follows = owner != null && !isStaying() && !owner.isSpectator();
        if (follows && owner.world == world && getDistanceSq(owner) > 28.0D * 28.0D) {
            startRush(1.2D, false);
            return;
        }
        boolean ownerWalks = follows && owner.world == world && (owner.onGround || owner.isInWater()) && !owner.capabilities.isFlying
                && !owner.isElytraFlying() && getDistanceSq(owner) < 16.0D * 16.0D;
        boolean grounded = onGround || floor(posX, posY + 0.5D, posZ) > posY - 2.5D;
        walk(grounded && (ownerWalks || isStaying() && onGround));
    }

    /**
     * Not fighting, nothing of a fight is left on it: whatever move it was in (a dodge from a blow by someone it won't
     * fight back, a fight broken off mid-move) ends, made light, seen and holding nothing. {@link #calmTick} brings it
     * back into phase once it is clear of whatever it is in.
     */
    private void settle() {
        State s = getState();
        if (s == State.IDLE || s == State.EMERGE || s == State.RUSH || s == State.OFFLINE || s == State.BOOT) {
            return;
        }
        setState(State.IDLE);
        bolts.clear();
        setDense(false);
        holding = false;
        liftTo = null;
        pendingMove = null;
        speed = 0D;
        if (mirage) {
            mirage = false;
            setInvisible(false);
        }
        phaseTicks = 0;
        moveHelper.setMoveTo(posX, posY, posZ, 0.0D);
    }

    /** Walking or flying: its pathfinder, its controls and its gravity all change with it. */
    private void walk(boolean on) {
        if (on == walking) {
            return;
        }
        walking = on;
        navigator.clearPath();
        navigator = on ? groundNav : flyNav;
        moveHelper = on ? walkControl : flyControl;
        setNoGravity(!on);
    }

    /** Where it keeps to while following: three blocks from its owner, on the side of them it is already on. */
    private Vec3d followSpot(EntityPlayer owner) {
        // On whichever side of them it already is: it closes in or drops back, and never swings round behind them
        // every time they turn.
        Vec3d side = flat(getPositionVector().subtract(owner.getPositionVector()));
        Vec3d spot = owner.getPositionVector().add(side.scale(3.0D));
        return walking ? spot : spot.add(0D, 1.5D, 0D);
    }

    // ------------------------------------------------------------------ flying home

    /**
     * Back to its owner, fast: straight there, out of phase and through whatever is in the way if its body can phase;
     * Ultron's climbs over it. Recalled (by the glasses), it comes faster still, and joins whatever fight they are in.
     */
    public void startRush(double speed, boolean assist) {
        State s = getState();
        if (s == State.OFFLINE || s == State.BOOT || s == State.EMERGE || getOwner() == null) {
            return;
        }
        if (fighting) {
            fighting = false;
            setAttackTarget(null);
            bolts.clear();
            setDense(false);
        }
        rushSpeed = speed;
        this.assist = assist;
        walk(false);
        navigator.clearPath();
        if (getVariant().caped) {
            setPhasing(true);
        }
        dataManager.set(STAYING, false);
        setState(State.RUSH);
        Vec3d c = chest();
        EntityPlayer owner = getOwner();
        Vec3d dirn = flat(owner.getPositionVector().subtract(getPositionVector()));
        fx(MsgTribunalFx.SYNTH_BOOM, c.x, c.y, c.z, dirn.x, 0.2D, dirn.z, getEntityId(), 16);
        sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 1.5F, 1.5F);
    }

    private void rushing() {
        EntityPlayer owner = getOwner();
        if (owner == null || owner.world != world || owner.isSpectator()) {
            arrive(null);
            return;
        }
        Vec3d to = followSpot(owner).add(0D, walking ? 1.5D : 0D, 0D);
        Vec3d toward = to.subtract(getPositionVector());
        double dist = toward.length();
        faceAlong(toward);
        if (dist < 3.5D) {
            if (!clear(getEntityBoundingBox())) {
                moveBy(new Vec3d(0D, 0.3D, 0D));
                return;
            }
            arrive(owner);
            return;
        }
        speed = Math.min(rushSpeed, speed + 0.25D);
        Vec3d step = toward.normalize().scale(Math.min(speed, dist * 0.5D));
        moveBy(step);
        if (!isPhasing() && collidedHorizontally) {
            moveBy(new Vec3d(0D, 0.6D, 0D));
        }
        if (stateTicks > 600) {
            arrive(owner);
        }
    }

    private void arrive(@Nullable EntityPlayer owner) {
        speed = 0D;
        if (isPhasing()) {
            solidifyHere();
        }
        setState(State.IDLE);
        if (assist && owner != null) {
            EntityLivingBase attacker = owner.getRevengeTarget();
            if (attacker != null && owner.ticksExisted - owner.getRevengeTimer() < 200 && !isOnSameTeam(attacker)) {
                setAttackTarget(attacker);
            }
        }
        assist = false;
    }

    private void solidifyHere() {
        setPhasing(false);
        Vec3d c = chest();
        fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 14);
        sound(SoundEvents.BLOCK_NOTE_CHIME, 1.2F, 1.8F);
    }

    // ------------------------------------------------------------------ its chamber

    /** Off to a chamber, to sleep in it and charge: not mid-fight, nor shut down, nor still waking. */
    public boolean sendToChamber(BlockPos pos) {
        State s = getState();
        if (fighting || s == State.OFFLINE || s == State.BOOT || s == State.EMERGE || isDead) {
            return false;
        }
        if (s == State.RUSH) {
            speed = 0D;
            setState(State.IDLE);
        }
        chamber = pos.toImmutable();
        chamberTicks = 0;
        chamberBest = Double.MAX_VALUE;
        chamberStuck = 0;
        entering = false;
        leaving = null;
        dataManager.set(STAYING, false);
        setProjecting(false);
        return true;
    }

    /** The chamber it is being put away in (for {@link SynthLink}), or null. */
    @Nullable
    public BlockPos dockedIn() {
        return docking ? chamber : null;
    }

    /** Being taken into its chamber: from now on it is the chamber's, not the world's. */
    public void markDocking() {
        docking = true;
    }

    /**
     * Making for its chamber: over to the step before it, then backing in through the open glass, turning to face out
     * as it goes, until the chamber takes it ({@link TileSynthChamber#take}). Given up if the chamber is gone or taken.
     */
    private boolean toChamber() {
        if (chamber == null) {
            return false;
        }
        net.minecraft.tileentity.TileEntity te = world.getTileEntity(chamber);
        if (!(te instanceof TileSynthChamber) || !((TileSynthChamber) te).free() || ++chamberTicks > 900) {
            chamber = null;
            noClip = false;
            return false;
        }
        TileSynthChamber tile = (TileSynthChamber) te;
        walk(false);
        if (isPhasing() && clear(getEntityBoundingBox())) {
            solidifyHere();
        }
        Vec3d step = tile.doorstep(), inside = tile.inside();
        double toStep = getPositionVector().distanceTo(step);
        // Nothing else steers it meanwhile: not its path, not the spot its flight was last told to make for.
        navigator.clearPath();
        moveHelper.setMoveTo(posX, posY, posZ, 0.0D);
        motionX = motionY = motionZ = 0D;
        if (entering) {
            chamberStuck = 0;
        } else if (toStep < chamberBest - 0.2D) {
            chamberBest = toStep;
            chamberStuck = 0;
        } else if (++chamberStuck > 60) {
            // Caught on something for three seconds: it slips through whatever it is.
            noClip = true;
        }
        if (!entering && toStep > 0.35D) {
            Vec3d toward = step.subtract(getPositionVector());
            faceAlong(toward);
            speed = Math.min(toStep > 12D ? 1.0D : 0.45D, speed + 0.08D);
            moveBy(toward.normalize().scale(Math.min(speed, toStep * 0.4D + 0.05D)));
            if (collidedHorizontally) {
                moveBy(new Vec3d(0D, 0.5D, 0D));
            }
            if (toStep < 4D) {
                tile.openDoor();
            }
            return true;
        }
        // At the step: in, backwards, turning to face out.
        entering = true;
        noClip = true;
        speed = 0D;
        tile.openDoor();
        faceToward(inside.add(tile.front().scale(6D)).add(0D, getEyeHeight(), 0D), 0.3F);
        Vec3d toward = inside.subtract(getPositionVector());
        if (toward.length() > 0.05D) {
            moveBy(toward.length() > 0.12D ? toward.normalize().scale(0.12D) : toward);
            return true;
        }
        if (!tile.take(this)) {
            chamber = null;
            noClip = false;
        }
        return true;
    }

    /** Woken in its chamber: it powers on where it stands, walks out, and (if {@code come}) comes to its owner. */
    public void wakeInChamber(Vec3d doorstep, boolean come) {
        leaving = doorstep;
        comeWhenUp = come;
        chamber = null;
        docking = false;
        setNoGravity(true);
        setState(State.BOOT);
    }

    /** Woken from afar for its owner: already on its way, out of the sky toward them. */
    public void comeNow() {
        chamber = null;
        docking = false;
        setNoGravity(true);
        setState(State.IDLE);
        recall();
    }

    /** Rested in its chamber: everything its stone does ready again; long enough, it wakes with more in it than it holds. */
    public void chargedUp(boolean overcharged) {
        signatureCooldown = 0;
        techniqueCooldown = 0;
        wardCooldown = 0;
        rewindCooldown = 0;
        phaseCooldown = 0;
        blinkCooldown = 0;
        extinguish();
        clearActivePotions();
        if (overcharged) {
            setAbsorptionAmount(Math.max(getAbsorptionAmount(), getMaxHealth() * 0.25F));
        }
    }

    /**
     * For a picture of one that never ticks (in its chamber, a menu, a player's disguise): Lucraft draws every living
     * thing at its size between last tick's and this one's, and unticked the last is 0, so it would swell and shrink
     * with the frame. One tick of that settles it.
     */
    public void settleSize() {
        lucraft.mods.lucraftcore.sizechanging.capabilities.ISizeChanging size = getCapability(
                lucraft.mods.lucraftcore.sizechanging.capabilities.CapabilitySizeChanging.SIZE_CHANGING_CAP, null);
        if (size != null) {
            size.tick();
        }
    }

    /** As a picture of it asleep in its chamber (client, never ticked): {@link State#DORMANT}, its projection off. */
    public void asSleeping() {
        dataManager.set(STATE, (byte) State.DORMANT.ordinal());
        dataManager.set(PROJECTING, false);
        setNoGravity(true);
    }

    /** Woken, walking out of its chamber to the step before it, before anything else. */
    private boolean stepOut() {
        if (leaving == null || getState() == State.BOOT) {
            return leaving != null;
        }
        noClip = true;
        Vec3d toward = leaving.subtract(getPositionVector());
        if (toward.length() > 0.08D) {
            moveBy(toward.length() > 0.14D ? toward.normalize().scale(0.14D) : toward);
            return true;
        }
        noClip = false;
        leaving = null;
        if (comeWhenUp) {
            comeWhenUp = false;
            recall();
        }
        return true;
    }

    /** Running from a fight its program says it can't win: back to its owner, or up and away from the nearest threat. */
    private void fleeing() {
        if (fighting) {
            fighting = false;
            bolts.clear();
            setPhasing(false);
            setDense(false);
            setState(State.IDLE);
        }
        EntityPlayer owner = getOwner();
        if (owner != null && owner.world == world) {
            if (getDistanceSq(owner) > 6.0D * 6.0D && getState() != State.RUSH) {
                startRush(1.4D, false);
            }
            return;
        }
        EntityLivingBase threat = getRevengeTarget();
        Vec3d away = threat == null ? facing() : flat(getPositionVector().subtract(threat.getPositionVector()));
        walk(false);
        moveHelper.setMoveTo(posX + away.x * 10D, posY + 4D, posZ + away.z * 10D, 1.5D);
    }

    // ------------------------------------------------------------------ shut down, opened, woken

    /** Shut down: it goes limp and dark and drops where it is, its head panel open, until a chip is put in it. */
    public void shutDown() {
        State s = getState();
        if (s == State.OFFLINE || s == State.EMERGE) {
            return;
        }
        setProjecting(false);
        fighting = false;
        setAttackTarget(null);
        bolts.clear();
        setPhasing(false);
        setDense(false);
        dataManager.set(COUNTDOWN, 0);
        walk(false);
        navigator.clearPath();
        setNoGravity(false);
        setState(State.OFFLINE);
        Vec3d c = chest();
        fx(MsgTribunalFx.SYNTH_DENSITY, c.x, c.y, c.z, 1.5D, 0, 0, getEntityId(), 20);
        sound(SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.5F, 0.7F);
        sound(SoundEvents.ENTITY_IRONGOLEM_HURT, 1.0F, 0.5F);
    }

    private void offline() {
        setNoGravity(false);
        setAttackTarget(null);
        navigator.clearPath();
        if (stateTicks % 60 == 0 && hasChip()) {
            // A faint pulse in its head: still a chip in there.
            sound(SoundEvents.BLOCK_NOTE_XYLOPHONE, 0.25F, 0.5F);
        }
    }

    /** Powering on round a chip: light flickers back into its eyes, and it rises. */
    private void booting() {
        if (stateTicks == 1) {
            sound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 1.3F, 1.6F);
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_CHARGE, c.x, c.y, c.z, 1.6D, 0, 0, getEntityId(), BOOT_TICKS);
        }
        if (stateTicks == BOOT_TICKS - 10) {
            setNoGravity(true);
            motionX = 0D;
            motionY = 0.25D;
            motionZ = 0D;
            sound(SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 1.0F, 0.8F);
        }
        if (stateTicks >= BOOT_TICKS) {
            setState(State.IDLE);
            poweredFor = 0;
            bootedRan = false;
            EntityPlayer owner = getOwner();
            if (owner != null) {
                owner.sendStatusMessage(styled(getVariant().title, TextFormatting.AQUA)
                        .appendSibling(styled(" is back online.", TextFormatting.GRAY)), true);
            }
        }
    }

    /** Its chip, taken out of the open back of its head. */
    private ItemStack removeChip() {
        MindUploads.untrack(this);
        ItemStack out = brain;
        brain = ItemStack.EMPTY;
        program = null;
        chipChanged();
        dataManager.set(OWNER, Optional.absent());
        sound(SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, 1.0F, 1.4F);
        return out;
    }

    /** A chip slipped into the open back of its head: whoever it belongs to now, it is theirs, and it powers on. */
    private void insertChip(ItemStack chip) {
        brain = chip;
        program = null;
        chipChanged();
        dataManager.set(OWNER, Optional.fromNullable(ItemMindChip.controller(chip)));
        dataManager.set(STAYING, false);
        MindUploads.track(this);
        sound(SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, 1.0F, 1.6F);
        setState(State.BOOT);
    }

    // ------------------------------------------------------------------ its program

    /** Its program, top to bottom: each rule whose WHEN has happened and whose IFs all hold does what it says. */
    private void runProgram() {
        ignoring.clear();
        prioritising.clear();
        SynthProgram p = program();
        if (p.isEmpty()) {
            return;
        }
        for (SynthProgram.Rule rule : p.rules) {
            if (!fires(rule.when)) {
                continue;
            }
            boolean all = true;
            for (SynthProgram.Block b : rule.ifs) {
                all &= holds(b);
            }
            if (!all) {
                continue;
            }
            for (SynthProgram.Block b : rule.dos) {
                act(b);
                if (isOffline() || isDead) {
                    return;
                }
            }
        }
        if (poweredFor > 20) {
            bootedRan = true;
        }
    }

    private boolean fires(SynthProgram.Block when) {
        EntityPlayer owner = getOwner();
        float health = getHealth() / getMaxHealth() * 100F;
        switch (when.type) {
            case ALWAYS:
                return true;
            case BOOTED:
                return !bootedRan;
            case OWNER_HURT:
                return owner != null && owner.getRevengeTarget() != null && owner.ticksExisted - owner.getRevengeTimer() < 40;
            case SELF_HURT:
                return getRevengeTarget() != null && ticksExisted - getRevengeTimer() < 40;
            case ENEMY_NEAR:
                return !candidates(SynthProgram.Target.HOSTILES, null, when.value).isEmpty();
            case HEALTH_LOW:
                return health <= when.value;
            case OWNER_FAR:
                return owner != null && owner.world == world && getDistance(owner) > when.value;
            default:
                return false;
        }
    }

    private boolean holds(SynthProgram.Block b) {
        EntityPlayer owner = getOwner();
        float health = getHealth() / getMaxHealth() * 100F;
        switch (b.type) {
            case HEALTH_BELOW:
                return health < b.value;
            case HEALTH_ABOVE:
                return health > b.value;
            case ENEMIES_AT_LEAST:
                return candidates(SynthProgram.Target.HOSTILES, null, 16D).size() >= b.value;
            case OWNER_HEALTH_BELOW:
                return owner != null && owner.getHealth() / owner.getMaxHealth() * 100F < b.value;
            case TARGET_IS:
                return getAttackTarget() != null && matches(b.target(), b.text, getAttackTarget());
            case FIGHTING:
                return fighting;
            case NIGHT:
                return !world.isDaytime();
            case DAY:
                return world.isDaytime();
            default:
                return true;
        }
    }

    private void act(SynthProgram.Block b) {
        switch (b.type) {
            case ATTACK: {
                EntityLivingBase target = getAttackTarget();
                if (target == null || !target.isEntityAlive() || !matches(b.target(), b.text, target)) {
                    EntityLivingBase next = nearest(b.target(), b.text, 24D);
                    if (next != null) {
                        setAttackTarget(next);
                    }
                }
                break;
            }
            case PRIORITISE: {
                prioritising.add(b);
                EntityLivingBase target = getAttackTarget();
                if (target != null && !matches(b.target(), b.text, target)) {
                    EntityLivingBase next = nearest(b.target(), b.text, 24D);
                    if (next != null) {
                        setAttackTarget(next);
                    }
                }
                break;
            }
            case IGNORE:
                ignoring.add(b);
                if (getAttackTarget() != null && matches(b.target(), b.text, getAttackTarget())) {
                    setAttackTarget(null);
                }
                break;
            case USE_MOVE:
                if (fighting) {
                    switch (b.move()) {
                        case PHASE:
                            pendingMove = getVariant().caped ? Move.PHASE : Move.COMBO;
                            break;
                        case DROP:
                            pendingMove = Move.DROP;
                            break;
                        case BEAM:
                            pendingMove = canBeam() ? Move.BEAM : Move.COMBO;
                            break;
                        case VOLLEY:
                            pendingMove = getVariant() == Variant.ULTRON ? Move.VOLLEY : Move.COMBO;
                            break;
                        default:
                            pendingMove = Move.COMBO;
                            break;
                    }
                }
                break;
            case FLEE:
                fleeTicks = Math.max(fleeTicks, 100);
                break;
            case RETURN: {
                EntityPlayer owner = getOwner();
                if (getState() != State.RUSH && owner != null && owner.world == world && getDistanceSq(owner) > 6.0D * 6.0D) {
                    startRush(1.4D, false);
                }
                break;
            }
            case STAY:
                dataManager.set(STAYING, true);
                break;
            case FOLLOW:
                dataManager.set(STAYING, false);
                break;
            case SHUT_DOWN:
                shutDown();
                break;
            case SELF_DESTRUCT:
                if (countdown() == 0) {
                    dataManager.set(COUNTDOWN, DESTRUCT_TICKS);
                    sound(SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE, 2F, 2F);
                    say(new String[][]{{"I'm sorry. There's no other way."}, {"Self-destruct engaged."}, {"If I can't have this world, nobody can!"}});
                }
                break;
            default:
                break;
        }
    }

    /** Whether something is of a kind its program names. */
    private boolean matches(SynthProgram.Target kind, String name, EntityLivingBase e) {
        EntityPlayer owner = getOwner();
        switch (kind) {
            case HOSTILES:
                return e instanceof IMob;
            case OWNER_ATTACKER:
                return owner != null && e == owner.getRevengeTarget();
            case SELF_ATTACKER:
                return e == getRevengeTarget();
            case PLAYERS:
                return e instanceof EntityPlayer;
            case NAMED:
                return e instanceof EntityPlayer && ((EntityPlayer) e).getGameProfile().getName().equalsIgnoreCase(name);
            case BOSSES:
                return !e.isNonBoss();
            case SYNTHEZOIDS:
                return e instanceof EntitySynthezoid;
            case UNDEAD:
                return e.getCreatureAttribute() == EnumCreatureAttribute.UNDEAD;
            default:
                return true;
        }
    }

    /** What it could go for, of a kind, within a range: alive, not its own side, not ignored. */
    private List<EntityLivingBase> candidates(SynthProgram.Target kind, @Nullable String name, double range) {
        String n = name == null ? "" : name;
        return world.getEntitiesWithinAABB(EntityLivingBase.class, getEntityBoundingBox().grow(range),
                e -> e != null && e != this && e.isEntityAlive() && !isOnSameTeam(e) && !spectating(e)
                        && !ignored(e) && matches(kind, n, e) && e.getDistanceSq(this) <= range * range);
    }

    @Nullable
    private EntityLivingBase nearest(SynthProgram.Target kind, String name, double range) {
        EntityLivingBase best = null;
        double bestD = Double.MAX_VALUE;
        for (EntityLivingBase e : candidates(kind, name, range)) {
            double d = e.getDistanceSq(this);
            if (d < bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    /** Whether its program says never to fight this. */
    private boolean ignored(EntityLivingBase e) {
        for (SynthProgram.Block b : ignoring) {
            if (matches(b.target(), b.text, e)) {
                return true;
            }
        }
        return false;
    }

    /** Counting down to blowing itself apart: faster beeps, a red glare; then the blast, and its stone and chip thrown clear. */
    private boolean selfDestructing() {
        int left = countdown() - 1;
        dataManager.set(COUNTDOWN, left);
        if (left % Math.max(2, left / 6) == 0) {
            sound(SoundEvents.BLOCK_NOTE_PLING, 2F, 2F - left / (float) DESTRUCT_TICKS);
        }
        if (left > 0) {
            return false;
        }
        Vec3d at = chest();
        fx(MsgTribunalFx.SYNTH_SLAM, posX, posY, posZ, 8D, 0, 0, getEntityId(), 40);
        fx(MsgTribunalFx.SYNTH_BURST, at.x, at.y, at.z, 6D, 0, 0, palette(), 20);
        if (!getStone().isEmpty()) {
            entityDropItem(takeStone(), 0F);
        }
        if (!brain.isEmpty()) {
            entityDropItem(brain.copy(), 0F);
            brain = ItemStack.EMPTY;
        }
        world.createExplosion(this, at.x, at.y, at.z, 5.0F, false);
        setDead();
        return true;
    }

    /** Knocked back, kinematically, by a blow that throws as Warlock's do. */
    public void knock(Vec3d by) {
        knock = knock.add(by);
    }

    /** Called back by its owner's glasses: here, fast, ready to fight. */
    public void recall() {
        startRush(2.4D, true);
    }

    /** Crouched in the cradle as the dry ice pours off it, then up and out, to hover. */
    private void emerging() {
        if (stateTicks < EMERGE_LEAP) {
            motionX = motionY = motionZ = 0D;
        }
        WorldServer server = (WorldServer) world;
        if (stateTicks < EMERGE_LEAP + 10) {
            for (int i = 0; i < 6; i++) {
                double a = rand.nextDouble() * Math.PI * 2.0D, r = 0.3D + rand.nextDouble() * 1.4D;
                server.spawnParticle(EnumParticleTypes.CLOUD, posX + Math.cos(a) * r, posY + 0.1D, posZ + Math.sin(a) * r,
                        0, Math.cos(a) * 0.08D, 0.01D, Math.sin(a) * 0.08D, 1.0D);
            }
        }
        if (stateTicks == 1) {
            playSound(SoundEvents.BLOCK_FIRE_EXTINGUISH, 1.6F, 0.5F);
            playSound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 1.2F, 1.4F);
        }
        if (stateTicks == EMERGE_LEAP) {
            Vec3d look = facing();
            motionX = look.x * 0.25D;
            motionY = 0.85D;
            motionZ = look.z * 0.25D;
            velocityChanged = true;
            playSound(SoundEvents.BLOCK_FIRE_EXTINGUISH, 1.2F, 0.8F);
            playSound(SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 1.0F, 0.6F);
            fx(MsgTribunalFx.SYNTH_BOOM, posX, posY + 0.2D, posZ, 0.0D, 1.0D, 0.0D, getEntityId(), 20);
            server.spawnParticle(EnumParticleTypes.CLOUD, posX, posY + 0.2D, posZ, 40, 0.8D, 0.1D, 0.8D, 0.05D);
        }
        if (stateTicks > EMERGE_LEAP) {
            motionX *= 0.8D;
            motionY *= 0.8D;
            motionZ *= 0.8D;
        }
        if (stateTicks >= EMERGE_TICKS) {
            setState(State.IDLE);
            EntityPlayer owner = getOwner();
            if (owner != null) {
                owner.sendMessage(styled(getVariant().title, TextFormatting.AQUA)
                        .appendSibling(styled(" opens its eyes, and knows you.", TextFormatting.GRAY)));
            }
        }
    }

    // ------------------------------------------------------------------ hovering, studying, choosing

    private void hover(int ticks) {
        setState(State.HOVER);
        float pace = getVariant() == Variant.WHITE_VISION ? 0.7F : getVariant() == Variant.ULTRON ? 0.9F : 1.0F;
        cooldown = Math.max(6, (int) (ticks * pace));
    }

    /** Hanging in the air a little above and away from its foe, circling, sizing it up. */
    private void hovering(EntityLivingBase target) {
        face(target, 0.3F);
        double rate = getVariant() == Variant.WHITE_VISION ? 0.022D : 0.016D;
        orbit += rate * (Math.sin(ticksExisted * 0.011D) > -0.3D ? 1D : -1D);
        double radius = 6.5D + 1.2D * Math.sin(ticksExisted * 0.035D);
        double x = target.posX + Math.cos(orbit) * radius, z = target.posZ + Math.sin(orbit) * radius;
        double y = Math.max(target.posY + 2.0D, floor(x, target.posY + 4D, z) + 1.8D);
        // Left behind, it closes the distance fast: the farther, the faster, and over whatever is in the way.
        double gap = getDistance(target);
        double pace = gap > 14D ? Math.min(1.7D, 0.55D + (gap - 14D) * 0.06D) : 0.55D;
        glide(new Vec3d(x, y + Math.sin(ticksExisted * 0.08D) * 0.15D, z), gap > 14D ? 0.25D : 0.12D, pace);
        if (gap > 14D && collidedHorizontally && !isPhasing()) {
            moveBy(new Vec3d(0D, 0.6D, 0D));
        }
        // The Space Stone: now and then it simply steps to the other side of you.
        if (stone() == EnumInfinityStone.SPACE && blinkCooldown == 0 && rand.nextInt(70) == 0) {
            blink(target, false);
        }
        if (--cooldown <= 0) {
            choose(target);
        }
    }

    /** Head on one side, a hand to its chin: it is working you out. */
    private void studying(EntityLivingBase target) {
        face(target, 0.25F);
        glide(getPositionVector().add(0D, Math.sin(stateTicks * 0.1D) * 0.03D, 0D), 1D, 0.1D);
        if (stateTicks == 18) {
            sound(SoundEvents.BLOCK_PORTAL_AMBIENT, 0.6F, 1.8F);
        }
        if (stateTicks >= STUDY_TICKS) {
            hover(12);
        }
    }

    private void choose(EntityLivingBase target) {
        Move next;
        if (pendingMove != null) {
            next = pendingMove;
            pendingMove = null;
        } else {
            Variant v = getVariant();
            double d = target.getDistance(this);
            boolean white = v == Variant.WHITE_VISION, ultron = v == Variant.ULTRON;
            int phase = v.caped ? (int) ((white ? 42 : 26) * (d > 5D ? 1.3D : 0.8D)) : 0;
            int combo = d < 8D ? (ultron ? 28 : 34) : 12;
            int drop = ultron ? 26 : 16;
            int beam = canBeam() ? (ultron ? 22 : white ? 20 : 32) : 0;
            int volley = ultron ? (d > 6D ? 38 : 22) : 0;
            // Its stone's own power whenever it is ready again: the reason to carry one.
            int signature = stone() != null && signatureCooldown == 0 ? (ultron ? 44 : 40) : 0;
            int hurl = target.width > 2.5F ? 0 : d < 10D ? (ultron ? 26 : 16) : 6;
            int technique = stone() != null && techniqueCooldown == 0 ? 34 : 0;
            int study = lastMove == Move.STUDY ? 0 : 6;
            do {
                int roll = rand.nextInt(phase + combo + drop + beam + volley + signature + hurl + technique + study);
                next = (roll -= phase) < 0 ? Move.PHASE : (roll -= combo) < 0 ? Move.COMBO : (roll -= drop) < 0 ? Move.DROP
                        : (roll -= beam) < 0 ? Move.BEAM : (roll -= volley) < 0 ? Move.VOLLEY
                        : (roll -= signature) < 0 ? Move.SIGNATURE : (roll -= hurl) < 0 ? Move.HURL
                        : (roll -= technique) < 0 ? Move.TECHNIQUE : Move.STUDY;
                // The phase strike is White Vision's signature; anything else, it mixes up.
            } while (next == lastMove && next != Move.PHASE);
        }
        start(next, target);
    }

    private void start(Move move, EntityLivingBase target) {
        lastMove = move;
        switch (move) {
            case STUDY:
                setState(State.STUDY);
                say(STUDY_LINES);
                break;
            case PHASE:
                passes = (getVariant() == Variant.WHITE_VISION ? 3 : 2) + (stone() == EnumInfinityStone.MIND ? 1 : 0);
                launchAt = null;
                setState(State.WINDUP);
                break;
            case COMBO:
                launched = false;
                if (stone() == EnumInfinityStone.SPACE && blinkCooldown == 0) {
                    blink(target, true);
                }
                setState(State.COMBO);
                break;
            case DROP:
                mark = null;
                setState(State.RISE);
                break;
            case BEAM:
                aim = chest(target);
                setState(State.CHARGE);
                break;
            case VOLLEY:
                setState(State.VOLLEY);
                break;
            case SIGNATURE:
                signatureCooldown = SIGNATURE_COOLDOWN;
                mark = null;
                liftTo = null;
                setState(State.SIGNATURE);
                say(SIGNATURE_LINES);
                break;
            case HURL:
                holding = false;
                setState(State.HURL);
                break;
            case TECHNIQUE:
                techniqueCooldown = 140;
                landed = false;
                mark = null;
                setState(State.TECHNIQUE);
                break;
        }
    }

    // ------------------------------------------------------------------ the phase strike

    /** Drawing back to one side of its foe, fading out of phase, a fist cocked. */
    private void windup(EntityLivingBase target) {
        int max = getVariant() == Variant.WHITE_VISION ? 3 : 2;
        int ticks = passes < max ? WINDUP_CHAINED : WINDUP_TICKS;
        if (stateTicks == 1) {
            if (launchAt == null) {
                Vec3d away = flat(getPositionVector().subtract(target.getPositionVector()));
                double spread = (rand.nextDouble() - 0.5D) * 1.4D;
                away = new Vec3d(away.x * Math.cos(spread) - away.z * Math.sin(spread), 0D, away.x * Math.sin(spread) + away.z * Math.cos(spread));
                Vec3d at = target.getPositionVector().add(away.scale(9D));
                launchAt = new Vec3d(at.x, Math.max(target.posY + 0.6D, floor(at.x, target.posY + 4D, at.z) + 0.8D), at.z);
            } else {
                launchAt = getPositionVector();
            }
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_CHARGE, c.x, c.y, c.z, 1.8D, 1, 0, getEntityId(), ticks);
            sound(SoundEvents.ENTITY_ILLAGER_PREPARE_MIRROR, 1.6F, 1.5F);
        }
        if (stateTicks == Math.min(4, ticks - 2)) {
            setPhasing(true);
            sound(SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 1.6F, 1.3F);
        }
        glide(launchAt, 0.3D, 1.1D);
        face(target, 0.5F);
        if (stateTicks >= ticks) {
            launch(target);
        }
    }

    private void launch(EntityLivingBase target) {
        Vec3d lead = new Vec3d(target.posX - target.prevPosX, 0D, target.posZ - target.prevPosZ).scale(4D);
        Vec3d at = chest(target).add(lead);
        Vec3d c = chest();
        dir = at.subtract(c).normalize();
        distance = at.distanceTo(c) + 4.5D;
        travelled = 0D;
        speed = 0.6D;
        landed = false;
        passes--;
        dashFrom = getPositionVector();
        faceAlong(dir);
        setState(State.DASH);
        fx(MsgTribunalFx.SYNTH_BOOM, c.x, c.y, c.z, dir.x, dir.y, dir.z, getEntityId(), 18);
        sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 2.5F, 1.4F);
        sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 1.5F, 1.8F);
    }

    /** Straight through its foe, out of phase: a cold shock passing through them as it goes. */
    private void dash(EntityLivingBase target) {
        speed = Math.min(2.3D, speed + 0.5D);
        Vec3d from = getPositionVector();
        Vec3d step = dir.scale(speed);
        if (!landed && target.isEntityAlive()) {
            Vec3d body = chest(target);
            Vec3d near = closest(from.add(0D, 1.2D, 0D), from.add(step).add(0D, 1.2D, 0D), body);
            if (near.distanceTo(body) < 1.4D) {
                landed = true;
                hitStop = 2;
                fx(MsgTribunalFx.SYNTH_IMPACT, body.x, body.y, body.z, dir.x, dir.y, dir.z, target.getEntityId(), palette() * 16);
                sound(SoundEvents.BLOCK_NOTE_CHIME, 2.5F, 0.5F);
                sound(SoundEvents.ENTITY_ENDERMEN_TELEPORT, 1.5F, 0.6F);
                harm(target, 0.06F);
                // Passing through someone leaves them reeling.
                target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 30, 2));
            }
        }
        moveBy(step);
        travelled += speed;
        if (travelled >= distance || stateTicks > DASH_MAX) {
            if (!clear(getEntityBoundingBox()) && stateTicks < DASH_MAX + 8) {
                // Still inside something: drift up out of it before coming back.
                moveBy(new Vec3d(0D, 0.4D, 0D));
                return;
            }
            solidify();
            setState(State.BACKHAND);
        }
    }

    /** Back into phase: a shock of light, and the dash's streak behind it. */
    private void solidify() {
        setPhasing(false);
        Vec3d c = chest();
        if (dashFrom != null) {
            fx(MsgTribunalFx.SYNTH_PHASE, dashFrom.x, dashFrom.y + 1.2D, dashFrom.z, c.x, c.y, c.z, getEntityId(), 14);
        }
        fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 16);
        sound(SoundEvents.BLOCK_NOTE_CHIME, 1.5F, 1.8F);
        sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 0.8F, 1.8F);
    }

    /** Spinning round on its foe, the back of its hand coming with it. */
    private void backhand(EntityLivingBase target) {
        face(target, stateTicks < BACKHAND_HIT ? 0.55F : 0.3F);
        if (stateTicks < BACKHAND_HIT) {
            Vec3d from = flat(getPositionVector().subtract(target.getPositionVector()));
            glide(target.getPositionVector().add(from.scale(2.0D)).add(0D, Math.max(0.0D, target.height - 1.6D), 0D), 0.35D, 1.4D);
        }
        if (stateTicks == 2) {
            sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.5F, 0.6F);
        }
        if (stateTicks == BACKHAND_HIT) {
            if (strike(target, 0.16F, 1.4D, 0.5D, true) && rand.nextInt(3) == 0) {
                say(LANDED);
            }
        }
        if (stateTicks >= BACKHAND_TICKS) {
            if (passes > 0 && target.getDistance(this) < 30D) {
                launchAt = getPositionVector();
                setState(State.WINDUP);
            } else {
                hover(30);
            }
        }
    }

    // ------------------------------------------------------------------ the combo

    /** In close: a palm, an elbow, a fist through the guard that launches, and a hammer as heavy as a mountain. */
    private void combo(EntityLivingBase target) {
        int t = stateTicks;
        if (t < COMBO_RISE || !launched) {
            Vec3d from = flat(getPositionVector().subtract(target.getPositionVector()));
            double y = Math.max(target.posY, floor(target.posX, target.posY + 2D, target.posZ) + 0.05D);
            glide(new Vec3d(target.posX + from.x * 1.6D, y, target.posZ + from.z * 1.6D), t < COMBO_PALM ? 0.45D : 0.3D, 1.6D);
            face(target, 0.6F);
        }
        if (t == 2) {
            sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 1.2F, 1.9F);
        }
        if (t == COMBO_PALM) {
            strike(target, 0.06F, 0.5D, 0.1D, false);
        } else if (t == COMBO_ELBOW) {
            strike(target, 0.07F, 0.7D, 0.15D, false);
        } else if (t == COMBO_UPPER - 3 && getVariant().caped) {
            // The fist goes out of phase, through whatever guard is up.
            setPhasing(true);
            sound(SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 1.2F, 1.8F);
        } else if (t == COMBO_UPPER) {
            setPhasing(false);
            launched = strike(target, 0.12F, 0.3D, 1.25D, true);
        } else if (t == COMBO_RISE && launched) {
            setDense(true);
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_DENSITY, c.x, c.y, c.z, 2.5D, 0, 0, getEntityId(), 12);
            sound(SoundEvents.BLOCK_ANVIL_PLACE, 1.0F, 0.5F);
        } else if (t > COMBO_RISE && t < COMBO_HAMMER && launched) {
            Vec3d back = flat(getPositionVector().subtract(target.getPositionVector())).scale(0.8D);
            glide(target.getPositionVector().add(back).add(0D, 2.6D, 0D), 0.5D, 1.6D);
            face(target, 0.8F);
        } else if (t == COMBO_HAMMER && launched) {
            Vec3d c = chest(target);
            if (c.distanceTo(chest()) < 4.5D) {
                fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y + 0.4D, c.z, 0D, -1D, 0D, target.getEntityId(), 2 + palette() * 16);
                sound(SoundEvents.BLOCK_ANVIL_LAND, 2F, 0.5F);
                sound(SoundEvents.ENTITY_IRONGOLEM_ATTACK, 2F, 0.6F);
                sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5F, 1.1F);
                harm(target, 0.18F);
                setMotion(target, target.motionX * 0.2D, -2.2D, target.motionZ * 0.2D);
                hitStop = 3;
            } else {
                sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 2F, 0.6F);
            }
        } else if (t == COMBO_HAMMER + 5) {
            setDense(false);
        }
        if (t >= COMBO_TICKS || t >= COMBO_RISE && !launched) {
            setPhasing(false);
            setDense(false);
            hover(32);
        }
    }

    /** One blow, at whatever is right in front of it. Returns whether it landed. */
    private boolean strike(EntityLivingBase target, float fraction, double knock, double lift, boolean big) {
        Vec3d c = chest(target);
        Vec3d forward = facing();
        double reach = chest().distanceTo(c);
        if (reach > 3.6D || forward.dotProduct(flat(c.subtract(chest()))) < 0.2D) {
            sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.5F, big ? 0.6F : 0.9F);
            return false;
        }
        swingArm(EnumHand.MAIN_HAND);
        Vec3d at = chest().add(c).scale(0.5D);
        fx(MsgTribunalFx.SYNTH_IMPACT, at.x, at.y, at.z, forward.x, big ? 0.8D : 0D, forward.z, target.getEntityId(), (big ? 1 : 0) + palette() * 16);
        sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 2F, big ? 0.6F : 0.85F);
        sound(SoundEvents.ENTITY_IRONGOLEM_ATTACK, 2F, big ? 0.7F : 1.1F);
        if (big) {
            sound(EternitySounds.COMET_IMPACT, 2F, 1.7F);
        }
        harm(target, fraction);
        push(target, forward, knock, lift);
        hitStop = big ? 3 : 1;
        return true;
    }

    // ------------------------------------------------------------------ the density drop

    /** Straight up, out of reach; the ground marked; and it makes itself heavy. */
    private void rising(EntityLivingBase target) {
        int t = stateTicks;
        if (t == 1) {
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_BOOM, c.x, c.y, c.z, 0D, 1D, 0D, getEntityId(), 20);
            sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 2.5F, 1.3F);
            sound(SoundEvents.ENTITY_FIREWORK_LAUNCH, 3F, 0.7F);
        }
        if (t <= RISE_CLIMB) {
            double climb = Math.min(1.8D, 0.35D + t * 0.13D);
            Vec3d over = new Vec3d(target.posX - posX, 0D, target.posZ - posZ).scale(0.08D);
            moveBy(new Vec3d(over.x, climb, over.z));
        }
        if (t == RISE_CLIMB) {
            Vec3d lead = new Vec3d(target.posX - target.prevPosX, 0D, target.posZ - target.prevPosZ).scale(5D);
            double x = target.posX + lead.x, z = target.posZ + lead.z;
            mark = new Vec3d(x, floor(x, target.posY + 3D, z), z);
            fx(MsgTribunalFx.SYNTH_MARK, mark.x, mark.y, mark.z, 5D, 0, 0, getEntityId(), RISE_TICKS - RISE_CLIMB + 12);
            sound(SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, 2.5F, 0.6F);
        }
        if (t == RISE_CLIMB + 3) {
            setDense(true);
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_DENSITY, c.x, c.y, c.z, 3.5D, 0, 0, getEntityId(), 16);
            sound(SoundEvents.BLOCK_ANVIL_PLACE, 2F, 0.4F);
            sound(SoundEvents.EVOCATION_ILLAGER_PREPARE_ATTACK, 1.5F, 0.6F);
        }
        if (mark != null) {
            faceToward(mark, 0.3F);
        }
        if (t >= RISE_TICKS) {
            if (mark == null) {
                setDense(false);
                hover(20);
                return;
            }
            speed = 0.5D;
            setState(State.DROP);
            sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 2.5F, 1.6F);
        }
    }

    /** Down like a meteor onto the mark. */
    private void dropping() {
        if (mark == null) {
            setDense(false);
            hover(20);
            return;
        }
        speed = Math.min(3.2D, speed + 0.5D);
        Vec3d toward = mark.subtract(getPositionVector());
        if (toward.length() <= speed || posY <= mark.y + 0.05D || stateTicks > 40) {
            moveBy(toward);
            impact();
            return;
        }
        double y = posY;
        moveBy(toward.normalize().scale(speed));
        faceToward(mark, 0.5F);
        if (collidedVertically && posY >= y - 0.01D) {
            // Something solid in the way: it lands on that instead.
            impact();
        }
    }

    private void impact() {
        setState(State.SLAM);
        Vec3d at = getPositionVector();
        fx(MsgTribunalFx.SYNTH_SLAM, at.x, at.y, at.z, 7D, 0, 0, getEntityId(), 40);
        sound(EternitySounds.COMET_IMPACT, 5F, 0.9F);
        sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 4F, 0.7F);
        sound(SoundEvents.BLOCK_ANVIL_LAND, 3F, 0.4F);
        for (EntityLivingBase victim : victims(at, 7D)) {
            double d = Math.sqrt(victim.getDistanceSq(at.x, at.y, at.z));
            float near = (float) (1D - d / 7D);
            harm(victim, 0.10F + 0.20F * near);
            push(victim, flat(victim.getPositionVector().subtract(at)), 0.5D + 1.1D * near, 0.5D + 0.6D * near);
        }
    }

    /** Down on one knee, fist in the ground. For a moment it is open. */
    private void slammed(EntityLivingBase target) {
        if (stateTicks == 8) {
            setDense(false);
        }
        if (stateTicks > 12) {
            face(target, 0.2F);
        }
        if (stateTicks >= SLAM_TICKS) {
            hover(28);
        }
    }

    // ------------------------------------------------------------------ the beam

    /** Hanging back, chest out, the light gathering in the stone (or Ultron's palms). */
    private void charging(EntityLivingBase target) {
        aim = chest(target);
        Vec3d away = flat(getPositionVector().subtract(target.getPositionVector()));
        double y = Math.max(target.posY + 2.2D, floor(posX, target.posY + 4D, posZ) + 2D);
        glide(new Vec3d(target.posX + away.x * 9D, y, target.posZ + away.z * 9D), 0.08D, 0.5D);
        faceToward(aim, 0.4F);
        if (stateTicks == 1) {
            Vec3d c = beamOrigin();
            fx(MsgTribunalFx.SYNTH_CHARGE, c.x, c.y, c.z, 2.6D, ultronBeam() ? 2 : 0, 0, getEntityId(), CHARGE_TICKS);
            sound(SoundEvents.BLOCK_NOTE_CHIME, 2F, 1.4F);
            sound(SoundEvents.ENTITY_GUARDIAN_ATTACK, 1.5F, 0.6F);
        }
        if (stateTicks >= CHARGE_TICKS) {
            setState(State.BEAM);
        }
    }

    /**
     * The beam, dragged after its foe; pushed back a little by what pours out of it. The Power Stone's is another thing:
     * unstable, never quite on its aim, crackling, its lightning leaping to whatever is near it, far harder, and ending
     * in a blast.
     */
    private void beam(EntityLivingBase target) {
        int t = stateTicks;
        boolean power = stone() == EnumInfinityStone.POWER;
        Vec3d want = chest(target);
        if (aim == null) {
            aim = want;
        }
        Vec3d toward = want.subtract(aim);
        double step = Math.min(toward.length(), ultronBeam() ? 0.26D : 0.32D);
        if (step > 1.0E-3D) {
            aim = aim.add(toward.normalize().scale(step));
        }
        faceToward(aim, 0.5F);
        Vec3d from = beamOrigin();
        Vec3d dirn = aim.subtract(from).normalize();
        if (power) {
            dirn = SynthBeam.wander(dirn, rand, t);
        }
        SynthBeam.Hit hit = SynthBeam.trace(world, this, from, dirn, this::isVictim);
        Vec3d end = hit.end();
        EntityLivingBase struck = hit.struck();
        fx(MsgTribunalFx.SYNTH_BEAM, from.x, from.y, from.z, end.x, end.y, end.z, getEntityId(), t | (power ? MsgTribunalFx.UNSTABLE : 0));
        // Its sound rides on it, played by the clients from the beam itself (SynthClient#hum).
        if (t == 1 && power) {
            sound(SoundEvents.ENTITY_LIGHTNING_IMPACT, 1.5F, 1.4F);
        }
        if (power && t % 3 == 0 && rand.nextInt(3) > 0) {
            // It crackles.
            sound(SoundEvents.ENTITY_LIGHTNING_IMPACT, 0.5F + rand.nextFloat() * 0.4F, 1.6F + rand.nextFloat() * 0.4F);
        }
        Vec3d back = dirn.scale(power ? -0.05D : -0.03D);
        moveBy(new Vec3d(back.x, back.y * 0.3D, back.z));
        if (t % 8 == 0 && struck == null && rand.nextInt(3) == 0 && world.getGameRules().getBoolean("mobGriefing")) {
            SynthBeam.scorch(world, this, from, end);
        }
        if (t % 4 == 0 && struck != null) {
            harm(struck, 0.05F * SynthBeam.strength(stone(), solar()));
            push(struck, dirn, power ? 0.45D : 0.3D, 0.08D);
            gift(struck, stone());
        }
        if (power && t % 4 == 2) {
            // Its lightning leaps to anyone close by it.
            for (EntityLivingBase near : SynthBeam.near(world, this, from, end, 1.8D, this::isVictim)) {
                if (near != struck) {
                    harm(near, 0.06F);
                    near.setFire(2);
                }
            }
        }
        if (t >= BEAM_FIRE) {
            if (power) {
                fx(MsgTribunalFx.SYNTH_BURST, end.x, end.y, end.z, 4.5D, 0, 0, palette(), 18);
                world.createExplosion(this, end.x, end.y, end.z, 2.4F, false);
                sound(SoundEvents.ENTITY_LIGHTNING_THUNDER, 2F, 1.3F);
            }
            hover(36);
        }
    }

    /** Each stone's gift, on every hit of its beam. */
    private void gift(EntityLivingBase victim, @Nullable EnumInfinityStone stone) {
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
                heal(2.0F);
                break;
            case MIND:
                victim.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 100, 1));
                break;
            default:
                break;
        }
    }

    /** Ultron fires from his palms, unless a stone in his brow gives him a better place to fire from. */
    private boolean ultronBeam() {
        return getVariant() == Variant.ULTRON && stone() == null;
    }

    private Vec3d beamOrigin() {
        return ultronBeam() ? hands() : brow();
    }

    // ------------------------------------------------------------------ Ultron's volley

    /** Blasts from one palm and then the other, from a comfortable distance. */
    private void volley(EntityLivingBase target) {
        int t = stateTicks;
        face(target, 0.4F);
        Vec3d away = flat(getPositionVector().subtract(target.getPositionVector()));
        double y = Math.max(target.posY + 2.2D, floor(posX, target.posY + 4D, posZ) + 2D);
        glide(new Vec3d(target.posX + away.x * 10D, y, target.posZ + away.z * 10D), 0.06D, 0.4D);
        if (t == 1) {
            Vec3d c = hands();
            fx(MsgTribunalFx.SYNTH_CHARGE, c.x, c.y, c.z, 1.6D, 2, 0, getEntityId(), VOLLEY_GATHER);
            sound(SoundEvents.BLOCK_NOTE_CHIME, 1.5F, 1.8F);
        }
        int shots = 6;
        int shot = t - VOLLEY_GATHER;
        if (shot >= 0 && shot % VOLLEY_GAP == 0 && shot / VOLLEY_GAP < shots) {
            int k = shot / VOLLEY_GAP;
            Vec3d hand = hand(k % 2 == 0);
            double pace = 1.3D;
            Vec3d at = chest(target);
            double flight = at.distanceTo(hand) / pace;
            at = at.add(new Vec3d(target.posX - target.prevPosX, 0D, target.posZ - target.prevPosZ).scale(flight * 0.8D));
            Vec3d vel = at.subtract(hand).normalize().scale(pace);
            Bolt bolt = new Bolt(nextBolt++, hand, vel);
            bolts.add(bolt);
            swingArm(k % 2 == 0 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND);
            fx(MsgTribunalFx.SYNTH_BOLT, hand.x, hand.y, hand.z, vel.x, vel.y, vel.z, bolt.id * 16 + palette(), 40);
            sound(EternitySounds.SYNTH_LASER, 1.4F, 1.35F + rand.nextFloat() * 0.25F);
            sound(SoundEvents.ENTITY_FIREWORK_BLAST, 1.2F, 0.8F);
        }
        if (t >= VOLLEY_GATHER + shots * VOLLEY_GAP + 8) {
            hover(32);
        }
    }

    private void tickBolts() {
        for (Bolt bolt : new ArrayList<>(bolts)) {
            if (!bolts.contains(bolt)) {
                continue;
            }
            bolt.age++;
            Vec3d next = bolt.pos.add(bolt.vel);
            boolean burst = bolt.age > 40;
            RayTraceResult wall = world.rayTraceBlocks(bolt.pos, next, false, true, false);
            if (wall != null && wall.typeOfHit == RayTraceResult.Type.BLOCK) {
                next = wall.hitVec;
                burst = true;
            }
            for (EntityLivingBase victim : victims(next, 3D)) {
                Vec3d body = victim.getPositionVector().add(0D, victim.height * 0.5D, 0D);
                if (closest(bolt.pos, next, body).distanceTo(body) < 1.1D) {
                    burst = true;
                }
            }
            bolt.pos = next;
            if (burst) {
                bolts.remove(bolt);
                fx(MsgTribunalFx.SYNTH_BURST, next.x, next.y, next.z, 2.4D, 0, 0, bolt.id * 16 + palette(), 14);
                world.playSound(null, next.x, next.y, next.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.3F, 1.6F);
                for (EntityLivingBase victim : victims(next, 2.6D)) {
                    harm(victim, 0.08F);
                    push(victim, flat(victim.getPositionVector().subtract(next)), 0.6D, 0.3D);
                    if (bolt.soul) {
                        victim.setFire(3);
                        victim.addPotionEffect(new PotionEffect(MobEffects.WITHER, 60, 0));
                        heal(2F);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ its stone's own power

    /**
     * What only its stone can do, once in a while. Power: it gathers the stone's light into itself and lets it go, a
     * nova that burns everything round it. Space: the floor opens under its foe, who falls out of the sky above, into
     * its fist. Time: its foe stopped where they stand, and between one moment and the next it is somewhere else round
     * them, striking, again and again, and then time starts. Reality: the Aether coils round its foe, crushing, and
     * bursts out of them. Soul: it tears at their soul, drinking their life into its own. Mind: it lifts them by their
     * mind, turns every monster nearby against its own kind, and throws them down.
     */
    private void signature(EntityLivingBase target) {
        EnumInfinityStone stone = stone();
        if (stone == null) {
            hover(10);
            return;
        }
        switch (stone) {
            case POWER:
                nova(target);
                break;
            case SPACE:
                rift(target);
                break;
            case TIME:
                stasis(target);
                break;
            case REALITY:
                bind(target);
                break;
            case SOUL:
                rend(target);
                break;
            case MIND:
                dominion(target);
                break;
        }
    }

    private void grip(EntityLivingBase held, int ticks) {
        Vec3d c = chest(held);
        EnumInfinityStone stone = stone();
        fx(MsgTribunalFx.SYNTH_GRIP, c.x, c.y, c.z, held.getEntityId(), stone == null ? 0 : stone.ordinal(), 0, getEntityId(), ticks);
    }

    /** Held where it stands: no walking, no falling, no being carried off. */
    private void pin(EntityLivingBase victim) {
        victim.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 4, 9, false, false));
        setMotion(victim, 0D, 0D, 0D);
        victim.fallDistance = 0F;
        if (victim instanceof EntityLiving) {
            ((EntityLiving) victim).getNavigator().clearPath();
        }
    }

    /** Hanging back from its foe, up a little, watching what it does to them. */
    private void standOff(EntityLivingBase target, double back, double up) {
        Vec3d away = flat(getPositionVector().subtract(target.getPositionVector()));
        double y = Math.max(target.posY + up, floor(posX, target.posY + up + 2D, posZ) + up);
        glide(new Vec3d(target.posX + away.x * back, y, target.posZ + away.z * back), 0.1D, 0.6D);
        face(target, 0.35F);
    }

    /** The Power Stone: the light gathered into it, crackling, until it can't hold it, and let go all at once. */
    private void nova(EntityLivingBase target) {
        int t = stateTicks;
        if (t < NOVA_BLAST) {
            standOff(target, 5D, 3.5D);
        }
        if (t == 1) {
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_CHARGE, c.x, c.y, c.z, 4.0D, 1, 0, getEntityId(), NOVA_BLAST);
            grip(this, NOVA_BLAST);
            sound(SoundEvents.BLOCK_NOTE_CHIME, 2F, 0.6F);
            sound(SoundEvents.EVOCATION_ILLAGER_PREPARE_ATTACK, 2F, 0.5F);
        }
        if (t > 4 && t < NOVA_BLAST && t % 3 == 0) {
            sound(SoundEvents.ENTITY_LIGHTNING_IMPACT, 0.4F + t / (float) NOVA_BLAST, 2F - t / (float) NOVA_BLAST * 0.6F);
        }
        if (t == NOVA_BLAST) {
            Vec3d c = chest();
            double reach = 10D;
            fx(MsgTribunalFx.SYNTH_NOVA, c.x, c.y, c.z, reach, 0, 0, getEntityId(), 30);
            fx(MsgTribunalFx.SYNTH_SLAM, c.x, floor(c.x, c.y, c.z), c.z, reach, 0, 0, getEntityId(), 40);
            sound(SoundEvents.ENTITY_LIGHTNING_THUNDER, 4F, 0.8F);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 4F, 0.6F);
            sound(EternitySounds.COMET_IMPACT, 4F, 1.2F);
            for (EntityLivingBase victim : victims(c, reach)) {
                float near = (float) (1D - Math.sqrt(victim.getDistanceSq(c.x, c.y, c.z)) / reach);
                harm(victim, 0.14F + 0.22F * near);
                Vec3d out = chest(victim).subtract(c);
                push(victim, out.lengthSquared() < 1.0E-4D ? facing() : out.normalize(), 1.0D + 1.4D * near, 0.5D + 0.5D * near);
                victim.setFire(5);
            }
            hitStop = 4;
        }
        if (t >= NOVA_TICKS) {
            hover(30);
        }
    }

    /** The Space Stone: the floor opens under its foe, and it is waiting in the sky they fall out of. */
    private void rift(EntityLivingBase target) {
        int t = stateTicks;
        if (t < RIFT_OPEN) {
            standOff(target, 4D, 2D);
            pin(target);
        }
        if (t == 1) {
            grip(target, RIFT_OPEN + 2);
            sound(SoundEvents.BLOCK_END_PORTAL_FRAME_FILL, 2F, 0.5F);
            sound(SoundEvents.BLOCK_PORTAL_TRIGGER, 0.6F, 1.8F);
        }
        if (t == RIFT_OPEN) {
            Vec3d from = chest(target);
            Vec3d to = null;
            for (double up : new double[]{11D, 8D, 5D}) {
                Vec3d at = target.getPositionVector().add(0D, up, 0D);
                if (target.world.getCollisionBoxes(target, target.getEntityBoundingBox().offset(0D, up, 0D)).isEmpty()) {
                    to = at;
                    break;
                }
            }
            if (to == null) {
                hover(10);
                return;
            }
            target.setPositionAndUpdate(to.x, to.y, to.z);
            setMotion(target, 0D, -0.1D, 0D);
            Vec3d now = chest(target);
            fx(MsgTribunalFx.SYNTH_PHASE, from.x, from.y, from.z, now.x, now.y, now.z, getEntityId(), 12);
            fx(MsgTribunalFx.SYNTH_SOLID, now.x, now.y, now.z, 0, 0, 0, getEntityId(), 12);
            sound(SoundEvents.ENTITY_ENDERMEN_TELEPORT, 2F, 0.6F);
            // It steps through after them, to above them.
            Vec3d over = to.add(0D, target.height + 1.2D, 0D);
            if (clear(getEntityBoundingBox().offset(over.x - posX, over.y - posY, over.z - posZ))) {
                Vec3d was = chest();
                setPosition(over.x, over.y, over.z);
                Vec3d c = chest();
                fx(MsgTribunalFx.SYNTH_PHASE, was.x, was.y, was.z, c.x, c.y, c.z, getEntityId(), 12);
            }
        }
        if (t > RIFT_OPEN && t < RIFT_STRIKE) {
            glide(target.getPositionVector().add(0D, target.height + 0.8D, 0D), 0.5D, 1.4D);
            face(target, 0.8F);
        }
        if (t == RIFT_STRIKE) {
            Vec3d c = chest(target);
            if (c.distanceTo(chest()) < 5D) {
                fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y + 0.4D, c.z, 0D, -1D, 0D, target.getEntityId(), 2 + palette() * 16);
                sound(SoundEvents.BLOCK_ANVIL_LAND, 2F, 0.5F);
                sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5F, 1.1F);
                harm(target, 0.16F);
                // Down, hard: the ground does the rest.
                setMotion(target, target.motionX * 0.2D, -3.0D, target.motionZ * 0.2D);
                target.fallDistance = Math.max(target.fallDistance, 6F);
                hitStop = 3;
            } else {
                sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 2F, 0.6F);
            }
        }
        if (t >= RIFT_TICKS) {
            hover(24);
        }
    }

    /**
     * The Time Stone: its foe held in a moment, and it everywhere round them in it, a blow from each side, and then
     * all the time it took at once.
     */
    private void stasis(EntityLivingBase target) {
        int t = stateTicks;
        if (t == 1) {
            grip(target, STASIS_LAST + 2);
            sound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 2F, 0.5F);
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.5F, 1.4F);
        }
        if (t < STASIS_LAST) {
            pin(target);
        }
        if (t < STASIS_FIRST) {
            Vec3d from = flat(getPositionVector().subtract(target.getPositionVector()));
            glide(target.getPositionVector().add(from.scale(2.4D)).add(0D, Math.max(0D, target.height - 1.6D), 0D), 0.3D, 1.2D);
            face(target, 0.5F);
        }
        if (t >= STASIS_FIRST && t < STASIS_LAST - 4 && (t - STASIS_FIRST) % STASIS_GAP == 0) {
            int k = (t - STASIS_FIRST) / STASIS_GAP;
            // Between one moment and the next: somewhere else round them.
            double a = Math.atan2(posZ - target.posZ, posX - target.posX) + 2.0D + rand.nextDouble() * 0.8D;
            Vec3d to = new Vec3d(target.posX + Math.cos(a) * 1.8D, target.posY + Math.max(0D, target.height - 1.6D),
                    target.posZ + Math.sin(a) * 1.8D);
            if (clear(getEntityBoundingBox().offset(to.x - posX, to.y - posY, to.z - posZ))) {
                Vec3d was = chest();
                setPosition(to.x, to.y, to.z);
                Vec3d c = chest();
                fx(MsgTribunalFx.SYNTH_PHASE, was.x, was.y, was.z, c.x, c.y, c.z, getEntityId(), 8);
            }
            face(target, 1F);
            strike(target, 0.045F, 0.05D, 0.02D, false);
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.5F, 0.7F + k * 0.15F);
        }
        if (t == STASIS_LAST) {
            face(target, 1F);
            // Time starts again, and every blow lands at once.
            strike(target, 0.12F, 1.8D, 0.6D, true);
            target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 80, 2));
            heal(4F);
            sound(SoundEvents.BLOCK_NOTE_BELL, 2F, 0.6F);
        }
        if (t >= STASIS_TICKS) {
            hover(26);
        }
    }

    /** The Reality Stone: the Aether coiled round its foe, tightening, blinding, until it bursts out of them. */
    private void bind(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 6D, 2D);
        if (t == 1) {
            grip(target, GRIP_RELEASE + 2);
            sound(SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 1.5F, 1.3F);
            sound(SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.8F, 1.6F);
        }
        if (t < GRIP_RELEASE) {
            pin(target);
            if (t % 5 == 0) {
                harm(target, 0.025F);
                target.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 40, 0));
                sound(SoundEvents.BLOCK_CHORUS_FLOWER_GROW, 1.5F, 0.6F);
            }
        }
        if (t == 20) {
            // It spreads, to anyone else near them.
            for (EntityLivingBase near : victims(chest(target), 6D)) {
                if (near != target) {
                    grip(near, GRIP_RELEASE - 18);
                    near.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 60, 0));
                    near.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 120, 0));
                    harm(near, 0.04F);
                }
            }
        }
        if (t == GRIP_RELEASE) {
            Vec3d c = chest(target);
            fx(MsgTribunalFx.SYNTH_BURST, c.x, c.y, c.z, 3.5D, 0, 0, palette(), 18);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 2F, 0.8F);
            sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 1.2F, 0.6F);
            harm(target, 0.14F);
            push(target, new Vec3d(0D, 1D, 0D), 0.6D, 0.6D);
            for (EntityLivingBase near : victims(c, 3.5D)) {
                if (near != target) {
                    harm(near, 0.06F);
                    push(near, flat(near.getPositionVector().subtract(c)), 0.8D, 0.3D);
                }
            }
        }
        if (t >= GRIP_TICKS) {
            hover(28);
        }
    }

    /** The Soul Stone: their soul torn at, their life drawn out of them and into it; and whoever else is near. */
    private void rend(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 5D, 1.5D);
        if (t == 1) {
            grip(target, GRIP_RELEASE + 2);
            sound(SoundEvents.ENTITY_VEX_CHARGE, 2F, 0.6F);
            sound(SoundEvents.ENTITY_WITHER_AMBIENT, 0.8F, 1.6F);
        }
        if (t < GRIP_RELEASE) {
            target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 5, 4, false, false));
            if (t % 4 == 0) {
                harm(target, 0.03F);
                heal(3F);
                sound(SoundEvents.ENTITY_VEX_AMBIENT, 1.2F, 0.8F + rand.nextFloat() * 0.4F);
            }
        }
        if (t == 20) {
            for (EntityLivingBase near : victims(chest(target), 7D)) {
                if (near != target) {
                    grip(near, GRIP_RELEASE - 18);
                    harm(near, 0.05F);
                    heal(2F);
                }
            }
        }
        if (t == GRIP_RELEASE) {
            Vec3d c = chest(target);
            fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y, c.z, 0D, 1D, 0D, target.getEntityId(), 1 + palette() * 16);
            sound(SoundEvents.ENTITY_VEX_CHARGE, 2.5F, 0.4F);
            sound(SoundEvents.ENTITY_WITHER_SHOOT, 1F, 0.7F);
            harm(target, 0.08F);
            target.addPotionEffect(new PotionEffect(MobEffects.WITHER, 80, 1));
            heal(6F);
        }
        if (t >= GRIP_TICKS) {
            hover(28);
        }
    }

    /**
     * The Mind Stone: its foe lifted by their mind and held, dazed; every monster near turned on its own kind (or on
     * its foe); then thrown down.
     */
    private void dominion(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 5D, 3D);
        if (t == 1) {
            liftTo = target.getPositionVector().add(0D, 4.5D, 0D);
            grip(target, GRIP_RELEASE);
            sound(SoundEvents.ENTITY_ILLAGER_CAST_SPELL, 2F, 0.8F);
            sound(SoundEvents.BLOCK_PORTAL_AMBIENT, 1F, 1.6F);
        }
        if (t < GRIP_RELEASE - 4 && liftTo != null) {
            Vec3d pull = liftTo.subtract(target.getPositionVector());
            setMotion(target, pull.x * 0.2D, MathHelper.clamp(pull.y * 0.25D, -0.3D, 0.45D), pull.z * 0.2D);
            target.fallDistance = 0F;
            if (target instanceof EntityLiving) {
                ((EntityLiving) target).getNavigator().clearPath();
            }
            if (t % 10 == 1) {
                target.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 120, 0));
                target.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 120, 1));
            }
        }
        if (t == 10) {
            int turned = 0;
            for (EntityLiving mob : world.getEntitiesWithinAABB(EntityLiving.class, getEntityBoundingBox().grow(14D),
                    e -> e != null && e != target && e instanceof IMob && e.isEntityAlive() && !isOnSameTeam(e) && e.isNonBoss())) {
                if (turned++ >= 6) {
                    break;
                }
                EntityLivingBase prey = target;
                if (target instanceof EntityLiving) {
                    // Monsters against monsters: whichever of its own kind is nearest it.
                    EntityLiving nearest = null;
                    double best = 14D * 14D;
                    for (EntityLiving other : world.getEntitiesWithinAABB(EntityLiving.class, mob.getEntityBoundingBox().grow(14D),
                            e -> e != null && e != mob && e instanceof IMob && e.isEntityAlive())) {
                        double d = other.getDistanceSq(mob);
                        if (d < best) {
                            best = d;
                            nearest = other;
                        }
                    }
                    if (nearest != null && rand.nextBoolean()) {
                        prey = nearest;
                    }
                }
                mob.setAttackTarget(prey);
                grip(mob, 24);
            }
            if (turned > 0) {
                sound(SoundEvents.EVOCATION_ILLAGER_PREPARE_WOLOLO, 1.5F, 1.3F);
            }
        }
        if (t == GRIP_RELEASE - 4) {
            Vec3d c = chest(target);
            fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y + 0.4D, c.z, 0D, -1D, 0D, target.getEntityId(), 2 + palette() * 16);
            sound(SoundEvents.BLOCK_ANVIL_LAND, 2F, 0.6F);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5F, 1.2F);
            harm(target, 0.14F);
            setMotion(target, 0D, -3.0D, 0D);
            target.fallDistance = Math.max(target.fallDistance, 4F);
            liftTo = null;
        }
        if (t >= GRIP_TICKS) {
            hover(28);
        }
    }

    // ------------------------------------------------------------------ its stone's second art

    /**
     * Its stone's lesser art, used more often than its {@link #signature}. Power: a fist charged with the stone, flown
     * into its foe, and it detonates. Space: it punches into portals by its own hands, and its fists come out of others
     * all round its foe. Time: a touch that ages them, sapping them, rotting their armour. Reality: it leaves an image of
     * itself where it was, goes unseen, and strikes from behind. Soul: soul fire flung from its brow at everyone it is
     * fighting, giving it their life. Mind: a wave of thought from its brow that knocks them reeling, dazes them, and
     * won't let them use what they hold.
     */
    private void technique(EntityLivingBase target) {
        EnumInfinityStone stone = stone();
        if (stone == null) {
            hover(10);
            return;
        }
        switch (stone) {
            case POWER:
                powerFist(target);
                break;
            case SPACE:
                portals(target);
                break;
            case TIME:
                decay(target);
                break;
            case REALITY:
                mirage(target);
                break;
            case SOUL:
                lash(target);
                break;
            case MIND:
                psionic(target);
                break;
        }
    }

    /** The Power Stone: the fist drawn back, filling with it, and flown in, and everything round where it lands thrown. */
    private void powerFist(EntityLivingBase target) {
        int t = stateTicks;
        if (t < POWERFIST_WIND) {
            standOff(target, 6D, 0.4D);
        }
        if (t == 1) {
            Vec3d h = hand(true);
            fx(MsgTribunalFx.SYNTH_CHARGE, h.x, h.y, h.z, 1.6D, 1, 0, getEntityId(), POWERFIST_WIND);
            sound(SoundEvents.EVOCATION_ILLAGER_PREPARE_ATTACK, 1.5F, 1.2F);
            sound(SoundEvents.BLOCK_NOTE_CHIME, 1.5F, 0.8F);
        }
        if (t == POWERFIST_WIND) {
            Vec3d c = chest();
            dir = chest(target).subtract(c).normalize();
            speed = 0.8D;
            faceAlong(dir);
            fx(MsgTribunalFx.SYNTH_BOOM, c.x, c.y, c.z, dir.x, dir.y, dir.z, getEntityId(), 16);
            sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 2F, 1.1F);
        }
        if (t > POWERFIST_WIND && !landed) {
            speed = Math.min(2.4D, speed + 0.4D);
            Vec3d step = dir.scale(speed);
            Vec3d body = chest(target), from = chest();
            Vec3d near = closest(from, from.add(step), body);
            if (near.distanceTo(body) < 1.7D) {
                landed = true;
                moveBy(near.subtract(from).subtract(dir.scale(1.0D)));
                face(target, 1F);
                swingArm(EnumHand.MAIN_HAND);
                fx(MsgTribunalFx.SYNTH_BURST, body.x, body.y, body.z, 4.5D, 0, 0, palette(), 18);
                fx(MsgTribunalFx.SYNTH_SLAM, body.x, floor(body.x, body.y, body.z), body.z, 4.5D, 0, 0, getEntityId(), 30);
                sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 3F, 0.8F);
                sound(SoundEvents.ENTITY_LIGHTNING_IMPACT, 2F, 1.2F);
                sound(EternitySounds.COMET_IMPACT, 2F, 1.4F);
                harm(target, 0.2F);
                push(target, dir, 2.2D, 0.6D);
                target.setFire(3);
                for (EntityLivingBase victim : victims(body, 4.5D)) {
                    if (victim != target) {
                        harm(victim, 0.08F);
                        push(victim, flat(victim.getPositionVector().subtract(body)), 1.2D, 0.4D);
                    }
                }
                hitStop = 4;
            } else {
                moveBy(step);
                if (t > POWERFIST_WIND + 14) {
                    landed = true;
                    sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 2F, 0.6F);
                }
            }
        }
        if (t >= POWERFIST_TICKS) {
            hover(26);
        }
    }

    /** The Space Stone: a portal by each fist as it throws it, and the fist out of another, somewhere round its foe. */
    private void portals(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 6D, 1D);
        int shot = t - PORTAL_FIRST;
        if (shot >= 0 && shot % PORTAL_GAP == 0 && shot / PORTAL_GAP < PORTAL_HITS) {
            int k = shot / PORTAL_GAP;
            boolean last = k == PORTAL_HITS - 1, right = k % 2 == 0;
            Vec3d f = facing();
            Vec3d h = hand(right).add(f.scale(0.4D));
            fx(MsgTribunalFx.SYNTH_PORTAL, h.x, h.y, h.z, f.x, f.y, f.z, getEntityId(), 8);
            double a = rand.nextDouble() * Math.PI * 2D;
            Vec3d n = new Vec3d(Math.cos(a), (rand.nextDouble() - 0.3D) * 1.2D, Math.sin(a)).normalize();
            Vec3d body = chest(target);
            Vec3d exit = body.add(n.scale(1.5D));
            fx(MsgTribunalFx.SYNTH_PORTAL, exit.x, exit.y, exit.z, -n.x, -n.y, -n.z, getEntityId(), 8);
            Vec3d hit = body.add(n.scale(0.4D));
            fx(MsgTribunalFx.SYNTH_IMPACT, hit.x, hit.y, hit.z, -n.x, -n.y, -n.z, target.getEntityId(), (last ? 1 : 0) + palette() * 16);
            swingArm(right ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND);
            harm(target, last ? 0.1F : 0.045F);
            push(target, n.scale(-1D), last ? 1.4D : 0.25D, 0.1D);
            sound(SoundEvents.ENTITY_ENDERMEN_TELEPORT, 1F, 1.5F + rand.nextFloat() * 0.3F);
            sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.5F, last ? 0.6F : 0.9F);
        }
        if (t >= PORTAL_FIRST + PORTAL_GAP * PORTAL_HITS + 8) {
            hover(26);
        }
    }

    /** The Time Stone: a touch, and years go by in them: weak, hungry, withering, their armour rotting on them. */
    private void decay(EntityLivingBase target) {
        int t = stateTicks;
        if (t < DECAY_TOUCH) {
            Vec3d from = flat(getPositionVector().subtract(target.getPositionVector()));
            glide(target.getPositionVector().add(from.scale(1.6D)).add(0D, Math.max(0D, target.height - 1.6D), 0D), 0.3D, 1.4D);
            face(target, 0.6F);
        }
        if (t == 1) {
            Vec3d h = hand(true);
            fx(MsgTribunalFx.SYNTH_CHARGE, h.x, h.y, h.z, 1.2D, 1, 0, getEntityId(), DECAY_TOUCH);
            sound(SoundEvents.BLOCK_NOTE_BELL, 1.2F, 1.8F);
        }
        if (t == DECAY_TOUCH) {
            Vec3d c = chest(target);
            if (c.distanceTo(chest()) > 3.6D) {
                sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.5F, 0.8F);
                hover(16);
                return;
            }
            swingArm(EnumHand.MAIN_HAND);
            grip(target, 24);
            fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y, c.z, facing().x, 0D, facing().z, target.getEntityId(), palette() * 16);
            harm(target, 0.06F);
            target.addPotionEffect(new PotionEffect(MobEffects.WITHER, 100, 1));
            target.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 140, 1));
            target.addPotionEffect(new PotionEffect(MobEffects.HUNGER, 140, 2));
            target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 100, 1));
            for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
                ItemStack worn = target.getItemStackFromSlot(slot);
                if (slot.getSlotType() == EntityEquipmentSlot.Type.ARMOR && worn.isItemStackDamageable()) {
                    worn.damageItem(Math.max(1, worn.getMaxDamage() * 15 / 100), target);
                }
            }
            sound(SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.5F, 1.4F);
            sound(SoundEvents.ENTITY_ITEM_BREAK, 1F, 0.6F);
        }
        if (t > DECAY_TOUCH) {
            standOff(target, 4D, 1D);
        }
        if (t >= DECAY_TICKS) {
            hover(24);
        }
    }

    /** The Reality Stone: its image left shimmering where it was, and it unseen, behind them. */
    private void mirage(EntityLivingBase target) {
        int t = stateTicks;
        if (t == 1) {
            mark = chest();
            mirage = true;
            setInvisible(true);
            fx(MsgTribunalFx.SYNTH_SOLID, mark.x, mark.y, mark.z, 0, 0, 0, getEntityId(), 10);
            sound(SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 2F, 0.8F);
            sound(SoundEvents.ENTITY_ILLAGER_CAST_SPELL, 1.2F, 1.3F);
        }
        if (t < MIRAGE_STRIKE) {
            if (mark != null && t % 4 == 0) {
                // Its image, still standing where it was.
                fx(MsgTribunalFx.SYNTH_SOLID, mark.x, mark.y, mark.z, 0, 0, 0, getEntityId(), 6);
            }
            Vec3d back = flat(target.getLookVec()).scale(-2.0D);
            glide(target.getPositionVector().add(back).add(0D, Math.max(0D, target.height - 1.6D), 0D), 0.2D, 1.0D);
            face(target, 0.4F);
        }
        if (t == MIRAGE_STRIKE) {
            mirage = false;
            setInvisible(false);
            Vec3d c = chest();
            fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 12);
            face(target, 1F);
            if (strike(target, 0.16F, 1.5D, 0.5D, true)) {
                target.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 60, 0));
                target.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 140, 0));
            }
        }
        if (t >= MIRAGE_TICKS) {
            hover(24);
        }
    }

    /** The Soul Stone: soul fire flung from its brow, at its foe and at everyone else it is fighting. */
    private void lash(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 7D, 2D);
        if (t == 1) {
            Vec3d b = brow();
            fx(MsgTribunalFx.SYNTH_CHARGE, b.x, b.y, b.z, 1.8D, 0, 0, getEntityId(), LASH_FIRST);
            sound(SoundEvents.ENTITY_VEX_CHARGE, 2F, 0.7F);
        }
        int shot = t - LASH_FIRST;
        if (shot >= 0 && shot % LASH_GAP == 0 && shot / LASH_GAP < LASH_SHOTS) {
            int k = shot / LASH_GAP;
            List<EntityLivingBase> foes = new ArrayList<>();
            foes.add(target);
            for (EntityLivingBase near : victims(chest(target), 10D)) {
                if (near != target) {
                    foes.add(near);
                }
            }
            EntityLivingBase prey = foes.get(k % Math.min(3, foes.size()));
            Vec3d from = brow();
            double pace = 1.1D;
            Vec3d at = chest(prey);
            at = at.add(new Vec3d(prey.posX - prey.prevPosX, 0D, prey.posZ - prey.prevPosZ).scale(at.distanceTo(from) / pace * 0.8D));
            Vec3d vel = at.subtract(from).normalize().scale(pace);
            Bolt bolt = new Bolt(nextBolt++, from, vel);
            bolt.soul = true;
            bolts.add(bolt);
            fx(MsgTribunalFx.SYNTH_BOLT, from.x, from.y, from.z, vel.x, vel.y, vel.z, bolt.id * 16 + palette(), 40);
            sound(SoundEvents.ENTITY_VEX_CHARGE, 1.5F, 1F + rand.nextFloat() * 0.3F);
            sound(SoundEvents.ENTITY_BLAZE_SHOOT, 1F, 0.6F);
        }
        if (t >= LASH_FIRST + LASH_GAP * LASH_SHOTS + 10) {
            hover(26);
        }
    }

    /** The Mind Stone: fingers to its brow; then a wave of thought out of it that nobody in its way can think through. */
    private void psionic(EntityLivingBase target) {
        int t = stateTicks;
        standOff(target, 5D, 1.5D);
        if (t == 1) {
            Vec3d b = brow();
            fx(MsgTribunalFx.SYNTH_CHARGE, b.x, b.y, b.z, 2.2D, 0, 0, getEntityId(), PSI_RELEASE);
            sound(SoundEvents.BLOCK_PORTAL_AMBIENT, 1F, 2F);
            sound(SoundEvents.ENTITY_ILLAGER_PREPARE_BLINDNESS, 1.5F, 1.4F);
        }
        if (t == PSI_RELEASE) {
            Vec3d from = brow();
            Vec3d look = chest(target).subtract(from).normalize();
            fx(MsgTribunalFx.SYNTH_BOOM, from.x, from.y, from.z, look.x, look.y, look.z, getEntityId(), 18);
            Vec3d on = from.add(look.scale(3.5D));
            fx(MsgTribunalFx.SYNTH_BOOM, on.x, on.y, on.z, look.x, look.y, look.z, getEntityId(), 18);
            sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 1.5F, 1.8F);
            sound(SoundEvents.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.5F, 1.6F);
            for (EntityLivingBase victim : victims(from, 10D)) {
                Vec3d to = chest(victim).subtract(from);
                double dist = to.length();
                if (dist < 0.5D || to.scale(1D / dist).dotProduct(look) > 0.6D) {
                    float near = (float) (1D - dist / 10D);
                    harm(victim, 0.06F + 0.08F * near);
                    push(victim, look, 1.0D + 0.8D * near, 0.3D);
                    victim.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 160, 0));
                    victim.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 60, 1));
                    victim.addPotionEffect(new PotionEffect(MobEffects.WEAKNESS, 100, 1));
                    disarm(victim);
                }
            }
        }
        if (t >= PSI_TICKS) {
            hover(26);
        }
    }

    /** Its mind won't let it use what it holds: a player's items are put out of use a while, a monster drops its own. */
    private void disarm(EntityLivingBase victim) {
        if (victim instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) victim;
            boolean any = false;
            for (EnumHand hand : EnumHand.values()) {
                ItemStack held = player.getHeldItem(hand);
                if (!held.isEmpty()) {
                    player.getCooldownTracker().setCooldown(held.getItem(), 100);
                    any = true;
                }
            }
            if (any) {
                player.sendStatusMessage(styled("Your mind won't let you use what you're holding.", TextFormatting.YELLOW), true);
            }
        } else if (victim instanceof EntityLiving && !victim.getHeldItemMainhand().isEmpty()) {
            victim.entityDropItem(victim.getHeldItemMainhand().copy(), 0F);
            victim.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    // ------------------------------------------------------------------ its stone's defence

    private static boolean projectile(@Nullable Entity e) {
        return e instanceof IProjectile || e instanceof EntityFireball;
    }

    /**
     * Each stone's own defence, before a blow lands; returns how much of it still lands (0: none). Power: its light
     * bursts out and throws whoever struck it, and takes most of the blow. Space: what is fired at it goes through a
     * portal and back at whoever fired it. Reality: the blow passes through an image of it, and it is beside it,
     * leaving them reeling. Soul: whoever lays a hand on it gives up some of their life to it. Mind: nothing fired at
     * it ever reaches it (and it slips out of the way of blows, {@link #attackEntityFrom}). Time: {@link #rewind}.
     */
    private float ward(DamageSource source, @Nullable Entity by, float amount, EnumInfinityStone stone) {
        Entity direct = source.getImmediateSource();
        switch (stone) {
            case POWER:
                if (by instanceof EntityLivingBase && wardCooldown == 0 && rand.nextFloat() < 0.35F && by.getDistanceSq(this) < 36D) {
                    EntityLivingBase living = (EntityLivingBase) by;
                    wardCooldown = 60;
                    Vec3d c = chest();
                    fx(MsgTribunalFx.SYNTH_BURST, c.x, c.y, c.z, 2.8D, 0, 0, palette(), 12);
                    sound(SoundEvents.ENTITY_LIGHTNING_IMPACT, 1.2F, 1.6F);
                    sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1F, 1.6F);
                    harm(living, 0.05F);
                    push(living, flat(living.getPositionVector().subtract(getPositionVector())), 1.8D, 0.5D);
                    living.setFire(3);
                    return amount * 0.4F;
                }
                break;
            case SPACE:
                if (projectile(direct) && rand.nextFloat() < 0.75F) {
                    if (!returning.contains(direct)) {
                        returning.add(direct);
                    }
                    return 0F;
                }
                break;
            case REALITY:
                if (by instanceof EntityLivingBase && direct == by && wardCooldown == 0 && rand.nextFloat() < 0.3F) {
                    EntityLivingBase living = (EntityLivingBase) by;
                    wardCooldown = 50;
                    Vec3d was = chest();
                    fx(MsgTribunalFx.SYNTH_SOLID, was.x, was.y, was.z, 0, 0, 0, getEntityId(), 12);
                    Vec3d side = new Vec3d(-facing().z, 0D, facing().x).scale(rand.nextBoolean() ? 2.2D : -2.2D);
                    if (clear(getEntityBoundingBox().offset(side.x, side.y, side.z))) {
                        setPosition(posX + side.x, posY, posZ + side.z);
                    }
                    living.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 100, 0));
                    living.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 25, 0));
                    sound(SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 1.5F, 0.7F);
                    return 0F;
                }
                break;
            case SOUL:
                if (by instanceof EntityLivingBase && direct == by && by.isEntityAlive()
                        && ("player".equals(source.getDamageType()) || "mob".equals(source.getDamageType()))) {
                    EntityLivingBase living = (EntityLivingBase) by;
                    living.attackEntityFrom(DamageSource.causeIndirectMagicDamage(this, this), amount * 0.3F);
                    heal(amount * 0.3F);
                    Vec3d c = chest(living);
                    fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 8);
                    sound(SoundEvents.ENTITY_VEX_HURT, 1F, 1.2F);
                }
                break;
            case MIND:
                if (projectile(direct)) {
                    Vec3d c = chest();
                    fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 6);
                    sound(SoundEvents.BLOCK_GLASS_HIT, 1.2F, 1.8F);
                    return 0F;
                }
                break;
            default:
                break;
        }
        return amount;
    }

    /** The Space Stone: what was fired at it, out of a portal by it and back at whoever fired it (now its own). */
    private void sendBack() {
        if (returning.isEmpty()) {
            return;
        }
        for (Entity projectile : returning) {
            if (projectile.isDead) {
                continue;
            }
            Entity shooter = projectile instanceof EntityArrow ? ((EntityArrow) projectile).shootingEntity
                    : projectile instanceof EntityFireball ? ((EntityFireball) projectile).shootingEntity
                    : projectile instanceof EntityThrowable ? ((EntityThrowable) projectile).getThrower() : null;
            Vec3d to = shooter != null && shooter != this ? new Vec3d(shooter.posX, shooter.posY + shooter.height * 0.6D, shooter.posZ) : chest().add(facing().scale(10D));
            Vec3d out = to.subtract(chest()).normalize();
            Vec3d start = chest().add(out.scale(1.4D));
            projectile.setPosition(start.x, start.y, start.z);
            projectile.motionX = out.x * 2.0D;
            projectile.motionY = out.y * 2.0D;
            projectile.motionZ = out.z * 2.0D;
            if (projectile instanceof EntityArrow) {
                ((EntityArrow) projectile).shootingEntity = this;
            } else if (projectile instanceof EntityFireball) {
                EntityFireball fireball = (EntityFireball) projectile;
                fireball.shootingEntity = this;
                fireball.accelerationX = out.x * 0.1D;
                fireball.accelerationY = out.y * 0.1D;
                fireball.accelerationZ = out.z * 0.1D;
            }
            projectile.velocityChanged = true;
            fx(MsgTribunalFx.SYNTH_PORTAL, start.x, start.y, start.z, out.x, out.y, out.z, getEntityId(), 10);
            sound(SoundEvents.ENTITY_ENDERMEN_TELEPORT, 1F, 1.8F);
        }
        returning.clear();
    }

    /** The Time Stone: back to how it was five seconds ago, where it was then, before the blow that would have broken it. */
    private void rewind() {
        rewindCooldown = 1200;
        int i = (ticksExisted + 1) % HISTORY;
        Vec3d was = chest();
        Vec3d then = pastPos[i];
        if (then != null && clear(getEntityBoundingBox().offset(then.x - posX, then.y - posY, then.z - posZ))) {
            setPosition(then.x, then.y, then.z);
        }
        setHealth(Math.max(getHealth(), Math.max(pastHealth[i], getMaxHealth() * 0.45F)));
        poise = 0F;
        Vec3d c = chest();
        fx(MsgTribunalFx.SYNTH_PHASE, was.x, was.y, was.z, c.x, c.y, c.z, getEntityId(), 16);
        fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 16);
        sound(SoundEvents.BLOCK_NOTE_BELL, 2F, 0.6F);
        sound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 1.5F, 0.5F);
        say(new String[][]{{"Not yet."}, {"Reverting."}, {"Let's try that again."}});
        if (fighting) {
            setPhasing(false);
            setDense(false);
            hover(14);
        }
    }

    // ------------------------------------------------------------------ the hurl

    /** In fast, seizes its foe, carries them up with it, and hurls them down and away. */
    private void hurl(EntityLivingBase target) {
        int t = stateTicks;
        if (t < HURL_GRAB) {
            Vec3d from = flat(getPositionVector().subtract(target.getPositionVector()));
            glide(target.getPositionVector().add(from.scale(1.3D)).add(0D, Math.max(0D, target.height - 1.6D), 0D), 0.45D, 1.8D);
            face(target, 0.7F);
            if (t == 2) {
                sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 1.5F, 1.7F);
            }
        }
        if (t == HURL_GRAB) {
            if (chest().distanceTo(chest(target)) > 3.4D) {
                sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.5F, 0.7F);
                hover(16);
                return;
            }
            holding = true;
            swingArm(EnumHand.MAIN_HAND);
            Vec3d c = chest(target);
            fx(MsgTribunalFx.SYNTH_IMPACT, c.x, c.y, c.z, facing().x, 0.3D, facing().z, target.getEntityId(), palette() * 16);
            sound(SoundEvents.ENTITY_IRONGOLEM_ATTACK, 2F, 0.8F);
            sound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.5F, 0.7F);
            harm(target, 0.04F);
            say(LANDED);
        }
        if (holding && t > HURL_GRAB && t < HURL_THROW) {
            // Up, with them held out before it.
            double climb = Math.min(0.55D, 0.12D + (t - HURL_GRAB) * 0.04D);
            moveBy(new Vec3d(0D, climb, 0D));
            Vec3d hold = chest().add(facing().scale(1.3D)).subtract(0D, target.height * 0.5D, 0D);
            Vec3d pull = hold.subtract(target.getPositionVector()).scale(0.6D);
            setMotion(target, pull.x, pull.y, pull.z);
            target.fallDistance = 0F;
            if (target instanceof EntityLiving) {
                ((EntityLiving) target).getNavigator().clearPath();
            }
        }
        if (holding && t == HURL_THROW) {
            Vec3d down = facing().add(0D, -1.1D, 0D).normalize();
            setMotion(target, down.x * 2.6D, down.y * 2.6D, down.z * 2.6D);
            // The ground does the rest.
            target.fallDistance = 8F;
            harm(target, 0.08F);
            swingArm(EnumHand.MAIN_HAND);
            Vec3d c = chest(target);
            fx(MsgTribunalFx.SYNTH_BOOM, c.x, c.y, c.z, down.x, down.y, down.z, getEntityId(), 16);
            sound(SoundEvents.ENTITY_FIREWORK_LARGE_BLAST, 2F, 0.8F);
            sound(SoundEvents.ENTITY_ENDERDRAGON_FLAP, 2F, 1.4F);
            holding = false;
        }
        if (t >= HURL_TICKS) {
            hover(30);
        }
    }

    // ------------------------------------------------------------------ evading, reeling, blinking

    /** Struck, it slips out of phase and aside, and comes straight back at you. */
    private void startEvade(@Nullable Entity by) {
        Vec3d away = by == null ? facing() : flat(getPositionVector().subtract(by.getPositionVector()));
        Vec3d side = new Vec3d(-away.z, 0D, away.x).scale(rand.nextBoolean() ? 1D : -1D);
        evadeDir = side.add(away.scale(0.4D)).normalize();
        setDense(false);
        holding = false;
        liftTo = null;
        Vec3d c = chest();
        Vec3d to = c.add(evadeDir.scale(3.2D));
        setPhasing(true);
        setState(State.EVADE);
        fx(MsgTribunalFx.SYNTH_PHASE, c.x, c.y, c.z, to.x, to.y, to.z, getEntityId(), 10);
        sound(SoundEvents.ENTITY_ILLAGER_MIRROR_MOVE, 1.5F, 1.6F);
        pendingMove = getVariant().caped && rand.nextBoolean() ? Move.PHASE : Move.COMBO;
    }

    private void evading() {
        double strength = 0.55D * (EVADE_TICKS - stateTicks) / EVADE_TICKS;
        moveBy(evadeDir.scale(Math.max(0D, strength)));
        if (stateTicks >= EVADE_TICKS) {
            if (clear(getEntityBoundingBox())) {
                setPhasing(false);
                Vec3d c = chest();
                fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 10);
                hover(4);
            } else if (stateTicks > EVADE_TICKS + 10) {
                // Slipped into something solid: up out of it.
                moveBy(new Vec3d(0D, 0.3D, 0D));
            }
        }
    }

    private void stagger() {
        setPhasing(false);
        setDense(false);
        poise = 0F;
        setState(State.STAGGER);
        sound(SoundEvents.ENTITY_IRONGOLEM_HURT, 2F, 0.8F);
        say(HURT);
    }

    private void staggered(EntityLivingBase target) {
        if (stateTicks < 8) {
            Vec3d back = facing().scale(-0.32D * (8 - stateTicks) / 8D);
            moveBy(new Vec3d(back.x, 0.04D, back.z));
        }
        if (stateTicks > 18) {
            face(target, 0.1F);
        }
        if (stateTicks >= STAGGER_TICKS) {
            hover(22);
        }
    }

    /** The Space Stone: it steps through space, to behind its foe or to the other side of it. */
    private void blink(EntityLivingBase target, boolean behind) {
        Vec3d from = chest();
        for (int tries = 0; tries < 8; tries++) {
            Vec3d to;
            if (behind) {
                Vec3d back = flat(target.getLookVec()).scale(-1.8D);
                to = target.getPositionVector().add(back);
            } else {
                double a = rand.nextDouble() * Math.PI * 2.0D;
                to = target.getPositionVector().add(Math.cos(a) * 6.5D, 2.0D + rand.nextDouble() * 1.5D, Math.sin(a) * 6.5D);
            }
            if (clear(getEntityBoundingBox().offset(to.x - posX, to.y - posY, to.z - posZ))) {
                setPosition(to.x, to.y, to.z);
                Vec3d c = chest();
                fx(MsgTribunalFx.SYNTH_PHASE, from.x, from.y, from.z, c.x, c.y, c.z, getEntityId(), 12);
                fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 12);
                sound(SoundEvents.ENTITY_ENDERMEN_TELEPORT, 1.5F, 0.7F);
                blinkCooldown = 100;
                face(target, 1F);
                return;
            }
            behind = false;
        }
    }

    // ------------------------------------------------------------------ out of a fight

    /**
     * With an owner, and not told to stay: keeps a few blocks off them on whatever side it is on ({@link #followSpot}),
     * walking when they walk and flying when they fly, and lets them be once it is there. Left far behind,
     * {@link #calmTick} flies it back fast instead.
     */
    private class FollowOwnerGoal extends EntityAIBase {

        FollowOwnerGoal() {
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            EntityPlayer owner = getOwner();
            return calm() && owner != null && !isStaying() && !owner.isSpectator() && owner.world == world
                    && distSq(followSpot(owner)) > 3.0D * 3.0D;
        }

        @Override
        public boolean shouldContinueExecuting() {
            EntityPlayer owner = getOwner();
            return calm() && owner != null && !isStaying() && owner.world == world && distSq(followSpot(owner)) > 1.4D * 1.4D;
        }

        @Override
        public void resetTask() {
            navigator.clearPath();
        }

        @Override
        public void updateTask() {
            EntityPlayer owner = getOwner();
            if (owner == null) {
                return;
            }
            getLookHelper().setLookPositionWithEntity(owner, 10.0F, getVerticalFaceSpeed());
            Vec3d spot = followSpot(owner);
            double far = distSq(spot);
            double pace = walking ? (far > 8D * 8D ? 1.6D : 1.15D) : 1.3D;
            if (navigator.noPath() || ticksExisted % 8 == 0) {
                if (!navigator.tryMoveToXYZ(spot.x, spot.y, spot.z, pace)) {
                    moveHelper.setMoveTo(spot.x, spot.y, spot.z, pace);
                }
            }
        }
    }

    /** A rogue keeps away from people: it flies off from anyone who comes near. */
    private class KeepAwayGoal extends EntityAIBase {

        @Nullable
        private EntityPlayer near;

        KeepAwayGoal() {
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            if (!calm() || getOwnerId() != null) {
                return false;
            }
            near = null;
            double best = 14.0D * 14.0D;
            for (EntityPlayer player : world.playerEntities) {
                double d = player.getDistanceSq(EntitySynthezoid.this);
                if (d < best && !player.isSpectator() && !player.isCreative()) {
                    best = d;
                    near = player;
                }
            }
            return near != null;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return calm() && near != null && near.isEntityAlive() && getDistanceSq(near) < 26.0D * 26.0D;
        }

        @Override
        public void updateTask() {
            if (near == null) {
                return;
            }
            Vec3d away = new Vec3d(posX - near.posX, 0.0D, posZ - near.posZ);
            if (away.lengthSquared() < 1.0E-4D) {
                away = new Vec3d(1.0D, 0.0D, 0.0D);
            }
            away = away.normalize().scale(10.0D);
            // To a few blocks over their head, and no higher.
            double up = MathHelper.clamp(near.posY + 6.0D - posY, -2.0D, 4.0D);
            moveHelper.setMoveTo(posX + away.x, posY + up, posZ + away.z, 1.4D);
            if (getVariant().caped && !isPhasing() && phaseCooldown == 0 && collidedHorizontally) {
                setPhasing(true);
                phaseTicks = 60;
            }
        }
    }

    /** Drifts about, unless told to stay. */
    private class WanderGoal extends EntityAIWanderAvoidWaterFlying {

        WanderGoal() {
            super(EntitySynthezoid.this, 0.8D);
        }

        @Override
        public boolean shouldExecute() {
            return calm() && !isStaying() && getOwnerId() == null && super.shouldExecute();
        }
    }

    /**
     * Its flight, as 1.20's hovering flying control: it makes for where it is told at its flying pace, and when it has
     * nowhere to go it simply hangs there (vanilla's {@code EntityFlyHelper} would let it fall).
     */
    private static final class HoverFlyHelper extends EntityMoveHelper {

        HoverFlyHelper(EntityLiving entity) {
            super(entity);
        }

        @Override
        public void onUpdateMoveHelper() {
            if (action == EntityMoveHelper.Action.MOVE_TO) {
                action = EntityMoveHelper.Action.WAIT;
                entity.setNoGravity(true);
                double dx = posX - entity.posX, dy = posY - entity.posY, dz = posZ - entity.posZ;
                if (dx * dx + dy * dy + dz * dz < 2.5000003E-7D) {
                    entity.setMoveVertical(0.0F);
                    entity.setMoveForward(0.0F);
                    return;
                }
                float yaw = (float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90.0F;
                entity.rotationYaw = limitAngle(entity.rotationYaw, yaw, 20.0F);
                float pace = (float) (speed * entity.getEntityAttribute(entity.onGround ? SharedMonsterAttributes.MOVEMENT_SPEED
                        : SharedMonsterAttributes.FLYING_SPEED).getAttributeValue());
                entity.setAIMoveSpeed(pace);
                double flat = MathHelper.sqrt(dx * dx + dz * dz);
                float pitch = (float) -(MathHelper.atan2(dy, flat) * (180D / Math.PI));
                entity.rotationPitch = limitAngle(entity.rotationPitch, pitch, 20.0F);
                entity.setMoveVertical(dy > 0.0D ? pace : -pace);
            } else {
                entity.setMoveVertical(0.0F);
                entity.setMoveForward(0.0F);
            }
        }
    }

    // ------------------------------------------------------------------ whom it goes after

    /**
     * Whom it goes after. Whoever it is on, it stays on: chased as far as {@link #CHASE_RANGE}, given up only once out
     * of its sight for {@link #LOSE_TICKS}, and then it looks round where it saw them last. With no one, the nearest it
     * holds a grudge against, as soon as it sees them; and it remembers them.
     */
    private void pursue() {
        watchOwner();
        long time = world.getTotalWorldTime();
        grudges.values().removeIf(until -> until < time);
        EntityLivingBase target = getAttackTarget();
        if (target != null && !pursuable(target, CHASE_RANGE)) {
            setAttackTarget(null);
            target = null;
        }
        if (target != null) {
            if (canEntityBeSeen(target)) {
                unseen = 0;
                lastSeen = target.getPositionVector();
            } else if (++unseen > LOSE_TICKS) {
                setAttackTarget(null);
                target = null;
                searchTicks = 240;
                say(LOST);
            }
        }
        if (target == null && ticksExisted % 10 == 0 && !grudges.isEmpty() && fleeTicks == 0) {
            EntityLivingBase next = null;
            double best = Double.MAX_VALUE;
            for (EntityLivingBase e : world.getEntitiesWithinAABB(EntityLivingBase.class, getEntityBoundingBox().grow(SPOT_RANGE),
                    e -> e != null && grudges.containsKey(e.getUniqueID()))) {
                double d = e.getDistanceSq(this);
                if (d < best && pursuable(e, SPOT_RANGE) && (d < 12.0D * 12.0D || canEntityBeSeen(e))) {
                    best = d;
                    next = e;
                }
            }
            if (next != null) {
                if (next != getRevengeTarget() && getOwnerId() == null) {
                    // Not a fresh blow: an old one it hasn't forgotten.
                    say(RECALL);
                }
                engage(next);
            }
        }
    }

    private void engage(EntityLivingBase who) {
        setAttackTarget(who);
        unseen = 0;
        lastSeen = who.getPositionVector();
        searchTicks = 0;
    }

    /** Someone it may go after, within a range: alive, here, not its own side, not ignored, not out of the fight. */
    private boolean pursuable(EntityLivingBase e, double range) {
        return e != this && e.isEntityAlive() && !e.isDead && e.world == world && e.getDistanceSq(this) < range * range
                && !isOnSameTeam(e) && !ignored(e) && !spectating(e);
    }

    /** Holds a blow against someone (whoever struck it, or struck or was struck by its owner). */
    private void bearGrudge(EntityLivingBase who) {
        if (who == this || isOnSameTeam(who) || who instanceof EntityArmorStand) {
            return;
        }
        long until = world.getTotalWorldTime() + (getOwnerId() == null ? GRUDGE_ROGUE : GRUDGE_ALLY);
        grudges.merge(who.getUniqueID(), until, Math::max);
    }

    /**
     * Its owner's fights are its own: whoever hurts them, and whoever they go for, whether or not that one is after
     * them. Not the beasts they hunt or the villagers they shove, unless those are after them too.
     */
    private void watchOwner() {
        EntityPlayer owner = getOwner();
        if (owner == null || owner.world != world) {
            return;
        }
        EntityLivingBase attacker = owner.getRevengeTarget();
        if (attacker != null && owner.getRevengeTimer() != ownerHurtAt) {
            ownerHurtAt = owner.getRevengeTimer();
            bearGrudge(attacker);
            answer(attacker);
        }
        EntityLivingBase struck = owner.getLastAttackedEntity();
        if (struck != null && owner.getLastAttackedEntityTime() != ownerHitAt) {
            ownerHitAt = owner.getLastAttackedEntityTime();
            boolean bystander = (struck instanceof EntityAnimal || struck instanceof EntityVillager)
                    && !(struck instanceof IMob) && !(struck instanceof EntityLiving && ((EntityLiving) struck).getAttackTarget() == owner);
            if (!bystander) {
                bearGrudge(struck);
                answer(struck);
            }
        }
    }

    /** Turns on someone new, if it is on no one, or on someone far off while this one is close. */
    private void answer(EntityLivingBase who) {
        EntityLivingBase target = getAttackTarget();
        if (!pursuable(who, CHASE_RANGE) || isOffline() || getState() == State.EMERGE || fleeTicks > 0) {
            return;
        }
        if (target == null || !target.isEntityAlive() || target.getDistanceSq(this) > 12.0D * 12.0D && who.getDistanceSq(this) < target.getDistanceSq(this)) {
            engage(who);
        }
    }

    /** Lost whoever it was after: a rogue goes to where it saw them last and looks round there for a while. */
    private boolean searching() {
        if (searchTicks <= 0) {
            return false;
        }
        searchTicks--;
        if (lastSeen == null || getOwnerId() != null || isStaying()) {
            searchTicks = 0;
            return false;
        }
        walk(false);
        Vec3d spot = lastSeen.add(0D, 2.5D, 0D);
        if (getPositionVector().squareDistanceTo(spot) > 4.0D) {
            moveHelper.setMoveTo(spot.x, spot.y, spot.z, 1.3D);
        } else {
            rotationYaw += 5F;
            rotationYawHead = rotationYaw;
        }
        return true;
    }

    // ------------------------------------------------------------------ harm

    private static boolean spectating(EntityLivingBase e) {
        return e instanceof EntityPlayer && (((EntityPlayer) e).isSpectator() || ((EntityPlayer) e).isCreative());
    }

    /**
     * Everyone near a point its blows may land on: whoever it is fighting, whoever struck it, and monsters. Never its
     * mind's owner or their other synthezoids, and never a bystander.
     */
    private List<EntityLivingBase> victims(Vec3d at, double radius) {
        return world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(at.x, at.y, at.z, at.x, at.y, at.z).grow(radius),
                e -> e != null && isVictim(e) && e.getDistanceSq(at.x, at.y, at.z) <= radius * radius);
    }

    /** Whether its blows may land on someone: whoever it is fighting, whoever struck it, or a monster. */
    private boolean isVictim(EntityLivingBase e) {
        return e != this && e.isEntityAlive() && !isOnSameTeam(e) && !spectating(e)
                && (e == getAttackTarget() || e == getRevengeTarget() || e instanceof IMob);
    }

    /** A share of a player's maximum health, or of fifty for anything else, scaled by the config. */
    private void harm(EntityLivingBase victim, float fraction) {
        if (!victim.isEntityAlive() || isOnSameTeam(victim)) {
            return;
        }
        float base = victim instanceof EntityPlayer ? victim.getMaxHealth() : 50.0F;
        float amount = fraction * base * (float) EternityConfig.synthezoids.damageScale;
        if (gem()) {
            // A stone in its brow puts all of it behind every blow.
            amount *= 1.3F;
        }
        if (amount > 0.0F) {
            victim.hurtResistantTime = 0;
            victim.attackEntityFrom(EternityDamage.synthBlow(this), amount);
        }
    }

    /** Sends someone flying. */
    private void push(EntityLivingBase victim, Vec3d direction, double strength, double lift) {
        if (victim instanceof EntityPlayer && ((EntityPlayer) victim).isSpectator()) {
            return;
        }
        double resist = 1.0D - victim.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).getAttributeValue() * 0.6D;
        setMotion(victim, victim.motionX + direction.x * strength * resist, Math.max(victim.motionY, 0D) + (direction.y * strength + lift) * resist,
                victim.motionZ + direction.z * strength * resist);
        victim.fallDistance = 0F;
    }

    private static void setMotion(Entity e, double x, double y, double z) {
        e.motionX = x;
        e.motionY = y;
        e.motionZ = z;
        e.velocityChanged = true;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source)) {
            return false;
        }
        State state = getState();
        if (state == State.EMERGE && source.getTrueSource() == null) {
            return false;
        }
        boolean bypass = source.canHarmInCreative();
        Entity by = source.getTrueSource();
        if (by != null && by.getUniqueID().equals(getOwnerId())) {
            // Its owner's blows it lets pass, and doesn't answer.
            return false;
        }
        if (!world.isRemote && by instanceof EntityLivingBase) {
            // Remembered, and answered (a blow it shrugs off or lets pass through it, too).
            bearGrudge((EntityLivingBase) by);
            answer((EntityLivingBase) by);
        }
        if (state == State.OFFLINE || state == State.BOOT) {
            // Shut down, it has no defence at all.
            return super.attackEntityFrom(source, amount * 2.0F);
        }
        if (!world.isRemote && !bypass) {
            if (isPhasing()) {
                // Straight through it.
                if (by != null && ticksExisted % 4 == 0) {
                    Vec3d c = chest();
                    fx(MsgTribunalFx.SYNTH_SOLID, c.x, c.y, c.z, 0, 0, 0, getEntityId(), 6);
                    sound(SoundEvents.BLOCK_GLASS_HIT, 1.2F, 1.6F);
                }
                return false;
            }
            boolean ready = state == State.HOVER || state == State.STUDY || state == State.IDLE || state == State.CHARGE;
            EnumInfinityStone stone = stone();
            if (stone != null) {
                amount = ward(source, by, amount, stone);
                if (amount <= 0F) {
                    return false;
                }
            }
            // The Mind Stone sees a blow coming in the middle of anything but its own heaviest moves.
            boolean foresees = stone == EnumInfinityStone.MIND && state != State.DASH && state != State.DROP && state != State.BEAM
                    && state != State.SIGNATURE && state != State.TECHNIQUE && state != State.EVADE;
            if (by != null && fighting && (ready && getVariant().caped || foresees)) {
                float chance = (getVariant() == Variant.WHITE_VISION ? 0.4F : 0.25F) + (stone == EnumInfinityStone.MIND ? 0.25F : 0F);
                if (phaseCooldown == 0 && rand.nextFloat() < chance) {
                    phaseCooldown = 40;
                    startEvade(by);
                    return false;
                }
            }
            if (stone == EnumInfinityStone.SPACE && blinkCooldown == 0 && by instanceof EntityLivingBase && rand.nextFloat() < 0.3F) {
                blink((EntityLivingBase) by, true);
                return false;
            }
        }
        if (state == State.SLAM || state == State.STAGGER) {
            amount *= 1.5F;
        }
        if (!world.isRemote && !bypass && stone() == EnumInfinityStone.TIME && rewindCooldown == 0 && isEntityAlive()
                && getHealth() - amount < getMaxHealth() * 0.3F) {
            // The blow that would have broken it never happens: it goes back to before it.
            rewind();
            return false;
        }
        boolean hit = super.attackEntityFrom(source, amount);
        if (hit && !world.isRemote) {
            poise += amount;
            if (poise > getMaxHealth() * 0.22F && state != State.SLAM && state != State.STAGGER && state != State.EMERGE && fighting) {
                stagger();
            } else if (amount > getMaxHealth() * 0.08F && rand.nextInt(4) == 0) {
                say(HURT);
            }
        }
        return hit;
    }

    @Override
    public void knockBack(Entity source, float strength, double x, double z) {
        if (!fighting) {
            super.knockBack(source, strength, x, z);
        }
    }

    @Override
    public void fall(float distance, float multiplier) {
    }

    @Override
    public boolean isEntityInsideOpaqueBlock() {
        return !isPhasing() && !noClip && super.isEntityInsideOpaqueBlock();
    }

    @Override
    public boolean canBePushed() {
        return !isPhasing() && !fighting && super.canBePushed();
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_IRONGOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_IRONGOLEM_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }

    @Override
    protected float getSoundPitch() {
        return getVariant() == Variant.ULTRON ? 0.7F : 1.3F;
    }

    /** It gives up its circuit (or Mind Chip) and part of its body; its stone falls from its head slot. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        super.dropFewItems(recentlyHit, looting);
        if (!brain.isEmpty()) {
            entityDropItem(brain.copy(), 0F);
            brain = ItemStack.EMPTY;
        }
        for (ItemStack stack : remains(getVariant())) {
            entityDropItem(stack, 0F);
        }
    }

    /** What is left of a synthezoid's body when it dies: half of what it was built from. */
    public static List<ItemStack> remains(Variant variant) {
        List<ItemStack> out = new ArrayList<>();
        Item vibranium = ForgeRegistries.ITEMS.getValue(VIBRANIUM);
        if (vibranium != null && vibranium != Items.AIR) {
            out.add(new ItemStack(vibranium, Math.max(1, EternityConfig.synthezoids.vibraniumCost / 2)));
        }
        out.add(new ItemStack(variant.material(), Math.max(1, variant.materialCost / 2)));
        return out;
    }

    // ------------------------------------------------------------------ its owner

    /**
     * Its owner, empty-handed, tells it to stay or follow. Shut down, the back of its head stands open: its controller
     * (or anyone, if it answers to nobody) can take its chip out, and anyone at all can slip a chip into an empty one,
     * which powers it on as theirs.
     */
    @Override
    protected boolean processInteract(EntityPlayer player, EnumHand hand) {
        if (hand != EnumHand.MAIN_HAND) {
            return super.processInteract(player, hand);
        }
        ItemStack held = player.getHeldItem(hand);
        if (isOffline()) {
            if (world.isRemote) {
                return true;
            }
            if (!hasChip() && ItemMindChip.isBrain(held)) {
                insertChip(held.splitStack(1));
                player.sendStatusMessage(styled("You slip the chip into its head. It stirs.", TextFormatting.AQUA), true);
                return true;
            }
            if (hasChip() && held.isEmpty()) {
                UUID controller = getOwnerId();
                if (controller != null && !controller.equals(player.getUniqueID())) {
                    player.sendStatusMessage(styled("Its head panel is locked to its owner.", TextFormatting.RED), true);
                    return true;
                }
                ItemStack chip = removeChip();
                if (!player.inventory.addItemStackToInventory(chip)) {
                    player.dropItem(chip, false);
                }
                player.sendStatusMessage(styled("You take its chip out. Anyone could put another in.", TextFormatting.GRAY), true);
                return true;
            }
            player.sendStatusMessage(styled(hasChip() ? "It is shut down. Its chip is still in it." : "It is shut down, its head empty.",
                    TextFormatting.GRAY), true);
            return true;
        }
        if (!held.isEmpty() || !player.getUniqueID().equals(getOwnerId())) {
            return super.processInteract(player, hand);
        }
        if (!world.isRemote) {
            boolean stay = !isStaying();
            dataManager.set(STAYING, stay);
            navigator.clearPath();
            player.sendStatusMessage(styled(getVariant().title, TextFormatting.AQUA)
                    .appendSibling(styled(stay ? " will stay here." : " follows you.", TextFormatting.GRAY)), true);
            playSound(SoundEvents.BLOCK_NOTE_CHIME, 0.6F, stay ? 0.8F : 1.4F);
        }
        return true;
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (!world.isRemote) {
            MindUploads.track(this);
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (!world.isRemote) {
            MindUploads.untrack(this);
            // Gone for good (killed, blown apart, or a body someone woke in), not just unloaded, nor taken into its
            // chamber. An unload leaves isDead false, and so does a change of dimension (Entity.changeDimension resets it).
            if (isDead && !docking) {
                SynthLink.forget(this);
            } else {
                SynthLink.remember(this);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private void fx(byte type, double x, double y, double z, double a, double b, double c, int id, int time) {
        EternityNetwork.sendAround(new MsgTribunalFx(type, x, y, z, a, b, c, id, time), dimension, x, y, z, 128D);
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        world.playSound(null, posX, posY + 1D, posZ, sound, SoundCategory.HOSTILE, volume, pitch);
    }

    private static TextComponentString styled(String text, TextFormatting colour) {
        TextComponentString c = new TextComponentString(text);
        c.getStyle().setColor(colour);
        return c;
    }

    /** It speaks to everyone near enough to hear. Never twice in three seconds. */
    private void say(String[][] lines) {
        if (ticksExisted - lastSpoke < 60) {
            return;
        }
        lastSpoke = ticksExisted;
        Variant v = getVariant();
        String[] set = lines[Math.min(v.ordinal(), lines.length - 1)];
        TextComponentString text = new TextComponentString("<" + v.title + "> ");
        text.getStyle().setColor(v.nameColour).setBold(true);
        TextComponentString line = new TextComponentString(set[rand.nextInt(set.length)]);
        line.getStyle().setColor(v.voiceColour).setBold(false);
        text.appendSibling(line);
        for (EntityPlayer player : world.playerEntities) {
            if (player.getDistance(this) < 48D) {
                player.sendMessage(text);
            }
        }
    }

    /** Whether a box is clear of every block (and solid entity) it could be stopped by. */
    private boolean clear(AxisAlignedBB box) {
        return world.getCollisionBoxes(this, box).isEmpty();
    }

    private double distSq(Vec3d at) {
        return getDistanceSq(at.x, at.y, at.z);
    }

    private Vec3d facing() {
        float yaw = (float) Math.toRadians(rotationYaw);
        return new Vec3d(-MathHelper.sin(yaw), 0D, MathHelper.cos(yaw));
    }

    public Vec3d chest() {
        return new Vec3d(posX, posY + 1.3D, posZ);
    }

    /** The middle of its brow, where the stone sits and the beam leaves it. */
    public Vec3d brow() {
        float yaw = (float) Math.toRadians(rotationYawHead), pitch = (float) Math.toRadians(rotationPitch);
        Vec3d look = new Vec3d(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
        return new Vec3d(posX, posY + 1.78D, posZ).add(look.scale(0.28D));
    }

    private static Vec3d chest(EntityLivingBase victim) {
        return new Vec3d(victim.posX, victim.posY + victim.height * 0.6D, victim.posZ);
    }

    /** Roughly where one of its palms is, thrust out in front of it. */
    public Vec3d hand(boolean right) {
        Vec3d forward = facing();
        Vec3d side = new Vec3d(-forward.z, 0D, forward.x).scale(right ? -0.4D : 0.4D);
        return chest().add(forward.scale(0.8D)).add(side).add(0D, 0.1D, 0D);
    }

    /** Between its palms, held out together. */
    public Vec3d hands() {
        float yaw = (float) Math.toRadians(rotationYaw), pitch = (float) Math.toRadians(rotationPitch);
        Vec3d look = new Vec3d(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
        return chest().add(look.scale(0.9D)).add(0D, 0.1D, 0D);
    }

    private static Vec3d flat(Vec3d v) {
        Vec3d f = new Vec3d(v.x, 0D, v.z);
        return f.lengthSquared() < 1.0E-6 ? new Vec3d(0D, 0D, 1D) : f.normalize();
    }

    private static Vec3d closest(Vec3d a, Vec3d b, Vec3d p) {
        return SynthBeam.closest(a, b, p);
    }

    /** The top of the ground under a point, looking down from y; far below if there is none. */
    private double floor(double x, double y, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(z));
        for (int i = 0; i < 48 && pos.getY() > 0; i++) {
            IBlockState state = world.getBlockState(pos);
            if (state.getMaterial().isLiquid()) {
                return pos.getY() + 1D;
            }
            AxisAlignedBB box = state.getCollisionBoundingBox(world, pos);
            if (box != null && box != net.minecraft.block.Block.NULL_AABB) {
                return pos.getY() + box.maxY;
            }
            pos.move(EnumFacing.DOWN);
        }
        return y - 48D;
    }

    /** Flown by hand: through whatever is solid only while out of phase. */
    private void moveBy(Vec3d step) {
        move(MoverType.SELF, step.x, step.y, step.z);
    }

    private void glide(Vec3d to, double rate, double max) {
        Vec3d step = to.subtract(getPositionVector()).scale(rate);
        if (step.length() > max) {
            step = step.normalize().scale(max);
        }
        moveBy(step);
    }

    private void face(Entity target, float rate) {
        faceToward(new Vec3d(target.posX, target.posY + target.getEyeHeight(), target.posZ), rate);
    }

    private void faceToward(Vec3d at, float rate) {
        double dx = at.x - posX, dz = at.z - posZ;
        double dy = at.y - (posY + getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        rotationYaw += MathHelper.wrapDegrees(yaw - rotationYaw) * rate;
        rotationYawHead = rotationYaw;
        rotationPitch += (pitch - rotationPitch) * rate;
    }

    private void faceAlong(Vec3d v) {
        if (v.x * v.x + v.z * v.z > 1.0E-6) {
            rotationYaw = (float) Math.toDegrees(Math.atan2(v.z, v.x)) - 90F;
            rotationYawHead = rotationYaw;
        }
        rotationPitch = 0F;
    }

    // ------------------------------------------------------------------ client: how it moves

    /** Its moves that streak: head first along the way it flies. */
    public boolean isStreaking() {
        State s = getState();
        return s == State.DASH || s == State.DROP || s == State.EVADE || s == State.RUSH;
    }

    /** How brightly what is in it burns in each state. */
    private float powerFor(State state, int t) {
        float base;
        switch (state) {
            case WINDUP:
                base = 0.4F + 0.7F * Math.min(1F, t / 10F);
                break;
            case DASH:
            case DROP:
                base = 1.1F;
                break;
            case BACKHAND:
                base = 0.8F;
                break;
            case COMBO:
                base = 0.65F;
                break;
            case RISE:
                base = 0.85F;
                break;
            case SLAM:
                base = t < 8 ? 1F : 0.4F;
                break;
            case CHARGE:
                base = 0.5F + 0.6F * Math.min(1F, t / (float) CHARGE_TICKS);
                break;
            case BEAM:
                base = 1.25F;
                break;
            case VOLLEY:
            case EVADE:
            case HURL:
                base = 0.9F;
                break;
            case STAGGER:
                base = 0.05F;
                break;
            case EMERGE:
                base = t < EMERGE_LEAP ? 0.2F + t / (float) EMERGE_LEAP : 0.9F;
                break;
            case HOVER:
            case STUDY:
                base = 0.35F;
                break;
            case RUSH:
                base = 1.0F;
                break;
            case SIGNATURE:
                base = 1.3F;
                break;
            case TECHNIQUE:
                base = 1.1F;
                break;
            case OFFLINE:
                base = 0F;
                break;
            case BOOT:
                base = Math.min(1F, t / (float) BOOT_TICKS);
                break;
            default:
                base = 0.25F;
                break;
        }
        return gem() ? Math.max(base, 0.55F) : base;
    }

    private void clientTick() {
        State state = getState();
        double vx = posX - prevPosX, vy = posY - prevPosY, vz = posZ - prevPosZ;
        velX += (vx - velX) * 0.6D;
        velY += (vy - velY) * 0.6D;
        velZ += (vz - velZ) * 0.6D;
        double speed = Math.sqrt(velX * velX + velY * velY + velZ * velZ);
        float yaw = (float) Math.toRadians(rotationYaw);
        double fwd = -velX * MathHelper.sin(yaw) + velZ * MathHelper.cos(yaw);
        double side = velX * MathHelper.cos(yaw) + velZ * MathHelper.sin(yaw);

        prevBodyPitch = bodyPitch;
        prevBodyRoll = bodyRoll;
        float wantPitch, rate;
        if (isStreaking() && speed > 0.3D) {
            wantPitch = (float) Math.toDegrees(Math.atan2(fwd, velY));
            rate = 0.45F;
        } else if (onGround && !fighting()) {
            wantPitch = 0F;
            rate = 0.3F;
        } else if (!fighting()) {
            // Calm, it barely leans: upright, as it floats in its portraits.
            wantPitch = (float) MathHelper.clamp(fwd * 30D, -8D, 14D);
            rate = 0.1F;
        } else {
            wantPitch = (float) MathHelper.clamp(fwd * 45D, -18D, 28D);
            rate = 0.15F;
        }
        bodyPitch += (wantPitch - bodyPitch) * rate;
        float yawRate = MathHelper.wrapDegrees(rotationYaw - prevRotationYaw);
        float wantRoll = isStreaking() ? MathHelper.clamp(-yawRate * 2.6F, -60F, 60F) : (float) MathHelper.clamp(-side * 40D, -16D, 16D);
        bodyRoll += (wantRoll - bodyRoll) * 0.2F;

        prevPower = power;
        power += (powerFor(state, stateAge) - power) * 0.18F;

        for (int i = TRAIL - 1; i > 0; i--) {
            System.arraycopy(trail[i - 1], 0, trail[i], 0, 6);
        }
        trail[0][0] = posX;
        trail[0][1] = posY;
        trail[0][2] = posZ;
        trail[0][3] = rotationYaw;
        trail[0][4] = bodyPitch;
        trail[0][5] = MathHelper.clamp((speed - 0.3D) / 1.0D, 0D, 1D) * (isPhasing() || isDense() || isStreaking() ? 1D : 0.4D);
        trailCount = Math.min(TRAIL, trailCount + 1);

        capeTick(fwd, side, speed);
    }

    /** On the client: whether it is in a fight (any of its fighting states). */
    public boolean fighting() {
        State s = getState();
        return s != State.IDLE && s != State.EMERGE && s != State.RUSH && s != State.OFFLINE && s != State.BOOT;
    }

    /**
     * The cape streams away from wherever the air comes from and hangs where it is still: each segment swings on a
     * spring toward the one above it, so a ripple runs down it; the faster it goes, the harder it flutters.
     */
    private void capeTick(double fwd, double side, double speed) {
        double p = Math.toRadians(bodyPitch);
        double airF = -fwd * 0.9D, airU = -0.12D - velY * 0.9D;
        double down = -(airF * Math.sin(p) + airU * Math.cos(p));
        double back = -airF * Math.cos(p) + airU * Math.sin(p);
        float theta = (float) MathHelper.clamp(Math.atan2(back, down), 0.06D, 1.45D);
        float strength = (float) Math.min(1D, speed * 0.9D);
        float t = ticksExisted;
        System.arraycopy(cape, 0, prevCape, 0, CAPE);
        for (int i = 0; i < CAPE; i++) {
            float flutter = MathHelper.sin(t * (0.3F + 0.55F * strength) - i * 1.15F) * (0.035F + 0.24F * strength) * (0.5F + i * 0.4F)
                    + MathHelper.sin(t * 0.07F + i * 0.8F) * 0.025F;
            float goal = (i == 0 ? theta : prevCape[i - 1] * 0.7F + theta * 0.3F) + flutter;
            capeSpin[i] += (goal - cape[i]) * 0.32F;
            capeSpin[i] *= 0.62F;
            cape[i] += capeSpin[i];
            if (i == 0) {
                cape[i] = Math.max(0.05F, cape[i]);
            } else {
                cape[i] = cape[i - 1] + MathHelper.clamp(cape[i] - cape[i - 1], -0.55F, 0.85F);
            }
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("Variant", getVariant().name());
        if (!brain.isEmpty()) {
            tag.setTag("Chip", brain.writeToNBT(new NBTTagCompound()));
        }
        UUID owner = getOwnerId();
        if (owner != null) {
            tag.setUniqueId("Owner", owner);
        }
        tag.setBoolean("Staying", isStaying());
        tag.setBoolean("Offline", isOffline());
        tag.setBoolean("Projecting", isProjecting());
        if (!grudges.isEmpty()) {
            NBTTagList list = new NBTTagList();
            for (Map.Entry<UUID, Long> g : grudges.entrySet()) {
                NBTTagCompound t = new NBTTagCompound();
                t.setUniqueId("Who", g.getKey());
                t.setLong("Until", g.getValue());
                list.appendTag(t);
            }
            tag.setTag("Grudges", list);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        try {
            setVariant(Variant.valueOf(tag.getString("Variant")));
        } catch (IllegalArgumentException ignored) {
            setVariant(Variant.VISION);
        }
        brain = tag.hasKey("Chip", Constants.NBT.TAG_COMPOUND) ? new ItemStack(tag.getCompoundTag("Chip")) : ItemStack.EMPTY;
        dataManager.set(OWNER, tag.hasUniqueId("Owner") ? Optional.of(tag.getUniqueId("Owner")) : Optional.absent());
        dataManager.set(STAYING, tag.getBoolean("Staying"));
        chipChanged();
        program = null;
        dataManager.set(PROJECTING, tag.getBoolean("Projecting"));
        // Only a body someone lives in keeps these (SynthDensity): its own come and go with its moves.
        dataManager.set(PHASING, tag.getBoolean(SynthDensity.PHASING));
        dataManager.set(DENSE, tag.getBoolean(SynthDensity.DENSE));
        grudges.clear();
        NBTTagList list = tag.getTagList("Grudges", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound g = list.getCompoundTagAt(i);
            if (g.hasUniqueId("Who")) {
                grudges.put(g.getUniqueId("Who"), g.getLong("Until"));
            }
        }
        if (tag.getBoolean("Offline")) {
            setState(State.OFFLINE);
            setNoGravity(false);
        }
    }
}
