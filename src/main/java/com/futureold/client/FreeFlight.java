package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.futureold.ModConfig;
import com.futureold.entity.Elytra;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Free elytra flight: the player turns in its own frame so it can loop and roll, and the camera rolls too. */
public final class FreeFlight {

    /** Degrees a tick the strafing keys turn (yaw) or roll at full input. */
    private static final double KEY_TURN = 4.0D, KEY_ROLL = 9.0D;
    /** The camera's lean: degrees per degree of yaw a tick, the most. */
    private static final float LEAN = 1.6F, LEAN_MAX = 22.0F;
    /** Degrees a tick of banking at a 90 degree roll and strength 1. */
    private static final double BANK_TURN = 3.5D;
    /** Sneak's levelling: the share of the roll taken back a tick, and its degrees a tick the most. */
    private static final double LEVEL_SHARE = 0.25D, LEVEL_MAX = 12.0D;

    /** On: the own player glides with free flight. */
    private static boolean active;
    /** The frame now and at the start of the tick: forward and up. */
    private static final double[] f = new double[3], u = new double[3], pf = new double[3], pu = new double[3];
    /** The yaw and pitch last written to the player, to notice the game setting them (a teleport). */
    private static float lastYaw, lastPitch;
    /** The roll left to level after the glide, now and at the start of the tick. */
    private static float residual, prevResidual;
    /** The mouse's turn not made yet: pitch up, yaw right, roll right (degrees). */
    private static double pendPitch, pendYaw, pendRoll;
    /** The last frame the mouse's turn was made (System.nanoTime), 0: none yet. */
    private static long lastFrame;
    /** The yaw the mouse made this tick, and the camera's lean now and at the start of the tick. */
    private static double tickYaw;
    private static float lean, prevLean;
    /** The keys' turn a tick, eased toward the keys. */
    private static double keyRate;

    public FreeFlight() {}

    private static boolean shouldFly(EntityPlayerSP p) {
        return ModConfig.elytraFreeFlight && Elytra.isFlying(p)
            && !p.capabilities.isFlying
            && !p.isInWater()
            && !p.handleLavaMovement()
            && p.ridingEntity == null;
    }

    // ------------------------------------------------------------------ the frame

