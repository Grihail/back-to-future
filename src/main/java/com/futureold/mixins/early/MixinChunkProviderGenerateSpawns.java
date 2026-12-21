package com.futureold.mixins.early;

import java.util.Random;

import net.minecraft.world.SpawnerAnimals;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.ChunkProviderGenerate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.spawn.NaturalSpawner26;

/** New overworld chunks spawn 26.3 creatures instead of 1.7.10's world-gen animals. */
@Mixin(ChunkProviderGenerate.class)
public abstract class MixinChunkProviderGenerateSpawns {

    @Redirect(
        method = "populate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/SpawnerAnimals;performWorldGenSpawning(Lnet/minecraft/world/World;Lnet/minecraft/world/biome/BiomeGenBase;IIIILjava/util/Random;)V"),
        require = 0)
    private void futureold$spawns26(World world, BiomeGenBase biome, int x, int z, int w, int h, Random random) {
        if (!NaturalSpawner26.spawnsForChunkGeneration(world, (x - 8) >> 4, (z - 8) >> 4)) {
            SpawnerAnimals.performWorldGenSpawning(world, biome, x, z, w, h, random);
        }
    }
}
