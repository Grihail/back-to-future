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

/** Renders a waterlogged block's fluid once per block in Angelica's meshing, across its versions. */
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
