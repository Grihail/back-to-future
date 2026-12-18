package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Screen26Host;
import com.futureold.client.menu.Sounds26;

/**
 * 26.4's screen of the music and sounds over 1.7.10's (client/menu/Sounds26, from the end of initGui, before Forge's
 * InitGuiEvent.Post, so other mods still add their buttons to this screen, and the list takes them); its own buttons'
 * presses go to it, other mods' to 1.7.10's actionPerformed; drawScreen draws 26.4's background, list and title under
 * the buttons. With 1.7.10's interface (ModConfig.modernInterface false) none of that.
 */
@Mixin(GuiScreenOptionsSounds.class)
public abstract class MixinGuiScreenOptionsSounds extends GuiScreen {

    @Shadow
    @Final
    private GuiScreen field_146505_f;

    @Unique
    private Sounds26 futureold$sounds;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        this.futureold$sounds = new Sounds26((GuiScreenOptionsSounds) (Object) this, this.field_146505_f);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$sounds);
        this.futureold$sounds.init((List<GuiButton>) this.buttonList, this.width, this.height);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$action26(GuiButton button, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$sounds != null && this.futureold$sounds.owns(button)) {
            ci.cancel();
            this.futureold$sounds.action(button);
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$sounds == null) {
            return;
        }
        ci.cancel();
        this.futureold$sounds.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$sounds.drawAfter(mouseX, mouseY);
    }
}
