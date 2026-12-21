package com.futureold.mixins.early.waterlog;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBucket;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.waterlog.FluidKeys;
import com.futureold.waterlog.WaterlogEvents;

/** A bucket emptied into a cell fills a block there that can hold the fluid. */
@Mixin(ItemBucket.class)
public abstract class MixinItemBucket {

    @Shadow
    private Block isFull;

    @Inject(method = "tryPlaceContainedLiquid", at = @At("HEAD"), cancellable = true)
    private void futureold$wlEmpty(World world, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        Boolean done = WaterlogEvents.emptyInto(world, x, y, z, FluidKeys.fluidOf(this.isFull));
        if (done != null) {
            cir.setReturnValue(done);
        }
    }
}
