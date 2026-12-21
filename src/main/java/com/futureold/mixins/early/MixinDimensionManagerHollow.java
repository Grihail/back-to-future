package com.futureold.mixins.early;

import java.util.Hashtable;

import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.WorldHollow;

/** Empties a server world when it is removed from DimensionManager. */
@Mixin(value = DimensionManager.class, remap = false)
public abstract class MixinDimensionManagerHollow {

    @Shadow
    private static Hashtable<Integer, WorldServer> worlds;

    @Inject(method = "setWorld", at = @At("HEAD"))
    private static void futureold$hollow(int id, WorldServer world, CallbackInfo ci) {
        if (world == null) {
            WorldHollow.hollow(worlds.get(id));
        }
    }
}
