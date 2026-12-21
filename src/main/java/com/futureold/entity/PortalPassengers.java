package com.futureold.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Vehicles go through portals with their passengers, who get back on in the other dimension. */
public class PortalPassengers {

    private static final int MAX_WAIT_TICKS = 100;
    /** Entities being moved by travelToDimension right now, so their copies aren't taken as duplicates. */
    private static final Set<Entity> TRAVELLING = Collections.newSetFromMap(new IdentityHashMap<>());

    public static void startTravel(Entity e) {
        TRAVELLING.add(e);
    }

    public static void endTravel(Entity e) {
        TRAVELLING.remove(e);
    }

    public static boolean isTravelling(Entity e) {
        return TRAVELLING.contains(e);
    }
    private static final List<Pending> PENDING = new ArrayList<>();
    private static final List<Transfer> TRANSFERS = new ArrayList<>();

    /** Passengers to send after their vehicle, from the worlds they are in now. */
    private static final class Transfer {

        final Entity vehicle;
        final List<Entity> passengers;
        final List<net.minecraft.world.World> worlds = new ArrayList<>();
        final int dimension;

        Transfer(Entity vehicle, List<Entity> passengers, int dimension) {
            this.vehicle = vehicle;
            this.passengers = passengers;
            this.dimension = dimension;
            for (Entity p : passengers) {
                this.worlds.add(p.worldObj);
            }
        }
    }

    private static final class Pending {

        final Entity vehicle;
        final List<Entity> passengers;
        int ticks;

        Pending(Entity vehicle, List<Entity> passengers) {
            this.vehicle = vehicle;
            this.passengers = passengers;
        }
    }

    /** The passengers in 26.3's order: a vehicle of seats', else its rider. */
    public static List<Entity> passengers(Entity vehicle) {
        if (vehicle instanceof SeatVehicle) {
            return new ArrayList<>(((SeatVehicle) vehicle).passengers());
        }
        return vehicle.riddenByEntity != null ? new ArrayList<>(Collections.singletonList(vehicle.riddenByEntity))
            : new ArrayList<>();
    }

    /** Whether the entity may go to that dimension: seats never, out of the End not with a player on it. */
    public static boolean canTravel(Entity entity, int dimension) {
        if (entity instanceof EntityBoatSeat) {
            return false;
        }
        if (entity.dimension == 1 && dimension == 1) {
            for (Entity p : passengers(entity)) {
                if (p instanceof EntityPlayer) {
                    return false;
                }
            }
        }
        return true;
    }

    /** ejectPassengers: all of them off (the server), in their order. */
    public static List<Entity> eject(Entity vehicle) {
        List<Entity> out = passengers(vehicle);
        for (Entity p : out) {
            p.mountEntity(null);
        }
        return out;
    }

    /** Sends each passenger to the vehicle's dimension to get back on. */
    public static void carry(Entity vehicle, List<Entity> passengers, int dimension) {
        Entity newVehicle = replacement(vehicle);
        if (newVehicle == null) {
            return;
        }
        List<Entity> going = new ArrayList<>(passengers.size());
        for (Entity p : passengers) {
            // (the old vehicle is in the new world already: transferEntityToWorld)
            if (p.isDead || p.ridingEntity != null) {
                continue;
            }
            // not taken by the portal meanwhile
            p.timeUntilPortal = p.getPortalCooldown();
            going.add(p);
        }
        if (!going.isEmpty()) {
            TRANSFERS.add(new Transfer(newVehicle, going, dimension));
        }
    }

    /** Moves a passenger at the end of the server tick, outside the entity loops. */
    private static void transfer(Transfer t) {
        Entity newVehicle = t.vehicle;
        List<Entity> moved = new ArrayList<>(t.passengers.size());
        for (int i = 0; i < t.passengers.size(); i++) {
            Entity p = t.passengers.get(i);
            if (p.isDead || p.ridingEntity != null || p.worldObj != t.worlds.get(i)) {
                continue;
            }
            p.timeUntilPortal = p.getPortalCooldown();
            if (p instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) p;
                player.travelToDimension(t.dimension);
                if (player.worldObj == newVehicle.worldObj) {
                    player.playerNetServerHandler.setPlayerLocation(
                        newVehicle.posX,
                        newVehicle.posY,
                        newVehicle.posZ,
                        player.rotationYaw,
                        player.rotationPitch);
                    moved.add(player);
                }
            } else {
                p.travelToDimension(t.dimension);
                Entity np = replacement(p);
                if (np != null) {
                    np.timeUntilPortal = np.getPortalCooldown();
                    np.setLocationAndAngles(
                        newVehicle.posX,
                        newVehicle.posY,
                        newVehicle.posZ,
                        np.rotationYaw,
                        np.rotationPitch);
                    moved.add(np);
                }
            }
        }
        if (!moved.isEmpty()) {
            PENDING.add(new Pending(newVehicle, moved));
        }
    }

    /** The new entity travelToDimension made from this one. */
    private static Entity replacement(Entity old) {
        if (!old.isDead) {
            return null;
        }
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(old.dimension);
        UUID id = old.getUniqueID();
        List<?> list = world.loadedEntityList;
        for (int i = list.size() - 1; i >= 0; i--) {
            Entity e = (Entity) list.get(i);
            if (e != old && !e.isDead && id.equals(e.getUniqueID())) {
                return e;
            }
        }
        return null;
    }

    /** Once every player passenger's client tracks the vehicle (or after 5 s), they get on in their order. */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // (a mob passenger's own passengers come after it, added while it goes)
        while (!TRANSFERS.isEmpty()) {
            transfer(TRANSFERS.remove(0));
        }
        if (PENDING.isEmpty()) {
            return;
        }
        Iterator<Pending> it = PENDING.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            Entity v = p.vehicle;
            if (v.isDead) {
                it.remove();
                continue;
            }
            p.passengers.removeIf(e -> e.isDead || e.worldObj != v.worldObj);
            boolean ready = true;
            for (Entity e : p.passengers) {
                if (e instanceof EntityPlayerMP && !((WorldServer) v.worldObj).getEntityTracker()
                    .getTrackingPlayers(v)
                    .contains(e)) {
                    ready = false;
                }
            }
            if (!ready && ++p.ticks < MAX_WAIT_TICKS) {
                continue;
            }
            it.remove();
            for (Entity e : p.passengers) {
                if (e.ridingEntity != null) {
                    continue;
                }
                if (v instanceof SeatVehicle) {
                    ((SeatVehicle) v).addPassenger(e);
                } else if (v.riddenByEntity == null) {
                    e.mountEntity(v);
                }
            }
            // its cooldown with its passengers on again (it waited with 300, a mob's, alone in the portal)
            v.timeUntilPortal = Math.min(v.timeUntilPortal, v.getPortalCooldown());
        }
    }
}
