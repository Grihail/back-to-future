package com.futureold.mixins.early.waterlog;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import com.futureold.waterlog.Faces;
import com.futureold.waterlog.LiquidHooks;
import com.futureold.waterlog.WaterlogState;

/** Forge classic fluids treat open waterlogged neighbours as sources and do not flow into waterloggable blocks. */
@Mixin(BlockFluidClassic.class)
public abstract class MixinBlockFluidClassic {

    @Inject(method = "canFlowInto", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void futureold$wlCanFlowInto(IBlockAccess access, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (access instanceof World && LiquidHooks.blocksFlow((World) access, x, y, z)) {
            cir.setReturnValue(false);
        }
    }

    /** The four sideways neighbours: the largest quanta around. */
    @WrapOperation(
        method = "updateTick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/fluids/BlockFluidClassic;getLargerQuanta(Lnet/minecraft/world/IBlockAccess;IIII)I",
            remap = false),
        require = 4)
    private int futureold$wlLargerQuanta(BlockFluidClassic self, IBlockAccess access, int nx, int ny, int nz, int compare,
        Operation<Integer> original, @Local(argsOnly = true) World world, @Local(argsOnly = true, ordinal = 0) int x,
        @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
        if (LiquidHooks.isSourceFor(world, nx, ny, nz, x, y, z, (Block) (Object) this)) {
            return Math.max(compare, ((BlockFluidBaseAccessor) (Object) this).futureold$wlQuantaPerBlock());
        }
        return original.call(self, access, nx, ny, nz, compare);
    }

    /** A waterlogged block open toward the flow feeds the fluid like a source. */
    @WrapOperation(
        method = "updateTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBlock(III)Lnet/minecraft/block/Block;"),
        require = 1)
    private Block futureold$wlBlockAbove(World world, int nx, int ny, int nz, Operation<Block> original,
        @Local(argsOnly = true, ordinal = 1) int y) {
        Block block = original.call(world, nx, ny, nz);
        Block self = (Block) (Object) this;
        if (block == self) {
            return block;
        }
        int dir = ((BlockFluidBaseAccessor) (Object) this).futureold$wlDensityDir();
        if (ny != y - dir) {
            return block;
        }
        Fluid fluid = WaterlogState.fluid(world, nx, ny, nz);
        return fluid != null && fluid.getBlock() == self
            && Faces.isOpen(world, nx, ny, nz, dir < 0 ? Faces.DOWN : Faces.UP) ? self : block;
    }
}
