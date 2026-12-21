package com.futureold.mixins.early.client;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Spawner display mob is made in the spawner's world but not spawned into it. */
@Mixin(MobSpawnerBaseLogic.class)
public abstract class MixinMobSpawnerDisplay {

    @Shadow
    public abstract World getSpawnerWorld();

    @Redirect(
        method = "func_98281_h",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityList;createEntityByName(Ljava/lang/String;Lnet/minecraft/world/World;)Lnet/minecraft/entity/Entity;"))
    private Entity futureold$inWorld(String name, World none) {
        Entity e = EntityList.createEntityByName(name, getSpawnerWorld());
        if (e != null) {
            e.worldObj = null;
        }
        return e;
    }
}
