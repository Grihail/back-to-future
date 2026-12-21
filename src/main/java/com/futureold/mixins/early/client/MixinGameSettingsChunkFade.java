package com.futureold.mixins.early.client;

import java.io.File;

import net.minecraft.client.settings.GameSettings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.ModConfig;
import com.futureold.client.ChunkFade;
import com.futureold.client.ElytraControls;
import com.futureold.client.SnowyLeaves;

/** Chunk Fade Time and Snowy Leaves video options, and the elytra controls line in options.txt. */
@Mixin(GameSettings.class)
public abstract class MixinGameSettingsChunkFade {

    @Shadow
    private File optionsFile;

    @Inject(method = "loadOptions", at = @At("RETURN"))
    private void futureold$loadElytra(CallbackInfo ci) {
        ElytraControls.load(this.optionsFile);
    }

    @Inject(method = "getOptionFloatValue", at = @At("HEAD"), cancellable = true)
    private void futureold$value(GameSettings.Options option, CallbackInfoReturnable<Float> cir) {
        if (ChunkFade.isOption(option)) {
            cir.setReturnValue(ChunkFade.seconds());
        }
    }

    @Inject(method = "setOptionFloatValue", at = @At("HEAD"), cancellable = true)
    private void futureold$set(GameSettings.Options option, float value, CallbackInfo ci) {
        if (ChunkFade.isOption(option)) {
            ChunkFade.setSeconds(value);
            ci.cancel();
        }
    }

    @Inject(method = "getOptionOrdinalValue", at = @At("HEAD"), cancellable = true)
    private void futureold$switch(GameSettings.Options option, CallbackInfoReturnable<Boolean> cir) {
        if (SnowyLeaves.isOption(option)) {
            cir.setReturnValue(ModConfig.snowyLeaves);
        }
    }

    @Inject(method = "setOptionValue", at = @At("HEAD"), cancellable = true)
    private void futureold$toggle(GameSettings.Options option, int value, CallbackInfo ci) {
        if (SnowyLeaves.isOption(option)) {
            SnowyLeaves.setEnabled(!ModConfig.snowyLeaves);
            ModConfig.saveClient();
            ci.cancel();
        }
    }

    @Inject(method = "getKeyBinding", at = @At("HEAD"), cancellable = true)
    private void futureold$caption(GameSettings.Options option, CallbackInfoReturnable<String> cir) {
        if (ChunkFade.isOption(option)) {
            cir.setReturnValue(ChunkFade.caption(ModConfig.chunkFadeSteps));
        }
    }

    @Inject(method = "saveOptions", at = @At("RETURN"))
    private void futureold$save(CallbackInfo ci) {
        ModConfig.saveClient();
        ElytraControls.save(this.optionsFile);
    }
}
