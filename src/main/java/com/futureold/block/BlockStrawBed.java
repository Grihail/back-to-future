package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;
import com.futureold.compat.BreakData;
import com.futureold.content.Spec;

/** Straw bed: never sets spawn and goes away when its sleeper wakes; in the End it goes away when used. */
public class BlockStrawBed extends BlockModBed {

    /** LevelEvent 2014 (Block.spawnDestroyParticles): the breaking's pieces without its sound; data BreakData. */
    public static final int DESTROY_PARTICLES = 2014;

    /** How much lower than 1.7.10's bed one lies in it: AbstractBedBlock.getSleepHeight, its 4 to a bed's 9 of 16. */
    public static final double SLEEP_LOWER = (9.0D - 4.0D) / 16.0D;

    private static final float BASE = 4.0F / 16.0F;
    private static final float PILLOW = 5.0F / 16.0F;

    BlockStrawBed(Spec.BlockSpec spec) {
        super(spec);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, BASE, 1.0F);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, isBlockHeadOfBed(world.getBlockMetadata(x, y, z)) ? PILLOW : BASE, 1.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, BASE, 1.0F);
    }

    /** HEAD_SHAPES: the base and the pillow on the half the bed faces. */
    @Override
    @SuppressWarnings("rawtypes")
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        int meta = world.getBlockMetadata(x, y, z);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, BASE, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        if (isBlockHeadOfBed(meta)) {
            switch (getDirection(meta)) {
                case 0:
                    setBlockBounds(0.0F, 0.0F, 0.5F, 1.0F, PILLOW, 1.0F);
                    break;
                case 1:
                    setBlockBounds(0.0F, 0.0F, 0.0F, 0.5F, PILLOW, 1.0F);
                    break;
                case 2:
                    setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, PILLOW, 0.5F);
                    break;
                default:
                    setBlockBounds(0.5F, 0.0F, 0.0F, 1.0F, PILLOW, 1.0F);
                    break;
            }
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        }
        setBlockBoundsBasedOnState(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx,
        float hy, float hz) {
        if (world.isRemote) {
            return true;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (!isBlockHeadOfBed(meta)) {
            int[] d = field_149981_a[getDirection(meta)];
            x += d[0];
            z += d[1];
            if (world.getBlock(x, y, z) != this) {
                return true;
            }
        }
        if (world.provider instanceof WorldProviderEnd) {
            destroyBed(world, x, y, z);
            return true;
        }
        if (!world.provider.isSurfaceWorld() || !world.provider.canRespawnHere()
            || world.getBiomeGenForCoords(x, z) == BiomeGenBase.hell) {
            // BlockBed would blow up here: the rule's when_dark, never met where time stands still
            player.addChatComponentMessage(new ChatComponentTranslation("tile.bed.noSleep"));
            return true;
        }
        // Sleeping as in a bed; its waking takes the bed away and leaves the spawn point (MixinEntityPlayer)
        return super.onBlockActivated(world, x, y, z, player, side, hx, hy, hz);
    }

    /** StrawBedBlock.destroyBed: its sound, the head gone (the foot following, onNeighborBlockChange). */
    static void destroyBed(World world, int x, int y, int z) {
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.straw_bed.break_leave", 1.0F,
            1.0F);
        world.setBlockToAir(x, y, z);
    }

    /** destroyOnLeave: the sleeper woke in this head (MixinEntityPlayer.wakeUpPlayer, the server). */
    public static void left(World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) instanceof BlockStrawBed) {
            destroyBed(world, x, y, z);
        }
    }

    /** A half without the other goes as updateShape's destroyBlock: the pieces, the head's drop. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        int meta = world.getBlockMetadata(x, y, z);
        int[] d = field_149981_a[getDirection(meta)];
        boolean head = isBlockHeadOfBed(meta);
        int ox = head ? x - d[0] : x + d[0];
        int oz = head ? z - d[1] : z + d[1];
        if (world.getBlock(ox, y, oz) == this) {
            return;
        }
        world.setBlockToAir(x, y, z);
        if (!world.isRemote) {
            world.playAuxSFX(DESTROY_PARTICLES, x, y, z, BreakData.of(this, meta));
            if (head) {
                dropBlockAsItem(world, x, y, z, meta, 0);
            }
        }
    }

    /** AbstractBedBlock.playerWillDestroy: in creative mode, the foot takes the head with it, dropping nothing. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        if (world.isRemote || !player.capabilities.isCreativeMode || isBlockHeadOfBed(meta)) {
            return;
        }
        int[] d = field_149981_a[getDirection(meta)];
        int hx = x + d[0];
        int hz = z + d[1];
        if (world.getBlock(hx, y, hz) == this && isBlockHeadOfBed(world.getBlockMetadata(hx, y, hz))) {
            int headMeta = world.getBlockMetadata(hx, y, hz);
            world.setBlock(hx, y, hz, net.minecraft.init.Blocks.air, 0, 2);
            world.playAuxSFXAtEntity(player, 2001, hx, y, hz, BreakData.of(this, headMeta));
        }
    }

    /** Its loot table: itself, from the head. */
    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return isBlockHeadOfBed(meta) ? ITEMS.get(this.color) : null;
    }

    /** No bounceRestitution nor fallDistanceReduction, unlike the beds. */
    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float distance) {}
}
