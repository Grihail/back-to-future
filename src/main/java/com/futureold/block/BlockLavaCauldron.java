package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockCauldron;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Lava cauldron: burns what is inside, buckets fill or empty it. */
public class BlockLavaCauldron extends BlockCauldron {

    /** Render type of the client's renderer (set by the client). */
    public static int renderType = -1;

    public BlockLavaCauldron() {
        setBlockTextureName("cauldron");
    }

    @Override
    public int getRenderType() {
        return renderType;
    }

    /** The lava's level, 1 to 3 (meta 1, 2; 0 is full, as cauldrons of lava were before they had levels). */
    public static int level(int meta) {
        return meta == 1 || meta == 2 ? meta : 3;
    }

    /** The meta of a level. */
    public static int metaOf(int level) {
        return level >= 3 ? 0 : level;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null) {
            return false;
        }
        // CauldronInteractions.LAVA: a bucket takes the lava (of a full cauldron only), then the default interactions
        if (held.getItem() == Items.bucket) {
            if (level(world.getBlockMetadata(x, y, z)) < 3) {
                return false;
            }
            Cauldrons
                .fillBucket(world, x, y, z, player, held, new ItemStack(Items.lava_bucket), "item.bucket.fill_lava");
            return true;
        }
        return Cauldrons.fillWithBucket(world, x, y, z, player, held);
    }

    /** In the lava (15 pixels deep): set on fire and hurt, as 26.3's lavaHurt. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity e) {
        double top = y + (6.0D + 3.0D * level(world.getBlockMetadata(x, y, z))) / 16;
        if (!world.isRemote && e.boundingBox.minY < top && !e.isImmuneToFire()) {
            e.setFire(15);
            e.attackEntityFrom(DamageSource.lava, 4.0F);
        }
    }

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