    /** The frame of yaw, pitch and roll (the game's degrees: yaw 0 looks to +Z, pitch is positive down). */
    private static void fromAngles(float yaw, float pitch, float roll, double[] fw, double[] up) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch), r = Math.toRadians(roll);
        double sy = Math.sin(y), cy = Math.cos(y), sp = Math.sin(p), cp = Math.cos(p);
        fw[0] = -sy * cp;
        fw[1] = -sp;
        fw[2] = cy * cp;
        // level up and right of this yaw and pitch, then rolled
        double ux = -sy * sp, uy = cp, uz = cy * sp;
        double rx = -cy, rz = -sy;
        double cr = Math.cos(r), sr = Math.sin(r);
        up[0] = ux * cr + rx * sr;
        up[1] = uy * cr;
        up[2] = uz * cr + rz * sr;
    }

    /** Yaw, pitch and roll of a frame; straight up or down the yaw stays near nearYaw. */
    private static float[] toAngles(double[] fw, double[] up, float nearYaw) {
        double fy = Math.max(-1.0D, Math.min(1.0D, fw[1]));
        float pitch = (float) Math.toDegrees(-Math.asin(fy));
        double horizontal = Math.sqrt(fw[0] * fw[0] + fw[2] * fw[2]);
        float yaw = horizontal < 1.0E-4D ? nearYaw : (float) Math.toDegrees(Math.atan2(-fw[0], fw[2]));
        yaw += 360.0F * Math.round((nearYaw - yaw) / 360.0F);
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        double sy = Math.sin(y), cy = Math.cos(y), sp = Math.sin(p), cp = Math.cos(p);
        double alongUp = up[0] * -sy * sp + up[1] * cp + up[2] * cy * sp;
        double alongRight = up[0] * -cy + up[2] * -sy;
        float roll = (float) Math.toDegrees(Math.atan2(alongRight, alongUp));
        return new float[] { yaw, pitch, roll };
    }

    /** Right = forward x up. */
    private static double[] right(double[] fw, double[] up) {
        return new double[] { fw[1] * up[2] - fw[2] * up[1], fw[2] * up[0] - fw[0] * up[2],
            fw[0] * up[1] - fw[1] * up[0] };
    }

    /** Turns {@code a} toward {@code b} by the angle (b is a's perpendicular): a = a cos + b sin, b = b cos - a sin. */
    private static void turn(double[] a, double[] b, double degrees) {
        if (degrees == 0.0D) {
            return;
        }
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        for (int i = 0; i < 3; i++) {
            double ai = a[i], bi = b[i];
            a[i] = ai * c + bi * s;
            b[i] = bi * c - ai * s;
        }
    }

    /** Pitch up, yaw right and roll right about the frame's own axes. */
    private static void rotateLocal(double[] fw, double[] up, double pitchUp, double yawRight, double rollRight) {
        if (pitchUp != 0.0D) {
            turn(fw, up, pitchUp);
        }
        if (yawRight != 0.0D) {
            double[] r = right(fw, up);
            turn(fw, r, yawRight);
        }
        if (rollRight != 0.0D) {
            double[] r = right(fw, up);
            turn(up, r, rollRight);
        }
        normalize(fw, up);
    }

    /** Turns the frame about the world's vertical (yaw grows). */
    private static void rotateWorldYaw(double[] fw, double[] up, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        for (double[] v : new double[][] { fw, up }) {
            double x = v[0], z = v[2];
            v[0] = x * c - z * s;
            v[2] = x * s + z * c;
        }
    }

    /** Keeps the frame unit and square, against rounding over many turns. */
    private static void normalize(double[] fw, double[] up) {
        scale(fw);
        double d = fw[0] * up[0] + fw[1] * up[1] + fw[2] * up[2];
        for (int i = 0; i < 3; i++) {
            up[i] -= fw[i] * d;
        }
        scale(up);
    }

    private static void scale(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l > 1.0E-9D) {
            v[0] /= l;
            v[1] /= l;
            v[2] /= l;
        }
    }

    /** The frame between the tick's start and now (linear, then made square: the turn of a tick is small). */
    private static float[] interpolated(float partial, float nearYaw) {
        double[] fw = new double[3], up = new double[3];
        for (int i = 0; i < 3; i++) {
            fw[i] = pf[i] + (f[i] - pf[i]) * partial;
            up[i] = pu[i] + (u[i] - pu[i]) * partial;
        }
        normalize(fw, up);
        return toAngles(fw, up, nearYaw);
    }

    /** Frame interpolated for this frame (forward then up), or null when not in free flight. */
    public static double[] frame(float partial) {
        if (!active) {
            return null;
        }
        double[] fw = new double[3], up = new double[3];
        for (int i = 0; i < 3; i++) {
            fw[i] = pf[i] + (f[i] - pf[i]) * partial;
            up[i] = pu[i] + (u[i] - pu[i]) * partial;
        }
        normalize(fw, up);
        return new double[] { fw[0], fw[1], fw[2], up[0], up[1], up[2] };
    }

    /** Writes the frame's direction to the player; {@code shiftPrev}: moves the previous angles by as much. */
    private static void apply(EntityPlayerSP p, boolean shiftPrev) {
        float[] a = toAngles(f, u, p.rotationYaw);
        if (shiftPrev) {
            p.prevRotationYaw += a[0] - p.rotationYaw;
            p.prevRotationPitch += a[1] - p.rotationPitch;
        }
        p.rotationYaw = a[0];
        p.rotationPitch = a[1];
        lastYaw = a[0];
        lastPitch = a[1];
    }

    /** Starts the frame from the player's direction, level, or keeps the roll if the game turned the player. */
    private static void resync(EntityPlayerSP p, float roll) {
        fromAngles(p.rotationYaw, p.rotationPitch, roll, f, u);
        System.arraycopy(f, 0, pf, 0, 3);
        System.arraycopy(u, 0, pu, 0, 3);
        lastYaw = p.rotationYaw;
        lastPitch = p.rotationPitch;
    }

    private static boolean turnedByGame(EntityPlayerSP p) {
        return Math.abs(p.rotationYaw - lastYaw) > 0.01F || Math.abs(p.rotationPitch - lastPitch) > 0.01F;
    }

    // ------------------------------------------------------------------ hooks

    /** Turns the frame by the mouse; false lets vanilla's setAngles handle it. */
    public static boolean mouse(EntityPlayerSP p, float dx, float dy) {
        if (!active || p != Minecraft.getMinecraft().thePlayer) {
            return false;
        }
        if (turnedByGame(p)) {
            resync(p, toAngles(f, u, lastYaw)[2]);
        }
        double side = dx * 0.15D;
        pendPitch += dy * 0.15D;
        if (ModConfig.elytraMouseRoll) {
            pendRoll += side;
        } else {
            pendYaw += side;
        }
        long now = System.nanoTime();
        double dt = lastFrame == 0L ? 0.0D : Math.min(0.25D, (now - lastFrame) / 1.0E9D);
        lastFrame = now;
        double tau = ModConfig.elytraSmoothing;
        double share = tau <= 0.0D ? 1.0D : 1.0D - Math.exp(-dt / tau);
        double up = pendPitch * share, yaw = pendYaw * share, roll = pendRoll * share;
        pendPitch -= up;
        pendYaw -= yaw;
        pendRoll -= roll;
        tickYaw += yaw;
        rotateLocal(f, u, up, yaw, roll);
        rotateLocal(pf, pu, up, yaw, roll);
        apply(p, true);
        return true;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null) {
            active = false;
            residual = prevResidual = 0.0F;
            return;
        }
        if (mc.isGamePaused()) { // the client's ticks go on through singleplayer's pause, the player's do not
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            System.arraycopy(f, 0, pf, 0, 3);
            System.arraycopy(u, 0, pu, 0, 3);
            prevResidual = residual;
            prevLean = lean;
            return;
        }
        // END: after the player's tick read the keys
        boolean fly = shouldFly(p);
        if (!fly) {
            if (active) {
                float roll = toAngles(f, u, p.rotationYaw)[2] + lean;
                residual = prevResidual = roll;
                active = false;
                pendPitch = pendYaw = pendRoll = 0.0D;
                lean = prevLean = 0.0F;
                keyRate = tickYaw = 0.0D;
                lastFrame = 0L;
                sendRoll(0.0F, true);
            }
            residual *= 0.7F;
            if (Math.abs(residual) < 0.1F) {
                residual = 0.0F;
            }
            return;
        }
        if (!active) {
            active = true;
            resync(p, residual);
            residual = prevResidual = 0.0F;
        } else if (turnedByGame(p)) {
            resync(p, toAngles(f, u, lastYaw)[2]);
        }
        float[] a = toAngles(f, u, p.rotationYaw);
        boolean mouseRoll = ModConfig.elytraMouseRoll;
        // the keys, eased in and out (strafe is positive to the left)
        double keys = -p.movementInput.moveStrafe * (mouseRoll ? KEY_TURN : KEY_ROLL);
        keyRate += (keys - keyRate) * 0.35D;
        if (Math.abs(keyRate) < 0.01D) {
            keyRate = 0.0D;
        }
        double cosPitch = Math.cos(Math.toRadians(a[1]));
        if (mouseRoll) {
            rotateLocal(f, u, 0.0D, keyRate, 0.0D);
            double bank = Math.sin(Math.toRadians(a[2])) * cosPitch * BANK_TURN * ModConfig.elytraBanking;
            rotateWorldYaw(f, u, bank);
        } else {
            rotateLocal(f, u, 0.0D, 0.0D, keyRate);
        }
        boolean level = p.movementInput.sneak;
        if (level) { // sneak levels the frame: its roll back toward 0
            double roll = toAngles(f, u, p.rotationYaw)[2];
            double step = Math.abs(roll) < 0.5D ? roll : Math.max(-LEVEL_MAX, Math.min(LEVEL_MAX, roll * LEVEL_SHARE));
            rotateLocal(f, u, 0.0D, 0.0D, -step);
        }
        normalize(f, u);
        apply(p, false);
        // the camera's lean into the mouse's turn
        float target = mouseRoll || level ? 0.0F : (float) Math.max(-LEAN_MAX, Math.min(LEAN_MAX, tickYaw * LEAN));
        tickYaw = 0.0D;
        lean += (target - lean) * 0.2F;
        sendRoll(toAngles(f, u, p.rotationYaw)[2], false);
    }

    /** The roll last sent to the server, and ticks since. */
    private static float sentRoll;
    private static int sinceSent;

    /** Sends the body roll to the server when it changes, every half second, or when the glide ends. */
    private static void sendRoll(float roll, boolean now) {
        sinceSent++;
        if (now || Math.abs(MathHelper.wrapAngleTo180_float(roll - sentRoll)) > 0.5F || sinceSent >= 10) {
            com.futureold.network.SignNet.sendFlightRoll(roll);
            sentRoll = roll;
            sinceSent = 0;
        }
    }

    /** The own body's roll in free flight between the tick's frames (client/FlightRolls), 0 when not in it. */
    public static float bodyRoll(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!active || mc.thePlayer == null) {
            return 0.0F;
        }
        float near = mc.thePlayer.prevRotationYaw + (mc.thePlayer.rotationYaw - mc.thePlayer.prevRotationYaw) * partial;
        return interpolated(partial, near)[2];
    }

    /** The saved angles of the view entity while the camera is set up. */
    private static float[] saved;

    /** Sets the camera's roll and the interpolated yaw and pitch until endCamera. */
    public static void beginCamera(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase view = mc.renderViewEntity;
        saved = null;
        if (view == null || view != mc.thePlayer || mc.gameSettings.debugCamEnable) {
            return;
        }
        float roll;
        if (active) {
            float near = view.prevRotationYaw + (view.rotationYaw - view.prevRotationYaw) * partial;
            float[] a = interpolated(partial, near);
            saved = new float[] { view.prevRotationYaw, view.rotationYaw, view.prevRotationPitch, view.rotationPitch };
            view.prevRotationYaw = view.rotationYaw = a[0];
            view.prevRotationPitch = view.rotationPitch = a[1];
            roll = a[2] + prevLean + (lean - prevLean) * partial;
        } else {
            roll = prevResidual + (residual - prevResidual) * partial;
        }
        if (roll != 0.0F && !view.isPlayerSleeping()) {
            GL11.glRotatef(mc.gameSettings.thirdPersonView == 2 ? -roll : roll, 0.0F, 0.0F, 1.0F);
        }
    }

    /** EntityRenderer.orientCamera, last: the player's angles back. */
    public static void endCamera() {
        if (saved == null) {
            return;
        }
        EntityLivingBase view = Minecraft.getMinecraft().renderViewEntity;
        if (view != null) {
            view.prevRotationYaw = saved[0];
            view.rotationYaw = saved[1];
            view.prevRotationPitch = saved[2];
            view.rotationPitch = saved[3];
        }
        saved = null;
    }
}
