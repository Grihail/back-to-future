package com.futureold.mixins.early.client.angelica;

import net.coderbot.iris.block_rendering.NbtConditionalIdMap;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;

import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnewhorizons.angelica.rendering.celeritas.AngelicaChunkBuildContext;
import com.gtnewhorizons.angelica.rendering.celeritas.AngelicaChunkBuilderMeshingTask;
import com.gtnewhorizons.angelica.rendering.celeritas.iris.BlockRenderContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.futureold.waterlog.client.ClientIndex;
import com.futureold.waterlog.FluidKeys;

/**
 * Angelica (Celeritas) meshing: after a waterlogged block is rendered, its fluid is rendered in the cell as a block of
 * its own, through the same {@code renderBlock} (translucent layer, the fluid context of the shader packs). Exactly
 * once per block: with the pass-1 render of the block, or with its pass-0 render if it has no pass 1. Runs on the
 * meshing threads (and for deferred blocks on the client thread); reads only {@link ClientIndex}.
 * <p>
 * Angelica up to 2.2.35 renders blocks in {@code execute} and its deferred ones (renderers that are not thread-safe)
 * in {@code completeDeferred}; 2.2.44 has no {@code completeDeferred}: it captures deferred blocks through its own
 * {@code drawBlock} and encodes them later as the block's material, so a deferred waterlogged block shows no water
 * there; 2.2.56 renders a block's passes in its own {@code renderBlockPasses}, called by {@code execute}. One call is
 * required, so every version loads.
 */
@Pseudo
@Mixin(value = AngelicaChunkBuilderMeshingTask.class, remap = false)
public abstract class MixinCeleritasWaterlog {

    @WrapOperation(
        method = { "execute", "completeDeferred", "renderBlockPasses" },
        at = @At(
            value = "INVOKE",
            target = "Lcom/gtnewhorizons/angelica/rendering/celeritas/AngelicaChunkBuilderMeshingTask;renderBlock(Lnet/minecraft/block/Block;IIIIILnet/minecraft/client/renderer/Tessellator;Lnet/minecraft/client/renderer/RenderBlocks;Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildBuffers;Lcom/gtnewhorizons/angelica/rendering/celeritas/AngelicaChunkBuildContext;Lcom/gtnewhorizons/angelica/rendering/celeritas/iris/BlockRenderContext;IIILorg/embeddedt/embeddium/impl/render/chunk/terrain/material/Material;ZLnet/coderbot/iris/block_rendering/NbtConditionalIdMap;J)V"),
        require = 1)
    private void futureold$wlRenderBlock(AngelicaChunkBuilderMeshingTask task, Block block, int meta, int x, int y, int z,
        int pass, Tessellator tessellator, RenderBlocks renderer, ChunkBuildBuffers buffers,
        AngelicaChunkBuildContext context, BlockRenderContext blockContext, int originX, int originY, int originZ,
        Material material, boolean overridden, NbtConditionalIdMap<Block> nbtMap, long time, Operation<Void> original) {
        original.call(
            task,
            block,
            meta,
            x,
            y,
            z,
            pass,
            tessellator,
            renderer,
            buffers,
            context,
            blockContext,
            originX,
            originY,
            originZ,
            material,
            overridden,
            nbtMap,
            time);
        if (FluidKeys.isFluidBlock(block) || pass != 1 && block.canRenderInPass(1)) {
            return;
        }
        Block fluid = ClientIndex.fluidBlockAt(x, y, z);
        if (fluid != null) {
            original.call(
                task,
                fluid,
                0,
                x,
                y,
                z,
                1,
                tessellator,
                renderer,
                buffers,
                context,
                blockContext,
                originX,
                originY,
                originZ,
                null,
                false,
                nbtMap,
                time);
        }
    }
}
