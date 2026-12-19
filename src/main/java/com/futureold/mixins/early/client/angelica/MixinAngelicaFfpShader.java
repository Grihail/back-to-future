package com.futureold.mixins.early.client.angelica;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.angelica.FfpFog;
import com.gtnewhorizons.angelica.glsm.ffp.FragmentShaderGenerator;

/** The fragment shaders of Angelica's emulated fixed pipeline with 26.3's two fogs (compat/angelica/FfpFog). */
@Pseudo
@Mixin(value = FragmentShaderGenerator.class, remap = false)
public abstract class MixinAngelicaFfpShader {

    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private static void futureold$fog(CallbackInfoReturnable<String> cir) {
        String src = cir.getReturnValue();
        String out = FfpFog.fragment(src);
        if (out != src) {
            cir.setReturnValue(out);
        }
    }
}
