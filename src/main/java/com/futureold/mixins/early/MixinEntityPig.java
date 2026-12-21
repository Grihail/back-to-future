package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Pigs;

/** 26.3 pig: variant and sound variant in its watcher and save, its sounds, a piglet's variant. */
@Mixin(EntityPig.class)
public abstract class MixinEntityPig {

    /** Whether the player's item is about to make it fall in love (Animal.mobInteract's playEatingSound). */
    @Unique
    private boolean futureold$feeding;

    private EntityPig futureold$self() {
        return (EntityPig) (Object) this;
    }

    @Inject(method = "entityInit", at = @At("RETURN"))
    private void futureold$data(CallbackInfo ci) {
        Pigs.defineData(futureold$self());
    }

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Pigs.sound(futureold$self(), "ambient"));
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Pigs.sound(futureold$self(), "hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Pigs.sound(futureold$self(), "death"));
    }

    @Inject(method = "func_145780_a", at = @At("HEAD"), cancellable = true)
    private void futureold$step(int x, int y, int z, Block block, CallbackInfo ci) {
        Pigs.step(futureold$self());
        ci.cancel();
    }

    /** EntityAnimal.interact's breeding: an adult not in love yet, given its food. */
    @Inject(method = "interact", at = @At("HEAD"))
    private void futureold$beforeFeed(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        EntityPig self = futureold$self();
        this.futureold$feeding = !self.worldObj.isRemote && self.getGrowingAge() == 0
            && !self.isInLove()
            && self.isBreedingItem(player.getCurrentEquippedItem());
    }

    @Inject(method = "interact", at = @At("RETURN"))
    private void futureold$fed(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (this.futureold$feeding && futureold$self().isInLove()) {
            Pigs.eat(futureold$self());
        }
        this.futureold$feeding = false;
    }

    /** getBreedOffspring: a parent's variant (also the piglet of a spawn egg used on it, ItemModSpawnEgg.OnMob). */
    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityPig;",
        at = @At("RETURN"))
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityPig> cir) {
        if (cir.getReturnValue() != null) {
            Pigs.bred(futureold$self(), partner, cir.getReturnValue());
        }
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void futureold$write(NBTTagCompound tag, CallbackInfo ci) {
        Pigs.write(futureold$self(), tag);
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        Pigs.read(futureold$self(), tag);
    }
}
