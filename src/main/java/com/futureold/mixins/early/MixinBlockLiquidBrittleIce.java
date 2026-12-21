package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.ModBlocks;

/** Water next to blue ice turns into brittle ice. */
@Mixin(BlockLiquid.class)
public abstract class MixinBlockLiquidBrittleIce {

    @Inject(method = "func_149805_n", at = @At("HEAD"), cancellable = true)
    private void futureold$brittleIce(World world, int x, int y, int z, CallbackInfo ci) {
        Block self = (Block) (Object) this;
        if (self.getMaterial() != Material.water || world.getBlock(x, y, z) != self) {
            return;
        }
        Block brittle = ModBlocks.get("brittle_ice");
        if (brittle == null) {
            return;
        }
        if ("blue_ice".equals(ModBlocks.idAt(world, x + 1, y, z)) || "blue_ice".equals(ModBlocks.idAt(world, x - 1, y, z))
            || "blue_ice".equals(ModBlocks.idAt(world, x, y, z + 1))
            || "blue_ice".equals(ModBlocks.idAt(world, x, y, z - 1))) {
            world.setBlock(x, y, z, brittle, ModBlocks.metaOf("brittle_ice"), 3);
            ci.cancel();
        }
    }
}
