package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.WorldHollow;

/**
 * The client world Minecraft.loadWorld replaces (exit to the menu, another dimension) is emptied once the new one is in
 * place and its WorldEvent.Unload has been posted ({@link WorldHollow}).
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftHollow {

    @Shadow
    public WorldClient theWorld;

    @Unique
    private WorldClient futureold$replaced;

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
    private void futureold$remember(WorldClient world, String message, CallbackInfo ci) {
        this.futureold$replaced = this.theWorld;
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("RETURN"))
    private void futureold$hollow(WorldClient world, String message, CallbackInfo ci) {
        WorldClient old = this.futureold$replaced;
        this.futureold$replaced = null;
        if (old != null && old != this.theWorld) {
            WorldHollow.hollow(old);
        }
    }
}
