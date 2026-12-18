package com.futureold.mixins.early.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.BundleClient;

import cpw.mods.fml.common.Loader;

/**
 * A container screen and bundles (client/BundleClient): a bundle no longer hovered or left when the screen closes
 * forgets its selection; a hovered bundle shows its tooltip while an item is carried (26.3's
 * showTooltipWithItemInHand; NEI, when there, shows it itself — compat/nei/BundleTooltipHandler).
 */
@Mixin(GuiContainer.class)
public abstract class MixinGuiContainer extends GuiScreen {

    @Shadow
    private Slot theSlot;

    /**
     * The effect cards of a screen that shows them, after its background and buttons, before its slots and the carried
     * item, as 26.4's (client/EffectCards); the depth test is off there. A compact card's tooltip comes last.
     */
    @Inject(
        method = "drawScreen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiScreen;drawScreen(IIF)V",
            shift = At.Shift.AFTER))
    private void futureold$effects(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (com.futureold.ModConfig.modernInterface && this instanceof AccessorInventoryEffectRenderer
            && ((AccessorInventoryEffectRenderer) this).futureold$showsEffects()) {
            com.futureold.client.EffectCards
                .draw((net.minecraft.client.renderer.InventoryEffectRenderer) (Object) this, mouseX, mouseY);
        }
    }

    @Inject(method = "drawScreen", at = @At("TAIL"))
    private void futureold$bundles(int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (this instanceof AccessorInventoryEffectRenderer) {
            java.util.List<String> tip = com.futureold.client.EffectCards.takeTooltip();
            if (tip != null) {
                func_146283_a(tip, mouseX, mouseY);
            }
        }
        BundleClient.hovered(this.theSlot);
        if (BundleClient.tooltipWithItemInHand((GuiContainer) (Object) this, this.theSlot)
            && !Loader.isModLoaded("NotEnoughItems")) {
            renderToolTip(this.theSlot.getStack(), mouseX, mouseY);
        }
    }

    @Inject(method = "onGuiClosed", at = @At("HEAD"))
    private void futureold$bundlesClosed(CallbackInfo ci) {
        BundleClient.closed();
    }
}
