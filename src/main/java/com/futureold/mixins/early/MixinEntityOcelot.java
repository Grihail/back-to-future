package com.futureold.mixins.early;


import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Ocelots;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MobAi;

/** 26.3 ocelot on vanilla's: AI port goals, trusting instead of taming, size and sounds. */
@Mixin(EntityOcelot.class)
public abstract class MixinEntityOcelot extends EntityTameable implements AiMob, Ocelots.Ocelot {

    @Unique
    private MobAi futureold$ai;

    @Unique
    private Goals.Tempt futureold$temptGoal;

    @Unique
    private Goals.AvoidEntity futureold$avoidPlayersGoal;

    public MixinEntityOcelot(World world) {
        super(world);
    }

    @Unique
    private EntityOcelot futureold$self() {
        return (EntityOcelot) (Object) this;
    }

    /** 26.3's size (0.6 by 0.7), its AI and goals; 1.7.10's tasks go. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$init(World world, CallbackInfo ci) {
        setSize(Ocelots.WIDTH, Ocelots.HEIGHT);
        setScaleForAge(isChild());
        this.tasks.taskEntries.clear();
        this.targetTasks.taskEntries.clear();
        Goals.Tempt[] tempt = new Goals.Tempt[1];
        this.futureold$ai = Ocelots.createAi(futureold$self(), this, tempt);
        this.futureold$temptGoal = tempt[0];
        futureold$reassessTrustingGoals();
    }

    @Inject(method = "entityInit", at = @At("RETURN"))
    private void futureold$data(CallbackInfo ci) {
        this.dataWatcher.addObject(Ocelots.DATA_TRUSTING, (byte) 0);
    }

    // ------------------------------------------------------------------ the AI

    @Override
    public MobAi ai() {
        return this.futureold$ai;
    }

    @Override
    public MobAi futureold$ai() {
        return this.futureold$ai;
    }

    @Override
    public boolean futureold$tempted() {
        return this.futureold$temptGoal != null && this.futureold$temptGoal.isRunning();
    }

    /** reassessTrustingGoals: it avoids players (priority 4) while it does not trust. */
    @Override
    public void futureold$reassessTrustingGoals() {
        if (this.futureold$ai == null) {
            return;
        }
        if (this.futureold$avoidPlayersGoal == null) {
            this.futureold$avoidPlayersGoal = Ocelots.avoidPlayersGoal(futureold$self(), this.futureold$ai);
        }
        this.futureold$ai.goalSelector.removeGoal(this.futureold$avoidPlayersGoal);
        if (!Ocelots.isTrusting(futureold$self())) {
            this.futureold$ai.goalSelector.addGoal(4, this.futureold$avoidPlayersGoal);
        }
    }

    /** Mob.serverAiStep (in place of 1.7.10's tasks and updateAITick), Animal's: no love but at age 0. */
    @Override
    protected void updateAITasks() {
        ++this.entityAge;
        despawnEntity();
        if (getGrowingAge() != 0) {
            resetInLove();
        }
        this.futureold$ai.serverAiStep(() -> Ocelots.customServerAiStep(futureold$self(), this.futureold$ai));
        this.isJumping = this.futureold$ai.jumping;
    }

    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return Ocelots.walkTargetValue(futureold$self(), x, y, z);
    }

    /** removeWhenFarAway: a stray that does not trust goes after 2 minutes. */
    @Inject(method = "canDespawn", at = @At("HEAD"), cancellable = true)
    private void futureold$despawn(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(!Ocelots.isTrusting(futureold$self()) && this.ticksExisted > 2400);
    }

    // ------------------------------------------------------------------ interaction, breeding

    /** Ocelot.mobInteract: trusting, not taming; else Animal's (1.7.10's tamed branch has nothing to act on). */
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$interact(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (Ocelots.interact(futureold$self(), player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isBreedingItem", at = @At("HEAD"), cancellable = true)
    private void futureold$food(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Ocelots.isFood(stack));
    }

    @Inject(method = "canMateWith", at = @At("HEAD"), cancellable = true)
    private void futureold$canMate(EntityAnimal partner, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(Ocelots.canMateWith(futureold$self(), partner));
    }

    /** getBreedOffspring: a plain ocelot. */
    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityOcelot;",
        at = @At("HEAD"),
        cancellable = true)
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityOcelot> cir) {
        cir.setReturnValue(new EntityOcelot(this.worldObj));
    }

    /** finalizeSpawn: no litter of two kittens 1 time in 7 (26.3's kittens are its group's, AgeableMobGroupData). */
    @Inject(method = "onSpawnWithEgg", at = @At("HEAD"), cancellable = true)
    private void futureold$noLitter(net.minecraft.entity.IEntityLivingData data,
        CallbackInfoReturnable<net.minecraft.entity.IEntityLivingData> cir) {
        cir.setReturnValue(super.onSpawnWithEgg(data));
    }

    // ------------------------------------------------------------------ sounds, size

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Ocelots.sound("ambient"));
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Ocelots.sound("hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Ocelots.sound("death"));
    }

    /** Mob's volume (1.7.10's ocelot had 0.4). */
    @Inject(method = "getSoundVolume", at = @At("HEAD"), cancellable = true)
    private void futureold$volume(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(1.0F);
    }

    /** getAmbientSoundInterval. */
    @Override
    public int getTalkInterval() {
        return 900;
    }

    @Override
    public float getEyeHeight() {
        return Ocelots.eyeHeight(futureold$self());
    }

    // ------------------------------------------------------------------ saving

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void futureold$write(NBTTagCompound tag, CallbackInfo ci) {
        Ocelots.write(futureold$self(), tag);
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        Ocelots.read(futureold$self(), tag);
    }
}
