package com.futureold.client;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.multiplayer.ThreadLanServerPing;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.WorldInfo;

import com.futureold.FutureOld;
import com.futureold.mixins.early.AccessorNetworkSystem;
import com.futureold.mixins.early.AccessorServerConfigurationManager;
import com.futureold.mixins.early.AccessorWorldInfo;
import com.futureold.mixins.early.client.AccessorIntegratedServer;
import com.futureold.spectator.Spectators;

import io.netty.channel.ChannelFuture;

/**
 * 26.4's IntegratedServer for the world options (client/menu/WorldOptions26) over 1.7.10's: publishServer with the
 * port asked for (1.7.10's shareToLAN picks one), unpublishServer (the LAN listener closed, the guests sent away),
 * forceGameMode (on by default, while this server runs; forced on joining players through 1.7.10's gameType of the
 * player list only while published and not hardcore, as getForcedGameType), the guests' command access (1.7.10's
 * commandsAllowedForAll), the world's default and the owner's own game mode, Allow Commands, and
 * updateGameModeBasedOnPermission (players without commands get the default while forced). The setters run on the
 * server's thread (SignNet.onServer); the getters are read by the screen.
 */
public final class LanServer {

    /** 26.4's game modes in their order (GameType.values()): the spectator is the mod's (spectator/Spectators). */
    public static final int SURVIVAL = 0, CREATIVE = 1, ADVENTURE = 2, SPECTATOR = 3;

    /** Weak: the server left keeps its worlds. */
    private static java.lang.ref.WeakReference<IntegratedServer> server = new java.lang.ref.WeakReference<>(null);
    private static boolean forceGameMode = true;

    private LanServer() {}

    private static void track(IntegratedServer s) {
        if (s != server.get()) {
            server = new java.lang.ref.WeakReference<>(s);
            forceGameMode = true;
        }
    }

    public static boolean published(IntegratedServer s) {
        return s.getPublic();
    }

    /** getPort: the port of the LAN listener, or -1. */
    public static int port(IntegratedServer s) {
        List<Object> endpoints = ((AccessorNetworkSystem) s.func_147137_ag()).futureold$endpoints();
        synchronized (endpoints) {
            for (Object o : endpoints) {
                SocketAddress a = ((ChannelFuture) o).channel()
                    .localAddress();
                if (a instanceof InetSocketAddress) {
                    return ((InetSocketAddress) a).getPort();
                }
            }
        }
        return -1;
    }

    public static boolean forceGameMode(IntegratedServer s) {
        track(s);
        return forceGameMode;
    }

    public static boolean guestCommandAccess(IntegratedServer s) {
        return ((AccessorServerConfigurationManager) s.getConfigurationManager()).futureold$commandsAllowedForAll();
    }

    public static WorldInfo info(IntegratedServer s) {
        return s.worldServers[0].getWorldInfo();
    }

    public static WorldSettings.GameType defaultGameType(IntegratedServer s) {
        return info(s).getGameType();
    }

    /** getPersonalGameMode: the owner's mode (26.4's order), or -1 when it has no player on the server. */
    public static int personalGameMode(IntegratedServer s) {
        EntityPlayerMP owner = owner(s);
        if (owner == null) {
            return -1;
        }
        return Spectators.is(owner) ? SPECTATOR : mode(owner.theItemInWorldManager.getGameType());
    }

    public static int mode(WorldSettings.GameType type) {
        return type == WorldSettings.GameType.CREATIVE ? CREATIVE
            : type == WorldSettings.GameType.ADVENTURE ? ADVENTURE : SURVIVAL;
    }

    public static WorldSettings.GameType type(int mode) {
        return mode == CREATIVE ? WorldSettings.GameType.CREATIVE
            : mode == ADVENTURE ? WorldSettings.GameType.ADVENTURE : WorldSettings.GameType.SURVIVAL;
    }

    private static EntityPlayerMP owner(IntegratedServer s) {
        String name = s.getServerOwner();
        return name == null ? null : s.getConfigurationManager()
            .func_152612_a(name);
    }

    // ------------------------------------------------------------------ on the server's thread

    /** ServerPlayer.setGameMode: true when it changed. */
    public static boolean setMode(EntityPlayerMP player, int mode) {
        boolean spectator = Spectators.is(player);
        if (mode == SPECTATOR) {
            if (spectator) {
                return false;
            }
            Spectators.set(player, true);
            return true;
        }
        WorldSettings.GameType type = type(mode);
        if (!spectator && player.theItemInWorldManager.getGameType() == type) {
            return false;
        }
        player.setGameType(type);
        if (spectator) {
            Spectators.set(player, false);
        }
        return true;
    }

