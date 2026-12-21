package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** End sky flashes: a sprite, a burst of sky light and a distant sound every so often. */
public final class EndFlashes {

    private static final ResourceLocation SPRITE = new ResourceLocation(FutureOld.MOD_ID, "textures/environment/end_flash.png");
    private static final ResourceLocation SOUND = new ResourceLocation(FutureOld.MOD_ID, "weather.end_flash");
    /** dimension_type/the_end: visual/sky_light_color. */
    public static final float SKY_R = 0xAC / 255.0F, SKY_G = 0x60 / 255.0F, SKY_B = 0xCD / 255.0F;

    private static long flashSeed = Long.MIN_VALUE;
    private static int offset;
    private static int duration;
    private static float intensity;
    private static float oldIntensity;
    private static float xAngle;
    private static float yAngle;
    private static World ticked;

    public EndFlashes() {}

    public static boolean has(World world) {
        return world != null && world.provider.dimensionId == 1;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        if (!has(world)) {
            ticked = null;
            intensity = oldIntensity = 0.0F;
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        if (world != ticked) {
            ticked = world;
            flashSeed = Long.MIN_VALUE;
            intensity = 0.0F;
        }
        long clock = world.getTotalWorldTime();
        parameters(clock);
        oldIntensity = intensity;
        intensity = intensity(clock);
        if (intensity > 0.0F && oldIntensity <= 0.0F && !(mc.currentScreen instanceof net.minecraft.client.gui.GuiWinGame)
            && mc.renderViewEntity != null) {
            mc.getSoundHandler()
                .playDelayedSound(new Sound(mc.renderViewEntity, xAngle, yAngle), 30);
        }
    }

    private static void parameters(long clock) {
        long seed = clock / 600L;
        if (seed != flashSeed) {
            // RandomSource.createThreadLocalInstance: java.util.Random's generator; Mth.randomBetween(Inclusive)
            Random random = new Random(seed);
            random.nextFloat();
            offset = random.nextInt(201);
            int max = Math.min(380, 600 - offset);
            duration = random.nextInt(max - 100 + 1) + 100;
            xAngle = random.nextFloat() * 70.0F - 60.0F;
            yAngle = random.nextFloat() * 360.0F - 180.0F;
            flashSeed = seed;
        }
    }

    private static float intensity(long clock) {
        long within = clock % 600L;
        return within >= offset && within <= offset + duration
            ? MathHelper.sin((within - offset) * (float) Math.PI / duration)
            : 0.0F;
    }

    /** The flash's brightness now, 0 out of the End. */
    public static float intensity(float partial) {
        return has(Minecraft.getMinecraft().theWorld) ? oldIntensity + (intensity - oldIntensity) * partial : 0.0F;
    }

    /** What the flash adds to the lightmap's sky factor (LightmapRenderStateExtractor). */
    public static float skyFactor(float partial) {
        float i = intensity(partial);
        if (i <= 0.0F) {
            return 0.0F;
        }
        return WorldFog.dragonFog(Minecraft.getMinecraft().theWorld) ? i / 3.0F : i;
    }

    /** SkyRenderer.renderEndFlash, after the End's sky (its GL state: blend on, depth mask off, no fog). */
    public static void renderSky(float partial) {
        float i = intensity(partial);
        if (i <= 1.0E-5F) {
            return;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(SPRITE);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        // BlendFunction.OVERLAY: added to the sky
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glColor4f(i, i, i, i);
        GL11.glPushMatrix();
        GL11.glRotatef(180.0F - yAngle, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-90.0F - xAngle, 1.0F, 0.0F, 0.0F);
        GL11.glTranslatef(0.0F, 100.0F, 0.0F);
        GL11.glScalef(60.0F, 1.0F, 60.0F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(-1.0D, 0.0D, -1.0D, 0.0D, 0.0D);
        t.addVertexWithUV(1.0D, 0.0D, -1.0D, 1.0D, 0.0D);
        t.addVertexWithUV(1.0D, 0.0D, 1.0D, 1.0D, 1.0D);
        t.addVertexWithUV(-1.0D, 0.0D, 1.0D, 0.0D, 1.0D);
        t.draw();
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** DirectionalSoundInstance: 10 blocks from the camera towards the flash, heard everywhere alike. */
    private static final class Sound extends MovingSound {

        private final EntityLivingBase camera;
        private final float dx, dy, dz;

        Sound(EntityLivingBase camera, float xAngle, float yAngle) {
            super(SOUND);
            this.camera = camera;
            // Vec3.directionFromRotation
            float yRad = -yAngle * (float) (Math.PI / 180.0) - (float) Math.PI;
            float xRad = -xAngle * (float) (Math.PI / 180.0);
            float horizontal = -MathHelper.cos(xRad);
            this.dx = MathHelper.sin(yRad) * horizontal * 10.0F;
            this.dy = MathHelper.sin(xRad) * 10.0F;
            this.dz = MathHelper.cos(yRad) * horizontal * 10.0F;
            this.field_147666_i = ISound.AttenuationType.NONE;
            this.update();
        }

        @Override
        public void update() {
            this.xPosF = (float) this.camera.posX + this.dx;
            this.yPosF = (float) this.camera.posY + this.dy;
            this.zPosF = (float) this.camera.posZ + this.dz;
        }
    }
}
