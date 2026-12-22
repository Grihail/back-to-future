package com.futureold.mixins.early.client.angelica;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.NibbleArray;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.angelica.MissingSections;
import com.gtnewhorizons.angelica.compat.ExtendedBlockStorageExt;
import com.gtnewhorizons.angelica.compat.mojang.ChunkSectionPos;
import com.gtnewhorizons.angelica.rendering.celeritas.world.cloned.ClonedChunkSection;

/** A section the client lacks is lit by the column's height map, as vanilla draws it, not as full sky: all-air cave sections lit the blocks around them. */
@Pseudo
@Mixin(value = ClonedChunkSection.class, remap = false)
public abstract class MixinCeleritasMissingSectionLight {

    @Shadow
    @Final
    private World world;

    @Shadow
    private ChunkSectionPos pos;

    @Shadow
    private ExtendedBlockStorageExt data;

    @Unique
    private boolean futureold$missing;

    @Unique
    private NibbleArray futureold$sky;

    /** On the thread that clones, which may read the client's chunks. */
    @Inject(method = "init", at = @At("RETURN"))
    private void futureold$cloned(ChunkSectionPos at, CallbackInfo ci) {
        this.futureold$missing = this.data != null && !this.data.hasSky;
        this.futureold$sky = this.futureold$missing ? MissingSections.sky(this.world, this.pos.getSectionX(), this.pos.getSectionY(), this.pos.getSectionZ()) : null;
    }

    @Inject(method = "getLightArray", at = @At("HEAD"), cancellable = true)
    private void futureold$missingSky(EnumSkyBlock type, CallbackInfoReturnable<NibbleArray> cir) {
        if (type == EnumSkyBlock.Sky && this.futureold$missing && this.futureold$sky != null) {
            cir.setReturnValue(this.futureold$sky);
        }
    }
}
