package com.futureold.mixins.early.command;

import net.minecraft.command.server.CommandTestForBlock;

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

/** /testforblock x y z: the y typed and the y its failures tell are 26.3's (command/Coords, compat/Height.shift). */
@Mixin(CommandTestForBlock.class)
public abstract class MixinCommandTestForBlockY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandTestForBlock;func_110666_a(Lnet/minecraft/command/ICommandSender;DLjava/lang/String;)D", ordinal = 1))
    private double futureold$y(ICommandSender sender, double base, String arg, Operation<Double> original) {
        return Coords.y(sender.getEntityWorld(), original.call(sender, base, arg), arg);
    }

    /** commands.testforblock.failed.*: x, y, z first. */
    @org.spongepowered.asm.mixin.injection.ModifyArg(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/CommandException;<init>(Ljava/lang/String;[Ljava/lang/Object;)V"),
        index = 1,
        require = 0)
    private Object[] futureold$told(Object[] args, @Local(argsOnly = true) ICommandSender sender) {
        if (args.length >= 3 && args[0] instanceof Integer && args[1] instanceof Integer y && args[2] instanceof Integer) {
            args[1] = Height.to26(sender.getEntityWorld(), (int) y);
        }
        return args;
    }
}
