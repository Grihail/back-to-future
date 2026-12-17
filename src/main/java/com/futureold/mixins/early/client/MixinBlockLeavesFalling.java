package com.futureold.mixins.early.client;

import java.util.Random;

import net.minecraft.block.BlockLeaves;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.FallingLeaves;

/**
 * Vanilla's leaves drop 26.3's falling leaves in their tint (TintedParticleLeavesBlock, 1 in 100), all but spruce's
 * (a plain LeavesBlock in 26.3); other mods' leaves are left as they are.
 */
@Mixin(BlockLeaves.class)
public abstract class MixinBlockLeavesFalling {

    @Inject(method = "randomDisplayTick", at = @At("RETURN"))
    private void futureold$fallingLeaves(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        FallingLeaves.tick(world, x, y, z, random);
    }
}
