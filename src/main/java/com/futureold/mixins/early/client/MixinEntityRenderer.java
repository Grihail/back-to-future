package com.futureold.mixins.early.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.EntityLivingBase;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ParticleOrder;

/**
 * The particles in the camera's medium drawn again after the water (client/ParticleOrder), right before the
 * translucent entities, with the same light, fog and state as vanilla's call before it, and the rain and snow after
 * them (skipped before the water, as 26.3's weather pass after the translucent one). {@code require = 0}: if
 * another mod changed renderWorld so that this point is gone, every particle stays before the water, as vanilla's.
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    @Shadow
    @Final
    private Minecraft mc;

    @Shadow
    public abstract void enableLightmap(double partial);

    @Shadow
    public abstract void disableLightmap(double partial);

    @Shadow
    private void setupFog(int mode, float partial) {}

    /** The mouse's factor of 8 is dropped while looking through a spyglass (client/SpyglassClient). */
    @org.spongepowered.asm.mixin.injection.ModifyConstant(
        method = "updateCameraAndRender",
        constant = @org.spongepowered.asm.mixin.injection.Constant(floatValue = 8.0F))
    private float futureold$scopeMouse(float vanilla) {
        return com.futureold.client.SpyglassClient.mouseFactor(vanilla);
    }

    @Shadow
    private float thirdPersonDistance;

    @Shadow
    private float thirdPersonDistanceTemp;

    /**
     * Camera.setup: from behind, the camera is the more of the player's distance (4) and its mount's (a happy ghast's
     * CAMERA_DISTANCE, 8) away.
     */
    @Inject(method = "orientCamera", at = @At("HEAD"))
    private void futureold$cameraDistance(float partial, CallbackInfo ci) {
        float d = com.futureold.entity.EntityHappyGhast.cameraDistance(this.mc.renderViewEntity);
        this.thirdPersonDistance = d;
        this.thirdPersonDistanceTemp = d;
    }

    /** Free flight on elytra: the camera's roll and the view between the tick's frames (client/FreeFlight). */
    @Inject(method = "orientCamera", at = @At("HEAD"))
    private void futureold$freeFlightCamera(float partial, CallbackInfo ci) {
        com.futureold.client.FreeFlight.beginCamera(partial);
    }

    @Inject(method = "orientCamera", at = @At("RETURN"))
    private void futureold$freeFlightCameraEnd(float partial, CallbackInfo ci) {
        com.futureold.client.FreeFlight.endCamera();
    }

    /** Free flight on elytra: the mouse turns the glider in its own frame (client/FreeFlight). */
    @org.spongepowered.asm.mixin.injection.Redirect(
        method = "updateCameraAndRender",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityClientPlayerMP;setAngles(FF)V"))
    private void futureold$freeFlightMouse(net.minecraft.client.entity.EntityClientPlayerMP player, float dx, float dy) {
        if (!com.futureold.client.FreeFlight.mouse(player, dx, dy)) {
            player.setAngles(dx, dy);
        }
    }

    /** Vanilla's call before the water is skipped by {@link MixinEntityRendererWeatherOrder}. */
    @Shadow
    protected abstract void renderRainSnow(float partial);

    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void futureold$frame(float partial, long finish, CallbackInfo ci) {
        ParticleOrder.beginFrame(this.mc.renderViewEntity);
    }

    @Inject(
        method = "renderWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/client/ForgeHooksClient;setRenderPass(I)V",
            ordinal = 2),
        require = 0)
    private void futureold$particlesAfterWater(float partial, long finish, CallbackInfo ci) {
        if (!ParticleOrder.startAfter()) {
            return;
        }
        EntityLivingBase view = this.mc.renderViewEntity;
        RenderHelper.disableStandardItemLighting(); // vanilla turned it on for the translucent entities
        enableLightmap(partial);
        this.mc.effectRenderer.renderLitParticles(view, partial);
        RenderHelper.disableStandardItemLighting();
        setupFog(0, partial);
        this.mc.effectRenderer.renderParticles(view, partial);
        disableLightmap(partial);
        ParticleOrder.endAfter();
        if (ParticleOrder.weatherAfter()) {
            // the state vanilla's call had: no depth written, faces culled, the world's fog (set above)
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_CULL_FACE);
            ParticleOrder.weather(true);
            try {
                renderRainSnow(partial);
            } finally {
                ParticleOrder.weather(false);
            }
            OpenGlHelper.glBlendFunc(770, 771, 1, 0);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
        // back to what the translucent entities expect: no depth written, no blend, their light
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_BLEND);
        RenderHelper.enableStandardItemLighting();
    }
}
