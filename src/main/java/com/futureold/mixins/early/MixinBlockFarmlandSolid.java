package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.block.DirtCovers;

/** Farmland turns to dirt under a solid block by 26.3's rule, pushing up what stands on it. */
@Mixin(BlockFarmland.class)
public abstract class MixinBlockFarmlandSolid {

    @Redirect(
        method = "onNeighborBlockChange",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/material/Material;isSolid()Z"))
    private boolean futureold$solid(Material material, World world, int x, int y, int z, Block neighbor) {
        return !world.isRemote && DirtCovers.isSolid(world, x, y + 1, z);
    }

    @Redirect(
        method = "onNeighborBlockChange",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;setBlock(IIILnet/minecraft/block/Block;)Z"))
    private boolean futureold$toDirt(World world, int x, int y, int z, Block dirt) {
        DirtCovers.turnToDirt(world, x, y, z);
        return true;
    }
}
