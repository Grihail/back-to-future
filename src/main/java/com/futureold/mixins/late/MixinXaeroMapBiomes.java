package com.futureold.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Xaero's World Map asks the biome itself for its grass, foliage and water colors, as it does for ids from 40, not
 * its copies of 1.7.10's formulas for the vanilla ones: those leave water untinted, for 1.7.10's blue water texture,
 * and the mod's is 26.3's grey one, which the biome's water color (block/WaterLook, by Forge's GetWaterColor) tints.
 */
@Pseudo
@Mixin(targets = "xaero.map.biome.MapBiomes", remap = false)
public abstract class MixinXaeroMapBiomes {

    @Inject(method = "isVanilla", at = @At("HEAD"), cancellable = true, require = 0)
    private void futureold$askBiome(int biomeId, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
