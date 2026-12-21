package com.futureold.client;

import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderBlockOverlayEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.WaterLook;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Under water as in 26.3: biome water fog the eyes adjust to, a faint overlay and ambient sounds. */
public final class WaterView {

    private static final ResourceLocation OVERLAY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/misc/underwater.png");

    private final Random random = new Random();
    /** 26.3's waterVisionTime: up 1 a tick under water to 600, down 10 a tick out of it. */
    private int visionTime;
    private boolean wasUnder;
    private Loop loop;
    /** The fog color shown, going to the biome's over 5 seconds as 26.3's (RGB 0..1), and when it last changed. */
    private float[] fog;
    private float[] fogFrom;
    private int fogTarget = -1;
    private long fogChanged;

    private static boolean under(Minecraft mc) {
        return mc.thePlayer != null && mc.thePlayer.isInsideOfMaterial(Material.water);
    }

    /** The one the client listens with (its eyes' time). */
    private static WaterView instance;

    public WaterView() {
        instance = this;
    }

    /** LocalPlayer.getWaterVision of the own player: 0 with its eyes out of water. */
    public static float waterVision() {
        WaterView v = instance;
        return v != null && under(Minecraft.getMinecraft()) ? v.vision() : 0.0F;
    }

    /** LocalPlayer.getWaterVision. */
    private float vision() {
        if (this.visionTime >= 600) {
            return 1.0F;
        }
        float a = MathHelper.clamp_float(this.visionTime / 100.0F, 0.0F, 1.0F);
        float b = this.visionTime < 100 ? 0.0F : MathHelper.clamp_float((this.visionTime - 100) / 500.0F, 0.0F, 1.0F);
        return a * 0.6F + b * 0.39999998F;
    }

    private WaterLook.Look look(Minecraft mc) {
        EntityClientPlayerMP p = mc.thePlayer;
        return WaterLook.of(
            com.futureold.compat.Height.biome(
                mc.theWorld,
                MathHelper.floor_double(p.posX),
                MathHelper.floor_double(p.posY + p.getEyeHeight()),
                MathHelper.floor_double(p.posZ)));
    }

