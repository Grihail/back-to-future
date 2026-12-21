package com.futureold.client;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.EntityViewRenderEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.block.BlockMilk;
import com.futureold.block.BlockPowderSnow;
import com.futureold.entity.Darkness;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Darkness effect on the own player: dimmer pulsing light, close dark fog and no sky. */
public final class DarknessClient {

    private static float factor;
    private static float factorPrevious;

    /** getEffectBlendFactor at a partial tick. */
    public static float blend(float partial) {
        return factorPrevious + (factor - factorPrevious) * partial;
    }

    /** calculateDarknessScale: what the light loses (before the gamma). */
    public static float scale(EntityLivingBase camera, float blend, float partial) {
        float darkness = 0.45F * blend;
        return Math.max(0.0F, MathHelper.cos((camera.ticksExisted - partial) * (float) Math.PI * 0.025F) * darkness);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        factorPrevious = factor;
        if (mc.thePlayer == null) {
            factor = factorPrevious = 0.0F;
            return;
        }
        PotionEffect effect = Darkness.of(mc.thePlayer);
        float target = effect != null && effect.getDuration() > Darkness.BLEND_TICKS ? 1.0F : 0.0F;
        float step = 1.0F / Darkness.BLEND_TICKS;
        factor += MathHelper.clamp_float(target - factor, -step, step);
    }

    @SubscribeEvent
    public void onFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (!(event.entity instanceof EntityLivingBase) || Darkness.of((EntityLivingBase) event.entity) == null
            || event.block.getMaterial() == Material.lava) {
            return;
        }
        setFog(event.farPlaneDistance, (float) event.renderPartialTicks);
    }

    /** Keeps the darkness fog when another fog (water, another mod's) cancels FogDensity. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        if (!event.isCanceled() || !(event.entity instanceof EntityLivingBase)
            || event.block.getMaterial() == Material.lava || event.block instanceof BlockPowderSnow
            || event.block instanceof BlockMilk) {
            return;
        }
        EntityLivingBase entity = (EntityLivingBase) event.entity;
        if (Darkness.of(entity) == null || entity.isPotionActive(Potion.blindness)) {
            return;
        }
        setFog(Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16.0F, (float) event.renderPartialTicks);
    }

    /** DarknessFogEnvironment.setupFog: from the render distance in to 15 blocks by the blend, starting at 3/4. */
    private static void setFog(float renderDistance, float partial) {
        float distance = renderDistance + (15.0F - renderDistance) * blend(partial);
        GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
        GL11.glFogf(GL11.GL_FOG_START, distance * 0.75F);
        GL11.glFogf(GL11.GL_FOG_END, distance);
    }

    /** With blindness or darkness there is no sky at all, only the fog's color. */
    public static boolean skyBlocked() {
        EntityLivingBase camera = Minecraft.getMinecraft().renderViewEntity;
        return camera != null && (camera.isPotionActive(Potion.blindness) || Darkness.of(camera) != null);
    }

    /** What the fog color is multiplied by: (1 - blend)², except in lava and powder snow. */
    public static float fogScale(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        float darkness = blend(partial);
        if (darkness <= 0.0F || mc.theWorld == null || mc.renderViewEntity == null) {
            return 1.0F;
        }
        net.minecraft.block.Block block = ActiveRenderInfo.getBlockAtEntityViewpoint(mc.theWorld, mc.renderViewEntity, partial);
        if (block.getMaterial() == Material.lava || block instanceof BlockPowderSnow) {
            return 1.0F;
        }
        return (1.0F - darkness) * (1.0F - darkness);
    }
}
