package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;

import com.futureold.compat.Height;
import com.futureold.content.Spec;
import com.futureold.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 26.3's PitcherCropBlock (meta: age 0 to 4 | 8 the upper half), drawn from its models: planted by its pod on farmland
 * (supports_crops) where the light is 8, one block until age 3, when it grows its upper half. A random tick of the
 * lower half grows it one age one time in (25 / CropBlock.getGrowthSpeed + 1), where its light is 8, the world goes on
 * above it and, from age 3, the place above is free; bone meal does too, on either half. A young bulb is 6 pixels
 * across, the rest 10; it stands 4, 15, 17, 28 and 32 pixels high, from a pixel down in the farmland, and is walked on
 * 3 (a bulb) or 5 pixels up. The lower half drops its pod, grown the pitcher plant; the upper none, but breaking it
 * breaks the lower (dropping it, as 26.3's updateShape destroys it), in creative without drops
 * (preventDropFromBottomPart). A bee does not grow it (it is no CropBlock).
 * <p>
 * 1.7.10's ways: its neighbors' changes, not updateShape of one side, check the halves; no ravager tramples it.
 */
public class BlockPitcherCrop extends BlockBush implements IGrowable, BakedModels.Holder {

    public static final int MAX_AGE = 4;
    private static final int UPPER = 8;
    /** DOUBLE_PLANT_AGE_INTERSECTION: from this age it is two blocks. */
    private static final int DOUBLE_PLANT_AGE_INTERSECTION = 3;
    private static final int[] PLANT_HEIGHTS = { 0, 9, 11, 22, 26 };

    private final String name;
    private final Variants variants;

    BlockPitcherCrop(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
        setTickRandomly(true);
        setCreativeTab(null);
    }

    static int age(int meta) {
        return Math.min(MAX_AGE, meta & 7);
    }

    static boolean isUpper(int meta) {
        return (meta & UPPER) != 0;
    }

    private static boolean isDouble(int age) {
        return age >= DOUBLE_PLANT_AGE_INTERSECTION;
    }

    // ------------------------------------------------------------------ look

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

    // ------------------------------------------------------------------ shape

    /** makeShapes: the lower half's part of its height (from a pixel down), the upper's above 16. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int age = age(meta);
        int height = (age == 0 ? 4 : 6) + PLANT_HEIGHTS[age];
        float w = (age == 0 ? 6 : 10) / 32.0F;
        if (isUpper(meta)) {
            setBlockBounds(0.5F - w, 0.0F, 0.5F - w, 0.5F + w, Math.max(0, height - 1 - 16) / 16.0F, 0.5F + w);
        } else {
            setBlockBounds(0.5F - w, -1.0F / 16.0F, 0.5F - w, 0.5F + w, Math.min(16, height - 1) / 16.0F, 0.5F + w);
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** getCollisionShape: the lower half's bulb (6 across, 3 up) or crop (10 across, 5 up); the upper half's none. */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (isUpper(meta)) {
            return null;
        }
        boolean bulb = age(meta) == 0;
        double w = (bulb ? 6 : 10) / 32.0D;
        return AxisAlignedBB.getBoundingBox(
            x + 0.5D - w,
            y - 1.0D / 16.0D,
            z + 0.5D - w,
            x + 0.5D + w,
            y + (bulb ? 3 : 5) / 16.0D,
            z + 0.5D + w);
    }

    // ------------------------------------------------------------------ where it stands

    /** canSurvive: the lower half where its light is 8, on supports_crops; the upper one on its lower half. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        if (isUpper(world.getBlockMetadata(x, y, z))) {
            return isLowerAt(world, x, y - 1, z);
        }
        return sufficientLight(world, x, y, z) && ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    /** Placed (getStateForPlacement: the lower half, age 0) where it may stand; nothing goes above it. */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) && sufficientLight(world, x, y, z)
            && ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    protected boolean canPlaceBlockOn(Block ground) {
        return ground == Blocks.farmland;
    }

    /** CropBlock.hasSufficientLight. */
    private static boolean sufficientLight(World world, int x, int y, int z) {
        return BlockBeetroots.rawBrightness(world, x, y, z) >= 8;
    }

    private boolean isLowerAt(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && !isUpper(world.getBlockMetadata(x, y, z));
    }

    private boolean isUpperAt(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && isUpper(world.getBlockMetadata(x, y, z));
    }

    /**
     * updateShape: grown double, a half without its other one goes, as does a lower one that can't stay; young, it
     * goes where it can't stay. Gone, it drops what it drops (Block.updateOrDestroy's destroyBlock).
     */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean gone;
        if (isUpper(meta)) {
            gone = !isLowerAt(world, x, y - 1, z);
        } else if (isDouble(age(meta))) {
            gone = !isUpperAt(world, x, y + 1, z) || !canBlockStay(world, x, y, z);
        } else {
            gone = !canBlockStay(world, x, y, z);
        }
        if (gone) {
            world.func_147480_a(x, y, z, true);
        }
    }

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    /** It sustains farmland as a crop. */
    @Override
    public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
        return EnumPlantType.Crop;
    }

    // ------------------------------------------------------------------ growing

    /** randomTick (isRandomlyTicking: the lower half, not grown): one age, one time in (25 / growth speed + 1). */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if (world.isRemote || isUpper(meta) || age(meta) >= MAX_AGE) {
            return;
        }
        float growthSpeed = BlockBeetroots.growthSpeed(this, world, x, y, z);
        if (random.nextInt((int) (25.0F / growthSpeed) + 1) == 0) {
            grow(world, x, y, z, 1);
        }
    }

    /** grow: the lower half aged, and the upper half put at its age once double (setBlockAndUpdate). */
    private void grow(World world, int x, int y, int z, int increase) {
        int updatedAge = Math.min(age(world.getBlockMetadata(x, y, z)) + increase, MAX_AGE);
        if (canGrow(world, x, y, z, updatedAge)) {
            world.setBlockMetadataWithNotify(x, y, z, updatedAge, 2);
            if (isDouble(updatedAge)) {
                world.setBlock(x, y + 1, z, this, updatedAge | UPPER, 3);
            }
        }
    }

    /** canGrow: not grown, its light, the world going on above, and (double) the place above air or itself. */
    private boolean canGrow(World world, int x, int y, int z, int newAge) {
        return age(world.getBlockMetadata(x, y, z)) < MAX_AGE && sufficientLight(world, x, y, z)
            && !Height.isOutside(world, y + 1)
            && (!isDouble(newAge) || world.isAirBlock(x, y + 1, z) || world.getBlock(x, y + 1, z) == this);
    }

    /** getLowerHalf: the lower half's y (this one or the one under it), or Integer.MIN_VALUE. */
    private int lowerHalf(World world, int x, int y, int z) {
        if (isLowerAt(world, x, y, z)) {
            return y;
        }
        return isLowerAt(world, x, y - 1, z) ? y - 1 : Integer.MIN_VALUE;
    }

    /** isValidBonemealTarget: its lower half can grow one age. */
    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int ly = lowerHalf(world, x, y, z);
        return ly != Integer.MIN_VALUE && canGrow(world, x, ly, z, age(world.getBlockMetadata(x, ly, z)) + 1);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int ly = lowerHalf(world, x, y, z);
        if (ly != Integer.MIN_VALUE) {
            grow(world, x, ly, z, 1);
        }
    }

    // ------------------------------------------------------------------ drops

    /** Its loot: of the lower half, the pod (age 0 to 3) or the pitcher plant (age 4); the upper half nothing. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (!isUpper(meta)) {
            out.add(age(meta) >= MAX_AGE ? plantStack() : ModItems.stack("pitcher_pod", 1));
        }
        return out;
    }

    static ItemStack plantStack() {
        return new ItemStack(ModBlocks.get("pitcher_plant"), 1, ModBlocks.metaOf("pitcher_plant"));
    }

    /** playerWillDestroy in creative (preventDropFromBottomPart): the upper half takes its lower one, no drops. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        if (!world.isRemote && player.capabilities.isCreativeMode && isUpper(meta) && isLowerAt(world, x, y - 1, z)) {
            int lowerMeta = world.getBlockMetadata(x, y - 1, z);
            world.setBlock(x, y - 1, z, Blocks.air, 0, 2);
            world.playAuxSFX(2001, x, y - 1, z, Block.getIdFromBlock(this) + (lowerMeta << 12));
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return null;
    }

    /** The pod is its item (getCloneItemStack). */
    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ModItems.stack("pitcher_pod", 1)
            .getItem();
    }
}