    public static void setPersonalGameType(IntegratedServer s, int mode) {
        EntityPlayerMP owner = owner(s);
        if (owner != null) {
            setMode(owner, mode);
        }
    }

    /** setWorldGameType: the world's default, then the players without commands while forced. */
    public static void setWorldGameType(IntegratedServer s, WorldSettings.GameType type) {
        info(s).setGameType(type);
        applyForced(s);
        updateGameModeBasedOnPermission(s);
    }

    public static void setWorldAllowCommands(IntegratedServer s, boolean allow) {
        ((AccessorWorldInfo) info(s)).futureold$setAllowCommands(allow);
        updateGameModeBasedOnPermission(s);
    }

    public static void setGuestCommandAccess(IntegratedServer s, boolean access) {
        s.getConfigurationManager()
            .setCommandsAllowedForAll(access);
        updateGameModeBasedOnPermission(s);
    }

    public static void setForceGameMode(IntegratedServer s, boolean force) {
        track(s);
        forceGameMode = force;
        applyForced(s);
        updateGameModeBasedOnPermission(s);
    }

    /** getForcedGameType into 1.7.10's player list: what joining players get. */
    private static void applyForced(IntegratedServer s) {
        boolean forced = forceGameMode(s) && published(s) && !s.isHardcore();
        s.getConfigurationManager()
            .func_152604_a(forced ? defaultGameType(s) : null);
    }

    private static void updateGameModeBasedOnPermission(IntegratedServer s) {
        if (!forceGameMode(s)) {
            return;
        }
        ServerConfigurationManager players = s.getConfigurationManager();
        int mode = mode(defaultGameType(s));
        for (Object o : new ArrayList<>(players.playerEntityList)) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (!players.func_152596_g(p.getGameProfile())) {
                setMode(p, mode);
            }
        }
    }

    /** publishServer: listens on the port, pings the LAN; false when it cannot. */
    public static boolean publish(IntegratedServer s, int port) {
        if (published(s)) {
            return false;
        }
        try {
            s.func_147137_ag()
                .addLanEndpoint(null, port);
            FutureOld.LOGGER.info("Published LAN server on port {}", port);
            AccessorIntegratedServer a = (AccessorIntegratedServer) s;
            a.futureold$setPublic(true);
            ThreadLanServerPing ping = new ThreadLanServerPing(s.getMOTD(), Integer.toString(port));
            a.futureold$setPing(ping);
            ping.start();
            applyForced(s);
            return true;
        } catch (Exception e) {
            FutureOld.LOGGER.warn("Could not publish the LAN server on port {}: {}", port, e.toString());
            return false;
        }
    }

    /** unpublishServer: the LAN listener closed, the other players sent away, the ping stopped. */
    public static boolean unpublish(IntegratedServer s) {
        if (!published(s)) {
            return false;
        }
        FutureOld.LOGGER.info("Unpublishing integrated server (was on port {})", port(s));
        List<Object> endpoints = ((AccessorNetworkSystem) s.func_147137_ag()).futureold$endpoints();
        synchronized (endpoints) {
            for (Iterator<Object> i = endpoints.iterator(); i.hasNext();) {
                ChannelFuture f = (ChannelFuture) i.next();
                if (f.channel()
                    .localAddress() instanceof InetSocketAddress) {
                    f.channel()
                        .close()
                        .syncUninterruptibly();
                    i.remove();
                }
            }
        }
        String owner = s.getServerOwner();
        String reason = I18n.format("multiplayer.disconnect.server_shutdown");
        for (Object o : new ArrayList<>(s.getConfigurationManager().playerEntityList)) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (!p.getCommandSenderName()
                .equals(owner)) {
                p.playerNetServerHandler.kickPlayerFromServer(reason);
            }
        }
        AccessorIntegratedServer a = (AccessorIntegratedServer) s;
        ThreadLanServerPing ping = a.futureold$ping();
        if (ping != null) {
            ping.interrupt();
            a.futureold$setPing(null);
        }
        a.futureold$setPublic(false);
        applyForced(s);
        return true;
    }

    // ------------------------------------------------------------------ ports (HttpUtil)

    /** HttpUtil.getAvailablePort */
    public static int availablePort() {
        try {
            int port = HttpUtil.func_76181_a();
            return port > 0 ? port : 25564;
        } catch (IOException e) {
            return 25564;
        }
    }

    /** HttpUtil.isPortAvailable */
    public static boolean portAvailable(int port) {
        try (ServerSocket socket = new ServerSocket(port)) {
            return socket.getLocalPort() == port;
        } catch (IOException e) {
            return false;
        }
    }
}
