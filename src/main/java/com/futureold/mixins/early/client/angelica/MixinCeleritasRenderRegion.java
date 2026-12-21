package com.futureold.mixins.early.client.angelica;

import org.embeddedt.embeddium.impl.render.chunk.RenderSection;
import org.embeddedt.embeddium.impl.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ChunkFade;

/** Records when Celeritas first builds a section and when it goes, for chunk fade. */
@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
public abstract class MixinCeleritasRenderRegion {

    @Shadow
    @Final
    private long[] sectionLoadTimes;

    /** A section already built keeps its first load time (addSection and removeSection zero it). */
    @Inject(method = "updateSectionLoadTime", at = @At("HEAD"), cancellable = true)
    private void futureold$firstBuildOnly(RenderSection section, CallbackInfo ci) {
        if (this.sectionLoadTimes[section.getSectionIndex()] != 0L) {
            ci.cancel();
        }
    }

    @Inject(method = "updateSectionLoadTime", at = @At("RETURN"))
    private void futureold$built(RenderSection section, CallbackInfo ci) {
        ChunkFade.built(section.getChunkX(), section.getChunkY(), section.getChunkZ(), ChunkFade.now());
    }

    @Inject(method = "addSection", at = @At("HEAD"))
    private void futureold$added(RenderSection section, CallbackInfo ci) {
        ChunkFade.built(section.getChunkX(), section.getChunkY(), section.getChunkZ(), 0.0F);
    }

    @Inject(method = "removeSection", at = @At("HEAD"))
    private void futureold$removed(RenderSection section, CallbackInfo ci) {
        ChunkFade.built(section.getChunkX(), section.getChunkY(), section.getChunkZ(), 0.0F);
    }
}
