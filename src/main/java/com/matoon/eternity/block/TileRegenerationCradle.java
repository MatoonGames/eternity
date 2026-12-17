package com.matoon.eternity.block;

import com.matoon.eternity.EternityConfig;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.EntitySynthezoid.Variant;
import com.matoon.eternity.entity.SynthSfx;
import com.matoon.eternity.item.ItemMindChip;
import com.matoon.eternity.item.ItemSolarGem;
import lucraft.mods.lucraftcore.infinity.items.ItemInfinityStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The works of a Regeneration Cradle. Its four slots take a mind (a Mind Chip, or a blank circuit for a body with none
 * of its own), an Infinity Stone (or the Solar Gem) for its brow if you like, the vibranium, and what the chosen body
 * takes besides. Started, it takes them all in and builds the body over {@code synthezoids.buildSeconds}: a lattice of
 * light first, then the muscle over it, then the skin and its circuitry, and last the mind lit up in its head. Then the
 * body climbs out of the dry ice and rises to hover ({@link EntitySynthezoid}). Broken half way, it gives everything back.
 */
public class TileRegenerationCradle extends TileEntity implements ITickable {

    public static final int SLOT_BRAIN = 0, SLOT_STONE = 1, SLOT_VIBRANIUM = 2, SLOT_MATERIAL = 3, SLOTS = 4;
    /** Menu buttons: one per body, then build. */
    public static final int BUTTON_BUILD = Variant.values().length;
    /** The vibranium it takes, by ore name. */
    public static final String VIBRANIUM = "ingotVibranium";

    private final Inventory inventory = new Inventory();
    private Variant variant = Variant.VISION;
    private boolean building;
    private int progress;
    /** What it is building with, taken out of the slots. */
    private ItemStack buildBrain = ItemStack.EMPTY, buildStone = ItemStack.EMPTY;
    private ItemStack spentVibranium = ItemStack.EMPTY;
    private int spentMaterial;
    private Variant buildVariant = Variant.VISION;

    /** Its slots, which only reach players standing at it. */
    public class Inventory extends InventoryBasic {

        Inventory() {
            super("tile.eternity.regeneration_cradle.name", false, SLOTS);
        }

        @Override
        public void markDirty() {
            super.markDirty();
            TileRegenerationCradle.this.markDirty();
        }

        @Override
        public boolean isUsableByPlayer(EntityPlayer player) {
            return !isInvalid() && world != null && world.getTileEntity(pos) == TileRegenerationCradle.this
                    && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return accepts(slot, stack);
        }
    }

    public Inventory getInventory() {
        return inventory;
    }

    /** Whether it is vibranium, by its ore names. */
    public static boolean vibranium(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (int id : OreDictionary.getOreIDs(stack)) {
            if (VIBRANIUM.equals(OreDictionary.getOreName(id))) {
                return true;
            }
        }
        return false;
    }

    /** What each slot takes. */
    public static boolean accepts(int slot, ItemStack stack) {
        switch (slot) {
            case SLOT_BRAIN:
                return ItemMindChip.isBrain(stack);
            case SLOT_STONE:
                return stack.getItem() instanceof ItemInfinityStone || ItemSolarGem.is(stack);
            case SLOT_VIBRANIUM:
                return vibranium(stack);
            case SLOT_MATERIAL:
                for (Variant v : Variant.values()) {
                    if (stack.getItem() == v.material()) {
                        return true;
                    }
                }
                return false;
            default:
                return false;
        }
    }

    public static int total() {
        return EternityConfig.synthezoids.buildSeconds * 20;
    }

    public boolean isBuilding() {
        return building;
    }

    public int getProgress() {
        return progress;
    }

    /** The body being built, or chosen. */
    public Variant getVariant() {
        return building ? buildVariant : variant;
    }

    /** The stone going into the body being built, for the renderer. */
    public ItemStack getBuildStone() {
        return buildStone;
    }

    /** The menu's view of it: 0 progress, 1 total, 2 chosen body, 3 building. */
    public int getField(int index) {
        switch (index) {
            case 0:
                return progress;
            case 1:
                return total();
            case 2:
                return getVariant().ordinal();
            case 3:
                return building ? 1 : 0;
            default:
                return 0;
        }
    }

    public static final int FIELDS = 4;

    // ------------------------------------------------------------------ the menu

    /** A button in its menu: choose a body, or build it. */
    public void button(EntityPlayer player, int id) {
        if (building) {
            return;
        }
        if (id >= 0 && id < Variant.values().length) {
            variant = Variant.byId(id);
            markDirty();
            sync();
        } else if (id == BUTTON_BUILD) {
            String why = start();
            if (why != null) {
                player.sendStatusMessage(new TextComponentString(TextFormatting.RED + why), true);
            }
        }
    }

