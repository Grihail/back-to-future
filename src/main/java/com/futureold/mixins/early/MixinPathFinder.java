package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.Monsters;

/** Vanilla pathfinding treats the mod's mob-openable doors as doors, open or shut by their meta. */
@Mixin(PathFinder.class)
public abstract class MixinPathFinder {

    @Redirect(
        method = "func_82565_a",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;getBlock(III)Lnet/minecraft/block/Block;",
            ordinal = 0))
    private static Block futureold$mobDoors(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b != Blocks.wooden_door && Monsters.isMobDoor(world, x, y, z) ? Blocks.wooden_door : b;
    }
}
