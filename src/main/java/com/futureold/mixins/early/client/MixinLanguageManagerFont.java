package com.futureold.mixins.early.client;

import net.minecraft.client.resources.LanguageManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.Fonts26;

/**
 * No language turns the text of the game to Unifont, as in 26.4: its letters are in the sheets (client/Fonts26), and
 * the GUI scale stays as set (1.7.10 made it even for Unifont). The option "Force Unicode Font" still does.
 */
@Mixin(LanguageManager.class)
public abstract class MixinLanguageManagerFont {

    @Inject(method = "isCurrentLocaleUnicode", at = @At("HEAD"), cancellable = true)
    private void futureold$sheets(CallbackInfoReturnable<Boolean> cir) {
        if (Fonts26.modern()) {
            cir.setReturnValue(false);
        }
    }
}
