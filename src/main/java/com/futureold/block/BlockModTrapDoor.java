package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Trapdoors as in 26.3: placed on any face without support, drawn from the 26.3 model. */
public class BlockModTrapDoor extends BlockTrapDoor implements BakedModels.Holder {

    /** The way the player looks (south, west, north, east) -> the facing, which is the opposite. */
    private static final int[] FACING_OF_LOOK = { 0, 3, 1, 2 };

    private final String name;
    private final boolean hand;
    /** Set on a floor or ceiling: the facing comes from the player, in onBlockPlacedBy. */
    private boolean facePlayer;

    BlockModTrapDoor(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.hand = spec.variants.get(0).hand;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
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
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        return canPlaceBlockAt(world, x, y, z);
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        this.facePlayer = side < 2;
        if (side < 2) {
            // Under a ceiling: the upper half
            return side == 0 ? 8 : 0;
        }
        return (side - 2) | (hy > 0.5F ? 8 : 0);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (this.facePlayer) {
            this.facePlayer = false;
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) & ~3 | FACING_OF_LOOK[look], 2);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote) {
            boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
            if (powered || neighbor.canProvidePower()) {
                func_150120_a(world, x, y, z, powered);
            }
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!this.hand || this.blockMaterial != Material.iron) {
            return super.onBlockActivated(world, x, y, z, player, side, hx, hy, hz);
        }
        int meta = world.getBlockMetadata(x, y, z) ^ 4;
        world.setBlockMetadataWithNotify(x, y, z, meta, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_trapdoor." + ((meta & 4) != 0 ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, y, z, player);
        return true;
    }

    /** A copper trapdoor toggled by redstone plays its own sound, not the wooden one. */
    @Override
    public void func_150120_a(World world, int x, int y, int z, boolean open) {
        if (!this.hand || this.blockMaterial != Material.iron) {
            super.func_150120_a(world, x, y, z, open);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (((meta & 4) != 0) == open) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta ^ 4, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_trapdoor." + (open ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, y, z, null);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
