package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.item.FireResistant;

/** Fire-resistant items don't burn and float up in lava. */
@Mixin(EntityItem.class)
public abstract class MixinEntityItem extends Entity {

    private MixinEntityItem(World world) {
        super(world);
    }

    private boolean futureold$fireproof() {
        return FireResistant.is(((EntityItem) (Object) this).getEntityItem());
    }

    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void futureold$fireImmune(CallbackInfo ci) {
        if (futureold$fireproof()) {
            this.isImmuneToFire = true;
            if (this.isBurning()) {
                this.extinguish();
            }
        }
    }

    @ModifyConstant(method = "onUpdate", constant = @Constant(doubleValue = 0.03999999910593033D))
    private double futureold$lavaFloat(double gravity) {
        if (futureold$fireproof() && this.handleLavaMovement()) {
            this.motionX *= 0.95D;
            this.motionZ *= 0.95D;
            return this.motionY < 0.06D ? -5.0E-4D : 0.0D;
        }
        return gravity;
    }

    @Redirect(
        method = "onUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getMaterial()Lnet/minecraft/block/material/Material;"))
    private Material futureold$noHop(Block block) {
        Material m = block.getMaterial();
        return m == Material.lava && futureold$fireproof() ? Material.air : m;
    }

    /** ItemEntity.hurtServer's onDestroyed: a destroyed bundle's items fall out (item/Bundles). */
    @Inject(
        method = "attackEntityFrom",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/item/EntityItem;setDead()V"))
    private void futureold$destroyed(net.minecraft.util.DamageSource source, float amount,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        com.futureold.item.Bundles.onDestroyed((EntityItem) (Object) this);
    }
}
