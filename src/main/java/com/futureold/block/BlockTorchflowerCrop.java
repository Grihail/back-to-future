package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Torchflower crop (meta: age 0 or 1) on farmland; grows into the torchflower. */
public class BlockTorchflowerCrop extends BlockCrops {

    /** getMaxAge: 2, the torchflower. */
    private static final int MAX_AGE = 2;

    private final Variants variants;

    BlockTorchflowerCrop(Spec.BlockSpec spec, Material material) {
        this.variants = new Variants(spec);
        setCreativeTab(null);
    }

    static int age(int meta) {
        return Math.min(MAX_AGE - 1, meta & 1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, age(meta));
    }

    /** Its models are crosses (block/cross). */
    @Override
    public int getRenderType() {
        return 1;
    }

    /** SHAPES: a column 6 across, 6 + 4 * age high. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float h = (6 + age(world.getBlockMetadata(x, y, z)) * 4) / 16.0F;
        setBlockBounds(5.0F / 16.0F, 0.0F, 5.0F / 16.0F, 11.0F / 16.0F, h, 11.0F / 16.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(5.0F / 16.0F, 0.0F, 5.0F / 16.0F, 11.0F / 16.0F, 6.0F / 16.0F, 11.0F / 16.0F);
    }

    // ------------------------------------------------------------------ where it stands

    /** CropBlock.canSurvive: light of 8, on supports_crops. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return BlockBeetroots.rawBrightness(world, x, y, z) >= 8
            && ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) && canBlockStay(world, x, y, z);
    }

    // ------------------------------------------------------------------ growing

    /** Random tick: grows 2 times in 3 like a crop. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote || random.nextInt(3) == 0) {
            return;
        }
        if (BlockBeetroots.rawBrightness(world, x, y, z) >= 9
            && random.nextInt((int) (25.0F / BlockBeetroots.growthSpeed(this, world, x, y, z)) + 1) == 0) {
            setAge(world, x, y, z, age(world.getBlockMetadata(x, y, z)) + 1);
        }
    }

    /** getStateForAge (flag 2): the age's crop, the torchflower at 2. */
    private static void setAge(World world, int x, int y, int z, int age) {
        if (age >= MAX_AGE) {
            world.setBlock(x, y, z, ModBlocks.get("torchflower"), ModBlocks.metaOf("torchflower"), 2);
        } else {
            world.setBlockMetadataWithNotify(x, y, z, age, 2);
        }
    }

    /** growCrops: one age (getBonemealAgeIncrease 1). */
    @Override
    public void func_149863_m(World world, int x, int y, int z) {
        setAge(world, x, y, z, Math.min(MAX_AGE, age(world.getBlockMetadata(x, y, z)) + 1));
    }

    /** isValidBonemealTarget: not grown (a crop here is never grown: that is the torchflower). */
    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        func_149863_m(world, x, y, z);
    }

    /** A bee's pollen (Bee's BeeGrowCropGoal: a CropBlock's getStateForAge(age + 1)). */
    public static void growByBee(World world, int x, int y, int z) {
        setAge(world, x, y, z, age(world.getBlockMetadata(x, y, z)) + 1);
    }

    // ------------------------------------------------------------------ drops

    /** Its loot: the seeds (explosion decay of one: always one). */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(ModItems.stack("torchflower_seeds", 1));
        return out;
    }

    @Override
    protected Item func_149866_i() {
        return ModItems.stack("torchflower_seeds", 1)
            .getItem();
    }

    @Override
    protected Item func_149865_P() {
        return func_149866_i();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return func_149866_i();
    }

    @Override
    public boolean canPlaceBlockOn(Block ground) {
        return ground == net.minecraft.init.Blocks.farmland;
    }
}
