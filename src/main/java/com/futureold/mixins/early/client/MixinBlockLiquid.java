package com.futureold.mixins.early.client;

import net.minecraft.block.BlockLiquid;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.block.BlockBarrier;

/** Water does not drip through impermeable blocks like the barrier. */
@Mixin(BlockLiquid.class)
public abstract class MixinBlockLiquid {

    @Redirect(
        method = "randomDisplayTick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;doesBlockHaveSolidTopSurface(Lnet/minecraft/world/IBlockAccess;III)Z"))
    private boolean futureold$impermeable(IBlockAccess world, int x, int y, int z) {
        return World.doesBlockHaveSolidTopSurface(world, x, y, z) && !(world.getBlock(x, y, z) instanceof BlockBarrier);
    }
}
