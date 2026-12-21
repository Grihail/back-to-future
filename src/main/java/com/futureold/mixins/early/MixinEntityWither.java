package com.futureold.mixins.early;

import net.minecraft.entity.boss.EntityWither;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.entity.VanillaSounds;

/** Blocks the wither breaks play its own sound, not a zombie breaking a door. */
@Mixin(EntityWither.class)
public abstract class MixinEntityWither {

    @ModifyArg(
        method = "updateAITasks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;playAuxSFXAtEntity(Lnet/minecraft/entity/player/EntityPlayer;IIIII)V"),
        index = 1)
    private int futureold$breakBlock(int type) {
        return type == 1012 ? VanillaSounds.WITHER_BREAK_BLOCK : type;
    }
}