    // ------------------------------------------------------------------ the tick: eyes and sounds

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.theWorld == null || mc.thePlayer == null || mc.isGamePaused()) {
            return;
        }
        boolean under = under(mc);
        this.visionTime = under ? Math.min(600, this.visionTime + 1) : Math.max(0, this.visionTime - 10);
        if (under != this.wasUnder) {
            play(mc, under ? "ambient.underwater.enter" : "ambient.underwater.exit");
            if (under && (this.loop == null || this.loop.isDonePlaying())) {
                this.loop = new Loop();
                mc.getSoundHandler()
                    .playSound(this.loop);
            }
        }
        this.wasUnder = under;
        if (under) {
            // 26.3's UnderwaterAmbientSoundHandler
            float f = this.random.nextFloat();
            if (f < 1.0E-4F) {
                play(mc, "ambient.underwater.loop.additions.ultra_rare");
            } else if (f < 0.001F) {
                play(mc, "ambient.underwater.loop.additions.rare");
            } else if (f < 0.01F) {
                play(mc, "ambient.underwater.loop.additions");
            }
        }
    }

    private static void play(Minecraft mc, String name) {
        mc.getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation(FutureOld.MOD_ID, name), 1.0F));
    }

    /** 26.3's UnderwaterAmbientSoundInstance: looped while under water, fading in and out over 2 seconds. */
    private static final class Loop extends MovingSound {

        private int fade;

        Loop() {
            super(new ResourceLocation(FutureOld.MOD_ID, "ambient.underwater.loop"));
            this.repeat = true;
            this.field_147665_h = 0;
            this.volume = 1.0E-4F;
            this.field_147666_i = ISound.AttenuationType.NONE;
        }

        @Override
        public void update() {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || mc.thePlayer.isDead) {
                this.donePlaying = true;
                return;
            }
            this.fade += under(mc) ? 1 : -1;
            this.fade = Math.min(this.fade, 40);
            if (this.fade < 0) {
                this.donePlaying = true;
                return;
            }
            this.volume = Math.max(0.0F, this.fade / 40.0F);
        }
    }

    /** 26.3's water ambience for 1.7.10's flowing water. */
    @SubscribeEvent
    public void onSound(PlaySoundEvent17 event) {
        if ("liquid.water".equals(event.name) && event.sound instanceof PositionedSoundRecord) {
            ISound s = event.sound;
            event.result = new PositionedSoundRecord(
                new ResourceLocation(FutureOld.MOD_ID, "block.water.ambient"),
                s.getVolume(),
                s.getPitch(),
                s.getXPosF(),
                s.getYPosF(),
                s.getZPosF());
        }
    }

    // ------------------------------------------------------------------ the fog

    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.block.getMaterial() != Material.water || mc.theWorld == null) {
            return;
        }
        int target = look(mc).fog;
        float[] want = { (target >> 16 & 255) / 255.0F, (target >> 8 & 255) / 255.0F, (target & 255) / 255.0F };
        long now = System.currentTimeMillis();
        if (this.fog == null) {
            this.fog = want;
            this.fogTarget = target;
        } else if (target != this.fogTarget) {
            this.fogFrom = this.fog.clone();
            this.fogTarget = target;
            this.fogChanged = now;
        }
        if (this.fogFrom != null) {
            float t = Math.min(1.0F, (now - this.fogChanged) / 5000.0F);
            for (int i = 0; i < 3; i++) {
                this.fog[i] = this.fogFrom[i] + (want[i] - this.fogFrom[i]) * t;
            }
            if (t >= 1.0F) {
                this.fogFrom = null;
            }
        } else {
            this.fog = want;
        }
        // The fog brightens as the eyes adjust to the water
        float u = vision();
        float r = this.fog[0];
        float g = this.fog[1];
        float b = this.fog[2];
        if (r > 0.0F && g > 0.0F && b > 0.0F) {
            float v = Math.min(1.0F / r, Math.min(1.0F / g, 1.0F / b));
            r = r * (1.0F - u) + r * v * u;
            g = g * (1.0F - u) + g * v * u;
            b = b * (1.0F - u) + b * v * u;
        }
        event.red = r;
        event.green = g;
        event.blue = b;
    }

    /** Linear, from 8 blocks behind the eyes to the biome's distance times the eyes' getting used (at least 1/4). */
    @SubscribeEvent
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.block.getMaterial() != Material.water || mc.theWorld == null) {
            return;
        }
        float end = look(mc).end * Math.max(0.25F, vision());
        GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
        GL11.glFogf(GL11.GL_FOG_START, WaterLook.fogStart);
        GL11.glFogf(GL11.GL_FOG_END, end);
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------ the overlay

    /** 26.3's ScreenEffectRenderer water: its texture, the player's light at alpha 0.1, moving with the look. */
    @SubscribeEvent
    public void onOverlay(RenderBlockOverlayEvent event) {
        if (event.overlayType != RenderBlockOverlayEvent.OverlayType.WATER) {
            return;
        }
        event.setCanceled(true);
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager()
            .bindTexture(OVERLAY);
        float b = event.player.getBrightness(event.renderPartialTicks);
        GL11.glColor4f(b, b, b, 0.1F);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        float u = -event.player.rotationYaw / 64.0F;
        float v = event.player.rotationPitch / 64.0F;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(-1.0D, -1.0D, -0.5D, 4.0F + u, 4.0F + v);
        t.addVertexWithUV(1.0D, -1.0D, -0.5D, u, 4.0F + v);
        t.addVertexWithUV(1.0D, 1.0D, -0.5D, u, v);
        t.addVertexWithUV(-1.0D, 1.0D, -0.5D, 4.0F + u, v);
        t.draw();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_BLEND);
    }

}
