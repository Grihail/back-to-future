package com.futureold.mixins.early.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.compat.Hodgepodge;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Puts back vanilla's inventory texture and crafting title when Hodgepodge moved the grid; priority 1100. */
@Mixin(value = GuiInventory.class, priority = 1100)
public abstract class MixinGuiInventoryCraftingGrid extends InventoryEffectRenderer {

    private MixinGuiInventoryCraftingGrid(Container container) {
        super(container);
    }

    @Inject(
        method = "drawGuiContainerBackgroundLayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/inventory/GuiInventory;drawTexturedModalRect(IIIIII)V",
            ordinal = 0))
    private void futureold$vanillaTexture(float partial, int mouseX, int mouseY, CallbackInfo ci) {
        if (Hodgepodge.movedCraftingGrid) {
            this.mc.getTextureManager()
                .bindTexture(field_147001_a);
        }
    }

    @WrapOperation(
        method = "drawGuiContainerForegroundLayer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I"))
    private int futureold$vanillaTitle(FontRenderer font, String text, int x, int y, int color,
        Operation<Integer> original) {
        return Hodgepodge.movedCraftingGrid ? original.call(font, text, x - Hodgepodge.DX, y - Hodgepodge.DY, color)
            : original.call(font, text, x, y, color);
    }
}
