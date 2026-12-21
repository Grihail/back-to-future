package com.futureold.mixins.early.client;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client placement check: a full snow layer isn't replaced, so the block goes on its side. */
@Mixin(ItemBlock.class)
public abstract class MixinItemBlockSnow {

    @Inject(method = "func_150936_a", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$fullSnow(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack,
        CallbackInfoReturnable<Boolean> cir) {
        if (world.getBlock(x, y, z) != Blocks.snow_layer || world.getBlock(x, y, z).isReplaceable(world, x, y, z)) {
            return;
        }
        int tx = x + Facing.offsetsXForSide[side];
        int ty = y + Facing.offsetsYForSide[side];
        int tz = z + Facing.offsetsZForSide[side];
        cir.setReturnValue(
            world.canPlaceEntityOnSide(((ItemBlock) (Object) this).field_150939_a, tx, ty, tz, false, side,
                (Entity) null, stack));
    }
}
