package com.futureold.mixins.early.client;

import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.EnumDifficulty;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.WorldDifficulty;

/**
 * The singleplayer world opens with its own difficulty (WorldDifficulty), not the game setting; a world saved before
 * the mod takes the game setting once, and keeps it from then on.
 */
@Mixin(IntegratedServer.class)
public abstract class MixinIntegratedServerDifficulty {

    @Inject(method = "func_147135_j", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$worldDifficulty(CallbackInfoReturnable<EnumDifficulty> cir) {
        EnumDifficulty own = WorldDifficulty.of(WorldDifficulty.overworld());
        if (own != null) {
            cir.setReturnValue(own);
        }
    }
}
