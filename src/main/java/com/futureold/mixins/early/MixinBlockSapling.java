package com.futureold.mixins.early;

import java.util.Random;

import net.minecraft.block.BlockSapling;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.BeeNests;

/** Vanilla oak and birch saplings near flowers may grow a bee nest. */
@Mixin(BlockSapling.class)
public abstract class MixinBlockSapling {

    @Unique
    private boolean futureold$flowers;

    @Inject(method = "func_149878_d", at = @At("HEAD"))
    private void futureold$beforeGrow(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        int type = world.getBlockMetadata(x, y, z) & 7;
        this.futureold$flowers = (type == 0 || type == 2) && BeeNests.hasFlowers(world, x, y, z);
    }

    @Inject(method = "func_149878_d", at = @At("RETURN"))
    private void futureold$afterGrow(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        if (this.futureold$flowers) {
            this.futureold$flowers = false;
            BeeNests.grownVanilla(world, x, y, z, random);
        }
    }
}
