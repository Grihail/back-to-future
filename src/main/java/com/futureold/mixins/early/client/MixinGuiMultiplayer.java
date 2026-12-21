package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ServerSelectionList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Multiplayer26;
import com.futureold.client.menu.MultiplayerHost;
import com.futureold.client.menu.Screen26Host;

/** 26.4 multiplayer screen over 1.7.10's, keeping its list, pinger and actions. */
@Mixin(GuiMultiplayer.class)
public abstract class MixinGuiMultiplayer extends GuiScreen implements MultiplayerHost {

    @Shadow
    private GuiScreen field_146798_g;

    @Shadow
    private ServerSelectionList field_146803_h;

    @Shadow
    private GuiButton field_146810_r;

    @Shadow
    private GuiButton field_146809_s;

    @Shadow
    private GuiButton field_146808_t;

    @Unique
    private Multiplayer26 futureold$multiplayer;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        if (this.futureold$multiplayer == null) {
            this.futureold$multiplayer = new Multiplayer26((GuiMultiplayer) (Object) this);
        }
        ((Screen26Host) this).futureold$setScreen26(this.futureold$multiplayer);
        List<GuiButton> buttons = (List<GuiButton>) this.buttonList;
        this.futureold$multiplayer.init(buttons, this.width, this.height);
        for (GuiButton b : buttons) {
            switch (b.id) {
                case 7:
                    this.field_146810_r = b;
                    break;
                case 1:
                    this.field_146809_s = b;
                    break;
                case 2:
                    this.field_146808_t = b;
                    break;
                default:
                    break;
            }
        }
        ((GuiMultiplayer) (Object) this).func_146790_a(this.field_146803_h.func_148193_k());
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this.futureold$multiplayer == null) {
            return;
        }
        ci.cancel();
        this.futureold$multiplayer.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$multiplayer.drawAfter(mouseX, mouseY);
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void futureold$key26(char typed, int keyCode, CallbackInfo ci) {
        if (this.futureold$multiplayer != null) {
            ci.cancel();
            this.futureold$multiplayer.key(typed, keyCode);
        }
    }

    /** Not 1.7.10's list (its rows are 26.4's to click), only GuiScreen's buttons. */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$click26(int x, int y, int button, CallbackInfo ci) {
        if (this.futureold$multiplayer != null) {
            ci.cancel();
            super.mouseClicked(x, y, button);
        }
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void futureold$closed26(CallbackInfo ci) {
        if (this.futureold$multiplayer != null) {
            this.futureold$multiplayer.close();
        }
    }

    @Override
    public ServerSelectionList futureold$list() {
        return this.field_146803_h;
    }

    @Override
    public int futureold$size() {
        return ((AccessorServerSelectionList) this.field_146803_h).futureold$getSize();
    }

    @Override
    public GuiScreen futureold$parent() {
        return this.field_146798_g;
    }
}
