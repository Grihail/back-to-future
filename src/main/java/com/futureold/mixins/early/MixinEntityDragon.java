package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.DragonAi;
import com.futureold.entity.DragonFight;

/** Runs the dragon on 26.3's phase AI and saves and syncs its phase. */
@Mixin(EntityDragon.class)
public abstract class MixinEntityDragon extends EntityLiving implements DragonAi.Holder {

    @Unique
    private DragonAi futureold$ai;

    protected MixinEntityDragon(World world) {
        super(world);
    }

    @Shadow
    protected abstract boolean func_82195_e(DamageSource source, float damage);

    @Override
    public DragonAi futureold$ai() {
        if (this.futureold$ai == null) {
            this.futureold$ai = new DragonAi((EntityDragon) (Object) this);
        }
        return this.futureold$ai;
    }

    @Override
    public boolean futureold$reallyHurt(DamageSource source, float damage) {
        return func_82195_e(source, damage);
    }

    @Inject(method = "entityInit", at = @At("TAIL"))
    private void futureold$phaseData(CallbackInfo ci) {
        this.dataWatcher.addObject(DragonAi.DATA_PHASE, DragonAi.HOLDING_PATTERN);
    }

    /** aiStep: the client's interpolation (1.7.10's), then 26.3's AI. */
    @Inject(method = "onLivingUpdate", at = @At("HEAD"), cancellable = true)
    private void futureold$aiStep(CallbackInfo ci) {
        ci.cancel();
        if (this.worldObj.isRemote && getHealth() > 0.0F && this.newPosRotationIncrements > 0) {
            double x = this.posX + (this.newPosX - this.posX) / this.newPosRotationIncrements;
            double y = this.posY + (this.newPosY - this.posY) / this.newPosRotationIncrements;
            double z = this.posZ + (this.newPosZ - this.posZ) / this.newPosRotationIncrements;
            double yaw = MathHelper.wrapAngleTo180_double(this.newRotationYaw - this.rotationYaw);
            this.rotationYaw = (float) (this.rotationYaw + yaw / this.newPosRotationIncrements);
            this.rotationPitch = (float) (this.rotationPitch
                + (this.newRotationPitch - this.rotationPitch) / this.newPosRotationIncrements);
            this.newPosRotationIncrements--;
            setPosition(x, y, z);
            setRotation(this.rotationYaw, this.rotationPitch);
        }
        futureold$ai().aiStep();
    }

    /** EnderDragon.hurt(part, source, damage). */
    @Inject(method = "attackEntityFromPart", at = @At("HEAD"), cancellable = true)
    private void futureold$hurtPart(EntityDragonPart part, DamageSource source, float damage,
        CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(futureold$ai().hurt(part, source, damage));
    }

    /** hurtServer: as the body. */
    @Inject(method = "attackEntityFrom", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(
            !this.worldObj.isRemote
                && futureold$ai().hurt(((EntityDragon) (Object) this).dragonPartBody, source, damage));
    }

    /** handleKillingBlow: flying, to the portal to die there. */
    @Override
    public void onDeath(DamageSource source) {
        if (!this.worldObj.isRemote && futureold$ai().handleKillingBlow()) {
            return;
        }
        super.onDeath(source);
    }

    /** None while it sits. */
    @Override
    public void knockBack(Entity attacker, float strength, double x, double z) {
        if (!futureold$ai().isSitting()) {
            super.knockBack(attacker, strength, x, z);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("DragonPhase", futureold$ai().phase().id());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("DragonPhase")) {
            futureold$ai().setPhase(tag.getInteger("DragonPhase"));
        }
    }

    /** EnderDragon.tickDeath (entity/DragonFight). */
    @Inject(method = "onDeathUpdate", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfo ci) {
        DragonFight.tickDeath((EntityDragon) (Object) this);
        ci.cancel();
    }
}
