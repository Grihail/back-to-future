package com.futureold.mixins.early;

import net.minecraft.village.VillageCollection;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Monsters;

/** Villages count the mod's wooden doors too. */
@Mixin(VillageCollection.class)
public abstract class MixinVillageCollection {

    @Shadow
    private World worldObj;

    @Inject(method = "isWoodenDoorAt", at = @At("HEAD"), cancellable = true)
    private void futureold$modDoors(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (Monsters.isWoodenDoor(this.worldObj, x, y, z)) {
            cir.setReturnValue(true);
        }
    }
}
