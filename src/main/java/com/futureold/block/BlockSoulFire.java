package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFire;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.init.Blocks;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Soul fire: burns on soul sand and soul soil, light 10, never spreads or burns out. */
public class BlockSoulFire extends BlockFire {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    BlockSoulFire(Spec.BlockSpec spec) {
        super();
    }

    /** soul_fire_base_blocks. */
    public static boolean base(IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b == Blocks.soul_sand || "soul_soil".equals(ModBlocks.idAt(world, x, y, z));
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return base(world, x, y - 1, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return base(world, x, y - 1, z);
    }

    /** Breaks with the fire extinguish sound when its base goes. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            world.func_147480_a(x, y, z, false);
        }
    }

    /** No spreading, no burning out. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (!canBlockStay(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public int tickRate(World world) {
        return 30;
    }

    @Override
    public boolean isBurning(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.icons = new IIcon[] { register.registerIcon(FutureOld.MOD_ID + ":soul_fire_0"),
            register.registerIcon(FutureOld.MOD_ID + ":soul_fire_1") };
        this.blockIcon = this.icons[0];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getFireIcon(int layer) {
        return this.icons[layer];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.icons[0];
    }
}
