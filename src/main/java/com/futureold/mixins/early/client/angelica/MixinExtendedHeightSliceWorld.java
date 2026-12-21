package com.futureold.mixins.early.client.angelica;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.ChunkFade;
import com.futureold.compat.angelica.Slices;

/** Gives ExtendedHeight the real world behind Angelica's WorldSlice, so plant colors use the 26.3 biome. */
@Pseudo
@Mixin(targets = "io.github.extendedheight.core.BiomeLookup", remap = false)
public abstract class MixinExtendedHeightSliceWorld {

    @Inject(method = "worldOf", at = @At("RETURN"), cancellable = true, require = 0)
    private static void futureold$sliceWorld(IBlockAccess access, CallbackInfoReturnable<World> cir) {
        if (cir.getReturnValue() == null && access != null && ChunkFade.angelica()) {
            World world = Slices.world(access);
            if (world != null) {
                cir.setReturnValue(world);
            }
        }
    }
}
