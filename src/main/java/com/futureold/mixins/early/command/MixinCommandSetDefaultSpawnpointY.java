package com.futureold.mixins.early.command;

import net.minecraft.command.server.CommandSetDefaultSpawnpoint;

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

/**
 * /setworldspawn [x y z]: the y typed, from the world's bottom to its top (1.7.10's 0…256), and the y told are
 * 26.3's (command/Coords, compat/Height.shift).
 */
@Mixin(CommandSetDefaultSpawnpoint.class)
public abstract class MixinCommandSetDefaultSpawnpointY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandSetDefaultSpawnpoint;parseIntBounded(Lnet/minecraft/command/ICommandSender;Ljava/lang/String;II)I", ordinal = 1))
    private int futureold$y(ICommandSender sender, String arg, int min, int max, Operation<Integer> original) {
        World world = sender.getEntityWorld();
        int bottom = Height.to26(world, Height.minY(world)), top = Height.to26(world, Height.maxY(world) + 1);
        return Coords.y(world, original.call(sender, arg, bottom, top));
    }

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/server/CommandSetDefaultSpawnpoint;func_152373_a(Lnet/minecraft/command/ICommandSender;Lnet/minecraft/command/ICommand;Ljava/lang/String;[Ljava/lang/Object;)V"))
    private void futureold$told(ICommandSender sender, ICommand command, String key, Object[] args, Operation<Void> original) {
        if (args.length > 1 && args[1] instanceof Integer y) {
            args[1] = Height.to26(sender.getEntityWorld(), (int) y);
        }
        original.call(sender, command, key, args);
    }
}
