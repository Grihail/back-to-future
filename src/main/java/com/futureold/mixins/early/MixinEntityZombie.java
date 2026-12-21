package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityVillager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.EntityZombieVillager;
import com.futureold.entity.Villagers;

/** Villagers killed by vanilla zombies become the mod's zombie villagers. */
@Mixin(EntityZombie.class)
public abstract class MixinEntityZombie {

    @Inject(method = "onKillEntity", at = @At("HEAD"), cancellable = true)
    private void futureold$killedVillager(EntityLivingBase entity, CallbackInfo ci) {
        if (entity instanceof EntityVillager && !Villagers.foreign(entity)) {
            EntityZombieVillager.convertVillager((EntityZombie) (Object) this, (EntityVillager) entity);
            ci.cancel();
        }
    }
}
