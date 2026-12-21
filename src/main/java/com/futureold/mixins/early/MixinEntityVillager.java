package com.futureold.mixins.early;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.village.MerchantRecipeList;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;
import com.futureold.entity.Villagers;
import com.futureold.trade.Merchant;
import com.futureold.trade.MerchantOffer;
import com.futureold.trade.MerchantOffers;

/** 26.3 villager data, trading, saving, sounds and gossip on vanilla villagers. */
@Mixin(EntityVillager.class)
public abstract class MixinEntityVillager extends EntityAgeable implements Villagers.Holder, Merchant,
    com.futureold.entity.ai.AiMob, com.futureold.entity.ai.brain.BrainMob,
    com.futureold.entity.ai.brain.Sensor.ItemWanter {

    @Shadow
    private MerchantRecipeList buyingList;

    @Shadow
    protected abstract void updateAITick();

    @Unique
    private final Villagers.State futureold$state = new Villagers.State();

    @Unique
    private com.futureold.entity.ai.MobAi futureold$ai;

    public MixinEntityVillager(World world) {
        super(world);
    }

    @Unique
    private EntityVillager futureold$self() {
        return (EntityVillager) (Object) this;
    }

    @Override
    public Villagers.State futureold$state() {
        return this.futureold$state;
    }

    /** Sets up the ported AI and navigation. */
    @Inject(method = "<init>(Lnet/minecraft/world/World;I)V", at = @At("RETURN"))
    private void futureold$init(World world, int profession, CallbackInfo ci) {
        com.futureold.entity.ai.MobAi ai = new com.futureold.entity.ai.MobAi(this);
        ai.moveControl = new com.futureold.entity.ai.MoveControl(ai);
        ai.lookControl = new com.futureold.entity.ai.LookControl(ai);
        com.futureold.entity.ai.GroundPathNavigation nav = new com.futureold.entity.ai.GroundPathNavigation(ai);
        nav.setCanOpenDoors(true);
        nav.setCanFloat(true);
        nav.setRequiredPathLength(48.0F);
        ai.navigation = nav;
        ai.setPathfindingMalus(com.futureold.entity.ai.PathType.FIRE_IN_NEIGHBOR, 16.0F);
        ai.setPathfindingMalus(com.futureold.entity.ai.PathType.FIRE, -1.0F);
        this.futureold$ai = ai;
    }

    @Override
    public com.futureold.entity.ai.MobAi ai() {
        return this.futureold$ai;
    }

    @Override
    public com.futureold.entity.ai.brain.Brain<?> getBrain() {
        return Villagers.brain(futureold$self());
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return Villagers.wantsToPickUp(futureold$self(), stack);
    }

    /** Lets it pick up items into its own inventory. */
    @Override
    public boolean picksUpLoot() {
        return true;
    }

    /** Runs the brain instead of 1.7.10's tasks; doesn't move while asleep. */
    @Override
    protected void updateAITasks() {
        if (Villagers.foreign(this)) {
            super.updateAITasks();
            return;
        }
        ++this.entityAge;
        despawnEntity();
        this.futureold$ai.serverAiStep(() -> Villagers.serverAiStep(futureold$self()));
        this.isJumping = this.futureold$ai.jumping;
        updateAITick();
        detachHome();
        if (Villagers.isSleeping(this)) {
            this.moveForward = 0.0F;
            this.moveStrafing = 0.0F;
            this.isJumping = false;
        }
    }

    /** hurtServer: it wakes; what hurt it is remembered (the hurt-by sensor). */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote && !Villagers.foreign(this) && Villagers.isSleeping(this)) {
            Villagers.stopSleeping(futureold$self());
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote && !Villagers.foreign(this)) {
            this.futureold$ai.hurtBy(source);
        }
        return hurt;
    }

    @Inject(method = "entityInit", at = @At("TAIL"))
    private void futureold$entityInit(CallbackInfo ci) {
        Villagers.entityInit(futureold$self());
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$interact(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (!Villagers.foreign(this)) {
            cir.setReturnValue(Villagers.interact(futureold$self(), player) || super.interact(player));
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        Villagers.onUpdate(futureold$self());
    }

    @Inject(method = "writeEntityToNBT", at = @At("TAIL"))
    private void futureold$write(NBTTagCompound tag, CallbackInfo ci) {
        if (!Villagers.foreign(this)) {
            Villagers.write(futureold$self(), tag);
        }
    }

    @Inject(method = "readEntityFromNBT", at = @At("TAIL"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        Villagers.read(futureold$self(), tag);
        if (!Villagers.foreign(this)) {
            // 1.7.10's trades read from 26.3's are not its own
            this.buyingList = null;
        }
    }

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambientSound(CallbackInfoReturnable<String> cir) {
        if (!Villagers.foreign(this)) {
            cir.setReturnValue(Villagers.ambientSound(futureold$self()));
        }
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurtSound(CallbackInfoReturnable<String> cir) {
        if (!Villagers.foreign(this)) {
            cir.setReturnValue(FutureOld.MOD_ID + ":entity.villager.hurt");
        }
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$deathSound(CallbackInfoReturnable<String> cir) {
        if (!Villagers.foreign(this)) {
            cir.setReturnValue(FutureOld.MOD_ID + ":entity.villager.death");
        }
    }

    /** setLastHurtByMob: 26.3's gossip and angry particles (not 1.7.10's as well, which come only in a village). */
    @Inject(method = "setRevengeTarget", at = @At("HEAD"))
    private void futureold$hurtBy(EntityLivingBase attacker, CallbackInfo ci) {
        if (!Villagers.foreign(this)) {
            Villagers.hurtBy(futureold$self(), attacker);
        }
    }

    @Redirect(
        method = "setRevengeTarget",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;setEntityState(Lnet/minecraft/entity/Entity;B)V"))
    private void futureold$noVanillaAnger(World world, net.minecraft.entity.Entity e, byte state) {
        if (Villagers.foreign(this)) {
            world.setEntityState(e, state);
        }
    }

    @Inject(method = "onDeath", at = @At("HEAD"))
    private void futureold$onDeath(DamageSource source, CallbackInfo ci) {
        if (!Villagers.foreign(this)) {
            Villagers.onDeath(futureold$self(), source);
        }
    }

    @Inject(method = "onSpawnWithEgg", at = @At("RETURN"))
    private void futureold$onSpawnWithEgg(IEntityLivingData data, CallbackInfoReturnable<IEntityLivingData> cir) {
        Villagers.onSpawnWithEgg(futureold$self());
    }

    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityVillager;",
        at = @At("RETURN"))
    private void futureold$breed(EntityAgeable partner, CallbackInfoReturnable<EntityVillager> cir) {
        if (partner instanceof EntityVillager && cir.getReturnValue() != null) {
            Villagers.breed(futureold$self(), (EntityVillager) partner, cir.getReturnValue());
        }
    }

    @Override
    public void onStruckByLightning(EntityLightningBolt bolt) {
        if (Villagers.foreign(this) || !Villagers.struckByLightning(futureold$self())) {
            super.onStruckByLightning(bolt);
        }
    }

    /** getTypeName: its profession's (a custom name first). */
    @Override
    public String getCommandSenderName() {
        if (!hasCustomNameTag() && !Villagers.foreign(this)) {
            return Villagers.typeName(this);
        }
        return super.getCommandSenderName();
    }

    // ------------------------------------------------------------------ Merchant

    @Override
    public EntityPlayer getTradingPlayer() {
        return futureold$self().getCustomer();
    }

    @Override
    public void setTradingPlayer(EntityPlayer player) {
        Villagers.setTradingPlayer(futureold$self(), player);
    }

    @Override
    public MerchantOffers getOffers() {
        return Villagers.getOffers(futureold$self());
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        Villagers.notifyTrade(futureold$self(), offer);
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        Villagers.notifyTradeUpdated(this, stack, "entity.villager.yes", "entity.villager.no");
    }

    @Override
    public int getVillagerXp() {
        return Villagers.getVillagerXp(futureold$self());
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return true;
    }

    @Override
    public boolean canRestock() {
        return true;
    }

    @Override
    public String getNotifyTradeSound() {
        return FutureOld.MOD_ID + ":entity.villager.yes";
    }

    @Override
    public boolean isClientSide() {
        return this.worldObj.isRemote;
    }

    @Override
    public boolean stillValid(EntityPlayer player) {
        return Villagers.stillValid(this, getTradingPlayer(), player);
    }
}
