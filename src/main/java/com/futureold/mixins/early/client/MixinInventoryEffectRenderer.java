package com.futureold.mixins.early.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.ModConfig;
import com.futureold.client.EffectCards;

/**
 * The effect cards as 26.4's (client/EffectCards): the inventory stays in the middle, whoever moved it in initGui
 * (1.7.10 by 60 pixels; Hodgepodge and NEI put it back), and 1.7.10's drawing of the cards, at the left, draws nothing.
 * With 1.7.10's interface (ModConfig.modernInterface false) 1.7.10's.
 */
@Mixin(InventoryEffectRenderer.class)
public abstract class MixinInventoryEffectRenderer extends GuiContainer implements EffectCards.Screen {

    @Shadow
    private boolean field_147045_u;

    private MixinInventoryEffectRenderer(Container container) {
        super(container);
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void futureold$middle(CallbackInfo ci) {
        if (ModConfig.modernInterface && this.field_147045_u) {
            this.guiLeft = (this.width - this.xSize) / 2;
        }
    }

    @Inject(method = "func_147044_g", at = @At("HEAD"), cancellable = true)
    private void futureold$noLeftCards(CallbackInfo ci) {
        if (ModConfig.modernInterface) {
            ci.cancel();
        }
    }

    @Override
    public int futureold$left() {
        return this.guiLeft;
    }

    @Override
    public int futureold$top() {
        return this.guiTop;
    }

    @Override
    public int futureold$imageWidth() {
        return this.xSize;
    }

    @Override
    public int futureold$width() {
        return this.width;
    }

    @Override
    public FontRenderer futureold$font() {
        return this.fontRendererObj;
    }
}
