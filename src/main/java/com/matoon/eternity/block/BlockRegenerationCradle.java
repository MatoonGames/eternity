package com.matoon.eternity.block;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.inventory.EternityGuis;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * The Regeneration Cradle: a long vibranium bed, two blocks end to end like a bed, in which a synthezoid is built
 * ({@link TileRegenerationCradle}). The foot holds the works and draws the whole thing; the head is where the body's
 * head lies. Placing it puts the head down in the way you face.
 */
public class BlockRegenerationCradle extends BlockHorizontal implements ITileEntityProvider {

    /** The head half (false: the foot, which holds the works). 1.20's BedPart, as a flag. */
    public static final PropertyBool HEAD = PropertyBool.create("head");

    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0D, 0D, 0D, 1D, 11D / 16D, 1D);

    public BlockRegenerationCradle() {
        super(Material.IRON, MapColor.GRAY);
        setRegistryName(Eternity.MODID, "regeneration_cradle");
        setTranslationKey(Eternity.MODID + ".regeneration_cradle");
        setHardness(8F);
        setResistance(1200F);
        setSoundType(SoundType.METAL);
        setLightLevel(5F / 15F);
        setHarvestLevel("pickaxe", 2);
        setCreativeTab(EternityTab.INSTANCE);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(HEAD, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, HEAD);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(HEAD, (meta & 4) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(HEAD) ? 4 : 0);
    }

    /** From one half, the way to the other. */
    public static EnumFacing toOther(IBlockState state) {
        EnumFacing facing = state.getValue(FACING);
        return state.getValue(HEAD) ? facing.getOpposite() : facing;
    }

    /** The foot of the cradle a block of it belongs to. */
    public static BlockPos foot(BlockPos pos, IBlockState state) {
        return state.getValue(HEAD) ? pos.offset(toOther(state)) : pos;
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing()).withProperty(HEAD, false);
    }

    /** Whether there is room for the head where it would go. */
    public static boolean roomFor(World world, BlockPos foot, EnumFacing facing) {
        BlockPos head = foot.offset(facing);
        return world.getBlockState(head).getBlock().isReplaceable(world, head) && world.getWorldBorder().contains(head);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (!world.isRemote) {
            EnumFacing facing = state.getValue(FACING);
            if (!roomFor(world, pos, facing)) {
                // No room for its head: it doesn't go down after all.
                world.setBlockToAir(pos);
                if (!(placer instanceof EntityPlayer && ((EntityPlayer) placer).isCreative())) {
                    spawnAsEntity(world, pos, new ItemStack(this));
                }
                return;
            }
            world.setBlockState(pos.offset(facing), state.withProperty(HEAD, true), 3);
        }
    }

    /** As a bed: one half gone, the other goes too; the foot drops the cradle if it is the one left. */
    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        BlockPos other = pos.offset(toOther(state));
        IBlockState there = world.getBlockState(other);
        if (there.getBlock() != this || there.getValue(HEAD) == state.getValue(HEAD)) {
            world.setBlockToAir(pos);
            if (!world.isRemote && !state.getValue(HEAD)) {
                dropBlockAsItem(world, pos, state, 0);
            }
        }
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return state.getValue(HEAD) ? Items.AIR : Item.getItemFromBlock(this);
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, net.minecraft.util.math.RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(this);
    }

    /** As a bed: broken in creative, the other half goes without dropping anything. */
    @Override
    public void onBlockHarvested(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        if (player.capabilities.isCreativeMode && state.getValue(HEAD)) {
            BlockPos foot = pos.offset(toOther(state));
            if (world.getBlockState(foot).getBlock() == this) {
                world.setBlockToAir(foot);
            }
        }
        super.onBlockHarvested(world, pos, state, player);
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileRegenerationCradle) {
            for (ItemStack stack : ((TileRegenerationCradle) tile).contentsOnBreak()) {
                InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        BlockPos foot = foot(pos, state);
        if (!world.isRemote && world.getTileEntity(foot) instanceof TileRegenerationCradle) {
            player.openGui(Eternity.instance, EternityGuis.CRADLE, world, foot.getX(), foot.getY(), foot.getZ());
        }
        return true;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SHAPE;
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
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return face == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) {
        return EnumPushReaction.BLOCK;
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        // The foot's tile draws the whole cradle; the head has nothing of its own to draw.
        return state.getValue(HEAD) ? EnumBlockRenderType.INVISIBLE : EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return !state.getValue(HEAD);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return (meta & 4) == 0 ? new TileRegenerationCradle() : null;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return state.getValue(HEAD) ? null : new TileRegenerationCradle();
    }
}
