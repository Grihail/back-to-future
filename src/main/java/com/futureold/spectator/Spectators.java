package com.futureold.spectator;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import com.futureold.entity.ShoulderParrots;
import com.futureold.network.SignNet;

/** Spectator mode as a player data flag; keep this class name, the old Spectator Mode mod looks for it. */
public final class Spectators {

    static final String TAG = "SpectatorMode";

    /** Whether the own player is a spectator, and its game type on the server (client). */
    public static volatile boolean clientSpectator;
    public static volatile int clientGameType;
    /** The client's game type is to be set anew (on its next tick: the message comes on the network thread). */
    public static volatile boolean clientApplyGameType;
    /** The own player (client): it does not know of the others whether they are spectators. */
    public static volatile EntityPlayer clientPlayer;

    private Spectators() {}

    public static boolean is(EntityPlayer player) {
        if (player.worldObj == null) {
            return false;
        }
        if (player.worldObj.isRemote) {
            return clientSpectator && player == clientPlayer;
        }
        return player.getEntityData()
            .getBoolean(TAG);
    }

    /** {@link #is} of any entity (or none). */
    public static boolean is(Entity entity) {
        return entity instanceof EntityPlayer && is((EntityPlayer) entity);
    }

    /** The players that EntitySelector.NO_CREATIVE_OR_SPECTATOR leaves out. */
    public static boolean creativeOrSpectator(EntityPlayer player) {
        return player.capabilities.isCreativeMode || is(player);
    }

    /** Starts or ends spectating; ending gives back the abilities of the player's game type (server). */
    public static void set(EntityPlayerMP player, boolean enabled) {
        player.getEntityData()
            .setBoolean(TAG, enabled);
        if (enabled) {
            // ServerPlayer.setGameMode: its parrots fly off, it leaves what it rides
            ShoulderParrots.removeEntitiesOnShoulder(player);
            if (player.ridingEntity != null) {
                player.mountEntity(null);
            }
            hold(player);
        } else {
            player.theItemInWorldManager.getGameType()
                .configurePlayerCapabilities(player.capabilities);
            player.noClip = false;
            player.setInvisible(player.isPotionActive(Potion.invisibility));
        }
        player.sendPlayerAbilities();
        sync(player);
    }

    /** A spectator's state, kept up every tick: a packet of the client or vanilla's code may have changed it. */
    static void hold(EntityPlayer player) {
        player.noClip = true;
        player.onGround = false;
        player.setSprinting(false);
        player.fallDistance = 0.0F;
        player.setInvisible(true);
        player.extinguish();
        player.capabilities.allowFlying = true;
        player.capabilities.isFlying = true;
        player.capabilities.disableDamage = true;
    }

    /** Tells the player's client (server). */
    static void sync(EntityPlayerMP player) {
        SignNet.sendSpectator(
            player,
            is(player),
            player.theItemInWorldManager.getGameType()
                .getID());
    }

    /** Switches game mode from F3 + F4 or F3 + N as the player's own /gamemode; never in hardcore. */
    public static void switchMode(EntityPlayerMP player, int mode) {
        GameModeChoice[] choices = GameModeChoice.values();
        if (mode < 0 || mode >= choices.length
            || player.worldObj.getWorldInfo()
                .isHardcoreModeEnabled()) {
            return;
        }
        MinecraftServer.getServer()
            .getCommandManager()
            .executeCommand(player, "gamemode " + choices[mode].command);
    }

    // ------------------------------------------------------------------ the world's searches (spectator/MixinWorld)

    /** EntitySelector.NO_SPECTATORS over the entities found in a box. */
    public static void removeFrom(World world, List<?> found) {
        if (found == null || found.isEmpty()) {
            return;
        }
        List<?> players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            EntityPlayer player = (EntityPlayer) players.get(i);
            if (is(player)) {
                found.remove(player);
            }
        }
    }

    public static boolean anyIn(World world) {
        List<?> players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            if (is((EntityPlayer) players.get(i))) {
                return true;
            }
        }
        return false;
    }

    /** World.getClosestPlayer without spectators (distance below 0: any). */
    public static EntityPlayer closestPlayer(World world, double x, double y, double z, double distance) {
        EntityPlayer closest = null;
        double best = distance < 0.0D ? Double.MAX_VALUE : distance * distance;
        List<?> players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            EntityPlayer player = (EntityPlayer) players.get(i);
            double d = player.getDistanceSq(x, y, z);
            if (d < best && !is(player)) {
                best = d;
                closest = player;
            }
        }
        return closest;
    }
}
