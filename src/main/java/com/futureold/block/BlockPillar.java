package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Blocks with an axis (logs, stems, basalt...): 4 variants per id, meta = variant | axis. */
public class BlockPillar extends BlockRotatedPillar implements ModBlocks.HasVariants {

    private final Variants variants;

    BlockPillar(Spec.BlockSpec spec, Material material) {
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
    protected IIcon getSideIcon(int meta) {
        return this.variants.icon(meta, 1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected IIcon getTopIcon(int meta) {
        return this.variants.icon(meta, 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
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

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return this.variants.light(world.getBlockMetadata(x, y, z));
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        if ("infested".equals(this.variants.get(meta).special)) {
            return new ArrayList<>();
        }
        return this.variants.drops(this, meta, fortune, world.rand);
    }

    @Override
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
        return this.variants.get(meta).silk;
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, meta, chance, fortune);
        if (!world.isRemote && "infested".equals(this.variants.get(meta).special)) {
            BlockCube.Infested.spawn(world, x, y, z);
        }
    }

    /** As BlockLog.breakBlock: a log's leaves look for a log again, within 26.3's distance (6). */
    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int meta) {
        if (this.blockMaterial == Material.wood) {
            CaveBlocks.leavesAround(world, x, y, z, 6);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean isWood(IBlockAccess world, int x, int y, int z) {
        return this.blockMaterial == Material.wood;
    }

    @Override
    public boolean canSustainLeaves(IBlockAccess world, int x, int y, int z) {
        return this.blockMaterial == Material.wood;
    }

}
