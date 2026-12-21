package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Raid;
import com.futureold.entity.RaidWitch;
import com.futureold.entity.Raider;

/** Makes the witch a raider: raid data, goals and healing raiders. */
@Mixin(EntityWitch.class)
public abstract class MixinEntityWitch extends EntityMob implements Raider, RaidWitch.Goals {

    @Unique
    private Raid futureold$raid;
    @Unique
    private int futureold$wave;
    @Unique
    private boolean futureold$canJoinRaid;
    @Unique
    private int futureold$ticksOutsideRaid;
    @Unique
    private boolean futureold$patrolLeader;
    @Unique
    private RaidWitch.HealRaiders futureold$healGoal;
    @Unique
    private RaidWitch.AttackPlayers futureold$attackPlayersGoal;

    public MixinEntityWitch(World world) {
        super(world);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$raiderGoals(World world, CallbackInfo ci) {
        EntityWitch self = (EntityWitch) (Object) this;
        this.futureold$healGoal = new RaidWitch.HealRaiders(self);
        this.futureold$attackPlayersGoal = new RaidWitch.AttackPlayers(self);
        RaidWitch.registerGoals(self, this.tasks, this.targetTasks, this.futureold$healGoal,
            this.futureold$attackPlayersGoal);
    }

    @Inject(method = "onLivingUpdate", at = @At("HEAD"))
    private void futureold$raiderStep(CallbackInfo ci) {
        if (!this.worldObj.isRemote && isEntityAlive()) {
            RaidWitch.aiStep((EntityWitch) (Object) this);
        }
    }

    /** Witch.aiStep: starting to drink a potion is heard. */
    @Inject(
        method = "onLivingUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/monster/EntityWitch;setAggressive(Z)V", ordinal = 1))
    private void futureold$drink(CallbackInfo ci) {
        RaidWitch.witchDrink((EntityWitch) (Object) this);
    }

    /** Witch.performRangedAttack: the throw is heard. */
    @Inject(
        method = "attackEntityWithRangedAttack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;spawnEntityInWorld(Lnet/minecraft/entity/Entity;)Z",
            shift = At.Shift.AFTER))
    private void futureold$throw(EntityLivingBase target, float power, CallbackInfo ci) {
        RaidWitch.witchThrow((EntityWitch) (Object) this);
    }

    @Inject(method = "attackEntityWithRangedAttack", at = @At("HEAD"), cancellable = true)
    private void futureold$healRaider(EntityLivingBase target, float power, CallbackInfo ci) {
        if (RaidWitch.throwAtRaider((EntityWitch) (Object) this, target)) {
            ci.cancel();
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        RaidWitch.die((EntityWitch) (Object) this, source);
        super.onDeath(source);
    }

    /** Raider.requiresCustomPersistence: not despawned in a raid. */
    @Override
    protected boolean canDespawn() {
        return this.futureold$raid == null && super.canDespawn();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        RaidWitch.save((EntityWitch) (Object) this, tag);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        RaidWitch.load((EntityWitch) (Object) this, tag);
    }

    // ------------------------------------------------------------------ Raider

    @Override
    public RaidWitch.HealRaiders futureold$heal() {
        return this.futureold$healGoal;
    }

    @Override
    public RaidWitch.AttackPlayers futureold$attackPlayers() {
        return this.futureold$attackPlayersGoal;
    }

    @Override
    public Raid getCurrentRaid() {
        return this.futureold$raid;
    }

    @Override
    public void setCurrentRaid(Raid raid) {
        this.futureold$raid = raid;
    }

    @Override
    public int getWave() {
        return this.futureold$wave;
    }

    @Override
    public void setWave(int wave) {
        this.futureold$wave = wave;
    }

    @Override
    public boolean canJoinRaid() {
        return this.futureold$canJoinRaid;
    }

    @Override
    public void setCanJoinRaid(boolean canJoinRaid) {
        this.futureold$canJoinRaid = canJoinRaid;
    }

    @Override
    public int getTicksOutsideRaid() {
        return this.futureold$ticksOutsideRaid;
    }

    @Override
    public void setTicksOutsideRaid(int ticks) {
        this.futureold$ticksOutsideRaid = ticks;
    }

    @Override
    public boolean isPatrolLeader() {
        return this.futureold$patrolLeader;
    }

    @Override
    public void setPatrolLeader(boolean leader) {
        this.futureold$patrolLeader = leader;
    }

    /** Witch.canBeLeader: never. */
    @Override
    public boolean canBeLeader() {
        return false;
    }

    @Override
    public int getNoActionTime() {
        return this.entityAge;
    }

    @Override
    public void setNoActionTime(int ticks) {
        this.entityAge = ticks;
    }

    /** Witch.applyRaidBuffs: none. */
    @Override
    public void applyRaidBuffs(int wave, boolean isCaptain) {}
}
