package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.grihail.modernposes.api.ModernHands;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Respawn anchor: glowstone charges it, charged it sets the spawn in the Nether and explodes elsewhere. */
public class BlockRespawnAnchor extends Block implements BakedModels.Holder {

    public static final int MAX_CHARGES = 4;

    private final String name;

    BlockRespawnAnchor(Spec.BlockSpec spec, Material material) {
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

    static int charge(int meta) {
        return Math.min(meta, MAX_CHARGES);
    }

    /** RespawnAnchorBlock.isRespawnFuel. */
    static boolean isRespawnFuel(ItemStack stack) {
        return stack != null && stack.getItem() == Item.getItemFromBlock(Blocks.glowstone);
    }

    /** RespawnAnchorBlock.useItemOn, and useWithoutItem when it falls through to it. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int charge = charge(world.getBlockMetadata(x, y, z));
        ItemStack held = player.getHeldItem();
        if (isRespawnFuel(held) && charge < MAX_CHARGES) {
            if (!world.isRemote) {
                RespawnAnchors.charge(world, x, y, z, player);
                // ItemStack.consume: none in creative
                if (!player.capabilities.isCreativeMode) {
                    held.stackSize--;
                    if (held.stackSize <= 0) {
                        player.inventory.mainInventory[player.inventory.currentItem] = null;
                    }
                }
            }
            return true;
        }
        // The main hand passes when the off hand would charge it (PASS: the item in the main hand is used instead)
        if (isRespawnFuel(ModernHands.getOffhand(player)) && charge < MAX_CHARGES) {
            return false;
        }
        // useWithoutItem
        if (charge == 0) {
            return false;
        }
        if (!world.isRemote) {
            if (!RespawnAnchors.canSetSpawn(world)) {
                RespawnAnchors.explode(world, x, y, z);
            } else if (player instanceof EntityPlayerMP) {
                RespawnAnchors.setSpawn((EntityPlayerMP) player, x, y, z);
            }
        }
        return true;
    }

    /** lightLevel: getScaledChargeLevel(state, 15). */
    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return world.getBlock(x, y, z) == this ? scaledCharge(world.getBlockMetadata(x, y, z), 15)
            : super.getLightValue(world, x, y, z);
    }

    /** RespawnAnchorBlock.getScaledChargeLevel. */
    static int scaledCharge(int meta, int maximum) {
        return (int) Math.floor(charge(meta) / 4.0F * maximum);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return scaledCharge(world.getBlockMetadata(x, y, z), 15);
    }

    /** animateTick: when charged, its ambient now and then and a reverse portal particle rising from its top. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (charge(world.getBlockMetadata(x, y, z)) == 0) {
            return;
        }
        if (random.nextInt(100) == 0) {
            world.playSound(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.respawn_anchor.ambient",
                1.0F,
                1.0F,
                false);
        }
        double px = x + 0.5D + (0.5D - random.nextDouble());
        double py = y + 1.0D;
        double pz = z + 0.5D + (0.5D - random.nextDouble());
        double ya = random.nextFloat() * 0.04D;
        FutureOld.proxy.reversePortal(world, px, py, pz, 0.0D, ya, 0.0D);
    }

    /** PushReaction.IMMOVEABLE. */
    @Override
    public int getMobilityFlag() {
        return 2;
    }

    /** The dragon_immune tag: the dragon flies through it. */
    @Override
    public boolean canEntityDestroy(IBlockAccess world, int x, int y, int z, Entity entity) {
        return !(entity instanceof EntityDragon) && super.canEntityDestroy(world, x, y, z, entity);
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
