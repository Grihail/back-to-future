package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.stream.GuiStreamUnavailable;
import net.minecraft.util.IChatComponent;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Message26;
import com.futureold.client.menu.Screen26Host;

/**
 * 26.4's ConfirmScreen (two buttons) or AlertScreen (one) over 1.7.10's "Broadcasting unavailable"
 * (client/menu/Message26, from the end of initGui, with 1.7.10's title and wrapped lines); drawScreen draws it
 * instead of 1.7.10's texts. With 1.7.10's interface (ModConfig.modernInterface false) none of that.
 */
@Mixin(GuiStreamUnavailable.class)
public abstract class MixinGuiStreamUnavailable extends GuiScreen {

    @Shadow
    @Final
    private IChatComponent field_152324_f;

    @Shadow
    @Final
    private List<String> field_152323_r;

    @Unique
    private Message26 futureold$message;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            this.futureold$message = null;
            return;
        }
        this.futureold$message = new Message26(this, this.field_152324_f.getFormattedText(), this.field_152323_r);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$message);
        this.futureold$message.init((List<GuiButton>) this.buttonList, this.width, this.height);
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface || this.futureold$message == null) {
            return;
        }
        ci.cancel();
        this.futureold$message.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$message.drawAfter(mouseX, mouseY);
    }
}
