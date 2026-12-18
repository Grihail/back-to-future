package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.ElytraControls;
import com.futureold.client.menu.KeyBinds26;
import com.futureold.client.menu.Screen26Host;

/**
 * 1.7.10's controls screen as 26.4's Key Binds (client/menu/KeyBinds26, from the end of initGui): its mouse options
 * go (they are 26.4's Mouse Settings, client/menu/Controls26), its list is 26.4's, Done and Reset Keys stay its own
 * (the field of Reset Keys points at the copy); binding stays its own (buttonId, keyTyped, mouseClicked while a key
 * is selected). With 1.7.10's interface (ModConfig.modernInterface false) none of that, but the elytra controls
 * (client/ElytraControls) get a button by its mouse options, as 1.7.10 would place a fourth.
 */
@Mixin(GuiControls.class)
public abstract class MixinGuiControls extends GuiScreen {

    @Shadow
    private GuiScreen parentScreen;

    @Shadow
    public KeyBinding buttonId;

    @Shadow
    private GuiButton field_146493_s;

    @Unique
    private KeyBinds26 futureold$keys;

    @SuppressWarnings("unchecked")
    @Inject(method = "initGui", at = @At("TAIL"))
    private void futureold$init26(CallbackInfo ci) {
        List<GuiButton> buttons = this.buttonList;
        if (!ModConfig.modernInterface) {
            this.futureold$keys = null;
            buttons.add(
                new GuiButton(
                    ElytraControls.BUTTON,
                    this.width / 2 - 155 + 160,
                    18 + 24,
                    150,
                    20,
                    ElytraControls.caption()));
            return;
        }
        buttons.removeIf(
            b -> b.id < 100 && (b.getClass() == GuiOptionButton.class || b.getClass() == GuiOptionSlider.class));
        this.futureold$keys = new KeyBinds26((GuiControls) (Object) this, this.parentScreen);
        ((Screen26Host) this).futureold$setScreen26(this.futureold$keys);
        this.futureold$keys.init(buttons, this.width, this.height);
        if (this.futureold$keys.resetAll() != null) {
            this.field_146493_s = this.futureold$keys.resetAll();
        }
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void futureold$press(GuiButton button, CallbackInfo ci) {
        if (button.id == ElytraControls.BUTTON && this.futureold$keys == null) {
            ElytraControls.toggle();
            button.displayString = ElytraControls.caption();
            ci.cancel();
        } else if (this.futureold$keys != null && this.futureold$keys.isListButton(button)) {
            this.futureold$keys.action(button);
            ci.cancel();
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void futureold$draw26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this.futureold$keys == null) {
            return;
        }
        ci.cancel();
        this.futureold$keys.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.futureold$keys.drawAfter(mouseX, mouseY);
    }

    /** No key selected: 26.4's clicks (the list, the focus, then the buttons), not 1.7.10's list. */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$click26(int x, int y, int button, CallbackInfo ci) {
        if (this.futureold$keys != null && this.buttonId == null) {
            ci.cancel();
            super.mouseClicked(x, y, button);
        }
    }

    @Inject(method = "mouseMovedOrUp", at = @At("HEAD"), cancellable = true)
    private void futureold$release26(int x, int y, int state, CallbackInfo ci) {
        if (this.futureold$keys != null) {
            ci.cancel();
            super.mouseMovedOrUp(x, y, state);
        }
    }
}
