package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.EntityAITempt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Chickens;
import com.futureold.entity.ai.TemptAny;

/** 26.3 chicken on vanilla's: variants, sounds, food, size and eggs. */
@Mixin(EntityChicken.class)
public abstract class MixinEntityChicken {

    private EntityChicken futureold$self() {
        return (EntityChicken) (Object) this;
    }

    /** defineSynchedData, the size; TemptGoal of chicken_food in place of 1.7.10's of wheat seeds (same priority). */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$init(World world, CallbackInfo ci) {
        EntityChicken self = futureold$self();
        Chickens.defineData(self);
        Chickens.resize(self, false);
        for (Object o : self.tasks.taskEntries) {
            EntityAITasks.EntityAITaskEntry entry = (EntityAITasks.EntityAITaskEntry) o;
            if (entry.action instanceof EntityAITempt) {
                entry.action = new TemptAny(self, 1.0D, Chickens.FOOD);
            }
        }
    }

    /** aiStep's egg: the variant's (gameplay/chicken_lay), with its sound and vibration (Chickens.layEgg). */
    @Redirect(
        method = "onLivingUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/EntityChicken;dropItem(Lnet/minecraft/item/Item;I)Lnet/minecraft/entity/item/EntityItem;"))
    private EntityItem futureold$layEgg(EntityChicken self, Item item, int count) {
        Chickens.layEgg(self);
        return null;
    }

    /** 1.7.10's mob.chicken.plop: Chickens.layEgg plays 26.3's entity.chicken.egg. */
    @Redirect(
        method = "onLivingUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/EntityChicken;playSound(Ljava/lang/String;FF)V"))
    private void futureold$noPlop(EntityChicken self, String sound, float volume, float pitch) {}

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Chickens.sound(futureold$self(), "ambient"));
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Chickens.sound(futureold$self(), "hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Chickens.sound(futureold$self(), "death"));
    }

    @Inject(method = "func_145780_a", at = @At("HEAD"), cancellable = true)
    private void futureold$step(int x, int y, int z, Block block, CallbackInfo ci) {
        Chickens.step(futureold$self());
        ci.cancel();
    }

    @Inject(method = "dropFewItems", at = @At("HEAD"), cancellable = true)
    private void futureold$loot(boolean player, int looting, CallbackInfo ci) {
        Chickens.dropLoot(futureold$self(), looting);
        ci.cancel();
    }

    @Inject(method = "isBreedingItem", at = @At("HEAD"), cancellable = true)
    private void futureold$food(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(stack != null && Chickens.isFood(stack));
    }

    /** getBreedOffspring: a parent's variant (also the chick of a spawn egg used on it, ItemModSpawnEgg.OnMob). */
    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityChicken;",
        at = @At("RETURN"))
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityChicken> cir) {
        if (cir.getReturnValue() != null) {
            Chickens.bred(futureold$self(), partner, cir.getReturnValue());
        }
    }

    @Inject(method = "canDespawn", at = @At("HEAD"), cancellable = true)
    private void futureold$despawn(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(futureold$self().func_152116_bZ());
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void futureold$write(NBTTagCompound tag, CallbackInfo ci) {
        Chickens.write(futureold$self(), futureold$self().timeUntilNextEgg, tag);
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        EntityChicken self = futureold$self();
        if (tag.hasKey("EggLayTime")) {
            self.timeUntilNextEgg = tag.getInteger("EggLayTime");
        }
        Chickens.read(self, tag);
    }
}
