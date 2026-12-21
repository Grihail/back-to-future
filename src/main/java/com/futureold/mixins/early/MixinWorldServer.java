package com.futureold.mixins.early;

import net.minecraft.block.Block;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.block.BlockLightningRod;
import com.futureold.block.Cauldrons;

/** Lightning hits the nearest lightning rod; snow also fills cauldrons with powder snow. */
@Mixin(WorldServer.class)
public abstract class MixinWorldServer {

    @Redirect(
        method = "func_147456_g",
        at = @At(
            value = "NEW",
            target = "(Lnet/minecraft/world/World;DDD)Lnet/minecraft/entity/effect/EntityLightningBolt;"))
    private EntityLightningBolt futureold$toRod(World world, double x, double y, double z) {
        EntityLightningBolt rod = BlockLightningRod.redirect(world, x, y, z);
        return rod != null ? rod : new EntityLightningBolt(world, x, y, z);
    }

    /** Biome.hasPrecipitation: rain or snow (1.7.10 asks for rain only). */
    @Redirect(
        method = "func_147456_g",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;canSpawnLightningBolt()Z"))
    private boolean futureold$precipitates(BiomeGenBase biome) {
        return biome.canSpawnLightningBolt() || biome.getEnableSnow();
    }

    @Redirect(
        method = "func_147456_g",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;fillWithRain(Lnet/minecraft/world/World;III)V"))
    private void futureold$precipitation(Block block, World world, int x, int y, int z) {
        Cauldrons.precipitation(block, world, x, y, z);
    }
}
