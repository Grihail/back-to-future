package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockMushroom;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.ModBlocks;
import com.futureold.block.Support;
import com.futureold.compat.Height;

/** Mushrooms stand on any block with a center support in any light; spreading keeps the light rule. */
@Mixin(BlockMushroom.class)
public abstract class MixinBlockMushroom {

    @Inject(method = "canBlockStay", at = @At("HEAD"), cancellable = true)
    private void futureold$canSurvive(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(!Height.isOutside(world, y) && Support.center(world, x, y - 1, z, ForgeDirection.UP));
    }

    @Redirect(
        method = "updateTick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/BlockMushroom;canBlockStay(Lnet/minecraft/world/World;III)Z"))
    private boolean futureold$canSpreadTo(BlockMushroom self, World world, int x, int y, int z) {
        if (Height.isOutside(world, y)) {
            return false;
        }
        Block below = world.getBlock(x, y - 1, z);
        String id = ModBlocks.idAt(world, x, y - 1, z);
        if (below == Blocks.mycelium || below == Blocks.dirt && world.getBlockMetadata(x, y - 1, z) == 2
            || "crimson_nylium".equals(id) || "warped_nylium".equals(id)) {
            return true;
        }
        return world.getFullBlockLightValue(x, y, z) < 13 && Support.center(world, x, y - 1, z, ForgeDirection.UP);
    }
}
