package com.futureold.mixins.early.waterlog;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.futureold.waterlog.LiquidHooks;

/** Entities in waterlogged cells count as in water. */
@Mixin(Entity.class)
public abstract class MixinEntity {

    @WrapOperation(
        method = "handleWaterMovement",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;handleMaterialAcceleration(Lnet/minecraft/util/AxisAlignedBB;Lnet/minecraft/block/material/Material;Lnet/minecraft/entity/Entity;)Z"),
        require = 1)
    private boolean futureold$wlInWater(World world, AxisAlignedBB box, Material material, Entity entity,
        Operation<Boolean> original) {
        return original.call(world, box, material, entity)
            || material == Material.water && LiquidHooks.boxInWaterlogged(world, box);
    }

    @Inject(method = "isInsideOfMaterial", at = @At("RETURN"), cancellable = true, require = 1)
    private void futureold$wlEyesInWater(Material material, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && material == Material.water
            && LiquidHooks.eyesInWaterlogged((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
