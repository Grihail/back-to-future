package com.futureold.mixins.early.command;

import net.minecraft.command.server.CommandSetBlock;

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

/** /setblock x y z: the y typed is 26.3's (command/Coords, compat/Height.shift). */
@Mixin(CommandSetBlock.class)
public abstract class MixinCommandSetBlockY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandSetBlock;func_110666_a(Lnet/minecraft/command/ICommandSender;DLjava/lang/String;)D", ordinal = 1))
    private double futureold$y(ICommandSender sender, double base, String arg, Operation<Double> original) {
        return Coords.y(sender.getEntityWorld(), original.call(sender, base, arg), arg);
    }
}
