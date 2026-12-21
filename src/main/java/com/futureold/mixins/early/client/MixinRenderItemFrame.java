package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.tileentity.RenderItemFrame;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.CompassNeedles;
import com.futureold.client.ExplorerMapRender;
import com.futureold.item.ItemExplorerMap;

/** Compass needles in frames point from the frame; explorer maps render as maps. */
@Mixin(RenderItemFrame.class)
public abstract class MixinRenderItemFrame {

    @Inject(method = "func_82402_b", at = @At("HEAD"))
    private void futureold$owner(EntityItemFrame frame, CallbackInfo ci) {
        CompassNeedles.frame = frame;
    }

    @Inject(method = "func_82402_b", at = @At("RETURN"))
    private void futureold$ownerDone(EntityItemFrame frame, CallbackInfo ci) {
        CompassNeedles.frame = null;
    }

    @Redirect(
        method = { "doRender(Lnet/minecraft/entity/item/EntityItemFrame;DDDFF)V", "func_82402_b" },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getItem()Lnet/minecraft/item/Item;"))
    private Item futureold$explorerMapAsMap(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof ItemExplorerMap ? Items.filled_map : item;
    }

    @Inject(
        method = "func_82402_b",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/MapItemRenderer;func_148250_a(Lnet/minecraft/world/storage/MapData;Z)V",
            shift = At.Shift.AFTER))
    private void futureold$explorerMapMarks(EntityItemFrame frame, CallbackInfo ci) {
        ItemStack stack = frame.getDisplayedItem();
        if (stack != null && stack.getItem() instanceof ItemExplorerMap) {
            ExplorerMapRender.drawMarks(stack, true);
        }
    }

    @Redirect(
        method = "func_82402_b",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/item/Item;getIconIndex(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/util/IIcon;"))
    private IIcon futureold$vanillaSprite(Item item, ItemStack stack) {
        return item.getIconFromDamage(stack.getItemDamage());
    }
}
