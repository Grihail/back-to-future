package com.futureold.client;

import java.lang.reflect.Field;
import java.net.URL;

import javax.sound.sampled.AudioFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import com.futureold.FutureOld;
import com.futureold.ModConfig;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystem;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.codecs.CodecJOrbis;

/** Wind sound in elytra free flight, louder on the side where blocks pass close. */
public class FlightWind {

    private static final double RANGE = 6.0D;
    private static final int RAYS = 12;
    /** Flight speeds (blocks a tick) from silent to full. */
    private static final double SPEED_MIN = 0.3D, SPEED_FULL = 1.8D;
    /** The mono wind's name in the sound system. */
    private static final String BUFFER = "futureold_flight_wind.mono";
    private static final float BASE_VOLUME = 0.6F;

    private static Field sndManager, sndSystem;
    /** The decoded mono wind, or null (not decoded yet), or an empty array (it failed). */
    private static byte[] mono;
    private static AudioFormat monoFormat;

    /** The sound system the wind is loaded into (a reloaded one has none of it). */
    private SoundSystem system;
    private final Voice[] voices = { new Voice("futureold_flight_wind_left"), new Voice("futureold_flight_wind_right") };

    private static SoundSystem systemOf(SoundManager m) {
        try {
            if (sndSystem == null) {
                sndSystem = ReflectionHelper.findField(SoundManager.class, "sndSystem", "field_148620_e");
            }
            return (SoundSystem) sndSystem.get(m);
        } catch (Exception e) {
            return null;
        }
    }

    private static SoundSystem system() {
        try {
            if (sndManager == null) {
                sndManager = ReflectionHelper.findField(SoundHandler.class, "sndManager", "field_147694_f");
            }
            return systemOf(
                (SoundManager) sndManager.get(
                    Minecraft.getMinecraft()
                        .getSoundHandler()));
        } catch (Exception e) {
            return null;
        }
    }

    /** SoundManager.setListener, after: in free flight the listener's look and up are the frame's. */
    public static void orientListener(SoundManager manager, float partial) {
        double[] fr = FreeFlight.frame(partial);
        if (fr == null) {
            return;
        }
        SoundSystem s = systemOf(manager);
        if (s != null) {
            s.setListenerOrientation(
                (float) fr[0],
                (float) fr[1],
                (float) fr[2],
                (float) fr[3],
                (float) fr[4],
                (float) fr[5]);
        }
    }

    /** A URL that reads through the resource manager: the mod's sounds come from its pack of 26.4's files, not the jar. */
    private static URL resource(ResourceLocation file) throws java.net.MalformedURLException {
        return new URL(null, "futureold-resource:" + file, new java.net.URLStreamHandler() {

            @Override
            protected java.net.URLConnection openConnection(URL u) {
                return new java.net.URLConnection(u) {

                    @Override
                    public void connect() {}

                    @Override
                    public java.io.InputStream getInputStream() throws java.io.IOException {
                        return Minecraft.getMinecraft()
                            .getResourceManager()
                            .getResource(file)
                            .getInputStream();
                    }
                };
            }
        });
    }

