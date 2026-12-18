package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.menu.Screen26;
import com.futureold.client.menu.Screen26Host;

/**
 * Every GuiScreen can carry a 26.4 screen (client/menu/Screen26) that its own mixin gives it (options, create
 * world, multiplayer): its input in GuiScreen's own methods — keys (in screens that do not override keyTyped;
 * the others call it from theirs), clicks (the buttons stay GuiScreen's), releases, drags and the wheel, the
 * tick and closing — and a button pressed from the keyboard as a click presses it.
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreenMenu26 implements Screen26Host {

    @Shadow
    public Minecraft mc;

    @Shadow
    public int width;

    @Shadow
    public int height;

    @Shadow
    protected List<GuiButton> buttonList;

    @Shadow
    protected abstract void actionPerformed(GuiButton button);

    @Unique
    private Screen26 futureold$screen26;

    @Override
    public Screen26 futureold$screen26() {
        return this.futureold$screen26;
    }

    @Override
    public void futureold$setScreen26(Screen26 screen) {
        this.futureold$screen26 = screen;
    }

    @Override
    public void futureold$press(GuiButton press) {
        // as GuiScreen.mouseClicked presses one, with Forge's events
        GuiScreen self = (GuiScreen) (Object) this;
        GuiScreenEvent.ActionPerformedEvent.Pre event = new GuiScreenEvent.ActionPerformedEvent.Pre(
            self,
            press,
            this.buttonList);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return;
        }
        event.button.func_146113_a(this.mc.getSoundHandler());
        this.actionPerformed(event.button);
        if (self.equals(this.mc.currentScreen)) {
            MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Post(self, event.button, this.buttonList));
        }
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void futureold$key26(char typed, int keyCode, CallbackInfo ci) {
        if (this.futureold$screen26 != null && this.futureold$screen26.key(typed, keyCode)) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void futureold$click26(int x, int y, int button, CallbackInfo ci) {
        if (this.futureold$screen26 != null && this.futureold$screen26.mouseClicked(x, y, button)) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseMovedOrUp", at = @At("HEAD"))
    private void futureold$release26(int x, int y, int state, CallbackInfo ci) {
        if (this.futureold$screen26 != null && state >= 0) {
            this.futureold$screen26.mouseReleased(state);
        }
    }

    @Inject(method = "mouseClickMove", at = @At("HEAD"))
    private void futureold$drag26(int x, int y, int button, long time, CallbackInfo ci) {
        if (this.futureold$screen26 != null) {
            this.futureold$screen26.mouseDragged(x, y);
        }
    }

    @Inject(method = "handleMouseInput", at = @At("TAIL"))
    private void futureold$wheel26(CallbackInfo ci) {
        int wheel = Mouse.getEventDWheel();
        if (this.futureold$screen26 != null && wheel != 0) {
            int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            this.futureold$screen26.mouseScrolled(x, y, wheel);
        }
    }

    @Inject(method = "updateScreen", at = @At("HEAD"))
    private void futureold$tick26(CallbackInfo ci) {
        if (this.futureold$screen26 != null) {
            this.futureold$screen26.tick();
        }
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void futureold$closed26(CallbackInfo ci) {
        if (this.futureold$screen26 != null) {
            this.futureold$screen26.close();
        }
    }
}
