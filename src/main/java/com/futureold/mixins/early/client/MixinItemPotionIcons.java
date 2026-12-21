package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;

/** 26.3 potion bottle textures without glint, colored by effects. */
@Mixin(ItemPotion.class)
public abstract class MixinItemPotionIcons {

    @Shadow
    private IIcon field_94590_d;
    @Shadow
    private IIcon field_94591_c;
    @Shadow
    private IIcon field_94592_ct;

    @Inject(method = "registerIcons", at = @At("HEAD"), cancellable = true)
    private void futureold$icons(IIconRegister register, CallbackInfo ci) {
        if ((Object) this != net.minecraft.init.Items.potionitem) {
            return;
        }
        this.field_94590_d = register.registerIcon(FutureOld.MOD_ID + ":potion");
        this.field_94591_c = register.registerIcon(FutureOld.MOD_ID + ":splash_potion");
        this.field_94592_ct = register.registerIcon(FutureOld.MOD_ID + ":potion_overlay");
        ci.cancel();
    }

    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true)
    private void futureold$noGlint(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "getColorFromItemStack", at = @At("HEAD"), cancellable = true)
    private void futureold$color(ItemStack stack, int pass, CallbackInfoReturnable<Integer> cir) {
        java.util.List<net.minecraft.potion.PotionEffect> effects = com.futureold.item.ModPotions.customEffects(stack);
        if (effects != null) {
            cir.setReturnValue(pass > 0 ? 0xFFFFFF : com.futureold.entity.Arrows.mixedColor(effects,
                com.futureold.entity.Potions.WATER_COLOR) & 0xFFFFFF);
        }
    }
}
