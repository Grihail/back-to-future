package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;

/** Sign and hanging sign item of one wood: placed on top, side or under a block, opens the editor. */
public class ItemModSign extends Item {

    private final String block;

    ItemModSign(String block, String sprite) {
        this.block = block;
        setTextureName(FutureOld.MOD_ID + ":" + sprite);
        setMaxStackSize(16);
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        return getUnlocalizedName();
    }

    @Override
    public String getUnlocalizedName() {
        return ModBlocks.get(this.block)
            .getUnlocalizedName();
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        return place(this.block, stack, player, world, x, y, z, side);
    }

    /** The facing index (south, west, north, east) of a horizontal side. */
    private static int facing(int side) {
        switch (side) {
            case 2:
                return 2;
            case 3:
                return 0;
            case 4:
                return 1;
            default:
                return 3;
        }
    }

    /** Places the sign of a 26.3 name (oak_sign, oak_hanging_sign...) as its item does. */
    public static boolean place(String name, ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        int side) {
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        } else {
            // On snow or grass: as if on the block under it
            side = 1;
        }
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) || !player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        String wood = name.substring(0, name.lastIndexOf(name.endsWith("_hanging_sign") ? "_hanging_sign" : "_sign"));
        Block block;
        int meta;
        if (name.endsWith("_hanging_sign")) {
            if (side == 0) {
                // Under a block: a full face holds it straight, facing the placer; else (or sneaking) by a chain
                boolean full = Support.full(world, x, y + 1, z, ForgeDirection.DOWN);
                if (full && !player.isSneaking()) {
                    block = ModBlocks.get(wood + "_hanging_sign_loose");
                    int look = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
                    meta = ModBlocks.metaOf(wood + "_hanging_sign_loose") | (look + 2) & 3;
                } else {
                    block = ModBlocks.get(wood + "_hanging_sign");
                    meta = MathHelper.floor_double((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
                }
            } else if (side >= 2) {
                // The bracket against the block clicked: the front across, to the placer's side
                block = ModBlocks.get(wood + "_wall_hanging_sign");
                int[] n = BlockModSign.DIRS[facing(side)];
                int f = n[0] == 0 ? 1 : 0;
                int[] d = BlockModSign.DIRS[f];
                if (d[0] * (player.posX - x - 0.5D) + d[1] * (player.posZ - z - 0.5D) < 0.0D) {
                    f += 2;
                }
                meta = ModBlocks.metaOf(wood + "_wall_hanging_sign") | f;
            } else {
                return false;
            }
        } else if (side == 1) {
            block = ModBlocks.get(wood + "_sign");
            meta = MathHelper.floor_double((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
        } else if (side >= 2) {
            block = ModBlocks.get(wood + "_wall_sign");
            meta = ModBlocks.metaOf(wood + "_wall_sign") | facing(side);
        } else {
            return false;
        }
        if (!((BlockModSign) block).canStay(world, x, y, z, meta)) {
            return false;
        }
        if (!world.setBlock(x, y, z, block, meta, 3)) {
            return false;
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            block.stepSound.func_150496_b(),
            (block.stepSound.getVolume() + 1.0F) / 2.0F,
            block.stepSound.getPitch() * 0.8F);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof TileModSign) {
            BlockModSign.edit(player, (TileModSign) te, true);
        }
        return true;
    }

}
