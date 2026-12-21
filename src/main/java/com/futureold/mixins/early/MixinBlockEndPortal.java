package com.futureold.mixins.early;

import net.minecraft.block.BlockEndPortal;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.EntityBoatSeat;

/** Lets vehicles with passengers through End portals. */
@Mixin(BlockEndPortal.class)
public abstract class MixinBlockEndPortal {

    @Inject(method = "onEntityCollidedWithBlock", at = @At("HEAD"), cancellable = true)
    private void futureold$vehicle(World world, int x, int y, int z, Entity entity, CallbackInfo ci) {
        if (!world.isRemote && entity.ridingEntity == null
            && entity.riddenByEntity != null
            && !(entity instanceof EntityBoatSeat)) {
            entity.travelToDimension(1);
            ci.cancel();
        }
    }
}
