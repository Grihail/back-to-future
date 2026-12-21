package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumDifficulty;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The owner's client settings no longer set the world's difficulty; the world keeps its own. */
@Mixin(EntityPlayerMP.class)
public abstract class MixinEntityPlayerMPDifficulty {

    @Redirect(
        method = "func_147100_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;func_147139_a(Lnet/minecraft/world/EnumDifficulty;)V"),
        remap = false)
    private void futureold$ownDifficulty(MinecraftServer server, EnumDifficulty difficulty) {}
}
