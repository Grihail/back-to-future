package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.DragonFight;
import com.futureold.entity.EndCrystal;

/** Ender crystal with beam target, base and invulnerability; breaking it explodes and notifies the dragon fight. */
@Mixin(EntityEnderCrystal.class)
public abstract class MixinEntityEnderCrystal implements EndCrystal {

    @Unique
    private static final int FUTUREOLD$SHOW_BOTTOM = 9;
    /** The beam target's x, y, z (10 to 12) and whether there is one (13). */
    @Unique
    private static final int FUTUREOLD$BEAM = 10;
    @Unique
    private static final int FUTUREOLD$HAS_BEAM = 13;

    @Unique
    private boolean futureold$invulnerable;

    @Unique
    private EntityEnderCrystal futureold$self() {
        return (EntityEnderCrystal) (Object) this;
    }

    @Inject(method = "entityInit", at = @At("RETURN"))
    private void futureold$data(CallbackInfo ci) {
        futureold$self().getDataWatcher()
            .addObject(FUTUREOLD$SHOW_BOTTOM, (byte) 1);
        for (int i = 0; i < 3; i++) {
            futureold$self().getDataWatcher()
                .addObject(FUTUREOLD$BEAM + i, 0);
        }
        futureold$self().getDataWatcher()
            .addObject(FUTUREOLD$HAS_BEAM, (byte) 0);
    }

    @Override
    public int[] futureold$getBeamTarget() {
        if (futureold$self().getDataWatcher()
            .getWatchableObjectByte(FUTUREOLD$HAS_BEAM) == 0) {
            return null;
        }
        int[] target = new int[3];
        for (int i = 0; i < 3; i++) {
            target[i] = futureold$self().getDataWatcher()
                .getWatchableObjectInt(FUTUREOLD$BEAM + i);
        }
        return target;
    }

    @Override
    public void futureold$setBeamTarget(int[] target) {
        if (target != null) {
            for (int i = 0; i < 3; i++) {
                futureold$self().getDataWatcher()
                    .updateObject(FUTUREOLD$BEAM + i, target[i]);
            }
        }
        futureold$self().getDataWatcher()
            .updateObject(FUTUREOLD$HAS_BEAM, (byte) (target != null ? 1 : 0));
    }

    @Override
    public boolean futureold$showsBottom() {
        return futureold$self().getDataWatcher()
            .getWatchableObjectByte(FUTUREOLD$SHOW_BOTTOM) != 0;
    }

    @Override
    public void futureold$setShowBottom(boolean show) {
        futureold$self().getDataWatcher()
            .updateObject(FUTUREOLD$SHOW_BOTTOM, (byte) (show ? 1 : 0));
    }

    @Override
    public void futureold$setPermanentlyInvulnerable(boolean invulnerable) {
        this.futureold$invulnerable = invulnerable;
    }

    /** shouldRenderAtSqrDistance: one that beams is drawn from far and out of sight (client). */
    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void futureold$beamSight(CallbackInfo ci) {
        EntityEnderCrystal crystal = futureold$self();
        if (crystal.worldObj.isRemote) {
            boolean beams = futureold$getBeamTarget() != null;
            crystal.ignoreFrustumCheck = beams;
            crystal.renderDistanceWeight = beams ? 16.0D : 1.0D;
        }
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void futureold$save(NBTTagCompound tag, CallbackInfo ci) {
        int[] beam = futureold$getBeamTarget();
        if (beam != null) {
            tag.setIntArray("beam_target", beam);
        }
        tag.setBoolean("ShowBottom", futureold$showsBottom());
        if (this.futureold$invulnerable) {
            tag.setBoolean("Invulnerable", true);
        }
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void futureold$load(NBTTagCompound tag, CallbackInfo ci) {
        int[] beam = tag.getIntArray("beam_target");
        futureold$setBeamTarget(beam.length == 3 ? beam : null);
        futureold$setShowBottom(!tag.hasKey("ShowBottom") || tag.getBoolean("ShowBottom"));
        this.futureold$invulnerable = tag.getBoolean("Invulnerable");
    }

    /** hurtServer. */
    @Inject(method = "attackEntityFrom", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        EntityEnderCrystal crystal = futureold$self();
        if (this.futureold$invulnerable || crystal.isEntityInvulnerable()) {
            cir.setReturnValue(false);
            return;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof EntityDragon) {
            cir.setReturnValue(false);
            return;
        }
        if (!crystal.isDead && !crystal.worldObj.isRemote) {
            crystal.setDead();
            if (!source.isExplosion()) {
                // at its feet (26.3's position): the top of what holds it, 1.7.10's posY
                crystal.worldObj.createExplosion(crystal, crystal.posX, crystal.posY, crystal.posZ, 6.0F, true);
            }
            DragonFight.onCrystalDestroyed(crystal);
        }
        cir.setReturnValue(true);
    }
}
