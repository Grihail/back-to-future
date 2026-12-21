package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

/** Lightning rod: draws lightning within 128 blocks and gives a signal of 15 for 8 ticks. */
public class BlockLightningRod extends Block implements BakedModels.Holder, ITileEntityProvider, Pistons.Movable {

    static final int POWERED = 8;
    /** 26.3's search radius of a lightning for a rod. */
    static final double RANGE = 128.0D;

    private final String name;

    BlockLightningRod(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        setTickRandomly(true);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** 26.3's shape: a rod 4 pixels thick along its facing. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z) & 7);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        bounds(1);
    }

    private void bounds(int facing) {
        float a = 6.0F / 16;
        float b = 10.0F / 16;
        switch (facing) {
            case 0:
            case 1:
                setBlockBounds(a, 0, a, b, 1, b);
                break;
            case 2:
            case 3:
                setBlockBounds(a, a, 0, b, b, 1);
                break;
            default:
                setBlockBounds(0, a, a, 1, b, b);
                break;
        }
    }

    /** Pointing out of the face clicked. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return side;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & POWERED) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & 7, 3);
            notifyAround(world, x, y, z, meta);
            return;
        }
        Copper.randomTick(world, x, y, z, random);
    }

    /** Struck by lightning: powered for 8 ticks. */
    void struck(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlockMetadataWithNotify(x, y, z, meta | POWERED, 3);
        notifyAround(world, x, y, z, meta);
        world.scheduleBlockUpdate(x, y, z, this, 8);
    }

    private void notifyAround(World world, int x, int y, int z, int meta) {
        world.notifyBlocksOfNeighborChange(x, y, z, this);
        ForgeDirection d = ForgeDirection.getOrientation(meta & 7);
        world.notifyBlocksOfNeighborChange(x - d.offsetX, y - d.offsetY, z - d.offsetZ, this);
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return (world.getBlockMetadata(x, y, z) & POWERED) != 0 ? 15 : 0;
    }

    /** Strongly to the block it stands on. */
    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & POWERED) != 0 && (meta & 7) == side ? 15 : 0;
    }

    // ------------------------------------------------------------------ the lightning's rod

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        world.removeTileEntity(x, y, z);
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int data) {
        super.onBlockEventReceived(world, x, y, z, id, data);
        TileEntity te = world.getTileEntity(x, y, z);
        return te != null && te.receiveClientEvent(id, data);
    }

    /** The nearest loaded rod within 128 blocks that tops its column, or null. */
    public static EntityLightningBolt redirect(World world, double x, double y, double z) {
        Tile best = null;
        double dist = RANGE * RANGE;
        for (Object o : new java.util.ArrayList<Object>(world.loadedTileEntityList)) {
            if (!(o instanceof Tile)) {
                continue;
            }
            Tile t = (Tile) o;
            double dx = t.xCoord + 0.5D - x;
            double dy = t.yCoord + 0.5D - y;
            double dz = t.zCoord + 0.5D - z;
            double d = dx * dx + dy * dy + dz * dz;
            if (d < dist && world.getPrecipitationHeight(t.xCoord, t.zCoord) == t.yCoord + 1) {
                dist = d;
                best = t;
            }
        }
        return best == null ? null
            : new EntityLightningBolt(world, best.xCoord + 0.5D, best.yCoord + 1, best.zCoord + 0.5D);
    }

    /** Marks a rod among the world's loaded tiles, so that lightning finds it. */
    public static class Tile extends TileEntity {

        /** Updated (doing nothing) so that 1.7.10 keeps it in loadedTileEntityList, where it is looked for. */
        @Override
        public boolean canUpdate() {
            return true;
        }
    }

}
