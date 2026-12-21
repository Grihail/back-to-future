package com.futureold.mixins.early;

import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Squids;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;

/** 26.3 squid on vanilla's: AI port goals, baby age, ink, sounds, water touch, loot. */
@Mixin(EntitySquid.class)
public abstract class MixinEntitySquid extends EntityWaterMob
    implements com.futureold.entity.ai.AiMob, Squids.Squid, Squids.Speeds, Squids.Sized {

    @Shadow
    private float rotationVelocity;

    @Shadow
    private float field_70871_bB;

    @Unique
    private MobAi futureold$ai;

    @Unique
    private double[] futureold$movement;

    @Unique
    private int futureold$age;

    @Unique
    private int futureold$forcedAge;

    public MixinEntitySquid(World world) {
        super(world);
    }

    private EntitySquid futureold$self() {
        return (EntitySquid) (Object) this;
    }

    /** Its size, its AI (AgeableWaterCreature: water costs nothing on a path), its goals. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$init(World world, CallbackInfo ci) {
        this.futureold$movement = new double[3];
        Squids.resize(futureold$self(), false);
        MobAi ai = new MobAi(this);
        ai.moveControl = new MoveControl(ai);
        ai.lookControl = new LookControl(ai);
        ai.navigation = new GroundPathNavigation(ai);
        ai.setPathfindingMalus(PathType.WATER, 0.0F);
        this.futureold$ai = ai;
        Squids.registerGoals(futureold$self(), ai);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(Squids.DATA_BABY, (byte) 0);
        this.dataWatcher.addObject(Squids.DATA_AGE_LOCKED, (byte) 0);
    }

    // ------------------------------------------------------------------ the AI

    @Override
    public MobAi ai() {
        return this.futureold$ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** Mob.serverAiStep (in place of 1.7.10's updateEntityActionState), after 1.7.10's despawning. */
    @Override
    protected void updateAITasks() {
        ++this.entityAge;
        despawnEntity();
        this.futureold$ai.serverAiStep(() -> {});
    }

    @Override
    public double[] futureold$movement() {
        return this.futureold$movement;
    }

    @Override
    public int futureold$noActionTime() {
        return this.entityAge;
    }

    @Override
    public boolean futureold$inWater() {
        return this.inWater;
    }

    @Override
    public float futureold$tentacleSpeed() {
        return this.rotationVelocity;
    }

    @Override
    public void futureold$setTentacleSpeed(float v) {
        this.rotationVelocity = v;
    }

    @Override
    public float futureold$rotateSpeed() {
        return this.field_70871_bB;
    }

    @Override
    public void futureold$setRotateSpeed(float v) {
        this.field_70871_bB = v;
    }

    @Override
    public void futureold$setSize(float width, float height) {
        setSize(width, height);
    }

    /** Squid.aiStep after LivingEntity's (in place of 1.7.10's, which gives it its random motion). */
    @Inject(
        method = "onLivingUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/EntityWaterMob;onLivingUpdate()V",
            shift = At.Shift.AFTER),
        cancellable = true)
    private void futureold$aiStep(CallbackInfo ci) {
        Squids.resize(futureold$self(), isChild());
        Squids.aiStep(futureold$self());
        ci.cancel();
    }

    /** travel: its motion, on the server (the client follows its positions); its movement makes vibrations. */
    @Inject(method = "moveEntityWithHeading", at = @At("HEAD"), cancellable = true)
    private void futureold$travel(float strafe, float forward, CallbackInfo ci) {
        ci.cancel();
        if (this.worldObj.isRemote) {
            return;
        }
        double x = this.posX, y = this.posY, z = this.posZ;
        moveEntity(this.motionX, this.motionY, this.motionZ);
        // MovementEmission.EVENTS (canTriggerWalking stays false: no step or swim sounds): Vibrations counts these
        double dx = this.posX - x, dy = this.posY - y, dz = this.posZ - z;
        this.distanceWalkedModified += (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.6F;
    }

    /** Squid.handleEntityEvent 19: the server's stroke ended. */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == Squids.STROKE_END) {
            ((EntitySquid) (Object) this).squidRotation = 0.0F;
        } else {
            super.handleHealthUpdate(id);
        }
    }

    // ------------------------------------------------------------------ water

    /** Entity.isInWater: wasTouchingWater, as handleWaterMovement finds it. */
    @Inject(method = "isInWater", at = @At("HEAD"), cancellable = true)
    private void futureold$isInWater(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(this.inWater);
    }

    /** In water if its box touches water, which 1.7.10's shrunken box misses for a baby. */
    @Override
    public boolean handleWaterMovement() {
        if (!com.futureold.entity.ai.Goals.touchesWater(this)) {
            return super.handleWaterMovement();
        }
        if (!this.inWater && this.ticksExisted > 0) {
            float f = net.minecraft.util.MathHelper.sqrt_double(
                this.motionX * this.motionX * 0.2D + this.motionY * this.motionY + this.motionZ * this.motionZ * 0.2D)
                * 0.2F;
            playSound(getSplashSound(), Math.min(f, 1.0F), 1.0F + (this.rand.nextFloat() - this.rand.nextFloat()) * 0.4F);
            float y = net.minecraft.util.MathHelper.floor_double(this.boundingBox.minY) + 1.0F;
            for (int i = 0; i < 1.0F + this.width * 20.0F; i++) {
                float dx = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                float dz = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                this.worldObj.spawnParticle("bubble", this.posX + dx, y, this.posZ + dz, this.motionX,
                    this.motionY - this.rand.nextFloat() * 0.2F, this.motionZ);
            }
            for (int i = 0; i < 1.0F + this.width * 20.0F; i++) {
                float dx = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                float dz = (this.rand.nextFloat() * 2.0F - 1.0F) * this.width;
                this.worldObj.spawnParticle("splash", this.posX + dx, y, this.posZ + dz, this.motionX, this.motionY,
                    this.motionZ);
            }
        }
        this.fallDistance = 0.0F;
        this.inWater = true;
        extinguish();
        return true;
    }

    /** AgeableWaterCreature.isPushedByFluid: false. */
    @Override
    public boolean isPushedByWater() {
        return false;
    }

    // ------------------------------------------------------------------ hurt, sounds, loot

    /** Squid.hurtServer: hurt with a mob it was hurt by, it squirts ink. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote && getAITarget() != null) {
            Squids.spawnInk(futureold$self());
        }
        return hurt;
    }

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Squids.sound(futureold$self(), "ambient"));
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Squids.sound(futureold$self(), "hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Squids.sound(futureold$self(), "death"));
    }

    @Inject(method = "dropFewItems", at = @At("HEAD"), cancellable = true)
    private void futureold$loot(boolean player, int looting, CallbackInfo ci) {
        Squids.dropLoot(futureold$self(), looting);
        ci.cancel();
    }

    // ------------------------------------------------------------------ its age

    @Override
    public boolean isChild() {
        return this.dataWatcher.getWatchableObjectByte(Squids.DATA_BABY) != 0;
    }

    @Override
    public float getEyeHeight() {
        return Squids.eyeHeight(futureold$self());
    }

    @Override
    public int futureold$age() {
        return this.futureold$age;
    }

    /** AgeableMob.setAge: crossing 0 tells the clients, and its size changes. */
    @Override
    public void futureold$setAge(int age) {
        int old = this.futureold$age;
        this.futureold$age = age;
        if (old < 0 != age < 0) {
            this.dataWatcher.updateObject(Squids.DATA_BABY, (byte) (age < 0 ? 1 : 0));
            Squids.resize(futureold$self(), age < 0);
        }
    }

    @Override
    public boolean futureold$isAgeLocked() {
        return this.dataWatcher.getWatchableObjectByte(Squids.DATA_AGE_LOCKED) != 0;
    }

    @Override
    public void futureold$setAgeLocked(boolean locked) {
        this.dataWatcher.updateObject(Squids.DATA_AGE_LOCKED, (byte) (locked ? 1 : 0));
    }

    @Override
    public boolean futureold$lockable() {
        return isChild();
    }

    /** AgeableMob.setAgeLockedData: the lock turned, growing up from a newborn's age. */
    @Override
    public void futureold$lockAge(boolean locked) {
        futureold$setAgeLocked(locked);
        futureold$setAge(Squids.BABY_START_AGE);
    }

    // ------------------------------------------------------------------ spawning, saving

    /** Squid.finalizeSpawn: AgeableMobGroupData(0.05). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        return Squids.finalizeSpawn(futureold$self(), super.onSpawnWithEgg(data));
    }

    @Inject(method = "getCanSpawnHere", at = @At("HEAD"), cancellable = true)
    private void futureold$spawnRules(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Squids.canSpawnHere(futureold$self()));
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        Squids.write(futureold$self(), this.futureold$forcedAge, tag);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        Squids.read(futureold$self(), tag);
        this.futureold$forcedAge = tag.getInteger("ForcedAge");
    }
}
