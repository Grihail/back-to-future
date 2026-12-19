package com.futureold.mixins.early.command;

import net.minecraft.command.server.CommandTeleport;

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

/** /tp x y z: the y typed and the y told are 26.3's (command/Coords, compat/Height.shift). */
@Mixin(CommandTeleport.class)
public abstract class MixinCommandTeleportY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandTeleport;func_110665_a(Lnet/minecraft/command/ICommandSender;DLjava/lang/String;II)D"))
    private double futureold$y(ICommandSender sender, double base, String arg, int min, int max, Operation<Double> original,
        @Local(ordinal = 0) EntityPlayerMP player) {
        return Coords.y(player.worldObj, original.call(sender, base, arg, min, max), arg);
    }

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandTeleport;func_152373_a(Lnet/minecraft/command/ICommandSender;Lnet/minecraft/command/ICommand;Ljava/lang/String;[Ljava/lang/Object;)V", ordinal = 2))
    private void futureold$told(ICommandSender sender, ICommand command, String key, Object[] args, Operation<Void> original,
        @Local(ordinal = 0) EntityPlayerMP player) {
        if (args.length == 4 && args[2] instanceof Double y) {
            args[2] = Height.to26(player.worldObj, (double) y);
        }
        original.call(sender, command, key, args);
    }
}
