package com.futureold.mixins.early.client.waterlog;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.world.ChunkCache;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.futureold.waterlog.client.ClientIndex;
import com.futureold.waterlog.FluidKeys;

/** Draws waterlogged fluid in the vanilla chunk renderer's translucent pass. */
@Mixin(WorldRenderer.class)
public abstract class MixinWorldRenderer {

    @Unique
    private int futureold$wlX;
    @Unique
    private int futureold$wlY;
    @Unique
    private int futureold$wlZ;
    /** The fluid block of the current cell, null if it is not waterlogged. */
    @Unique
    private Block futureold$wlFluid;
    @Unique
    private int futureold$wlPass;

    @WrapOperation(
        method = "updateRenderer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/ChunkCache;getBlock(III)Lnet/minecraft/block/Block;"),
        require = 1)
    private Block futureold$wlReadBlock(ChunkCache cache, int x, int y, int z, Operation<Block> original) {
        Block block = original.call(cache, x, y, z);
        this.futureold$wlX = x;
        this.futureold$wlY = y;
        this.futureold$wlZ = z;
        this.futureold$wlFluid = FluidKeys.isFluidBlock(block) ? null : ClientIndex.fluidBlockAt(x, y, z);
        return block;
    }

    /** A section with waterlogged cells needs the translucent pass. */
    @WrapOperation(
        method = "updateRenderer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderBlockPass()I"),
        require = 1)
    private int futureold$wlRenderPass(Block block, Operation<Integer> original) {
        int pass = original.call(block);
        return this.futureold$wlFluid != null ? Math.max(pass, 1) : pass;
    }

    @WrapOperation(
        method = "updateRenderer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;canRenderInPass(I)Z", remap = false),
        require = 1)
    private boolean futureold$wlCanRenderInPass(Block block, int pass, Operation<Boolean> original) {
        this.futureold$wlPass = pass;
        return original.call(block, pass) || pass == 1 && this.futureold$wlFluid != null;
    }

    /** The block itself (if it renders in this pass) and, in pass 1, the fluid of the cell. */
    @WrapOperation(
        method = "updateRenderer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderBlocks;renderBlockByRenderType(Lnet/minecraft/block/Block;III)Z",
            ordinal = 0),
        require = 1)
    private boolean futureold$wlRender(RenderBlocks renderer, Block block, int x, int y, int z, Operation<Boolean> original) {
        boolean drawn = false;
        if (this.futureold$wlFluid != null && this.futureold$wlPass == 1 && x == this.futureold$wlX && y == this.futureold$wlY && z == this.futureold$wlZ) {
            drawn = original.call(renderer, this.futureold$wlFluid, x, y, z);
        }
        if (block.canRenderInPass(this.futureold$wlPass)) {
            drawn |= original.call(renderer, block, x, y, z);
        }
        return drawn;
    }

    /** The second render of the block the camera is in: not for a block that is only here for its fluid. */
    @WrapOperation(
        method = "updateRenderer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderBlocks;renderBlockByRenderType(Lnet/minecraft/block/Block;III)Z",
            ordinal = 1),
        require = 1)
    private boolean futureold$wlRenderInside(RenderBlocks renderer, Block block, int x, int y, int z,
        Operation<Boolean> original) {
        return block.canRenderInPass(this.futureold$wlPass) && original.call(renderer, block, x, y, z);
    }
}
