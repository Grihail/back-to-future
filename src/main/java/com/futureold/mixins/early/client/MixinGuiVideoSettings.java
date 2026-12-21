package com.futureold.mixins.early.client;

import java.util.Arrays;

import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.client.settings.GameSettings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.client.ChunkFade;
import com.futureold.client.SnowyLeaves;

/** Adds Chunk Fade Time and Snowy Leaves to the video settings. */
@Mixin(GuiVideoSettings.class)
public abstract class MixinGuiVideoSettings {

    @ModifyArg(
        method = "initGui",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiOptionsRowList;<init>(Lnet/minecraft/client/Minecraft;IIIII[Lnet/minecraft/client/settings/GameSettings$Options;)V"),
        index = 6)
    private GameSettings.Options[] futureold$chunkFade(GameSettings.Options[] options) {
        GameSettings.Options[] out = Arrays.copyOf(options, options.length + 2);
        out[options.length] = ChunkFade.Option.OPTION;
        out[options.length + 1] = SnowyLeaves.Option.OPTION;
        return out;
    }
}
