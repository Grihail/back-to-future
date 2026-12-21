package com.futureold.mixins.early.client;

import java.nio.IntBuffer;

import net.minecraft.client.renderer.RenderList;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.TerrainShader;

/** Draws each section of a render list with its own fade while the terrain shader is on. */
@Mixin(RenderList.class)
public abstract class MixinRenderListFade {

    @Shadow
    public int renderChunkX;
    @Shadow
    public int renderChunkY;
    @Shadow
    public int renderChunkZ;
    @Shadow
    private double cameraX;
    @Shadow
    private double cameraY;
    @Shadow
    private double cameraZ;
    @Shadow
    private IntBuffer glLists;
    @Shadow
    private boolean valid;
    @Shadow
    private boolean bufferFlipped;

    @Inject(method = "callLists", at = @At("HEAD"), cancellable = true)
    private void futureold$oneByOne(CallbackInfo ci) {
        if (!TerrainShader.drawing()) {
            return;
        }
        ci.cancel();
        if (!this.valid) {
            return;
        }
        if (!this.bufferFlipped) {
            this.glLists.flip();
            this.bufferFlipped = true;
        }
        if (this.glLists.remaining() > 0) {
            GL11.glPushMatrix();
            GL11.glTranslatef(
                (float) (this.renderChunkX - this.cameraX),
                (float) (this.renderChunkY - this.cameraY),
                (float) (this.renderChunkZ - this.cameraZ));
            TerrainShader.callLists(this.glLists);
            GL11.glPopMatrix();
        }
    }
}
