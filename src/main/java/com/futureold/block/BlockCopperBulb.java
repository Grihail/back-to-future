package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Copper bulb: a redstone pulse toggles the light; brightness drops as it oxidizes. */
public class BlockCopperBulb extends Block implements ModBlocks.HasVariants {

    private final Variants variants;

    BlockCopperBulb(Spec.BlockSpec spec, Material material) {
        super(material);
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

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, meta & 3);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & 1) != 0 ? this.variants.light(meta) : 0;
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
    }

    @Override
    public float getBlockHardness(World world, int x, int y, int z) {
        return this.variants.hardness(world.getBlockMetadata(x, y, z));
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        flip(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        flip(world, x, y, z);
    }

    /** 26.3's checkAndFlip: on the rising edge of the power the light toggles. */
    private void flip(World world, int x, int y, int z) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (powered == ((meta & 2) != 0)) {
            return;
        }
        int next = meta;
        if (powered) {
            next ^= 1;
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.copper_bulb.turn_" + ((next & 1) != 0 ? "on" : "off"),
                1.0F,
                1.0F);
        }
        next = next & ~2 | (powered ? 2 : 0);
        world.setBlockMetadataWithNotify(x, y, z, next, 3);
        if (((next ^ meta) & 1) != 0) {
            // A meta change alone relights nothing on the server (its chunks would come to clients dark or lit wrong)
            world.func_147451_t(x, y, z);
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return (world.getBlockMetadata(x, y, z) & 1) != 0 ? 15 : 0;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
