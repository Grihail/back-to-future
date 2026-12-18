package com.futureold.mixins.early.client;

import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Menu26;

/**
 * 26.4's menu background (Screen.extractBackground: the panorama blurred under menu_background, in a world the world
 * blurred under inworld_menu_background) in place of 1.7.10's dirt, for every screen that draws GuiScreen's
 * drawBackground (drawDefaultBackground out of a world), other mods' too. With 1.7.10's interface
 * (ModConfig.modernInterface false) the dirt.
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreenBackground {

    @Shadow
    public int width;

    @Shadow
    public int height;

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true)
    private void futureold$background26(int tint, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        ci.cancel();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        Menu26.background(this.width, this.height, 0);
        if (!blend) {
            GL11.glDisable(GL11.GL_BLEND);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
