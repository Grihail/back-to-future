package com.futureold.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.grihail.modernposes.api.ModernPoses;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Body roll of players in free flight: own from the local frame, others' from the server, eased. */
public class FlightRolls {

    /** Others' roll by entity id: the target, the shown one now and at the tick's start. */
    private static final Map<Integer, float[]> ROLLS = new HashMap<>();

    /** A roll another player's client sent (network thread). */
    public static void received(int entity, float roll) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> {
                float[] r = ROLLS.get(entity);
                if (r == null) {
                    ROLLS.put(entity, new float[] { roll, roll, roll });
                } else {
                    r[0] = roll;
                }
            });
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (Minecraft.getMinecraft().theWorld == null) {
            ROLLS.clear();
            return;
        }
        for (Iterator<float[]> it = ROLLS.values()
            .iterator(); it.hasNext();) {
            float[] r = it.next();
            r[2] = r[1];
            r[1] += MathHelper.wrapAngleTo180_float(r[0] - r[1]) * 0.5F;
            if (r[0] == 0.0F && Math.abs(r[1]) < 0.1F && Math.abs(r[2]) < 0.1F) {
                it.remove();
            }
        }
    }

    /** The roll of a player's body now (degrees, right wing down positive), 0 if none. */
    private static float roll(EntityPlayer p, float partial) {
        if (p == Minecraft.getMinecraft().thePlayer) {
            return FreeFlight.bodyRoll(partial);
        }
        float[] r = ROLLS.get(p.getEntityId());
        return r == null ? 0.0F : r[2] + MathHelper.wrapAngleTo180_float(r[1] - r[2]) * partial;
    }

    /** Rolls the gliding body about its axis after Modern Poses laid it along the look. */
    public static void rotateBody(EntityPlayer p, float partial) {
        if (p.isPlayerSleeping() || !ModernPoses.isFallFlying(p)) {
            return;
        }
        float roll = roll(p, partial);
        if (roll != 0.0F) {
            GL11.glRotatef(roll * ModernPoses.fallFlyingAmount(p, partial), 0.0F, 1.0F, 0.0F);
        }
    }
}
