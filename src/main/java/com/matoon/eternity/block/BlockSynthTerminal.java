package com.matoon.eternity.block;

import com.matoon.eternity.Eternity;
import com.matoon.eternity.EternityTab;
import com.matoon.eternity.inventory.EternityGuis;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Synthezoid Terminal: a vibranium desk, a keyboard and an angled screen, lit from within. Opened, it takes one
 * chip ({@link TileSynthTerminal}) and shows the program on it in a block-coding editor, to write a new one or change
 * the old. Its model is plain JSON.
 */
public class BlockSynthTerminal extends BlockHorizontal implements ITileEntityProvider {

    /** The desk and the screen behind it, drawn facing north (in pixels). */
    private static final double[][] BOXES = {{0, 0, 2, 16, 9, 16}, {1, 9, 10, 15, 16, 14}};

    public BlockSynthTerminal() {
        super(Material.IRON, MapColor.GRAY);
        setRegistryName(Eternity.MODID, "synth_terminal");
        setTranslationKey(Eternity.MODID + ".synth_terminal");
        setHardness(4F);
        setResistance(600F);
        setSoundType(SoundType.METAL);
        setLightLevel(7F / 15F);
        setHarvestLevel("pickaxe", 2);
        setCreativeTab(EternityTab.INSTANCE);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex();
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        // Its screen toward whoever set it down.
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (!world.isRemote && world.getTileEntity(pos) instanceof TileSynthTerminal) {
            player.openGui(Eternity.instance, EternityGuis.TERMINAL, world, pos.getX(), pos.getY(), pos.getZ());
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileSynthTerminal) {
            InventoryHelper.dropInventoryItems(world, pos, ((TileSynthTerminal) tile).getInventory());
        }
        super.breakBlock(world, pos, state);
    }

    /** A box drawn facing north, turned to wherever this one faces. */
    private static AxisAlignedBB box(double[] b, EnumFacing facing) {
        double x0 = b[0] / 16D, y0 = b[1] / 16D, z0 = b[2] / 16D, x1 = b[3] / 16D, y1 = b[4] / 16D, z1 = b[5] / 16D;
        int turns = (facing.getHorizontalIndex() - EnumFacing.NORTH.getHorizontalIndex() + 4) % 4;
        for (int i = 0; i < turns; i++) {
            double nx0 = 1.0D - z1, nz0 = x0, nx1 = 1.0D - z0, nz1 = x1;
            x0 = nx0;
            z0 = nz0;
            x1 = nx1;
            z1 = nz1;
        }
        return new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        EnumFacing facing = state.getValue(FACING);
        return box(BOXES[0], facing).union(box(BOXES[1], facing));
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> boxes,
                                      @Nullable Entity entity, boolean actual) {
        for (double[] b : BOXES) {
            addCollisionBoxToList(pos, entityBox, boxes, box(b, state.getValue(FACING)));
        }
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

    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileSynthTerminal();
    }
}
