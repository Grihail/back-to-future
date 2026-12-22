package com.futureold.mixins.early;

import java.util.Random;

import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Sheeps;

/** A spawning sheep's wool color by its biome, and the wool dyed by any dye. */
@Mixin(EntitySheep.class)
public abstract class MixinEntitySheep {

    @Redirect(
        method = "onSpawnWithEgg",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/EntitySheep;getRandomFleeceColor(Ljava/util/Random;)I"))
    private int futureold$spawnColor(Random random) {
        return Sheeps.spawnColor((EntitySheep) (Object) this);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$dye(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (Sheeps.dye((EntitySheep) (Object) this, player)) {
            cir.setReturnValue(true);
        }
    }
}
