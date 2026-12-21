package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ChunkFade;

/** Records when a section was first built, for the chunk fade. */
@Mixin(WorldRenderer.class)
public abstract class MixinWorldRendererFade {

    @Shadow
    public World worldObj;
    @Shadow
    public int posX;
    @Shadow
    public int posY;
    @Shadow
    public int posZ;
    @Shadow
    public boolean needsUpdate;
    @Shadow
    private int glRenderList;

    @Unique
    private float futureold$built;

    @Inject(method = "setPosition", at = @At("HEAD"))
    private void futureold$moved(int x, int y, int z, CallbackInfo ci) {
        if (x != this.posX || y != this.posY || z != this.posZ) {
            if (this.futureold$built > 0.0F) {
                ChunkFade.built(this.posX >> 4, this.posY >> 4, this.posZ >> 4, 0.0F);
            }
            this.futureold$built = 0.0F;
            ChunkFade.listBuilt(this.glRenderList, 0.0F);
            ChunkFade.listBuilt(this.glRenderList + 1, 0.0F);
        }
    }

    @Inject(method = "updateRenderer", at = @At("HEAD"))
    private void futureold$build(EntityLivingBase viewer, CallbackInfo ci) {
        if (this.needsUpdate && this.futureold$built <= 0.0F && this.worldObj != null && !ChunkFade.angelica()
            && !this.worldObj.getChunkFromBlockCoords(this.posX, this.posZ)
                .isEmpty()) {
            this.futureold$built = ChunkFade.now();
            ChunkFade.built(this.posX >> 4, this.posY >> 4, this.posZ >> 4, this.futureold$built);
            ChunkFade.listBuilt(this.glRenderList, this.futureold$built);
            ChunkFade.listBuilt(this.glRenderList + 1, this.futureold$built);
        }
    }
}
