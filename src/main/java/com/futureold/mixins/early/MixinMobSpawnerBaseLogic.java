package com.futureold.mixins.early;

import net.minecraft.entity.EntityList;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A new spawner spawns nothing until its mob is set, and without a mob shows no flames or spin. */
@Mixin(MobSpawnerBaseLogic.class)
public abstract class MixinMobSpawnerBaseLogic {

    @Shadow
    public abstract String getEntityNameToSpawn();

    @Shadow
    public abstract World getSpawnerWorld();

    @ModifyConstant(method = "<init>", constant = @Constant(stringValue = "Pig"))
    private String futureold$empty(String pig) {
        return "";
    }

    @Inject(method = "updateSpawner", at = @At("HEAD"), cancellable = true)
    private void futureold$nothingShown(CallbackInfo ci) {
        World world = getSpawnerWorld();
        if (world != null && world.isRemote && !EntityList.stringToClassMapping.containsKey(getEntityNameToSpawn())) {
            ci.cancel();
        }
    }
}
