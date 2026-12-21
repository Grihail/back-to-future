package com.futureold.entity;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Bee stingers stuck in players; the server counts them and tells the clients. */
public final class Stingers {

    /** The server's count and time to the next falling out, per player. */
    private static final Map<EntityPlayer, int[]> SERVER = new WeakHashMap<>();
    /** The client's counts, by entity id. */
    public static final Map<Integer, Integer> CLIENT = new ConcurrentHashMap<>();

    /** A bee stung a player (server). */
    static void add(EntityPlayer player) {
        int[] s = SERVER.get(player);
        if (s == null) {
            s = new int[2];
            SERVER.put(player, s);
        }
        s[0]++;
        SignNet.sendStingers(player, s[0], null);
    }

    /** The stingers in a player (client). */
    public static int count(EntityPlayer player) {
        Integer c = CLIENT.get(player.getEntityId());
        return c == null ? 0 : c;
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.worldObj.isRemote) {
            return;
        }
        int[] s = SERVER.get(event.player);
        if (s == null || s[0] <= 0) {
            return;
        }
        if (s[1] <= 0) {
            s[1] = 20 * (30 - s[0]);
        }
        s[1]--;
        if (s[1] <= 0) {
            s[0]--;
            SignNet.sendStingers(event.player, s[0], null);
        }
    }

    /** A player comes into another's view: it learns of its stingers. */
    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.target instanceof EntityPlayer && event.entityPlayer instanceof EntityPlayerMP) {
            int[] s = SERVER.get(event.target);
            if (s != null && s[0] > 0) {
                SignNet.sendStingers((EntityPlayer) event.target, s[0], (EntityPlayerMP) event.entityPlayer);
            }
        }
    }

    /** Death takes them out: the new player starts with none. */
    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        SERVER.remove(event.original);
    }
}
