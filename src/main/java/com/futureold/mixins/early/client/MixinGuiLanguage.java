package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiLanguage;
import net.minecraft.client.gui.GuiScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Language26;
import com.futureold.client.menu.Screen26Host;

/**
 * 26.4's language screen over 1.7.10's (client/menu/Language26, from the end of initGui: 1.7.10's Force Unicode Font
 * and Done taken out, its list neither drawn nor clicked, since drawScreen draws 26.4's screen instead); its own
 * buttons' presses are its own. With 1.7.10's interface (ModConfig.modernInterface false) none of that.
 */
@Mixin(GuiLanguage.class)
public abstract class MixinGuiLanguage extends GuiScreen {

    @Shadow
    protected GuiScreen field_146453_a;

    @Unique
    private Language26 futureold$language;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$language == null) {
            this.futureold$language = new Language26(this, this.field_146453_a);
        }
        ((Screen26Host) this).futureold$setScreen26(this.futureold$language);
        this.futureold$language.init((List<GuiButton>) this.buttonList, this.width, this.height);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$action26(GuiButton button, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$language != null && this.futureold$language.action(button)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$language == null) {
            return;
        }
        ci.cancel();
        this.futureold$language.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$language.drawAfter(mouseX, mouseY);
    }
}
