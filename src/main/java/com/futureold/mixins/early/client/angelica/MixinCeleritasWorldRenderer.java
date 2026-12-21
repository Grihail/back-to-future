package com.futureold.mixins.early.client.angelica;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;

import org.embeddedt.embeddium.impl.render.terrain.SimpleWorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.client.RenderCulling;
import com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer;

/** Keeps entities that skip the frustum check or that RenderCulling marks as visible. */
@Pseudo
@Mixin(value = CeleritasWorldRenderer.class, remap = false)
public abstract class MixinCeleritasWorldRenderer {

    @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true)
    private void futureold$visible(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity.ignoreFrustumCheck) {
            cir.setReturnValue(true);
            return;
        }
        List<AxisAlignedBB> boxes = RenderCulling.boxes(entity);
        if (boxes == null) {
            return;
        }
        SimpleWorldRenderer<?, ?, ?, ?, ?> self = (SimpleWorldRenderer<?, ?, ?, ?, ?>) (Object) this;
        for (AxisAlignedBB b : boxes) {
            if (self.isBoxVisible(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)) {
                cir.setReturnValue(true);
                return;
            }
        }
    }
}
