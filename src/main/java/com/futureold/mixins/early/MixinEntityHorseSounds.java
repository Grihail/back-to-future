package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.VanillaSounds;

/** 26.3 horse sounds: foals, mules, chests, jumps, eating, zombie horse anger. */
@Mixin(EntityHorse.class)
public abstract class MixinEntityHorseSounds implements VanillaSounds.Gallop {

    @Shadow
    private int field_110285_bP;

    @Override
    public int futureold$gallop() {
        return this.field_110285_bP;
    }

    @Override
    public void futureold$setGallop(int n) {
        this.field_110285_bP = n;
    }

    private EntityHorse futureold$self() {
        return (EntityHorse) (Object) this;
    }

    @Inject(method = "getAngrySoundName", at = @At("RETURN"), cancellable = true)
    private void futureold$angry(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(VanillaSounds.horseAngry(futureold$self(), cir.getReturnValue()));
    }

    @ModifyArg(
        method = { "fall", "func_145780_a", "interact", "moveEntityWithHeading" },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/passive/EntityHorse;playSound(Ljava/lang/String;FF)V"),
        index = 0)
    private String futureold$named(String name) {
        return VanillaSounds.horseSound(futureold$self(), name);
    }

    @Redirect(
        method = "func_110266_cB",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;playSoundAtEntity(Lnet/minecraft/entity/Entity;Ljava/lang/String;FF)V"))
    private void futureold$eat(World world, Entity self, String name, float volume, float pitch) {
        String sound = VanillaSounds.horseEat(futureold$self());
        if (sound != null) {
            world.playSoundAtEntity(self, sound, volume, pitch);
        }
    }
}
