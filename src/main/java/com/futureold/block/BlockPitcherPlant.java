package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.Height;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The pitcher plant, 26.3's DoublePlantBlock (meta: 8 the upper half), drawn from its models moved off the middle of
 * its place (OffsetType.XZ, as its shape): a tall flower put where vegetation stands (supports_vegetation) with room
 * above it in the world, its upper half put with it (setPlacedBy). A half without its other one goes, as does a lower
 * one that can't stay (updateShape: dropping what it drops); the lower half drops the plant, the upper none, so either
 * broken gives one; broken in creative, the upper half takes its lower one without drops
 * (preventDropFromBottomPart). Its item is flat. Bone meal does nothing (26.3's is no BonemealableBlock).
 */
public class BlockPitcherPlant extends BlockBush implements BakedModels.Holder, BakedModels.Offset {

    private static final int UPPER = 8;

    private final String name;
    private final Variants variants;

    BlockPitcherPlant(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.variants = new Variants(spec);
    }

    static boolean isUpper(int meta) {
        return (meta & UPPER) != 0;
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

    /** The item is flat, as 26.3's (item/pitcher_plant). */
    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return FutureOld.MOD_ID + ":" + this.variants.get(0).item;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public double offsetX(int x, int y, int z) {
        return BlockBamboo.offset(x, z, false);
    }

    @Override
    public double offsetZ(int x, int y, int z) {
        return BlockBamboo.offset(x, z, true);
    }

    /** The whole block (VegetationBlock's shape), moved by its offset. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float dx = (float) offsetX(x, y, z);
        float dz = (float) offsetZ(x, y, z);
        setBlockBounds(dx, 0.0F, dz, 1.0F + dx, 1.0F, 1.0F + dz);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ where it stands

    private boolean isLowerAt(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && !isUpper(world.getBlockMetadata(x, y, z));
    }

    private boolean isUpperAt(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this && isUpper(world.getBlockMetadata(x, y, z));
    }

    /** canSurvive: the lower half on supports_vegetation, the upper one on its lower half. */
    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        if (isUpper(world.getBlockMetadata(x, y, z))) {
            return isLowerAt(world, x, y - 1, z);
        }
        return ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    /** getStateForPlacement: below the world's top, the place above replaceable; and the ground. */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) && !Height.isOutside(world, y + 1)
            && world.getBlock(x, y + 1, z)
                .isReplaceable(world, x, y + 1, z)
            && ModBlocks.isAny(this.variants.get(0).support, world, x, y - 1, z);
    }

    @Override
    protected boolean canPlaceBlockOn(Block ground) {
        return true;
    }

    /** setPlacedBy: the upper half above (setBlockAndUpdate). */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        world.setBlock(x, y + 1, z, this, UPPER, 3);
    }

    /** updateShape: a half without its other one, or a lower one that can't stay, goes (with its drops). */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean gone = isUpper(meta) ? !isLowerAt(world, x, y - 1, z)
            : !isUpperAt(world, x, y + 1, z) || !canBlockStay(world, x, y, z);
        if (gone) {
            world.func_147480_a(x, y, z, true);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {}

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    // ------------------------------------------------------------------ drops

    /** Its loot: the plant, of the lower half. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        if (!isUpper(meta)) {
            out.add(new ItemStack(this, 1, 0));
        }
        return out;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    /** playerWillDestroy in creative (preventDropFromBottomPart): the upper half takes its lower one, no drops. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        if (!world.isRemote && player.capabilities.isCreativeMode && isUpper(meta) && isLowerAt(world, x, y - 1, z)) {
            world.setBlock(x, y - 1, z, Blocks.air, 0, 2);
            world.playAuxSFX(2001, x, y - 1, z, Block.getIdFromBlock(this));
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(this);
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }
}
