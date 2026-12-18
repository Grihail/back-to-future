package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScreenChatOptions;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.ChatOptions26;
import com.futureold.client.menu.Screen26Host;

/**
 * 26.4's screen of the chat settings over 1.7.10's (client/menu/ChatOptions26, from the end of initGui, before Forge's
 * InitGuiEvent.Post, so other mods still add their buttons to this screen, and the list takes them); its own buttons'
 * presses go to it, other mods' to 1.7.10's actionPerformed; drawScreen draws 26.4's background, list and title under
 * the buttons. With 1.7.10's interface (ModConfig.modernInterface false) none of that.
 */
@Mixin(ScreenChatOptions.class)
public abstract class MixinScreenChatOptions extends GuiScreen {

    @Shadow
    @Final
    private GuiScreen field_146396_g;

    @Unique
    private ChatOptions26 futureold$chat;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        this.futureold$chat = new ChatOptions26((ScreenChatOptions) (Object) this, this.field_146396_g);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$chat);
        this.futureold$chat.init((List<GuiButton>) this.buttonList, this.width, this.height);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$action26(GuiButton button, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$chat != null && this.futureold$chat.owns(button)) {
            ci.cancel();
            this.futureold$chat.action(button);
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$chat == null) {
            return;
        }
        ci.cancel();
        this.futureold$chat.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$chat.drawAfter(mouseX, mouseY);
    }
}
