package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Mangrove propagule: a standing one grows the tree, a hanging one ages under the leaves. */
public class BlockPropagule extends Block implements IGrowable, BakedModels.Holder, BakedModels.Offset {

    static final int STANDING = 8;
    private static final int MAX_AGE = 4;
    /** 26.3's SHAPE_MIN_Y by age (pixels). */
    private static final int[] MIN_Y = { 13, 10, 7, 3, 0 };

    private final String name;
    private final String item;
    private final List<String> support;
    private final List<String> hangs;
    final Spec.VariantSpec spec;

    BlockPropagule(Spec.BlockSpec spec, Material material) {
        super(material);
        this.spec = spec.variants.get(0);
        this.name = spec.name;
        this.item = this.spec.item;
        this.support = this.spec.support;
        this.hangs = this.spec.hangs;
        setTickRandomly(true);
    }

    static boolean hanging(int meta) {
        return (meta & STANDING) == 0;
    }

    private static int age(int meta) {
        return hanging(meta) ? Math.min(meta, MAX_AGE) : MAX_AGE;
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

    /** The item is flat, as 26.3's. */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.item;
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
    public double offsetX(int x, int y, int z) {
        return BlockBamboo.offset(x, z, false);
    }

    @Override
    public double offsetZ(int x, int y, int z) {
        return BlockBamboo.offset(x, z, true);
    }

    // ------------------------------------------------------------------ shape

    /** 26.3's column of 2 pixels, from its age's height (a standing one's: the ground) to the top. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float dx = (float) offsetX(x, y, z);
        float dz = (float) offsetZ(x, y, z);
        float p = 1.0F / 16;
        int age = age(world.getBlockMetadata(x, y, z));
        setBlockBounds(7 * p + dx, MIN_Y[age] * p, 7 * p + dz, 9 * p + dx, 1.0F, 9 * p + dz);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    // ------------------------------------------------------------------ placing and support

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && ModBlocks.isAny(this.support, world, x, y - 1, z);
    }

    /** 26.3's getStateForPlacement: standing, grown. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return STANDING;
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        if (hanging(world.getBlockMetadata(x, y, z))) {
            return ModBlocks.isAnyBlock(this.hangs, world, x, y + 1, z);
        }
        return ModBlocks.isAny(this.support, world, x, y - 1, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    // ------------------------------------------------------------------ growth

    /** 26.3's randomTick: a hanging one ages, a standing one advances one time in 7. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (hanging(meta)) {
            if (age(meta) < MAX_AGE) {
                world.setBlockMetadataWithNotify(x, y, z, meta + 1, 2);
            }
        } else if (random.nextInt(7) == 0) {
            advance(world, x, y, z, random);
        }
    }

    /** 26.3's advanceTree: stage 1 first, then the tree. */
    private void advance(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 1) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta | 1, 4);
        } else {
            MangroveTree.grow(world, x, y, z, random, this, meta);
        }
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int meta = world.getBlockMetadata(x, y, z);
        // A standing one: the shortest tree (2 logs) must fit under the top of the world
        return hanging(meta) ? age(meta) < MAX_AGE : y + 2 <= com.futureold.compat.Height.maxY(world);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        return hanging(meta) ? age(meta) < MAX_AGE : world.rand.nextFloat() < 0.45F;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (hanging(meta) && age(meta) < MAX_AGE) {
            world.setBlockMetadataWithNotify(x, y, z, meta + 1, 2);
        } else {
            advance(world, x, y, z, random);
        }
    }

    // ------------------------------------------------------------------ drops: itself, only grown

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (age(meta) == MAX_AGE) {
            out.add(new ItemStack(this));
        }
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }
}
