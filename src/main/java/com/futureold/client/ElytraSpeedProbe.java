package com.futureold.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;

import com.futureold.entity.Elytra;
import com.futureold.entity.EntityModFirework;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Client command /elytraspeed: logs glide speed each second against what 26.3 would give. */
public final class ElytraSpeedProbe extends CommandBase {

    private static boolean on;
    private int ticks;
    private double distance;
    private int calls;
    private boolean wasFlying;

    @Override
    public String getCommandName() {
        return "elytraspeed";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/elytraspeed";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        on = !on;
        Elytra.debugOn = on;
        sender.addChatMessage(new ChatComponentText("Elytra speed check: " + (on ? "on" : "off")));
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP p = mc.thePlayer;
        if (event.phase != TickEvent.Phase.END || p == null) {
            return;
        }
        int calls = Elytra.travelCalls;
        Elytra.travelCalls = 0;
        boolean flying = Elytra.isFlying(p);
        if (on && flying != this.wasFlying) {
            p.addChatMessage(new ChatComponentText("client: gliding " + (flying ? "on" : "off")
                + String.format(" (y %.1f, motion y %.2f, fall %.1f)", p.posY - p.yOffset, p.motionY, p.fallDistance)));
        }
        this.wasFlying = flying;
        if (!on || !Elytra.isFlying(p)) {
            this.ticks = 0;
            this.distance = 0.0D;
            this.calls = 0;
            return;
        }
        double dx = p.posX - p.prevPosX, dy = p.posY - p.prevPosY, dz = p.posZ - p.prevPosZ;
        this.distance += Math.sqrt(dx * dx + dy * dy + dz * dz);
        this.calls += calls;
        if (++this.ticks < 20) {
            return;
        }
        int rockets = 0;
        for (Object o : (List<?>) mc.theWorld.loadedEntityList) {
            if (o instanceof EntityModFirework && ((EntityModFirework) o).attachedId() == p.getEntityId()) {
                rockets++;
            }
        }
        double expected = steady(p.rotationPitch, rockets) * 20.0D;
        p.addChatMessage(
            new ChatComponentText(
                String.format(
                    "%.1f b/s, glide calls %.2f/tick, rockets %d | 26.3 at pitch %.0f: %.1f b/s",
                    this.distance,
                    this.calls / 20.0D,
                    rockets,
                    p.rotationPitch,
                    expected)));
        this.ticks = 0;
        this.distance = 0.0D;
        this.calls = 0;
    }

    /** 26.3's glide at a fixed pitch after 600 ticks (rockets pushing each tick), its speed a tick. */
    static double steady(float pitchDeg, int rockets) {
        double pitch = pitchDeg * Math.PI / 180.0D;
        // getLookAngle at yaw 0: (0, -sin, cos)
        double lx = 0.0D, ly = -Math.sin(pitch), lz = Math.cos(pitch);
        double mx = 0.0D, my = 0.0D, mz = 0.0D;
        for (int t = 0; t < 600; t++) {
            for (int r = 0; r < rockets; r++) {
                mx += lx * 0.1D + (lx * 1.5D - mx) * 0.5D;
                my += ly * 0.1D + (ly * 1.5D - my) * 0.5D;
                mz += lz * 0.1D + (lz * 1.5D - mz) * 0.5D;
            }
            double lookHor = Math.sqrt(lx * lx + lz * lz);
            double moveHor = Math.sqrt(mx * mx + mz * mz);
            double lift = Math.cos(pitch) * Math.cos(pitch);
            my += 0.08D * (-1.0D + lift * 0.75D);
            if (my < 0.0D && lookHor > 0.0D) {
                double c = my * -0.1D * lift;
                mx += lx * c / lookHor;
                my += c;
                mz += lz * c / lookHor;
            }
            if (pitch < 0.0D && lookHor > 0.0D) {
                double c = moveHor * -MathHelper.sin((float) pitch) * 0.04D;
                mx += -lx * c / lookHor;
                my += c * 3.2D;
                mz += -lz * c / lookHor;
            }
            if (lookHor > 0.0D) {
                mx += (lx / lookHor * moveHor - mx) * 0.1D;
                mz += (lz / lookHor * moveHor - mz) * 0.1D;
            }
            mx *= 0.99F;
            my *= 0.98F;
            mz *= 0.99F;
        }
        return Math.sqrt(mx * mx + my * my + mz * mz);
    }
}
