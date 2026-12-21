package com.futureold.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.FillBucketEvent;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Powder snow bucket: places the snow; an empty bucket picks powder snow up. */
public class ItemPowderSnowBucket extends Item {

    public ItemPowderSnowBucket() {
        setMaxStackSize(1);
        setContainerItem(Items.bucket);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        Block snow = ModBlocks.get("powder_snow");
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        if (!player.canPlayerEdit(x, y, z, side, stack) || !world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            return false;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, snow, 0, 3);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":item.bucket.empty_powder_snow",
            1.0F,
            1.0F);
        if (!player.capabilities.isCreativeMode) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.bucket));
        }
        return true;
    }

    /** An empty bucket on powder snow. */
    @SubscribeEvent
    public void onFillBucket(FillBucketEvent event) {
        MovingObjectPosition hit = event.target;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || event.current.getItem() != Items.bucket) {
            return;
        }
        World world = event.world;
        if (world.getBlock(hit.blockX, hit.blockY, hit.blockZ) != ModBlocks.get("powder_snow")) {
            return;
        }
        if (!world.isRemote) {
            world.setBlock(hit.blockX, hit.blockY, hit.blockZ, Blocks.air, 0, 3);
        }
        world.playSoundAtEntity(event.entityPlayer, FutureOld.MOD_ID + ":item.bucket.fill_powder_snow", 1.0F, 1.0F);
        event.result = new ItemStack(this);
        event.setResult(Event.Result.ALLOW);
    }

}
