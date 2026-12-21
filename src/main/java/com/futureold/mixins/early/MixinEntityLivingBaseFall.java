package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Landing with fall damage plays the block's fall sound, not its step sound. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBaseFall {

    @Redirect(
        method = "fall",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block$SoundType;getStepResourcePath()Ljava/lang/String;"))
    private String futureold$fallSound(Block.SoundType type) {
        return com.futureold.block.ModSounds.fall(type);
    }
}
