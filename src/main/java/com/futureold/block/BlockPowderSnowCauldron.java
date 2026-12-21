package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockCauldron;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Powder snow cauldron: levels 1-3, filled by snowfall or a bucket; burning entities melt it and are put out. */
public class BlockPowderSnowCauldron extends BlockCauldron {

    public BlockPowderSnowCauldron() {
        setBlockTextureName("cauldron");
    }

    @Override
    public int getRenderType() {
        return BlockLavaCauldron.renderType;
    }

    /** The snow's level, 1 to 3 (the meta). */
    public static int level(int meta) {
        return Math.max(1, Math.min(3, meta));
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null) {
            return false;
        }
        // CauldronInteractions.POWDER_SNOW: a bucket takes a full cauldron's snow, then the default interactions
        if (held.getItem() == Items.bucket) {
            if (level(world.getBlockMetadata(x, y, z)) < 3) {
                return false;
            }
            Cauldrons.fillBucket(
                world,
                x,
                y,
                z,
                player,
                held,
                new ItemStack(Cauldrons.powderSnowBucket()),
                "item.bucket.fill_powder_snow");
            return true;
        }
        return Cauldrons.fillWithBucket(world, x, y, z, player, held);
    }

    /** A burning entity in the snow melts a level into water and is put out. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity e) {
        int level = level(world.getBlockMetadata(x, y, z));
        if (world.isRemote || !Cauldrons.inContent(e, x, y, z, level)) {
            return;
        }
        if (e.isBurning() && Cauldrons.mayInteract(world, e, x, y, z)) {
            // As a cauldron of water of the same level, lowered (an empty cauldron at 0)
            world.setBlock(x, y, z, Blocks.cauldron, level - 1, 3);
        }
        e.extinguish();
    }

    /** Snowfall is the world's tick's ({@link Cauldrons#precipitation}), not 1.7.10's rain. */
    @Override
    public void fillWithRain(World world, int x, int y, int z) {}

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return level(world.getBlockMetadata(x, y, z));
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Items.cauldron;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Items.cauldron;
    }
}
