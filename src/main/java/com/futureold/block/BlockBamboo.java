package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Bamboo and its sapling: meta is age, leaves and done-growing stage; grows up to 16 high. */
public class BlockBamboo extends Block implements IGrowable, BakedModels.Holder, BakedModels.Offset {

    static final int MAX_HEIGHT = 16;

    private final String name;
    private final boolean sapling;
    private final List<String> support;
    private final String texture;
    @SideOnly(Side.CLIENT)
    private IIcon icon;

    BlockBamboo(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.sapling = spec.kind.equals("bamboo_sapling");
        this.support = spec.variants.get(0).support != null ? spec.variants.get(0).support
            : java.util.Collections.emptyList();
        this.texture = Variants.sprites(spec.variants.get(0))[0];
        setTickRandomly(true);
    }

    static Block stalk() {
        return ModBlocks.get("bamboo");
    }

    static Block saplingBlock() {
        return ModBlocks.get("bamboo_sapling");
    }

    @Override
    public String modelName() {
        return this.name;
    }

    // ------------------------------------------------------------------ the offset

    /** 26.3's Mth.getSeed(x, 0, z). */
    private static long seed(int x, int z) {
        long l = (long) (x * 3129871) ^ (long) z * 116129781L;
        l = l * l * 42317861L + l * 11L;
        return l >> 16;
    }

    /** 26.3's XZ offset of the block at (x, z), up to a quarter block. */
    public static double offset(int x, int z, boolean ofZ) {
        long s = seed(x, z) >> (ofZ ? 8 : 0);
        double o = ((s & 15L) / 15.0F - 0.5D) * 0.5D;
        return Math.max(-0.25D, Math.min(0.25D, o));
    }

    @Override
    public double offsetX(int x, int y, int z) {
        return offset(x, z, false);
    }

    @Override
    public double offsetZ(int x, int y, int z) {
        return offset(x, z, true);
    }

    // ------------------------------------------------------------------ look and shape

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
        this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.sapling ? this.icon : BakedModels.particle(this.name);
    }

    @Override
    public int getRenderType() {
        return this.sapling ? 1 : BakedModels.renderType;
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
        float ox = (float) offset(x, z, false);
        float oz = (float) offset(x, z, true);
        float p = 1.0F / 16;
        if (this.sapling) {
            setBlockBounds(4 * p + ox, 0, 4 * p + oz, 12 * p + ox, 12 * p, 12 * p + oz);
        } else {
            float r = (world.getBlockMetadata(x, y, z) >> 1 & 3) == 2 ? 5 * p : 3 * p;
            setBlockBounds(0.5F - r + ox, 0, 0.5F - r + oz, 0.5F + r + ox, 1, 0.5F + r + oz);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if (this.sapling) {
            return null;
        }
        double ox = offset(x, z, false);
        double oz = offset(x, z, true);
        double a = 6.5D / 16;
        double b = 9.5D / 16;
        return AxisAlignedBB.getBoundingBox(x + a + ox, y, z + a + oz, x + b + ox, y + 1, z + b + oz);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
        ItemStack held = player.getCurrentEquippedItem();
        return held != null && held.getItem() instanceof ItemSword ? 1.0F
            : super.getPlayerRelativeBlockHardness(player, world, x, y, z);
    }

    // ------------------------------------------------------------------ support

    boolean supported(World world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        if (below == stalk() || below == saplingBlock()) {
            return true;
        }
        int meta = world.getBlockMetadata(x, y - 1, z);
        for (String ref : this.support) {
            if (Refs.matches(ref, below, meta)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && supported(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!supported(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
            return;
        }
        Block above = world.getBlock(x, y + 1, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (this.sapling && above == stalk()) {
            // A sapling under bamboo becomes bamboo
            world.setBlock(x, y, z, stalk(), 0, 3);
        } else if (!this.sapling && above == this && (world.getBlockMetadata(x, y + 1, z) & 1) > (meta & 1)) {
            world.setBlockMetadataWithNotify(x, y, z, meta | 1, 3);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        if (!supported(world, x, y, z)) {
            world.func_147480_a(x, y, z, true);
            return;
        }
        if (this.sapling) {
            if (random.nextInt(3) == 0 && world.isAirBlock(x, y + 1, z)
                && world.getFullBlockLightValue(x, y + 1, z) >= 9) {
                world.setBlock(x, y + 1, z, stalk(), 1 << 1, 3);
            }
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0 && random.nextInt(3) == 0
            && world.isAirBlock(x, y + 1, z)
            && world.getFullBlockLightValue(x, y + 1, z) >= 9) {
            int height = below(world, x, y, z) + 1;
            if (height < MAX_HEIGHT) {
                grow(world, x, y, z, random, height);
            }
        }
    }

    private static int below(World world, int x, int y, int z) {
        int n = 0;
        while (n < MAX_HEIGHT && world.getBlock(x, y - n - 1, z) == stalk()) {
            n++;
        }
        return n;
    }

    private static int above(World world, int x, int y, int z) {
        int n = 0;
        while (n < MAX_HEIGHT && world.getBlock(x, y + n + 1, z) == stalk()) {
            n++;
        }
        return n;
    }

    /** 26.3's growBamboo: a new top above (x, y, z), of {@code height} under it. */
    private static void grow(World world, int x, int y, int z, Random random, int height) {
        Block stalk = stalk();
        int meta = world.getBlockMetadata(x, y, z);
        Block below = world.getBlock(x, y - 1, z);
        int belowMeta = world.getBlockMetadata(x, y - 1, z);
        boolean twoBelow = world.getBlock(x, y - 2, z) == stalk;
        int leaves = 0;
        if (height >= 1) {
            if (below != stalk || (belowMeta >> 1 & 3) == 0) {
                leaves = 1;
            } else {
                leaves = 2;
                if (twoBelow) {
                    world.setBlockMetadataWithNotify(x, y - 1, z, belowMeta & ~6 | 1 << 1, 3);
                    world.setBlockMetadataWithNotify(x, y - 2, z, world.getBlockMetadata(x, y - 2, z) & ~6, 3);
                }
            }
        }
        int age = (meta & 1) != 1 && !twoBelow ? 0 : 1;
        int stage = (height < 11 || !(random.nextFloat() < 0.25F)) && height != 15 ? 0 : 1;
        world.setBlock(x, y + 1, z, stalk, age | leaves << 1 | stage << 3, 3);
    }

    // ------------------------------------------------------------------ bone meal

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        if (this.sapling) {
            return world.isAirBlock(x, y + 1, z);
        }
        int up = above(world, x, y, z);
        int down = below(world, x, y, z);
        return up + down + 1 < MAX_HEIGHT && (world.getBlockMetadata(x, y + up, z) & 8) == 0;
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        if (this.sapling) {
            world.setBlock(x, y + 1, z, stalk(), 1 << 1, 3);
            return;
        }
        int up = above(world, x, y, z);
        int total = up + below(world, x, y, z) + 1;
        int growths = 1 + random.nextInt(2);
        for (int i = 0; i < growths; i++) {
            int ty = y + up;
            if (total >= MAX_HEIGHT || (world.getBlockMetadata(x, ty, z) & 8) != 0 || !world.isAirBlock(x, ty + 1, z)) {
                return;
            }
            grow(world, x, ty, z, random, total);
            up++;
            total++;
        }
    }

    // ------------------------------------------------------------------ drops

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(ModItems.stack("bamboo", 1));
        return out;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ModItems.stack("bamboo", 1)
            .getItem();
    }

}
