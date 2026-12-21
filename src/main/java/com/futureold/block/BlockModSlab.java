package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.BlockSlab;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Slabs, 8 per id: meta = variant | 8 for the upper half; each id also has a double block. */
public class BlockModSlab extends BlockSlab implements ModBlocks.HasVariants {

    private final Variants variants;
    /** The single slab of a double one, and the other way round. */
    BlockModSlab other;

    BlockModSlab(Spec.BlockSpec spec, Material material, boolean full) {
        super(full, material);
        this.variants = new Variants(spec);
        this.useNeighborBrightness = !full;
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    boolean isDouble() {
        return this.field_150004_a;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

    private BlockModSlab single() {
        return this.field_150004_a ? this.other : this;
    }

    @Override
    public String func_150002_b(int meta) {
        return "tile." + FutureOld.MOD_ID + "." + this.variants.get(meta).id;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, side < 2 ? side : 2);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        if (!this.field_150004_a) {
            this.variants.subBlocks(item, list);
        }
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Item.getItemFromBlock(single());
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(single());
    }

    @Override
    protected ItemStack createStackedBlock(int meta) {
        return new ItemStack(Item.getItemFromBlock(single()), this.field_150004_a ? 2 : 1, meta & 7);
    }

    @Override
    public float getBlockHardness(World world, int x, int y, int z) {
        return this.variants.hardness(world.getBlockMetadata(x, y, z));
    }

    @Override
    public float getExplosionResistance(Entity exploder, World world, int x, int y, int z, double ex, double ey,
        double ez) {
        return this.variants.resistance(world.getBlockMetadata(x, y, z));
    }

}
