package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Ocelots;

/** Loads old tamed ocelots as the mod's cats. */
@Mixin(EntityList.class)
public abstract class MixinEntityListOcelot {

    @Inject(method = "createEntityFromNBT", at = @At("HEAD"))
    private static void futureold$catSplit(NBTTagCompound tag, World world, CallbackInfoReturnable<Entity> cir) {
        Ocelots.convertTag(tag);
    }
}
