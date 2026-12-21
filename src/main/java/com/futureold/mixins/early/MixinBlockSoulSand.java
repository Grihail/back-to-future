package com.futureold.mixins.early;

import net.minecraft.block.BlockSoulSand;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.item.SoulSpeed;

/** Soul Speed cancels soul sand's slowdown. */
@Mixin(BlockSoulSand.class)
public abstract class MixinBlockSoulSand {

    @Inject(method = "onEntityCollidedWithBlock", at = @At("HEAD"), cancellable = true)
    private void futureold$soulSpeed(World world, int x, int y, int z, Entity entity, CallbackInfo ci) {
        if (SoulSpeed.efficient(entity)) {
            ci.cancel();
        }
    }
}
