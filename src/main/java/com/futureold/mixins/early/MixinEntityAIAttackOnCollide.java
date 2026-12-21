package com.futureold.mixins.early;

import net.minecraft.entity.ai.EntityAIAttackOnCollide;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla melee as 26.3: one hit per 20 ticks, path refreshed without Forge's penalty. */
@Mixin(EntityAIAttackOnCollide.class)
public abstract class MixinEntityAIAttackOnCollide {

    /** Forge's own field (not obfuscated). */
    @Shadow(remap = false)
    private int failedPathFindingPenalty;

    @Inject(method = "updateTask", at = @At("HEAD"))
    private void futureold$noPenalty(CallbackInfo ci) {
        this.failedPathFindingPenalty = 0;
    }

    /** updateTask's {@code this.attackTick <= 20}: 26.3's {@code ticksUntilNextAttack <= 0}. */
    @ModifyConstant(method = "updateTask", constant = @Constant(intValue = 20, ordinal = 0))
    private int futureold$waitOver(int twenty) {
        return 0;
    }
}
