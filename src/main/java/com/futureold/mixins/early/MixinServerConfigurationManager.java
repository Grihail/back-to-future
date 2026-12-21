package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.WorldProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.RespawnAnchors;

/** Respawns at a respawn anchor in its dimension, even the Nether, and plays the deplete sound. */
@Mixin(ServerConfigurationManager.class)
public abstract class MixinServerConfigurationManager {

    @Unique
    private RespawnAnchors.Spot futureold$spot;

    @Inject(method = "respawnPlayer", at = @At("HEAD"))
    private void futureold$findAnchor(EntityPlayerMP player, int dimension, boolean conqueredEnd,
        CallbackInfoReturnable<EntityPlayerMP> cir) {
        // After the End's credits the point is kept and no charge used (keepAllPlayerData)
        this.futureold$spot = RespawnAnchors.respawn(player, !conqueredEnd);
    }

    @ModifyVariable(
        method = "respawnPlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;worldServerForDimension(I)Lnet/minecraft/world/WorldServer;",
            ordinal = 0),
        argsOnly = true)
    private int futureold$anchorDimension(int dimension) {
        return this.futureold$spot != null ? this.futureold$spot.dimension : dimension;
    }

    @Redirect(
        method = "respawnPlayer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/WorldProvider;canRespawnHere()Z"))
    private boolean futureold$canRespawn(WorldProvider provider) {
        return this.futureold$spot != null || provider.canRespawnHere();
    }

    @Redirect(
        method = "respawnPlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayerMP;getBedLocation(I)Lnet/minecraft/util/ChunkCoordinates;",
            remap = false))
    private ChunkCoordinates futureold$bed(EntityPlayerMP player, int dimension) {
        return this.futureold$spot != null ? null : player.getBedLocation(dimension);
    }

    @Redirect(
        method = "respawnPlayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayerMP;clonePlayer(Lnet/minecraft/entity/player/EntityPlayer;Z)V"))
    private void futureold$standUp(EntityPlayerMP fresh, EntityPlayer old, boolean conqueredEnd) {
        fresh.clonePlayer(old, conqueredEnd);
        RespawnAnchors.Spot spot = this.futureold$spot;
        if (spot != null) {
            fresh.setLocationAndAngles(spot.x, spot.y, spot.z, spot.yaw, 0.0F);
        }
    }

    @Inject(method = "respawnPlayer", at = @At("RETURN"))
    private void futureold$deplete(EntityPlayerMP player, int dimension, boolean conqueredEnd,
        CallbackInfoReturnable<EntityPlayerMP> cir) {
        RespawnAnchors.Spot spot = this.futureold$spot;
        this.futureold$spot = null;
        if (spot != null && !conqueredEnd) {
            RespawnAnchors.depleteSound(cir.getReturnValue(), spot);
        }
    }
}
