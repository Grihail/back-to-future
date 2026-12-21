package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Shelf mushroom: a shelf on a block's side, bone meal grows it, bounces what lands on it. */
public class BlockShelfMushroom extends Block implements BakedModels.Holder, IGrowable {

    private static final int AGE = 4;
    /** Set while placing: the facing is chosen by the placer's look, the face clicked being the top or bottom. */
    private static final int BY_LOOK = 8;
    /** The way each facing points (x, z), and its side. */
    private static final int[][] DIRS = { { 0, -1 }, { 0, 1 }, { -1, 0 }, { 1, 0 } };
    private static final ForgeDirection[] SIDES = { ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST,
        ForgeDirection.EAST };
    /** The shape pointing north (against the block to the south), by age: x0, y0, z0, x1, y1, z1; the top's y0. */
    private static final float[][] SHAPES = { { 3, 8, 9, 13, 11, 16, 9 }, { 1, 6, 6, 15, 11, 16, 8 } };

    private final String name;

    BlockShelfMushroom(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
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

    // ------------------------------------------------------------------ shape

    /** The shape (from y0, or the top's y0) turned to the facing, in blocks. */
    private void bounds(int meta, boolean top) {
        float[] s = SHAPES[(meta & AGE) != 0 ? 1 : 0];
        float x0 = s[0] / 16;
        float x1 = s[3] / 16;
        float z0 = s[2] / 16;
        float z1 = s[5] / 16;
        float y0 = (top ? s[6] : s[1]) / 16;
        float y1 = s[4] / 16;
        switch (meta & 3) {
            case 0:
                setBlockBounds(x0, y0, z0, x1, y1, z1);
                break;
            case 1:
                setBlockBounds(x0, y0, 1 - z1, x1, y1, 1 - z0);
                break;
            case 2:
                setBlockBounds(z0, y0, x0, z1, y1, x1);
                break;
            default:
                setBlockBounds(1 - z1, y0, x0, 1 - z0, y1, x1);
                break;
        }
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z), false);
    }

    /** One stands on its top. */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        bounds(world.getBlockMetadata(x, y, z), true);
        AxisAlignedBB box = super.getCollisionBoundingBoxFromPool(world, x, y, z);
        bounds(world.getBlockMetadata(x, y, z), false);
        return box;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ on the side of a block

    private static boolean canStay(World world, int x, int y, int z, int facing) {
        int bx = x - DIRS[facing][0];
        int bz = z - DIRS[facing][1];
        return Support.full(world, bx, y, bz, SIDES[facing]);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        if (!super.canPlaceBlockAt(world, x, y, z)) {
            return false;
        }
        for (int f = 0; f < 4; f++) {
            if (canStay(world, x, y, z, f)) {
                return true;
            }
        }
        return false;
    }

    /** Pointing away from the side clicked; clicked on a top or bottom, chosen by the look (onBlockPlacedBy). */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        if (side >= 2) {
            int f = side - 2;
            if (canStay(world, x, y, z, f)) {
                return f;
            }
        }
        return BY_LOOK;
    }

    /** 26.3: against the block the placer looks at most, of those it can be put on. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if ((world.getBlockMetadata(x, y, z) & BY_LOOK) == 0) {
            return;
        }
        // The horizontal ways of the look, nearest first: ahead, the sides, behind
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        // look: 0 south, 1 west, 2 north, 3 east -> the facing pointing back at the placer
        int[] back = { 0, 3, 1, 2 };
        int[] order = { back[look], back[(look + 1) & 3], back[(look + 3) & 3], back[(look + 2) & 3] };
        for (int f : order) {
            if (canStay(world, x, y, z, f)) {
                world.setBlockMetadataWithNotify(x, y, z, f, 2);
                return;
            }
        }
        world.setBlockMetadataWithNotify(x, y, z, 0, 2);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canStay(world, x, y, z, world.getBlockMetadata(x, y, z) & 3)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    // ------------------------------------------------------------------ bouncing

    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float distance) {
        // 26.3's fallDistanceReduction 0.5 and bounceRestitution 0.75 (a slime block's being 1)
        entity.fallDistance *= 0.5F;
        if (entity.isSneaking() || entity.motionY >= 0.0D) {
            return;
        }
        double speed = -entity.motionY * 0.75D * (entity instanceof EntityLivingBase ? 1.0D : 0.8D);
        ((Stuck) entity).futureold$bounce(speed);
        if (!world.isRemote && !(entity instanceof EntityItem) && !(entity instanceof EntityTNTPrimed)) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.shelf_mushroom.bounce",
                1.0F,
                1.0F);
        }
    }

    // ------------------------------------------------------------------ bone meal and drops

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        return (world.getBlockMetadata(x, y, z) & AGE) == 0;
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) | AGE, 2);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int quantityDropped(int meta, int fortune, Random random) {
        return (meta & AGE) != 0 ? 2 : 1;
    }

}
