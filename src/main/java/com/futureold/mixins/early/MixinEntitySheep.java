package com.futureold.mixins.early;

import java.util.Random;

import net.minecraft.entity.passive.EntitySheep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.Sheeps;

/** A spawning sheep's wool color by its biome, set after vanilla's own pick. */
@Mixin(EntitySheep.class)
public abstract class MixinEntitySheep {

    @Redirect(
        method = "onSpawnWithEgg",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/EntitySheep;getRandomFleeceColor(Ljava/util/Random;)I"))
    private int futureold$spawnColor(Random random) {
        return Sheeps.spawnColor((EntitySheep) (Object) this);
    }
}
