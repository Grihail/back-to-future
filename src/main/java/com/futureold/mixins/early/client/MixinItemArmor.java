package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.TrimRender;

/** A trimmed armor item draws its trim in an extra render pass. */
@Mixin(ItemArmor.class)
public abstract class MixinItemArmor extends Item {

    @Shadow
    public abstract ItemArmor.ArmorMaterial getArmorMaterial();

    @Inject(method = "requiresMultipleRenderPasses", at = @At("HEAD"), cancellable = true)
    private void futureold$passes(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }

    @Inject(method = "registerIcons", at = @At("RETURN"))
    private void futureold$trimIcons(IIconRegister register, CallbackInfo ci) {
        TrimRender.registerIcons(register);
    }

    @Override
    public int getRenderPasses(int meta) {
        return (getArmorMaterial() == ItemArmor.ArmorMaterial.CLOTH ? 2 : 1) + 1;
    }

    @Override
    public IIcon getIcon(ItemStack stack, int pass) {
        int last = getRenderPasses(stack.getItemDamage()) - 1;
        if (pass == last) {
            IIcon trim = TrimRender.icon(stack);
            if (trim != null) {
                return trim;
            }
            pass = last - 1;
        }
        return pass == 0 ? getIconFromDamage(stack.getItemDamage())
            : getIconFromDamageForRenderPass(stack.getItemDamage(), pass);
    }
}
