package com.futureold.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Xaero's World Map asks the biome for its colors, so the mod's grey water gets its biome tint. */
@Pseudo
@Mixin(targets = "xaero.map.biome.MapBiomes", remap = false)
public abstract class MixinXaeroMapBiomes {

    @Inject(method = "isVanilla", at = @At("HEAD"), cancellable = true, require = 0)
    private void futureold$askBiome(int biomeId, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
