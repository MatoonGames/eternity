package com.matoon.eternity.block;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.entity.EntitySynthezoid;
import com.matoon.eternity.entity.SynthPlayer;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The synthezoid chamber: three blocks wide, deep and tall, each block of it knowing where in the whole it sits
 * ({@link #X}, {@link #Y}, {@link #Z}, in the world's axes; the middle of the floor, (1, 0, 1), holds
 * {@link TileSynthChamber} and draws what moves), facing the way it opens. Inside, a tube two blocks across: the
 * outer half of each side block is wall, the middle column and the one in front of it (the door) are open but for
 * the floor and the roof. Its frame is its 27 blocks' own JSON models, one per X/Y/Z.
 * <p>
 * 1.12's sixteen metadata values can't hold 108 states, so a block keeps only its facing and whether it is the master;
 * X, Y and Z are worked out from where the master stands ({@link #getActualState}).
 * <p>
 * Used: someone living in a synthezoid steps in to charge; asleep in it, a synthezoid is woken by its owner and comes
 * to them; empty, the nearest of their synthezoids is sent to sleep in it.
 */
public class BlockSynthChamber extends BlockHorizontal implements ITileEntityProvider {

    public static final PropertyInteger X = PropertyInteger.create("x", 0, 2), Y = PropertyInteger.create("y", 0, 2),
            Z = PropertyInteger.create("z", 0, 2);

    private static final AxisAlignedBB FLOOR = new AxisAlignedBB(0D, 0D, 0D, 1D, 5D / 16D, 1D),
            ROOF = new AxisAlignedBB(0D, 12D / 16D, 0D, 1D, 1D, 1D), AIM = new AxisAlignedBB(6D / 16D, 6D / 16D, 6D / 16D, 10D / 16D, 10D / 16D, 10D / 16D);

    /** Set while one block's breaking takes the rest down, so they don't each try again. */
    private static boolean removing;

    public BlockSynthChamber() {
        super(Material.IRON, MapColor.SNOW);
        setRegistryName(Eternity.MODID, "synth_chamber");
        setTranslationKey(Eternity.MODID + ".synth_chamber");
        setHardness(6F);
        setResistance(1200F);
        setSoundType(SoundType.METAL);
        setLightLevel(7F / 15F);
        setHarvestLevel("pickaxe", 2);
        setCreativeTab(EternityTab.INSTANCE);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(X, 1).withProperty(Y, 0).withProperty(Z, 1));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, X, Y, Z);
    }

    /** Bits 0-1 the facing, bit 2 the master. Not the master, it reads as the middle of the chamber until made actual. */
    @Override
    public IBlockState getStateFromMeta(int meta) {
        IBlockState state = getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
        return (meta & 4) != 0 ? state : state.withProperty(Y, 1);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (isMaster(state) ? 4 : 0);
    }

    public static boolean isMaster(IBlockState state) {
        return state.getValue(X) == 1 && state.getValue(Y) == 0 && state.getValue(Z) == 1;
    }

    /** The middle of the floor of the chamber a block of it belongs to (itself if none is found). */
    public static BlockPos master(IBlockAccess world, BlockPos pos, IBlockState state) {
        if (state.getBlock() instanceof BlockSynthChamber && isMaster(state)) {
            return pos;
        }
        for (int dy = 0; dy >= -2; dy--) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = pos.add(dx, dy, dz);
                    if (p.equals(pos)) {
                        continue;
                    }
                    IBlockState there = world.getBlockState(p);
                    if (there.getBlock() instanceof BlockSynthChamber && isMaster(there)) {
                        return p;
                    }
                }
            }
        }
        return pos;
    }

    /** Where in the whole this block sits, from where its master stands. */
    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        if (isMaster(state)) {
            return state;
        }
        BlockPos master = master(world, pos, state);
        if (master.equals(pos)) {
            return state;
        }
        return state.withProperty(X, 1 + pos.getX() - master.getX()).withProperty(Y, pos.getY() - master.getY())
                .withProperty(Z, 1 + pos.getZ() - master.getZ());
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos centre) {
        if (centre.getY() + 2 >= world.getHeight()) {
            return false;
        }
        for (BlockPos p : BlockPos.getAllInBox(centre.add(-1, 0, -1), centre.add(1, 2, 1))) {
            if (!world.getBlockState(p).getBlock().isReplaceable(world, p) || !world.getWorldBorder().contains(p)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        // Open toward whoever sets it down.
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (!world.isRemote) {
            for (int x = 0; x < 3; x++) {
                for (int y = 0; y < 3; y++) {
                    for (int z = 0; z < 3; z++) {
                        if (x != 1 || y != 0 || z != 1) {
                            world.setBlockState(pos.add(x - 1, y, z - 1), state.withProperty(X, x).withProperty(Y, y).withProperty(Z, z), 3);
                        }
                    }
                }
            }
        }
    }

    /** One block of it gone, the rest go too (no drops: the one broken drops it); broken open, it wakes its sleeper. */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileSynthChamber) {
            ((TileSynthChamber) tile).release(null);
        }
        if (!world.isRemote && !removing) {
            BlockPos master = master(world, pos, state);
            removing = true;
            try {
                for (int x = 0; x < 3; x++) {
                    for (int y = 0; y < 3; y++) {
                        for (int z = 0; z < 3; z++) {
                            BlockPos p = master.add(x - 1, y, z - 1);
                            if (!p.equals(pos) && world.getBlockState(p).getBlock() == this) {
                                world.setBlockToAir(p);
                            }
                        }
                    }
                }
            } finally {
                removing = false;
            }
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) {
            return false;
        }
        if (world.isRemote || !(player instanceof EntityPlayerMP)) {
            return true;
        }
        TileEntity tile = world.getTileEntity(master(world, pos, state));
        if (!(tile instanceof TileSynthChamber)) {
            return true;
        }
        EntityPlayerMP sp = (EntityPlayerMP) player;
        TileSynthChamber chamber = (TileSynthChamber) tile;
        if (chamber.occupied()) {
            if (!sp.getUniqueID().equals(chamber.sleeperOwner())) {
                sp.sendStatusMessage(new TextComponentString(TextFormatting.RED + "It doesn't answer to you."), true);
            } else {
                chamber.release(sp);
            }
        } else if (SynthPlayer.inSynth(sp)) {
            chamber.openDoor();
            sp.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + "Step in to charge."), true);
        } else {
            sendNearest(sp, chamber);
        }
        return true;
    }

    /** The nearest of their synthezoids that can go, sent to sleep in it. */
    private static void sendNearest(EntityPlayerMP player, TileSynthChamber chamber) {
        EntitySynthezoid best = null;
        double bestD = 64.0D * 64.0D;
        Vec3d inside = chamber.inside();
        for (EntitySynthezoid synth : player.world.getEntitiesWithinAABB(EntitySynthezoid.class, player.getEntityBoundingBox().grow(64.0D),
                s -> s != null && player.getUniqueID().equals(s.getOwnerId()) && !s.isOffline())) {
            double d = synth.getDistanceSq(inside.x, inside.y, inside.z);
            if (d < bestD) {
                bestD = d;
                best = synth;
            }
        }
        if (best == null) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "None of your synthezoids is near enough to send."), true);
        } else if (best.sendToChamber(chamber.getPos())) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + best.getDisplayName().getUnformattedText()
                    + TextFormatting.GRAY + " is going to its chamber."), true);
        } else {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "It can't go now."), true);
        }
    }

    // ------------------------------------------------------------------ shape

    /** Its floor, its roof, and the outer half of each side block; open in the middle and at the door. */
    private static void boxes(IBlockState actual, List<AxisAlignedBB> out) {
        int x = actual.getValue(X), y = actual.getValue(Y), z = actual.getValue(Z);
        EnumFacing front = actual.getValue(FACING);
        if (y == 0) {
            out.add(FLOOR);
        } else if (y == 2) {
            out.add(ROOF);
        }
        boolean door = x - 1 == front.getXOffset() && z - 1 == front.getZOffset();
        if ((x != 1 || z != 1) && !door) {
            double x0 = x == 2 ? 0.5D : 0D, x1 = x == 0 ? 0.5D : 1D;
            double z0 = z == 2 ? 0.5D : 0D, z1 = z == 0 ? 0.5D : 1D;
            out.add(new AxisAlignedBB(x0, 0D, z0, x1, 1D, z1));
        }
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> list,
                                      @Nullable Entity entity, boolean isActualState) {
        IBlockState actual = isActualState ? state : getActualState(state, world, pos);
        List<AxisAlignedBB> own = new java.util.ArrayList<>();
        boxes(actual, own);
        for (AxisAlignedBB box : own) {
            addCollisionBoxToList(pos, entityBox, list, box);
        }
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        List<AxisAlignedBB> own = new java.util.ArrayList<>();
        boxes(getActualState(state, world, pos), own);
        if (own.isEmpty()) {
            // Something to aim at, even where it is open.
            return AIM;
        }
        AxisAlignedBB box = own.get(0);
        for (int i = 1; i < own.size(); i++) {
            box = box.union(own.get(i));
        }
        return box;
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        List<AxisAlignedBB> own = new java.util.ArrayList<>();
        boxes(getActualState(state, world, pos), own);
        return own.isEmpty() ? NULL_AABB : getBoundingBox(state, world, pos);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean causesSuffocation(IBlockState state) {
        return false;
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) {
        return EnumPushReaction.BLOCK;
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        // Its frame is its blocks' own models (built with the chunk); what moves, the master's tile draws.
        return EnumBlockRenderType.MODEL;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getRenderLayer() {
        // Glass is cutout, as vanilla's.
        return BlockRenderLayer.CUTOUT;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return true;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return isMaster(state);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return (meta & 4) != 0 ? new TileSynthChamber() : null;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return isMaster(state) ? new TileSynthChamber() : null;
    }
}
