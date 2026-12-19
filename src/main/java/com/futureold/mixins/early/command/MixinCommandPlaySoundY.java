package com.futureold.mixins.early.command;

import net.minecraft.command.CommandPlaySound;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.futureold.command.Coords;
import com.futureold.compat.Height;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

/** /playsound ... x y z: the y typed is 26.3's (command/Coords, compat/Height.shift). */
@Mixin(CommandPlaySound.class)
public abstract class MixinCommandPlaySoundY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/CommandPlaySound;func_110665_a(Lnet/minecraft/command/ICommandSender;DLjava/lang/String;II)D"))
    private double futureold$y(ICommandSender sender, double base, String arg, int min, int max, Operation<Double> original,
        @Local(ordinal = 0) EntityPlayerMP player) {
        return Coords.y(player.worldObj, original.call(sender, base, arg, min, max), arg);
    }
}
