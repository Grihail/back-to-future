package com.futureold.mixins.early.command;

import net.minecraft.command.CommandSetSpawnpoint;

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
 * /spawnpoint [player x y z]: the y typed, from the world's bottom to its top (1.7.10's 0…256), and the y told are
 * 26.3's (command/Coords, compat/Height.shift).
 */
@Mixin(CommandSetSpawnpoint.class)
public abstract class MixinCommandSetSpawnpointY {

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/CommandSetSpawnpoint;parseIntBounded(Lnet/minecraft/command/ICommandSender;Ljava/lang/String;II)I", ordinal = 1))
    private int futureold$y(ICommandSender sender, String arg, int min, int max, Operation<Integer> original, @Local(ordinal = 0) EntityPlayerMP player) {
        World world = player.worldObj;
        int bottom = Height.to26(world, Height.minY(world)), top = Height.to26(world, Height.maxY(world) + 1);
        return Coords.y(world, original.call(sender, arg, bottom, top));
    }

    @WrapOperation(
        method = "processCommand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/command/CommandSetSpawnpoint;func_152373_a(Lnet/minecraft/command/ICommandSender;Lnet/minecraft/command/ICommand;Ljava/lang/String;[Ljava/lang/Object;)V"))
    private void futureold$told(ICommandSender sender, ICommand command, String key, Object[] args, Operation<Void> original, @Local(ordinal = 0) EntityPlayerMP player) {
        if (args.length > 2 && args[2] instanceof Integer y) {
            args[2] = Height.to26(player.worldObj, (int) y);
        }
        original.call(sender, command, key, args);
    }
}