    /** Starts building, or says what's missing. */
    @Nullable
    private String start() {
        if (!com.matoon.eternity.EternityConfig.synthezoids.enabled) {
            return "Synthezoids are switched off on this server.";
        }
        ItemStack brain = inventory.getStackInSlot(SLOT_BRAIN);
        if (brain.isEmpty()) {
            return "It needs a mind: a Mind Chip, or a blank Advanced Circuit.";
        }
        int cost = EternityConfig.synthezoids.vibraniumCost;
        ItemStack vibranium = inventory.getStackInSlot(SLOT_VIBRANIUM);
        if (!vibranium(vibranium) || vibranium.getCount() < cost) {
            return "It needs " + cost + " vibranium ingots.";
        }
        ItemStack material = inventory.getStackInSlot(SLOT_MATERIAL);
        if (material.getItem() != variant.material() || material.getCount() < variant.materialCost) {
            return variant.title + " also takes " + variant.materialCost + " " + new ItemStack(variant.material()).getDisplayName();
        }
        if (!room()) {
            return "It needs open air above it.";
        }
        buildBrain = brain.splitStack(1);
        ItemStack stone = inventory.getStackInSlot(SLOT_STONE);
        buildStone = stone.isEmpty() ? ItemStack.EMPTY : stone.splitStack(1);
        spentVibranium = vibranium.splitStack(cost);
        material.shrink(variant.materialCost);
        spentMaterial = variant.materialCost;
        buildVariant = variant;
        building = true;
        progress = 0;
        inventory.markDirty();
        if (world != null) {
            world.playSound(null, pos, SynthSfx.ACTIVATE, SoundCategory.BLOCKS, 1.2F, 0.8F);
            world.playSound(null, pos, SynthSfx.CONDUIT, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        sync();
        return null;
    }

    /** Two blocks of air above both halves, for the body to rise out of it. */
    private boolean room() {
        if (world == null) {
            return false;
        }
        BlockPos head = pos.offset(facing());
        for (BlockPos at : new BlockPos[]{pos, head}) {
            for (int up = 1; up <= 2; up++) {
                BlockPos p = at.up(up);
                IBlockState state = world.getBlockState(p);
                if (state.getCollisionBoundingBox(world, p) != null) {
                    return false;
                }
            }
        }
        return true;
    }

    public EnumFacing facing() {
        IBlockState state = world == null ? null : world.getBlockState(pos);
        return state != null && state.getBlock() instanceof BlockRegenerationCradle ? state.getValue(BlockRegenerationCradle.FACING) : EnumFacing.NORTH;
    }

    // ------------------------------------------------------------------ building

    /** The build, as the cradle plays it: power coming up, three sweeps of the gantry, the mind lit, the vent. */
    public enum Stage {
        BOOT(0.0F, 0.05F), LATTICE(0.05F, 0.3F), MUSCLE(0.3F, 0.55F), SKIN(0.55F, 0.8F), MIND(0.8F, 0.95F), VENT(0.95F, 1.0F);

        public final float from, to;

        Stage(float from, float to) {
            this.from = from;
            this.to = to;
        }

        public static Stage at(float p) {
            for (Stage s : values()) {
                if (p < s.to) {
                    return s;
                }
            }
            return VENT;
        }

        /** How far into this stage the build is, 0 to 1. */
        public float local(float p) {
            return MathHelper.clamp((p - from) / (to - from), 0.0F, 1.0F);
        }
    }

    @Override
    public void update() {
        if (!building || world == null) {
            return;
        }
        progress++;
        int total = total();
        float p = Math.min(1.0F, progress / (float) total);
        Stage stage = Stage.at(p);
        if (world.isRemote) {
            clientFx(stage, stage.local(p));
            return;
        }
        Vec3d mid = middle();
        Stage was = Stage.at(Math.max(0.0F, (progress - 1) / (float) total));
        if (stage != was || progress == 1) {
            cue(stage, mid);
        }
        if (progress % 40 == 0 && stage != Stage.VENT) {
            sound(mid, SynthSfx.AMBIENT, 0.4F, 0.6F + 1.0F * p);
        }
        if (progress % 100 == 0) {
            sync();
        }
        if (progress >= total) {
            finish();
        }
    }

    /** Each stage announces itself. */
    private void cue(Stage stage, Vec3d at) {
        switch (stage) {
            case BOOT:
                sound(at, SynthSfx.ACTIVATE, 1.2F, 0.7F);
                sound(at, SynthSfx.CONDUIT, 1.0F, 0.8F);
                break;
            case LATTICE:
            case SKIN:
                sound(at, SynthSfx.SELECT, 1.0F, 1.5F);
                break;
            case MUSCLE:
                sound(at, SynthSfx.SELECT, 1.0F, 0.9F);
                sound(at, SynthSfx.SPREAD, 1.0F, 0.6F);
                break;
            case MIND:
                sound(at, SynthSfx.CONDUIT, 1.5F, 1.4F);
                sound(at, SynthSfx.RESONATE, 1.5F, 0.6F);
                break;
            case VENT:
                sound(at, SoundEvents.BLOCK_FIRE_EXTINGUISH, 1.5F, 0.4F);
                sound(at, SynthSfx.DEACTIVATE, 1.0F, 1.6F);
                break;
            default:
                break;
        }
    }

    private void sound(Vec3d at, SoundEvent sound, float volume, float pitch) {
        world.playSound(null, at.x, at.y, at.z, sound, SoundCategory.BLOCKS, volume, pitch);
    }

    /** Where the gantry is along the bed (pixels in the cradle's own space, -8 at the foot to 24 at the head). */
    public static float gantry(float p) {
        Stage stage = Stage.at(p);
        float t = stage.local(p);
        float e = t * t * (3.0F - 2.0F * t);
        float foot = -5.5F, head = 16.0F;
        switch (stage) {
            case BOOT:
                return foot;
            case LATTICE:
            case SKIN:
                return lerp(e, foot, head);
            case MUSCLE:
                return lerp(e, head, foot);
            case MIND: {
                float m = Math.min(1.0F, t * 4.0F);
                return lerp(m * m * (3.0F - 2.0F * m), foot, head - 1.5F);
            }
            default:
                return lerp(e, head - 1.5F, foot);
        }
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /** A point in the cradle's own space (pixels: x across, y down from the floor, z from the foot), in the world. */
    public Vec3d local(double x, double y, double z) {
        EnumFacing facing = facing();
        EnumFacing side = facing.rotateY();
        return new Vec3d(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D).add(facing.getXOffset() * z / 16.0D + side.getXOffset() * x / 16.0D,
                -y / 16.0D, facing.getZOffset() * z / 16.0D + side.getZOffset() * x / 16.0D);
    }

    /** What floats in the tub, on the client: motes in the haze, sparks off the scan and the mind, and the dry ice venting. */
    private void clientFx(Stage stage, float t) {
        Random rand = world.rand;
        if (stage != Stage.BOOT && stage != Stage.VENT && progress % 4 == 0) {
            Vec3d at = local((rand.nextDouble() - 0.5D) * 10.0D, -7.0D - rand.nextDouble() * 4.0D, -5.0D + rand.nextDouble() * 26.0D);
            world.spawnParticle(EnumParticleTypes.END_ROD, at.x, at.y, at.z, 0.0D, 0.006D, 0.0D);
        }
        if ((stage == Stage.LATTICE || stage == Stage.MUSCLE || stage == Stage.SKIN) && rand.nextInt(4) == 0) {
            Vec3d at = local((rand.nextDouble() - 0.5D) * 8.0D, -10.5D, gantry(progress / (float) total()));
            world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, at.x, at.y, at.z, (rand.nextDouble() - 0.5D) * 0.1D, 0.04D, (rand.nextDouble() - 0.5D) * 0.1D);
        }
        if (stage == Stage.MIND && t > 0.1F && rand.nextInt(3) == 0) {
            Vec3d at = local((rand.nextDouble() - 0.5D) * 3.0D, -11.0D, 16.0D + rand.nextDouble() * 4.0D);
            world.spawnParticle(EnumParticleTypes.FIREWORKS_SPARK, at.x, at.y, at.z, 0.0D, 0.03D, 0.0D);
        }
        if (stage == Stage.VENT) {
            // Dry ice: it pours over the walls and rolls down the sides, and boils up out of the tub.
            for (int i = 0; i < 6; i++) {
                double side = rand.nextBoolean() ? 1.0D : -1.0D;
                double z = -7.0D + rand.nextDouble() * 30.0D;
                Vec3d at = local(side * 8.5D, -13.0D, z);
                Vec3d out = local(side * 8.5D + side, -13.0D, z).subtract(at);
                world.spawnParticle(EnumParticleTypes.CLOUD, at.x, at.y, at.z, out.x * 0.9D, -0.02D - rand.nextDouble() * 0.02D, out.z * 0.9D);
            }
            for (int i = 0; i < 3; i++) {
                Vec3d at = local((rand.nextDouble() - 0.5D) * 10.0D, -8.0D, -5.0D + rand.nextDouble() * 26.0D);
                world.spawnParticle(EnumParticleTypes.CLOUD, at.x, at.y, at.z, 0.0D, 0.03D + rand.nextDouble() * 0.03D, 0.0D);
            }
        }
    }

    /** The middle of the cradle, on top of it. */
    public Vec3d middle() {
        EnumFacing facing = facing();
        return new Vec3d(pos.getX() + 0.5D + facing.getXOffset() * 0.5D, pos.getY() + 11.0D / 16.0D, pos.getZ() + 0.5D + facing.getZOffset() * 0.5D);
    }

    /** Done: the body climbs out, those near hear it, and the cradle is empty again. */
    private void finish() {
        Vec3d at = middle();
        EntitySynthezoid synth = EntitySynthezoid.build(world, buildVariant, buildBrain, buildStone);
        // It lay with its head to the cradle's head, and sits up facing its foot.
        float yaw = facing().getOpposite().getHorizontalAngle();
        synth.setLocationAndAngles(at.x, at.y, at.z, yaw, 0.0F);
        synth.rotationYawHead = yaw;
        synth.renderYawOffset = yaw;
        world.spawnEntity(synth);
        WorldServer server = (WorldServer) world;
        server.spawnParticle(EnumParticleTypes.CLOUD, at.x, at.y + 0.2D, at.z, 80, 0.7D, 0.1D, 1.2D, 0.04D);
        server.spawnParticle(EnumParticleTypes.END_ROD, at.x, at.y + 0.6D, at.z, 30, 0.4D, 0.4D, 0.9D, 0.05D);
        sound(at, SoundEvents.BLOCK_FIRE_EXTINGUISH, 2.0F, 0.4F);
        sound(at, SynthSfx.SELECT, 1.5F, 0.8F);
        for (EntityPlayer near : world.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(pos).grow(16.0D))) {
            near.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + buildVariant.title + " is complete."), true);
        }
        building = false;
        progress = 0;
        buildBrain = ItemStack.EMPTY;
        buildStone = ItemStack.EMPTY;
        spentVibranium = ItemStack.EMPTY;
        spentMaterial = 0;
        markDirty();
        sync();
    }

    /** Everything it holds, and all a half-built body took, to drop as it breaks. */
    public List<ItemStack> contentsOnBreak() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            out.add(inventory.getStackInSlot(i).copy());
        }
        if (building) {
            out.add(buildBrain.copy());
            out.add(buildStone.copy());
            out.add(spentVibranium.copy());
            out.add(new ItemStack(buildVariant.material(), spentMaterial));
        }
        out.removeIf(ItemStack::isEmpty);
        return out;
    }

    // ------------------------------------------------------------------ saving and syncing

    private void sync() {
        markDirty();
        if (world != null && !world.isRemote) {
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < SLOTS; i++) {
            items.set(i, inventory.getStackInSlot(i));
        }
        ItemStackHelper.saveAllItems(tag, items);
        saveState(tag);
        tag.setTag("BuildBrain", buildBrain.writeToNBT(new NBTTagCompound()));
        tag.setTag("SpentVibranium", spentVibranium.writeToNBT(new NBTTagCompound()));
        tag.setInteger("SpentMaterial", spentMaterial);
        return tag;
    }

    private void saveState(NBTTagCompound tag) {
        tag.setString("Variant", variant.name());
        tag.setString("BuildVariant", buildVariant.name());
        tag.setBoolean("Building", building);
        tag.setInteger("Progress", progress);
        tag.setTag("BuildStone", buildStone.writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag.hasKey("Items")) {
            NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
            ItemStackHelper.loadAllItems(tag, items);
            for (int i = 0; i < SLOTS; i++) {
                inventory.setInventorySlotContents(i, items.get(i));
            }
        }
        readState(tag);
        if (tag.hasKey("BuildBrain")) {
            buildBrain = new ItemStack(tag.getCompoundTag("BuildBrain"));
            spentVibranium = new ItemStack(tag.getCompoundTag("SpentVibranium"));
            spentMaterial = tag.getInteger("SpentMaterial");
        }
    }

    private void readState(NBTTagCompound tag) {
        variant = variant(tag.getString("Variant"));
        buildVariant = variant(tag.getString("BuildVariant"));
        building = tag.getBoolean("Building");
        progress = tag.getInteger("Progress");
        buildStone = new ItemStack(tag.getCompoundTag("BuildStone"));
    }

    private static Variant variant(String name) {
        try {
            return Variant.valueOf(name);
        } catch (IllegalArgumentException e) {
            return Variant.VISION;
        }
    }

    /** What the client needs to draw it: the body, how far along, its stone. */
    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = super.writeToNBT(new NBTTagCompound());
        saveState(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity packet) {
        readState(packet.getNbtCompound());
    }

    @Override
    public boolean shouldRefresh(net.minecraft.world.World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).grow(1.5D, 3.0D, 1.5D);
    }
}
