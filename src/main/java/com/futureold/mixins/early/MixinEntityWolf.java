package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.FutureOld;
import com.futureold.entity.WolfArmor;
import com.futureold.entity.Wolves;

/** Wolf armor, variants, sound variants and the collar dyed by any dye on vanilla's wolf. */
@Mixin(EntityWolf.class)
public abstract class MixinEntityWolf {

    private EntityWolf futureold$self() {
        return (EntityWolf) (Object) this;
    }

    @Inject(method = "entityInit", at = @At("RETURN"))
    private void futureold$data(CallbackInfo ci) {
        futureold$self().getDataWatcher()
            .addObjectByDataType(WolfArmor.DATA, 5);
        Wolves.defineData(futureold$self());
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void futureold$write(NBTTagCompound tag, CallbackInfo ci) {
        ItemStack armor = WolfArmor.get(futureold$self());
        if (armor != null) {
            tag.setTag("body_armor_item", armor.writeToNBT(new NBTTagCompound()));
        }
        Wolves.write(futureold$self(), tag);
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void futureold$read(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("body_armor_item")) {
            WolfArmor.set(futureold$self(), ItemStack.loadItemStackFromNBT(tag.getCompoundTag("body_armor_item")));
        }
        Wolves.read(futureold$self(), tag);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$dyeCollar(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (Wolves.dyeCollar(futureold$self(), player)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Wolves.ambient(futureold$self()));
    }

    /** getHurtSound: the armor's damage when it took the hurt, else its set's. */
    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(
            WolfArmor.tookHurt(futureold$self()) ? FutureOld.MOD_ID + ":item.wolf_armor.damage"
                : Wolves.sound(futureold$self(), "hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Wolves.sound(futureold$self(), "death"));
    }

    @Inject(method = "func_145780_a", at = @At("HEAD"), cancellable = true)
    private void futureold$step(int x, int y, int z, Block block, CallbackInfo ci) {
        Wolves.step(futureold$self());
        ci.cancel();
    }

    /** getBreedOffspring: a parent's variant (also the pup of a spawn egg used on it, ItemModSpawnEgg.OnMob). */
    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityWolf;",
        at = @At("RETURN"))
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityWolf> cir) {
        if (cir.getReturnValue() != null) {
            Wolves.bred(futureold$self(), partner, cir.getReturnValue());
        }
    }
}
