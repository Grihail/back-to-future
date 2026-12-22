package com.futureold.mixins.early.client.waterlog;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.waterlog.LiquidHooks;

/** The block at the camera, which picks the underwater fog and fog colour: a waterlogged cell is its water. */
@Mixin(ActiveRenderInfo.class)
public abstract class MixinActiveRenderInfo {

    @Inject(method = "getBlockAtEntityViewpoint", at = @At("RETURN"), cancellable = true, require = 1)
    private static void futureold$wlViewInWater(World world, EntityLivingBase entity, float partialTicks,
        CallbackInfoReturnable<Block> cir) {
        if (cir.getReturnValue()
            .getMaterial()
            .isLiquid()) {
            return;
        }
        Vec3 view = com.futureold.client.CameraEye.of(entity, partialTicks);
        Block water = LiquidHooks.waterAt(
            world,
            MathHelper.floor_double(view.xCoord),
            MathHelper.floor_double(view.yCoord),
            MathHelper.floor_double(view.zCoord));
        if (water != null) {
            cir.setReturnValue(water);
        }
    }
}
