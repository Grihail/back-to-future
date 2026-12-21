package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSnooper;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Screen26Host;
import com.futureold.client.menu.Snooper26;

/** Shows the snooper settings as 26.4's telemetry screen. */
@Mixin(GuiSnooper.class)
public abstract class MixinGuiSnooper extends GuiScreen {

    @Shadow
    @Final
    private List<String> field_146604_g;

    @Shadow
    @Final
    private List<String> field_146609_h;

    @Shadow
    private String field_146610_i;

    @Shadow
    private GuiButton field_146605_t;

    @Unique
    private Snooper26 futureold$snooper;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            this.futureold$snooper = null;
            return;
        }
        this.futureold$snooper = new Snooper26(this, this.field_146610_i, this.field_146604_g, this.field_146609_h);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$snooper);
        GuiButton toggle = this.futureold$snooper.init((List<GuiButton>) this.buttonList, this.width, this.height);
        if (toggle != null) {
            this.field_146605_t = toggle;
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface || this.futureold$snooper == null) {
            return;
        }
        ci.cancel();
        this.futureold$snooper.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$snooper.drawAfter(mouseX, mouseY);
    }
}
