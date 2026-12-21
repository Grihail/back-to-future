package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Lanterns, 8 per id (meta: variant << 1 | hanging), standing or hanging; copper ones age like copper. */
public class BlockLantern extends Block implements ModBlocks.HasVariants, BakedModels.Holder {

    static final int HANGING = 1;

    private final Variants variants;
    private final String name;

    BlockLantern(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
    }

    @Override
    public Variants variants() {
        return this.variants;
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
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return this.variants.light(world.getBlockMetadata(x, y, z));
    }

    @Override
    public float getBlockHardness(World world, int x, int y, int z) {
        return this.variants.hardness(world.getBlockMetadata(x, y, z));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
    }

    /** 26.3's shapes: the lantern and its top (5, 0, 5 to 11, 9, 11), a pixel higher when hanging. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        float dy = (world.getBlockMetadata(x, y, z) & HANGING) != 0 ? p : 0.0F;
        setBlockBounds(5 * p, dy, 5 * p, 11 * p, 9 * p + dy, 11 * p);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ standing and hanging

    /** Whether this face can hold something at its center (full faces, posts of chains, fences, walls, panes). */
    static boolean holdsCenter(World world, int x, int y, int z, ForgeDirection face) {
        Block b = world.getBlock(x, y, z);
        if (Support.center(world, x, y, z, face)) {
            return true;
        }
        if (b instanceof BlockChain) {
            // Along Y only
            return world.getBlockMetadata(x, y, z) == 0;
        }
        return b instanceof BlockFence || b instanceof BlockWall || b instanceof BlockPane;
    }

    private static boolean canStay(World world, int x, int y, int z, boolean hanging) {
        return hanging ? holdsCenter(world, x, y + 1, z, ForgeDirection.DOWN)
            : holdsCenter(world, x, y - 1, z, ForgeDirection.UP);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z)
            && (canStay(world, x, y, z, false) || canStay(world, x, y, z, true));
    }

    /** 26.3: hanging when the placer looks up and it can hang, else standing if it can. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int meta = this.variants.itemMeta(stack.getItemDamage());
        boolean first = placer.rotationPitch < 0.0F;
        boolean hanging = canStay(world, x, y, z, first) ? first : !first;
        world.setBlockMetadataWithNotify(x, y, z, meta | (hanging ? HANGING : 0), 2);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canStay(world, x, y, z, (world.getBlockMetadata(x, y, z) & HANGING) != 0)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
