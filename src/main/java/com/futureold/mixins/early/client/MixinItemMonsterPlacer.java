package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityList;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.SpawnEggs;

/** Vanilla spawn eggs use 26.3's per-mob sprites; other mods' eggs are untouched. */
@Mixin(ItemMonsterPlacer.class)
public abstract class MixinItemMonsterPlacer {

    @Inject(method = "registerIcons", at = @At("TAIL"))
    private void futureold$icons(IIconRegister register, CallbackInfo ci) {
        SpawnEggs.register(register);
    }

    @Inject(method = "getIconFromDamageForRenderPass", at = @At("HEAD"), cancellable = true)
    private void futureold$icon(int damage, int pass, CallbackInfoReturnable<IIcon> cir) {
        IIcon icon = SpawnEggs.icon(EntityList.getStringFromID(damage));
        if (icon != null) {
            // Both passes the same sprite, untinted
            cir.setReturnValue(icon);
        }
    }

    @Inject(method = "getColorFromItemStack", at = @At("HEAD"), cancellable = true)
    private void futureold$color(ItemStack stack, int pass, CallbackInfoReturnable<Integer> cir) {
        if (SpawnEggs.icon(EntityList.getStringFromID(stack.getItemDamage())) != null) {
            cir.setReturnValue(0xFFFFFF);
        }
    }
}
