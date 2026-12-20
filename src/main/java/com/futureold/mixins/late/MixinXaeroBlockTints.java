package com.futureold.mixins.late;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.MapTint;
import com.futureold.compat.XaeroPos;

/**
 * Xaero's World Map tints an opaque block's texture as the game does for the mod's blocks it would guess wrong
 * (block/MapTint): getBlockBiomeColour(world, block, meta, state, pos, dest, biome) fills dest with the color type
 * (0 none, 1 grass, 2 foliage, 3 the color in dest[2], -1 unknown yet), the biome and that color, and guesses the type
 * by the block's item color, white for leaf litter (its dry foliage was never put on: white dots) and a constant for
 * mangrove leaves. Such a block gets the color its top face has at the place, of type 3 (Xaero keeps it with the
 * pixel); off the client's thread, where the world is not to be read, the type stays unknown, as Xaero leaves its own
 * type 3 there.
 */
@Pseudo
@Mixin(targets = "xaero.map.cache.BlockStateColorTypeCache", remap = false)
public abstract class MixinXaeroBlockTints {

    private static final ThreadLocal<int[]> futureold$xyz = ThreadLocal.withInitial(() -> new int[3]);

    @Inject(method = "getBlockBiomeColour", at = @At("HEAD"), cancellable = true, require = 0)
    private void futureold$tint(World world, Block block, int meta, int state, @Coerce Object pos, int[] dest,
        int biomeId, CallbackInfo ci) {
        if (!(block instanceof MapTint tint) || world == null) {
            return;
        }
        int[] p = futureold$xyz.get();
        if (!XaeroPos.read(pos, p)) {
            return;
        }
        ci.cancel();
        if (!Minecraft.getMinecraft()
            .func_152345_ab()) {
            dest[0] = -1;
            dest[1] = biomeId;
            dest[2] = 0;
            return;
        }
        int c = tint.mapTint(world, p[0], p[1], p[2], meta) & 0xFFFFFF;
        dest[0] = c == 0xFFFFFF ? 0 : 3;
        dest[1] = -1;
        dest[2] = c;
    }
}
