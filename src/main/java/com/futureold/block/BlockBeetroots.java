package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Beetroots, as 26.3's BeetrootBlock (meta: age 0 to 3) on farmland: a random tick grows it 2 times in 3 as a crop does
 * (CropBlock.randomTick with its getGrowthSpeed, light 9 above), bone meal by a third of a crop's (2 to 5, so 0 or 1);
 * it is 2, 4, 6 or 8 pixels high. Grown, it gives a beetroot and seeds by fortune (binomial of 3 + fortune at 4/7),
 * else a seed (its loot table).
 */
public class BlockBeetroots extends BlockCrops implements ModBlocks.HasVariants {

    private static final int MAX_AGE = 3;

    private final Variants variants;

    BlockBeetroots(Spec.BlockSpec spec, Material material) {
        this.variants = new Variants(spec);
        setCreativeTab(null);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    static int age(int meta) {
        return Math.min(MAX_AGE, meta & 3);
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

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0, 0, 0, 1, (2 + age(world.getBlockMetadata(x, y, z)) * 2) / 16.0F, 1);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 0.125F, 1);
    }

    // ------------------------------------------------------------------ growing

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        // BlockBush: off where it can't stay
        checkAndDropBlock(world, x, y, z);
        if (world.getBlock(x, y, z) != this || random.nextInt(3) == 0) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (world.getBlockLightValue(x, y + 1, z) >= 9 && age(meta) < MAX_AGE
            && random.nextInt((int) (25.0F / growthSpeed(this, world, x, y, z)) + 1) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, age(meta) + 1, 2);
        }
    }

    /**
     * CropBlock.getGrowthSpeed of a crop block: the farmland around below (moist counts 3), halved among rows of its
     * kind.
     */
    static float growthSpeed(Block self, World world, int x, int y, int z) {
        float speed = 1.0F;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                float s = 0.0F;
                if (world.getBlock(x + dx, y - 1, z + dz) == Blocks.farmland) {
                    s = world.getBlockMetadata(x + dx, y - 1, z + dz) > 0 ? 3.0F : 1.0F;
                }
                if (dx != 0 || dz != 0) {
                    s /= 4.0F;
                }
                speed += s;
            }
        }
        boolean horizontal = world.getBlock(x - 1, y, z) == self || world.getBlock(x + 1, y, z) == self;
        boolean vertical = world.getBlock(x, y, z - 1) == self || world.getBlock(x, y, z + 1) == self;
        if (horizontal && vertical || world.getBlock(x - 1, y, z - 1) == self
            || world.getBlock(x + 1, y, z - 1) == self
            || world.getBlock(x + 1, y, z + 1) == self
            || world.getBlock(x - 1, y, z + 1) == self) {
            speed /= 2.0F;
        }
        return speed;
    }

    /**
     * Level.getRawBrightness(pos, 0): the light at a place, of the sky as it is by day (not darkened by the time of
     * day, as 1.7.10's getBlockLightValue is) or of blocks.
     */
    static int rawBrightness(World world, int x, int y, int z) {
        return Math.max(
            world.getSavedLightValue(net.minecraft.world.EnumSkyBlock.Sky, x, y, z),
            world.getSavedLightValue(net.minecraft.world.EnumSkyBlock.Block, x, y, z));
    }

    /** Bone meal (and a bee's pollen): one more age, or none (a crop's 2 to 5, a third of it). */
    @Override
    public void func_149863_m(World world, int x, int y, int z) {
        int add = (2 + world.rand.nextInt(4)) / 3;
        world.setBlockMetadataWithNotify(x, y, z, Math.min(MAX_AGE, age(world.getBlockMetadata(x, y, z)) + add), 2);
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return age(world.getBlockMetadata(x, y, z)) < MAX_AGE;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        func_149863_m(world, x, y, z);
    }

    /** One age, as a bee's pollen grows it (26.3's Bee: getStateForAge(age + 1)), or -1 when grown. */
    public static int nextAge(int meta) {
        return age(meta) < MAX_AGE ? age(meta) + 1 : -1;
    }

    // ------------------------------------------------------------------ drops

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (age(meta) < MAX_AGE) {
            out.add(ModItems.stack("beetroot_seeds", 1));
            return out;
        }
        out.add(ModItems.stack("beetroot", 1));
        // binomial_with_bonus_count: extra 3, probability 0.5714286
        int seeds = 0;
        for (int i = 0; i < 3 + fortune; i++) {
            if (world.rand.nextFloat() < 0.5714286F) {
                seeds++;
            }
        }
        if (seeds > 0) {
            out.add(ModItems.stack("beetroot_seeds", seeds));
        }
        return out;
    }

    @Override
    protected Item func_149866_i() {
        return ModItems.stack("beetroot_seeds", 1)
            .getItem();
    }

    @Override
    protected Item func_149865_P() {
        return ModItems.stack("beetroot", 1)
            .getItem();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return func_149866_i();
    }

    @Override
    public boolean canPlaceBlockOn(Block ground) {
        return ground == Blocks.farmland;
    }

}
