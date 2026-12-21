package com.futureold.mixins.early;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAITarget;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.EnumDifficulty;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Target goals skip players in peaceful. */
@Mixin(EntityAITarget.class)
public abstract class MixinEntityAITarget {

    @Shadow
    protected EntityCreature taskOwner;

    private static boolean futureold$peacefulPlayer(EntityLivingBase target) {
        return target instanceof EntityPlayer && target.worldObj.difficultySetting == EnumDifficulty.PEACEFUL;
    }

    @Inject(method = "isSuitableTarget", at = @At("HEAD"), cancellable = true)
    private void futureold$peaceful(EntityLivingBase target, boolean includeInvincibles,
        CallbackInfoReturnable<Boolean> cir) {
        if (futureold$peacefulPlayer(target)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueExecuting", at = @At("HEAD"), cancellable = true)
    private void futureold$peacefulKept(CallbackInfoReturnable<Boolean> cir) {
        if (futureold$peacefulPlayer(this.taskOwner.getAttackTarget())) {
            cir.setReturnValue(false);
        }
    }
}
