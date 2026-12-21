package com.futureold.block;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Barrier: invisible, unbreakable full block that holds torches, conducts power and blocks wind bursts. */
public class BlockBarrier extends BlockCube {

    BlockBarrier(Spec.BlockSpec spec, Material material) {
        super(spec, material);
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** isSuffocating, isRedstoneConductor: a full collision block. */
    @Override
    public boolean isNormalCube() {
        return true;
    }

    /** Block.isFaceSturdy: its full collision shape. */
    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    @Override
    public int getMobilityFlag() {
        return 2;
    }

    @Override
    public boolean canCreatureSpawn(EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public boolean canEntityDestroy(IBlockAccess world, int x, int y, int z, Entity entity) {
        return !(entity instanceof EntityDragon || entity instanceof EntityWither);
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return new ArrayList<>();
    }

    @Override
    public boolean canSilkHarvest(World world, net.minecraft.entity.player.EntityPlayer player, int x, int y, int z,
        int meta) {
        return false;
    }

    /** noTerrainParticles. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean addHitEffects(World world, net.minecraft.util.MovingObjectPosition target,
        EffectRenderer effectRenderer) {
        return true;
    }

    /** noTerrainParticles. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean addDestroyEffects(World world, int x, int y, int z, int meta, EffectRenderer effectRenderer) {
        return true;
    }

    /** Whether a particle is the terrain particle of a block without them (noTerrainParticles): blockcrack_<id>_<meta>. */
    public static boolean noTerrainParticles(String particle) {
        if (!particle.startsWith("blockcrack_")) {
            return false;
        }
        String[] parts = particle.split("_");
        try {
            return Block.getBlockById(Integer.parseInt(parts[1])) instanceof BlockBarrier;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The barrier's item: epic (Items.BARRIER). */
    public static class ItemBarrier extends ItemBlock {

        public ItemBarrier(Block block) {
            super(block);
        }

        @Override
        public EnumRarity getRarity(ItemStack stack) {
            return EnumRarity.epic;
        }
    }

    /** ScreenEffectRenderer.getViewBlockingState: an invisible block does not cover the view of who is in it. */
    @SideOnly(Side.CLIENT)
    public static final class Overlay {

        @SubscribeEvent
        public void onOverlay(RenderBlockOverlayEvent event) {
            if (event.overlayType == RenderBlockOverlayEvent.OverlayType.BLOCK
                && event.blockForOverlay instanceof BlockBarrier) {
                event.setCanceled(true);
            }
        }
    }
}
