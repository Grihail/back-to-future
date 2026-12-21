package com.futureold.mixins.early.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCocoa;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Fences;
import com.futureold.client.ConnectedRender;

/** Fences tell Fences which one is drawn; walls, panes and bars drawn as in 26.3. */
@Mixin(RenderBlocks.class)
public abstract class MixinRenderBlocks {

    @Inject(method = "renderBlockFence", at = @At("HEAD"))
    private void futureold$fenceStart(BlockFence fence, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        Fences.at(x, y, z);
    }

    @Inject(method = "renderBlockFence", at = @At("RETURN"))
    private void futureold$fenceEnd(BlockFence fence, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        Fences.done();
    }

    @Shadow
    public net.minecraft.world.IBlockAccess blockAccess;

    /** Client-side fire on soul sand or soil is drawn as soul fire right away. */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockFire",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/BlockFire;getFireIcon(I)Lnet/minecraft/util/IIcon;"))
    private net.minecraft.util.IIcon futureold$soulFireIcon(net.minecraft.block.BlockFire fire, int layer,
        net.minecraft.block.BlockFire block, int x, int y, int z) {
        Block soul = com.futureold.block.ModBlocks.get("soul_fire");
        if (fire == net.minecraft.init.Blocks.fire && soul instanceof net.minecraft.block.BlockFire
            && com.futureold.block.BlockSoulFire.base(this.blockAccess, x, y - 1, z)) {
            return ((net.minecraft.block.BlockFire) soul).getFireIcon(layer);
        }
        return fire.getFireIcon(layer);
    }

    /** The mod's potted plants drawn as crossed squares or by their potted model. */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockFlowerpot",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int futureold$pottedPlant(Block block) {
        if (com.futureold.block.Pots.model(block, 0) != null) {
            return -1;
        }
        return block instanceof com.futureold.block.BlockModPlant || block instanceof com.futureold.block.BlockModSapling
            ? 1
            : block.getRenderType();
    }

    @Inject(method = "renderBlockFlowerpot", at = @At("RETURN"))
    private void futureold$pottedModel(net.minecraft.block.BlockFlowerPot pot, int x, int y, int z,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        net.minecraft.tileentity.TileEntity te = this.blockAccess.getTileEntity(x, y, z);
        if (!(te instanceof net.minecraft.tileentity.TileEntityFlowerPot)) {
            return;
        }
        net.minecraft.tileentity.TileEntityFlowerPot fp = (net.minecraft.tileentity.TileEntityFlowerPot) te;
        if (fp.getFlowerPotItem() == null) {
            return;
        }
        String key = com.futureold.block.Pots.model(fp.getFlowerPotItem());
        if (key == null) {
            key = com.futureold.block.Pots
                .model(Block.getBlockFromItem(fp.getFlowerPotItem()), fp.getFlowerPotData());
        }
        if (key != null) {
            com.futureold.client.BlockRenderers.drawQuads(
                com.futureold.block.BakedModels.quads("potted", key),
                x,
                y,
                z,
                pot.getMixedBrightnessForBlock(this.blockAccess, x, y, z));
        }
    }

    /** Water in a cauldron in the biome's water color, as 26.3's (its texture is grey now: WaterLook). */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockCauldron",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/block/BlockLiquid;getLiquidIcon(Ljava/lang/String;)Lnet/minecraft/util/IIcon;"))
    private net.minecraft.util.IIcon futureold$cauldronWater(String name, net.minecraft.block.BlockCauldron cauldron,
        int x, int y, int z) {
        int c = net.minecraft.init.Blocks.water.colorMultiplier(this.blockAccess, x, y, z);
        net.minecraft.client.renderer.Tessellator.instance
            .setColorOpaque_F((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F);
        return net.minecraft.block.BlockLiquid.getLiquidIcon(name);
    }

    /** Vanilla's stairs, wall and anvil items (and the mod's walls, of vanilla's kind) face as 26.3's (ItemShapes). */
    @Inject(method = "renderBlockAsItem", at = @At("HEAD"), cancellable = true)
    private void futureold$turnedItem(Block block, int meta, float brightness,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        int type = block.getRenderType();
        if (type == 10) {
            com.futureold.client.ItemShapes.stairs(block, meta, (RenderBlocks) (Object) this);
            ci.cancel();
        } else if (type == 32) {
            com.futureold.client.ItemShapes.wall(block, meta, (RenderBlocks) (Object) this);
            ci.cancel();
        } else if (type == 35 && block instanceof net.minecraft.block.BlockAnvil) {
            // anvil item turned a quarter, as 26.3's
            org.lwjgl.opengl.GL11.glPushMatrix();
            org.lwjgl.opengl.GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            org.lwjgl.opengl.GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            ((RenderBlocks) (Object) this)
                .renderBlockAnvilOrient((net.minecraft.block.BlockAnvil) block, 0, 0, 0, meta << 2, true);
            org.lwjgl.opengl.GL11.glPopMatrix();
            ci.cancel();
        }
    }

    /** Ripe cocoa texture coordinates shifted a pixel right, as 26.3's. */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockCocoa",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IIcon;getInterpolatedU(D)F", ordinal = 0))
    private float futureold$cocoaSideMin(IIcon icon, double u, BlockCocoa block, int x, int y, int z) {
        return icon.getInterpolatedU(u + futureold$ripeShift(x, y, z));
    }

    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockCocoa",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IIcon;getInterpolatedU(D)F", ordinal = 1))
    private float futureold$cocoaSideMax(IIcon icon, double u, BlockCocoa block, int x, int y, int z) {
        return icon.getInterpolatedU(u + futureold$ripeShift(x, y, z));
    }

    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockCocoa",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IIcon;getInterpolatedU(D)F", ordinal = 2))
    private float futureold$cocoaTopU(IIcon icon, double u, BlockCocoa block, int x, int y, int z) {
        return icon.getInterpolatedU(u + futureold$ripeShift(x, y, z));
    }

    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "renderBlockCocoa",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IIcon;getInterpolatedV(D)F", ordinal = 2))
    private float futureold$cocoaTopV(IIcon icon, double v, BlockCocoa block, int x, int y, int z) {
        return icon.getInterpolatedV(v + futureold$ripeShift(x, y, z));
    }

    private double futureold$ripeShift(int x, int y, int z) {
        return BlockCocoa.func_149987_c(this.blockAccess.getBlockMetadata(x, y, z)) >= 2 ? 1.0D
            : 0.0D;
    }

    @Inject(method = "renderBlockWall", at = @At("HEAD"), cancellable = true)
    private void futureold$wall(BlockWall wall, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(ConnectedRender.wall((RenderBlocks) (Object) this, wall, x, y, z));
    }

    @Inject(method = "renderBlockPane", at = @At("HEAD"), cancellable = true)
    private void futureold$pane(BlockPane pane, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(ConnectedRender.pane((RenderBlocks) (Object) this, pane, x, y, z));
    }

    @Inject(method = "renderBlockStainedGlassPane", at = @At("HEAD"), cancellable = true)
    private void futureold$stainedPane(Block pane, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(ConnectedRender.pane((RenderBlocks) (Object) this, (BlockPane) pane, x, y, z));
    }
}