    /** The elytra's wind loop decoded and mixed down to mono (once). */
    private static boolean decode() {
        if (mono != null) {
            return mono.length > 0;
        }
        mono = new byte[0];
        CodecJOrbis codec = new CodecJOrbis();
        try {
            URL url = resource(new ResourceLocation(FutureOld.MOD_ID, "sounds/item/elytra/elytra_loop.ogg"));
            if (!codec.initialize(url)) {
                return false;
            }
            SoundBuffer all = codec.readAll();
            AudioFormat f = all == null ? null : all.audioFormat;
            if (f == null || f.getSampleSizeInBits() != 16 || f.getChannels() < 1) {
                return false;
            }
            int channels = f.getChannels();
            boolean big = f.isBigEndian();
            byte[] in = all.audioData;
            int frames = in.length / (2 * channels);
            byte[] out = new byte[frames * 2];
            for (int i = 0; i < frames; i++) {
                int sum = 0;
                for (int c = 0; c < channels; c++) {
                    int at = (i * channels + c) * 2;
                    sum += big ? (short) ((in[at] << 8) | (in[at + 1] & 0xFF))
                        : (short) ((in[at + 1] << 8) | (in[at] & 0xFF));
                }
                int s = sum / channels;
                if (big) {
                    out[i * 2] = (byte) (s >> 8);
                    out[i * 2 + 1] = (byte) s;
                } else {
                    out[i * 2] = (byte) s;
                    out[i * 2 + 1] = (byte) (s >> 8);
                }
            }
            mono = out;
            monoFormat = new AudioFormat(f.getSampleRate(), 16, 1, true, big);
            return true;
        } catch (Exception e) {
            FutureOld.LOGGER.warn("Free flight's wind: the elytra's loop could not be decoded", e);
            return false;
        } finally {
            codec.cleanup();
        }
    }

