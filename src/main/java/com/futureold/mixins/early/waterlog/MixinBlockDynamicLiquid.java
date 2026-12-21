package com.futureold.mixins.early.waterlog;

import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import com.futureold.waterlog.LiquidHooks;

/** Flowing liquids skip waterlogged blocks; water counts open waterlogged neighbors as sources. */
@Mixin(BlockDynamicLiquid.class)
public abstract class MixinBlockDynamicLiquid extends BlockLiquid {

    @Shadow
    int field_149815_a;

    protected MixinBlockDynamicLiquid(Material material) {
        super(material);
    }

    /** {@code func_149807_p}: whether the cell blocks the flow. One that holds water, or could, does, for every liquid. */
    @Inject(method = "func_149807_p", at = @At("HEAD"), cancellable = true, require = 1)
    private void futureold$wlBlocksFlow(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (LiquidHooks.blocksFlow(world, x, y, z)) {
            cir.setReturnValue(true);
        }
    }

    /** The four sideways neighbours ({@code func_149810_a}: the smallest level around, counting the sources). */
    @WrapOperation(
        method = "updateTick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/BlockDynamicLiquid;func_149810_a(Lnet/minecraft/world/World;IIII)I"),
        require = 4)
    private int futureold$wlSideLevel(BlockDynamicLiquid self, World world, int nx, int ny, int nz, int current,
        Operation<Integer> original, @Local(argsOnly = true, ordinal = 0) int x,
        @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
        if (LiquidHooks.isSourceFor(world, nx, ny, nz, x, y, z, this.blockMaterial)) {
            this.field_149815_a++;
            return 0;
        }
        return original.call(self, world, nx, ny, nz, current);
    }

    /** A waterlogged block below counts as a source for making a new source. */
    @WrapOperation(
        method = "updateTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/material/Material;isSolid()Z"),
        require = 1)
    private boolean futureold$wlSourceBelow(Material below, Operation<Boolean> original,
        @Local(argsOnly = true) World world, @Local(argsOnly = true, ordinal = 0) int x,
        @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
        return original.call(below)
            || this.blockMaterial == Material.water && LiquidHooks.holdsWater(world, x, y - 1, z);
    }

    /** The cell above ({@code func_149804_e} at y + 1): a waterlogged block open at the bottom feeds falling water. */
    @WrapOperation(
        method = "updateTick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/BlockDynamicLiquid;func_149804_e(Lnet/minecraft/world/World;III)I"),
        require = 3)
    private int futureold$wlLevelAbove(BlockDynamicLiquid self, World world, int nx, int ny, int nz, Operation<Integer> original,
        @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int y,
        @Local(argsOnly = true, ordinal = 2) int z) {
        if (ny != y && LiquidHooks.isSourceFor(world, nx, ny, nz, x, y, z, this.blockMaterial)) {
            return 0;
        }
        return original.call(self, world, nx, ny, nz);
    }
}
