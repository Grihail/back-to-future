package com.futureold.mixins.early;

import net.minecraft.block.BlockPortal;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.EntityBoatSeat;

/** Nether portal lets vehicles in with their passengers. */
@Mixin(BlockPortal.class)
public abstract class MixinBlockPortal {

    @Inject(method = "onEntityCollidedWithBlock", at = @At("HEAD"), cancellable = true)
    private void futureold$vehicle(World world, int x, int y, int z, Entity entity, CallbackInfo ci) {
        if (entity.ridingEntity == null && entity.riddenByEntity != null && !(entity instanceof EntityBoatSeat)) {
            entity.setInPortal();
            ci.cancel();
        }
    }
}
