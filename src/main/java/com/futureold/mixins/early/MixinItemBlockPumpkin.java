package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;

/** Pumpkin item damage 4 is the uncarved pumpkin, placed as meta 4; any other is the carved one. */
@Mixin(ItemBlock.class)
public abstract class MixinItemBlockPumpkin {

    @Shadow
    @Final
    public Block field_150939_a;

    @Redirect(method = "onItemUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemBlock;getMetadata(I)I"))
    private int futureold$uncarvedMeta(ItemBlock item, int damage) {
        return this.field_150939_a == Blocks.pumpkin && damage == 4 ? 4 : item.getMetadata(damage);
    }

    @Inject(method = "getUnlocalizedName(Lnet/minecraft/item/ItemStack;)Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void futureold$carvedName(ItemStack stack, CallbackInfoReturnable<String> cir) {
        if (this.field_150939_a == Blocks.pumpkin && stack != null && stack.getItemDamage() != 4) {
            cir.setReturnValue("tile." + FutureOld.MOD_ID + ".carved_pumpkin");
        }
    }
}
