package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Chickens;

/** A thrown egg carries its variant to the chick and breaks into item particles. */
@Mixin(EntityEgg.class)
public abstract class MixinEntityEgg {

    @Inject(
        method = { "<init>(Lnet/minecraft/world/World;)V",
            "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/EntityLivingBase;)V",
            "<init>(Lnet/minecraft/world/World;DDD)V" },
        at = @At("RETURN"))
    private void futureold$variantData(CallbackInfo ci) {
        ((EntityEgg) (Object) this).getDataWatcher()
            .addObject(Chickens.DATA_EGG_VARIANT, (byte) 0);
    }

    /** onHit: the item's CHICKEN_VARIANT on the chick. */
    @Redirect(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;spawnEntityInWorld(Lnet/minecraft/entity/Entity;)Z"))
    private boolean futureold$chick(World world, Entity entity) {
        if (entity instanceof EntityChicken) {
            Chickens.setVariant((EntityChicken) entity, Chickens.eggVariant((EntityEgg) (Object) this));
        }
        return world.spawnEntityInWorld(entity);
    }

    /** handleEntityEvent 3: eight of the item's break particles, each moving up to 0.04 a way. */
    @Redirect(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;spawnParticle(Ljava/lang/String;DDDDDD)V"))
    private void futureold$particle(World world, String name, double x, double y, double z, double vx, double vy,
        double vz) {
        EntityEgg self = (EntityEgg) (Object) this;
        ItemStack item = Chickens.egg(Chickens.eggVariant(self));
        world.spawnParticle(
            "iconcrack_" + Item.getIdFromItem(item.getItem()) + "_" + item.getItemDamage(),
            x,
            y,
            z,
            (self.worldObj.rand.nextFloat() - 0.5D) * 0.08D,
            (self.worldObj.rand.nextFloat() - 0.5D) * 0.08D,
            (self.worldObj.rand.nextFloat() - 0.5D) * 0.08D);
    }
}
