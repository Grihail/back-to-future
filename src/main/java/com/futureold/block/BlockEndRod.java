package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** End rod: a thin glowing rod along its facing, gives off particles. */
public class BlockEndRod extends Block implements BakedModels.Holder {

    private final String name;

    BlockEndRod(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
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

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z) % 6);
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

    @Override
    public net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    /** Out of the face clicked, or back if the block clicked is an end rod facing that way. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        int ox = x - Facing.offsetsXForSide[side], oy = y - Facing.offsetsYForSide[side],
            oz = z - Facing.offsetsZForSide[side];
        if (world.getBlock(ox, oy, oz) == this && world.getBlockMetadata(ox, oy, oz) == side) {
            return Facing.oppositeSide[side];
        }
        return side;
    }

    /** Pushed by pistons as any block (26.3's PushReaction.NORMAL); its material alone would break it. */
    @Override
    public int getMobilityFlag() {
        return 0;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int f = world.getBlockMetadata(x, y, z) % 6;
        double px = x + 0.55D - random.nextFloat() * 0.1F;
        double py = y + 0.55D - random.nextFloat() * 0.1F;
        double pz = z + 0.55D - random.nextFloat() * 0.1F;
        double r = 0.4F - (random.nextFloat() + random.nextFloat()) * 0.4F;
        if (random.nextInt(5) == 0) {
            FutureOld.proxy.endRod(
                world,
                px + Facing.offsetsXForSide[f] * r,
                py + Facing.offsetsYForSide[f] * r,
                pz + Facing.offsetsZForSide[f] * r,
                random.nextGaussian() * 0.005D,
                random.nextGaussian() * 0.005D,
                random.nextGaussian() * 0.005D);
        }
    }
}
