package com.futureold.mixins.early.client.angelica;

import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.futureold.client.BiomeFog;
import com.gtnewhorizons.angelica.rendering.celeritas.SmoothBiomeColorCache;

/** Angelica's blended biome colors use the 26.3 biome at the point. */
@Pseudo
@Mixin(value = SmoothBiomeColorCache.class, remap = false)
public abstract class MixinCeleritasBiomeColors {

    @ModifyVariable(
        method = "resolveColor(Lcom/gtnewhorizons/angelica/rendering/celeritas/SmoothBiomeColorCache$ColorType;Lnet/minecraft/world/biome/BiomeGenBase;III)I",
        at = @At("HEAD"),
        argsOnly = true,
        require = 0)
    private BiomeGenBase futureold$biomeAt(BiomeGenBase column, SmoothBiomeColorCache.ColorType type, BiomeGenBase same,
        int x, int y, int z) {
        return BiomeFog.biomeAt(column, x, y, z);
    }
}
