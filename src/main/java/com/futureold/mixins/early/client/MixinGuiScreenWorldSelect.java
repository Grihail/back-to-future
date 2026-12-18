package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.menu.WorldSelect26;
import com.futureold.client.menu.WorldSelectHost;

/**
 * Input of 26.4's world list (client/menu/WorldSelect26) in GuiScreen's own methods, which 1.7.10's GuiSelectWorld
 * does not override: keys, clicks (the buttons stay GuiScreen's), drags and the wheel, the search box's cursor tick
 * and the icons' release when the screen closes.
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreenWorldSelect {

    @Shadow
    public Minecraft mc;

    @Shadow
    public int width;

    @Shadow
    public int height;

    @org.spongepowered.asm.mixin.Unique
    private WorldSelect26 futureold$list() {
        Object self = this;
        return self instanceof WorldSelectHost ? ((WorldSelectHost) self).futureold$worldSelect() : null;
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void futureold$key(char typed, int keyCode, CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null) {
            ci.cancel();
            list.key(typed, keyCode);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$click(int x, int y, int button, CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null && list.mouseClicked(x, y, button)) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseMovedOrUp", at = @At("HEAD"))
    private void futureold$release(int x, int y, int state, CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null) {
            list.mouseReleased(state);
        }
    }

    @Inject(method = "mouseClickMove", at = @At("HEAD"))
    private void futureold$drag(int x, int y, int button, long time, CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null) {
            list.mouseDragged(x, y);
        }
    }

    @Inject(method = "handleMouseInput", at = @At("TAIL"))
    private void futureold$wheel(CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        int wheel = Mouse.getEventDWheel();
        if (list != null && wheel != 0) {
            int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            list.mouseScrolled(x, y, wheel);
        }
    }

    @Inject(method = "updateScreen", at = @At("HEAD"))
    private void futureold$tick(CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null) {
            list.tick();
        }
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void futureold$closed(CallbackInfo ci) {
        WorldSelect26 list = this.futureold$list();
        if (list != null) {
            list.close();
        }
    }
}
