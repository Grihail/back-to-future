package com.futureold.mixins.early.client.angelica;

import java.io.IOException;
import java.io.InputStream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.Fonts26;
import com.gtnewhorizons.angelica.client.font.FontProviderUnicode;

/**
 * Unifont in Angelica's text (client/Fonts26): a letter takes a whole number of pixels, as 26.4's UnihexProvider and as
 * FontRenderer measures it (Angelica drew half a pixel more, so a long line came out wider than measured: past the
 * edge of a book's page), and glyph_sizes.bin is read to its end.
 */
@Pseudo
@Mixin(value = FontProviderUnicode.class, remap = false)
public abstract class MixinAngelicaUnifont {

    @Inject(method = "getXAdvance", at = @At("RETURN"), cancellable = true, require = 0)
    private void futureold$whole(char c, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue((float) Math.floor(cir.getReturnValueF()));
    }

    @Redirect(
        method = { "onResourceManagerReload", "func_110549_a" },
        at = @At(value = "INVOKE", target = "Ljava/io/InputStream;read([B)I"),
        require = 0)
    private int futureold$readFully(InputStream in, byte[] to) throws IOException {
        return Fonts26.readFully(in, to);
    }
}
