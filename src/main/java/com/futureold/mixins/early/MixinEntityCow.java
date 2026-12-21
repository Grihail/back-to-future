package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.Cows;

/** Cow variants, sounds, 26.3 size and adult-only milking on vanilla's cow (logic in entity/Cows). */
@Mixin(EntityCow.class)
public abstract class MixinEntityCow extends EntityAnimal {

    public MixinEntityCow(World world) {
        super(world);
    }

    private EntityCow futureold$self() {
        return (EntityCow) (Object) this;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$size(World world, CallbackInfo ci) {
        Cows.resize(futureold$self(), false);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        Cows.defineData(futureold$self());
    }

    @Inject(method = "getLivingSound", at = @At("HEAD"), cancellable = true)
    private void futureold$ambient(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Cows.sound(futureold$self(), "ambient"));
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void futureold$hurt(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Cows.sound(futureold$self(), "hurt"));
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void futureold$death(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Cows.sound(futureold$self(), "death"));
    }

    @Inject(method = "func_145780_a", at = @At("HEAD"), cancellable = true)
    private void futureold$step(int x, int y, int z, Block block, CallbackInfo ci) {
        Cows.step(futureold$self());
        ci.cancel();
    }

    /** AbstractCow.mobInteract's bucket (1.7.10 milked calves, and gave nothing in creative mode, silently). */
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void futureold$milk(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held != null && held.getItem() == Items.bucket) {
            cir.setReturnValue(Cows.milk(futureold$self(), player, held));
        }
    }

    /** Cow.getBreedOffspring: a parent's variant (also the calf of a spawn egg used on it, ItemModSpawnEgg.OnMob). */
    @Inject(
        method = "createChild(Lnet/minecraft/entity/EntityAgeable;)Lnet/minecraft/entity/passive/EntityCow;",
        at = @At("RETURN"))
    private void futureold$child(EntityAgeable partner, CallbackInfoReturnable<EntityCow> cir) {
        if (cir.getReturnValue() != null && !((Object) this instanceof EntityMooshroom)) {
            Cows.bred(futureold$self(), partner, cir.getReturnValue());
        }
    }

    /** A cow's variant and sounds (a mooshroom saves its own, Mooshrooms.write). */
    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (!((Object) this instanceof EntityMooshroom)) {
            Cows.write(futureold$self(), tag);
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (!((Object) this instanceof EntityMooshroom)) {
            Cows.read(futureold$self(), tag);
        }
    }
}
