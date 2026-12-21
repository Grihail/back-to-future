package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Observer: a change in front of its face gives a 2-tick strong pulse from its back 2 ticks later. */
public class BlockObserver extends Block implements BakedModels.Holder {

    private static final int POWERED = 8;

    private final String name;

    BlockObserver(Spec.BlockSpec spec, Material material) {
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
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    private static int facing(int meta) {
        return meta & 7;
    }

    /** getNearestLookingDirection: the way the placer looks, its face that way. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing;
        if (placer.rotationPitch > 45.0F) {
            facing = 0;
        } else if (placer.rotationPitch < -45.0F) {
            facing = 1;
        } else {
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            facing = new int[] { 3, 4, 2, 5 }[look];
        }
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
    }

    // ------------------------------------------------------------------ watching

    /** A block changed: observers facing it start their pulse unless already powered or scheduled. */
    public static void changed(World world, int x, int y, int z) {
        for (int f = 0; f < 6; f++) {
            int ox = x - Facing.offsetsXForSide[f];
            int oy = y - Facing.offsetsYForSide[f];
            int oz = z - Facing.offsetsZForSide[f];
            if (!world.getChunkProvider()
                .chunkExists(ox >> 4, oz >> 4)) {
                continue; // not loading a chunk for a neighbour's change
            }
            Block b = world.getBlock(ox, oy, oz);
            if (b instanceof BlockObserver) {
                int meta = world.getBlockMetadata(ox, oy, oz);
                if (facing(meta) == f && (meta & POWERED) == 0) {
                    world.scheduleBlockUpdate(ox, oy, oz, b, 2);
                }
            }
        }
    }

    /** Set down by a piston: starts the pulse like 26.3 does, unless it moved powered. */
    public static void landed(World world, int x, int y, int z, int movedMeta) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockObserver && (movedMeta & POWERED) == 0) {
            world.scheduleBlockUpdate(x, y, z, b, 2);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & POWERED) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~POWERED, 2);
        } else {
            world.setBlockMetadataWithNotify(x, y, z, meta | POWERED, 2);
            world.scheduleBlockUpdate(x, y, z, this, 2);
        }
        updateBehind(world, x, y, z, facing(meta));
    }

    /** updateNeighborsInFront: the block behind and those around it, but for this one. */
    private void updateBehind(World world, int x, int y, int z, int facing) {
        int bx = x - Facing.offsetsXForSide[facing];
        int by = y - Facing.offsetsYForSide[facing];
        int bz = z - Facing.offsetsZForSide[facing];
        world.notifyBlockOfNeighborChange(bx, by, bz, this);
        world.notifyBlocksOfNeighborChange(bx, by, bz, this, facing);
    }

    /** Moved by a piston, it gives no power (26.3's onPlace). */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.isRemote && (meta & POWERED) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta & ~POWERED, 2);
            updateBehind(world, x, y, z, facing(meta));
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        super.breakBlock(world, x, y, z, block, meta);
        if ((meta & POWERED) != 0) {
            updateBehind(world, x, y, z, facing(meta));
        }
    }

    // ------------------------------------------------------------------ redstone

    @Override
    public boolean canProvidePower() {
        return true;
    }

    /** Out of its back only: to the block there, asking toward its face. */
    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & POWERED) != 0 && facing(meta) == side ? 15 : 0;
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return isProvidingWeakPower(world, x, y, z, side);
    }

    /** Redstone dust connects only to its back. */
    @Override
    public boolean canConnectRedstone(IBlockAccess world, int x, int y, int z, int side) {
        return side >= 0 && side < 4 && new int[] { 3, 4, 2, 5 }[side] == facing(world.getBlockMetadata(x, y, z));
    }

    @Override
    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return false;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }
}
