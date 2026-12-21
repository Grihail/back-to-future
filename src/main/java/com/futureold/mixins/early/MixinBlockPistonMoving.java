package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonMoving;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A moving block collides with its own shape, its bounds set from its meta first. */
@Mixin(BlockPistonMoving.class)
public abstract class MixinBlockPistonMoving {

    @Inject(method = "func_149964_a", at = @At("HEAD"))
    private void futureold$bounds(World world, int x, int y, int z, Block moved, float progress, int side,
        CallbackInfoReturnable<AxisAlignedBB> cir) {
        if (moved != null && moved != (Object) this && moved.getMaterial() != Material.air) {
            moved.setBlockBoundsBasedOnState(world, x, y, z);
        }
    }
}
