package com.futureold.mixins.early.client;

import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.menu.Menu26;

/**
 * 26.4's list (AbstractSelectionList) over 1.7.10's GuiSlot, for the lists of 1.7.10's and other mods' screens: the
 * list's background (menu_list_background, inworld_ in a world) scrolled with it in place of the dark dirt, the rows
 * clipped to the list instead of the dirt over the header and the footer, the separators over its top and bottom,
 * without 1.7.10's shadows at its edges, and 26.4's scroll bar (scroller_background and scroller) in place of
 * 1.7.10's. With 1.7.10's interface (ModConfig.modernInterface false) all as 1.7.10.
 */
@Mixin(GuiSlot.class)
public abstract class MixinGuiSlot {

    @Shadow
    public int top;

    @Shadow
    public int bottom;

    @Shadow
    public int left;

    @Shadow
    public int right;

    @Shadow
    private float amountScrolled;

    @Shadow
    protected abstract int getContentHeight();

    @Shadow
    public abstract int func_148135_f();

    @Shadow
    protected abstract int getScrollBarX();

    @Shadow
    private void overlayBackground(int y0, int y1, int alpha0, int alpha1) {}

    /** extractListBackground: menu_list_background tiled by 32, scrolled with the list. */
    @Inject(method = "drawContainerBackground", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$listBackground26(Tessellator tessellator, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        ci.cancel();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        Menu26.blit(
            Menu26.listBackground(),
            this.left,
            this.top,
            this.right,
            this.bottom + (int) this.amountScrolled,
            this.right - this.left,
            this.bottom - this.top,
            32,
            32,
            1.0F);
        if (!blend) {
            GL11.glDisable(GL11.GL_BLEND);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The rows (the header and the slots) clipped to the list, until the first overlay. */
    @Inject(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiSlot;drawContainerBackground(Lnet/minecraft/client/renderer/Tessellator;)V",
            shift = At.Shift.AFTER,
            remap = false))
    private void futureold$clip26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (ModConfig.modernInterface) {
            Menu26.clip(this.top, this.bottom);
        }
    }

    /** The dirt over the header: the clip ends, and the header separator over the list's top. */
    @Redirect(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiSlot;overlayBackground(IIII)V",
            ordinal = 0))
    private void futureold$header26(GuiSlot slot, int y0, int y1, int alpha0, int alpha1) {
        if (!ModConfig.modernInterface) {
            this.overlayBackground(y0, y1, alpha0, alpha1);
            return;
        }
        Menu26.unclip();
        this.futureold$separator(Menu26.headerSeparator(), this.top - 2);
    }

    /** The dirt over the footer: the footer separator under the list's bottom. */
    @Redirect(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiSlot;overlayBackground(IIII)V",
            ordinal = 1))
    private void futureold$footer26(GuiSlot slot, int y0, int y1, int alpha0, int alpha1) {
        if (!ModConfig.modernInterface) {
            this.overlayBackground(y0, y1, alpha0, alpha1);
            return;
        }
        this.futureold$separator(Menu26.footerSeparator(), this.bottom);
    }

    private void futureold$separator(net.minecraft.util.ResourceLocation sprite, int y) {
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        Menu26.blit(sprite, this.left, y, 0.0F, 0.0F, this.right - this.left, 2, 32, 2, 1.0F);
        if (!blend) {
            GL11.glDisable(GL11.GL_BLEND);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** No shadows at the list's edges and no 1.7.10 scroll bar: what drawScreen tessellates itself is clear. */
    @ModifyArg(
        method = "drawScreen",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;setColorRGBA_I(II)V"),
        index = 1)
    private int futureold$clear26(int alpha) {
        return ModConfig.modernInterface ? 0 : alpha;
    }

    /** 26.4's scroll bar where 1.7.10's was, its scroller by 1.7.10's sizes. */
    @Inject(
        method = "drawScreen",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiSlot;func_148142_b(II)V"))
    private void futureold$scrollbar26(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!ModConfig.modernInterface) {
            return;
        }
        int max = this.func_148135_f();
        if (max <= 0) {
            return;
        }
        int h = this.bottom - this.top;
        int thumbH = h * h / Math.max(1, this.getContentHeight());
        if (thumbH < 32) {
            thumbH = 32;
        }
        if (thumbH > h - 8) {
            thumbH = h - 8;
        }
        int thumbY = Math.max(this.top, (int) this.amountScrolled * (h - thumbH) / max + this.top);
        Menu26.scrollbar(this.getScrollBarX(), this.top, h, thumbY, thumbH);
        // as drawScreen left it for func_148142_b
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 0, 1);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
