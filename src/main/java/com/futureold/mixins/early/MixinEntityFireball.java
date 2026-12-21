package com.futureold.mixins.early;

import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.FutureOld;
import com.futureold.block.BlockTarget;
import com.futureold.entity.EntityDragonFireball;

/** Projectile hit callbacks, the dragon fireball's trail and breeze deflection. */
@Mixin(EntityFireball.class)
public abstract class MixinEntityFireball {

    @Shadow
    protected abstract void onImpact(MovingObjectPosition hit);

    @Redirect(
        method = "onUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/projectile/EntityFireball;onImpact(Lnet/minecraft/util/MovingObjectPosition;)V"))
    private void futureold$target(EntityFireball self, MovingObjectPosition hit) {
        if (hit.entityHit != null && com.futureold.entity.WindCharges.deflected(self, hit.entityHit)) {
            return;
        }
        BlockTarget.projectileHit(self, hit);
        onImpact(hit);
    }

    /** The dragon's fireball trails dragon's breath (getTrailParticle), not smoke. */
    @Redirect(
        method = "onUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;spawnParticle(Ljava/lang/String;DDDDDD)V"))
    private void futureold$trail(World world, String name, double x, double y, double z, double vx, double vy,
        double vz) {
        if ((Object) this instanceof EntityDragonFireball && "smoke".equals(name)) {
            // Only on the client, or singleplayer would add particles from the server thread
            if (world.isRemote) FutureOld.proxy.dragonBreath(world, x, y, z, vx, vy, vz, 1.0F);
        } else {
            world.spawnParticle(name, x, y, z, vx, vy, vz);
        }
    }
}
