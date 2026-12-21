package com.futureold.mixins.early.client;

import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.BiomeFog;

/** Fog color by 26.3 biomes, and sky color toward the weather fog in rain and snow. */
@Mixin(World.class)
public abstract class MixinWorldBiomeFog {

    @Inject(method = "getFogColor", at = @At("HEAD"), cancellable = true)
    private void futureold$biomeFog(float partial, CallbackInfoReturnable<Vec3> cir) {
        Vec3 c = BiomeFog.fogColor((World) (Object) this, partial);
        if (c != null) {
            cir.setReturnValue(c);
        }
    }

    @Inject(method = "getSkyColor", at = @At("RETURN"))
    private void futureold$weatherSky(net.minecraft.entity.Entity entity, float partial,
        CallbackInfoReturnable<Vec3> cir) {
        World world = (World) (Object) this;
        if (world.isRemote && cir.getReturnValue() != null) {
            com.futureold.client.WorldFog.weatherSkyColor(cir.getReturnValue(), world, partial);
        }
    }
}
