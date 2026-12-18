package com.futureold.mixins.early;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.storage.WorldInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.WorldDifficulty;

/** The server's difficulty, once set, is the world's own (WorldDifficulty): kept in its level.dat. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServerDifficulty {

    @Inject(method = "func_147139_a", at = @At("TAIL"), remap = false)
    private void futureold$keep(EnumDifficulty difficulty, CallbackInfo ci) {
        WorldInfo info = WorldDifficulty.overworld();
        if (info != null) {
            WorldDifficulty.set(info, info.isHardcoreModeEnabled() ? EnumDifficulty.HARD : difficulty);
        }
    }
}