    /** Each tick: the rays, and the voices' targets eased. */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld == null) {
            stop();
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        for (Voice v : this.voices) {
            v.tickStart();
        }
        double[] fr = FreeFlight.frame(1.0F);
        double vx = p.posX - p.prevPosX, vy = p.posY - p.prevPosY, vz = p.posZ - p.prevPosZ;
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double s = fr == null ? 0.0D : Math.max(0.0D, Math.min(1.0D, (speed - SPEED_MIN) / (SPEED_FULL - SPEED_MIN)));
        double[][] hits = s > 0.0D && ModConfig.elytraWindVolume > 0.0D ? listen(p, fr, vx / speed, vy / speed, vz / speed)
            : null;
        for (int side = 0; side < 2; side++) {
            Voice v = this.voices[side];
            double target = hits == null ? 0.0D : s * Math.min(1.0D, hits[side][3] / 1.2D);
            v.gain += (target - v.gain) * 0.25D;
            if (v.gain < 0.002D && target == 0.0D) {
                v.gain = 0.0D;
            }
            if (hits != null && hits[side][3] > 0.0D) {
                double w = hits[side][3];
                if (v.prevGain == 0.0D && v.gain > 0.0D) { // a new place: no glide from the old one
                    v.prevX = v.x = hits[side][0] / w;
                    v.prevY = v.y = hits[side][1] / w;
                    v.prevZ = v.z = hits[side][2] / w;
                } else {
                    v.x += (hits[side][0] / w - v.x) * 0.4D;
                    v.y += (hits[side][1] / w - v.y) * 0.4D;
                    v.z += (hits[side][2] / w - v.z) * 0.4D;
                }
            }
        }
    }

    /** Each frame: the voices' loudness and place between the ticks' values. */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        boolean sounding = false;
        for (Voice v : this.voices) {
            sounding |= v.gain > 0.0D || v.prevGain > 0.0D;
        }
        if (!sounding) {
            stop();
            return;
        }
        SoundSystem system = system();
        if (system == null || !decode()) {
            return;
        }
        if (system != this.system) {
            this.system = system;
            system.loadSound(mono, monoFormat, BUFFER);
            for (Voice v : this.voices) {
                v.created = false;
            }
        }
        float partial = event.renderTickTime;
        float level = mc.isGamePaused() ? 0.0F
            : BASE_VOLUME * mc.gameSettings.getSoundLevel(SoundCategory.PLAYERS) * (float) ModConfig.elytraWindVolume;
        for (Voice v : this.voices) {
            v.frame(system, partial, level);
        }
    }

    /** The rays: for the left and the right, the hits' weighted sum of places and the weights' sum. */
    private static double[][] listen(EntityPlayerSP p, double[] fr, double nx, double ny, double nz) {
        // the camera's right: forward x up
        double rx = fr[1] * fr[5] - fr[2] * fr[4], ry = fr[2] * fr[3] - fr[0] * fr[5], rz = fr[0] * fr[4] - fr[1] * fr[3];
        // two directions across the flight: n x up, or n x east when flying straight up or down
        double ax = -nz, ay = 0.0D, az = nx;
        double al = Math.sqrt(ax * ax + az * az);
        if (al < 0.1D) {
            ax = 0.0D;
            ay = nz;
            az = -ny;
            al = Math.sqrt(ay * ay + az * az);
        }
        ax /= al;
        ay /= al;
        az /= al;
        double bx = ay * nz - az * ny, by = az * nx - ax * nz, bz = ax * ny - ay * nx;
        double cx = p.posX, cy = (p.boundingBox.minY + p.boundingBox.maxY) * 0.5D, cz = p.posZ;
        double[][] sums = new double[2][4];
        for (int ring = 0; ring < 2; ring++) {
            double ahead = ring == 0 ? 0.0D : 2.0D;
            double weight = ring == 0 ? 1.0D : 0.6D;
            double ox = cx + nx * ahead, oy = cy + ny * ahead, oz = cz + nz * ahead;
            for (int k = 0; k < RAYS; k++) {
                double ang = 2.0D * Math.PI * k / RAYS;
                double c = Math.cos(ang), sn = Math.sin(ang);
                double dx = ax * c + bx * sn, dy = ay * c + by * sn, dz = az * c + bz * sn;
                MovingObjectPosition hit = p.worldObj.func_147447_a(
                    Vec3.createVectorHelper(ox, oy, oz),
                    Vec3.createVectorHelper(ox + dx * RANGE, oy + dy * RANGE, oz + dz * RANGE),
                    false,
                    true,
                    false);
                if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || hit.hitVec == null) {
                    continue;
                }
                double hx = hit.hitVec.xCoord - ox, hy = hit.hitVec.yCoord - oy, hz = hit.hitVec.zCoord - oz;
                double close = Math.max(0.0D, 1.0D - Math.sqrt(hx * hx + hy * hy + hz * hz) / RANGE);
                double w = close * close * weight;
                if (w <= 0.0D) {
                    continue;
                }
                double[] sum = sums[dx * rx + dy * ry + dz * rz > 0.0D ? 1 : 0];
                sum[0] += hit.hitVec.xCoord * w;
                sum[1] += hit.hitVec.yCoord * w;
                sum[2] += hit.hitVec.zCoord * w;
                sum[3] += w;
            }
        }
        return sums;
    }

    private void stop() {
        for (Voice v : this.voices) {
            if (v.created && this.system != null) {
                this.system.removeSource(v.name);
            }
            v.created = false;
            v.gain = v.prevGain = 0.0D;
        }
    }

    /** One side's wind. */
    private static final class Voice {

        final String name;
        boolean created;
        /** Loudness 0..1 and place, now and at the tick's start. */
        double gain, prevGain;
        double x, y, z, prevX, prevY, prevZ;

        Voice(String name) {
            this.name = name;
        }

        void tickStart() {
            this.prevGain = this.gain;
            this.prevX = this.x;
            this.prevY = this.y;
            this.prevZ = this.z;
        }

        void frame(SoundSystem system, float partial, float level) {
            double g = this.prevGain + (this.gain - this.prevGain) * partial;
            float x = (float) (this.prevX + (this.x - this.prevX) * partial);
            float y = (float) (this.prevY + (this.y - this.prevY) * partial);
            float z = (float) (this.prevZ + (this.z - this.prevZ) * partial);
            if (!this.created) {
                if (g <= 0.0D) {
                    return;
                }
                system.newSource(false, this.name, BUFFER, true, x, y, z, SoundSystemConfig.ATTENUATION_NONE, 0.0F);
                system.setVolume(this.name, 0.0F);
                system.play(this.name);
                this.created = true;
            }
            system.setPosition(this.name, x, y, z);
            system.setVolume(this.name, (float) (g * level));
        }
    }
}
