package com.futureold.mixins.early.client;

import net.minecraft.client.resources.LanguageManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.Fonts26;

/** No language forces Unifont; only the Force Unicode option does. */
@Mixin(LanguageManager.class)
public abstract class MixinLanguageManagerFont {

    @Inject(method = "isCurrentLocaleUnicode", at = @At("HEAD"), cancellable = true)
    private void futureold$sheets(CallbackInfoReturnable<Boolean> cir) {
        if (Fonts26.modern()) {
            cir.setReturnValue(false);
        }
    }
}
