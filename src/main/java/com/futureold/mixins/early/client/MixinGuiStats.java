package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.achievement.GuiStats;
import net.minecraft.stats.StatFileWriter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Screen26Host;
import com.futureold.client.menu.Stats26;

/**
 * 26.4's statistics screen over 1.7.10's (client/menu/Stats26, from the end of initGui, which still asks the server
 * for the statistics): 1.7.10's buttons are not made (func_146541_h), the statistics' arrival (func_146509_g) fills
 * 26.4's lists, and drawScreen draws 26.4's screen under its Done (id 0, 1.7.10's action). With 1.7.10's interface
 * (ModConfig.modernInterface false) none of that.
 */
@Mixin(GuiStats.class)
public abstract class MixinGuiStats extends GuiScreen {

    @Shadow
    protected GuiScreen field_146549_a;

    @Shadow
    private StatFileWriter field_146546_t;

    /** Still waiting for the statistics (1.7.10's name). */
    @Shadow
    private boolean doesGuiPauseGame;

    @Unique
    private Stats26 futureold$stats;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$stats == null) {
            this.futureold$stats = new Stats26(this, this.field_146549_a, this.field_146546_t);
        }
        ((Screen26Host) this).futureold$setScreen26(this.futureold$stats);
        this.futureold$stats.init((List<GuiButton>) this.buttonList, this.width, this.height);
        if (!this.doesGuiPauseGame) {
            this.futureold$stats.loaded();
        }
    }

    /** 1.7.10's Done and tab buttons: 26.4's screen has its own. */
    @Inject(method = "func_146541_h", at = @At("HEAD"), cancellable = true)
    private void futureold$noButtons(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        ci.cancel();
    }

    @Inject(method = "func_146509_g", at = @At("TAIL"))
    private void futureold$loaded(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$stats != null) {
            this.futureold$stats.loaded();
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$stats == null) {
            return;
        }
        ci.cancel();
        this.futureold$stats.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$stats.drawAfter(mouseX, mouseY);
    }
}
