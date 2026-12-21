package com.futureold.mixins.early.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.BundleClient;
import com.futureold.item.Bundles;

/** Bundle wheel selection and tooltip in screens. */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen {

    @Inject(method = "handleMouseInput", at = @At("HEAD"))
    private void futureold$bundleWheel(CallbackInfo ci) {
        Object self = this;
        BundleClient.wheelUsed = false;
        if (self instanceof GuiContainer) {
            BundleClient.mouseEvent(((AccessorGuiContainer) self).futureold$hoveredSlot());
        }
    }

    @Inject(method = "renderToolTip", at = @At("HEAD"), cancellable = true)
    private void futureold$bundleTooltip(ItemStack stack, int x, int y, CallbackInfo ci) {
        if (Bundles.is(stack)) {
            BundleClient.drawTooltip((GuiScreen) (Object) this, stack, x, y);
            ci.cancel();
        }
    }
}
