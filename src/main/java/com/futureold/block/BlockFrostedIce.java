package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockIce;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.stats.StatList;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Frosted ice from Frost Walker: ages and melts by scheduled ticks in light, drops nothing. */
public class BlockFrostedIce extends BlockIce implements ModBlocks.HasVariants {

    private final Variants variants;

    BlockFrostedIce(Spec.BlockSpec spec) {
        super();
        this.variants = new Variants(spec);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    /** frosted_ice_<age>. */
    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, Math.min(meta & 3, 3));
    }

    /** 26.4's IceBlock.skipRendering: no face against face_occluding_ice_blocks (ice, brittle ice, frosted ice). */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.ice || b instanceof BlockBrittleIce || b instanceof BlockFrostedIce) {
            return false;
        }
        return super.shouldSideBeRendered(world, x, y, z, side);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        world.scheduleBlockUpdate(x, y, z, this, nextInt(world.rand, 60, 120));
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        if (random.nextInt(3) == 0 || fewerNeighboursThan(world, x, y, z, 4)) {
            int age = world.getBlockMetadata(x, y, z) & 3;
            int brightness = world.provider.dimensionId == 1 ? world.getSavedLightValue(EnumSkyBlock.Block, x, y, z)
                : world.getBlockLightValue(x, y, z);
            if (brightness > 11 - age - getLightOpacity() && slightlyMelt(world, x, y, z)) {
                for (int side = 0; side < 6; side++) {
                    int nx = x + Facing.offsetsXForSide[side];
                    int ny = y + Facing.offsetsYForSide[side];
                    int nz = z + Facing.offsetsZForSide[side];
                    if (world.getBlock(nx, ny, nz) == this && !slightlyMelt(world, nx, ny, nz)) {
                        world.scheduleBlockUpdate(nx, ny, nz, this, nextInt(random, 20, 40));
                    }
                }
                return;
            }
        }
        world.scheduleBlockUpdate(x, y, z, this, nextInt(random, 20, 40));
    }

    /** Ages by one, with a block change vibration; at age 3 melts instead (true). */
    private boolean slightlyMelt(World world, int x, int y, int z) {
        int age = world.getBlockMetadata(x, y, z) & 3;
        if (age < 3) {
            world.setBlockMetadataWithNotify(x, y, z, age + 1, 2);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, null);
            return false;
        }
        melt(world, x, y, z);
        return true;
    }

    /** IceBlock.melt: a block destroy vibration, then water (and its neighbour update), or air in the Nether. */
    private void melt(World world, int x, int y, int z) {
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 12, null);
        if (world.provider.isHellWorld) {
            world.setBlockToAir(x, y, z);
            return;
        }
        world.setBlock(x, y, z, Blocks.water);
        world.notifyBlockOfNeighborChange(x, y, z, Blocks.water);
    }

    /** neighborChanged of the neighbours of a frosted ice block that is gone: those with fewer than 2 such melt. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if (world.isRemote) {
            return;
        }
        for (int side = 0; side < 6; side++) {
            int nx = x + Facing.offsetsXForSide[side];
            int ny = y + Facing.offsetsYForSide[side];
            int nz = z + Facing.offsetsZForSide[side];
            if (world.getBlock(nx, ny, nz) == this && fewerNeighboursThan(world, nx, ny, nz, 2)) {
                melt(world, nx, ny, nz);
            }
        }
    }

    private boolean fewerNeighboursThan(IBlockAccess world, int x, int y, int z, int limit) {
        int n = 0;
        for (int side = 0; side < 6; side++) {
            if (world.getBlock(x + Facing.offsetsXForSide[side], y + Facing.offsetsYForSide[side],
                z + Facing.offsetsZForSide[side]) == this && ++n >= limit) {
                return false;
            }
        }
        return true;
    }

    /** IceBlock.playerDestroy with no loot. */
    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        player.addStat(StatList.mineBlockStatArray[Block.getIdFromBlock(this)], 1);
        player.addExhaustion(0.025F);
        if (EnchantmentHelper.getSilkTouchModifier(player)) {
            return;
        }
        if (world.provider.isHellWorld) {
            world.setBlockToAir(x, y, z);
            return;
        }
        Material below = world.getBlock(x, y - 1, z)
            .getMaterial();
        if (below.blocksMovement() || below.isLiquid()) {
            world.setBlock(x, y, z, Blocks.water);
        }
    }

    @Override
    public boolean canCreatureSpawn(EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return false;
    }

    /** Mth.nextInt. */
    private static int nextInt(Random random, int min, int max) {
        return min >= max ? min : random.nextInt(max - min + 1) + min;
    }
}
