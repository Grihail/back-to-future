package com.futureold.mixins.early;

import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Mutes the server's 1.7.10 cave sound; the client plays 26.3's mood instead. */
@Mixin(World.class)
public abstract class MixinWorldMoodSound {

    @Redirect(
        method = "func_147467_a",
        require = 0,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V"))
    private void futureold$noCaveSound(World world, double x, double y, double z, String sound, float volume,
        float pitch) {}
}
