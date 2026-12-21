package com.futureold.entity;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.FutureOld;
import com.futureold.mixins.early.AccessorWorld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Drops a second copy of an entity already in the world with the same UUID, as 26.3 does. */
public final class DuplicateGuard {

    private final Map<World, Map<UUID, WeakReference<Entity>>> seen = new WeakHashMap<>();

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        Entity e = event.entity;
        World world = event.world;
        if (world.isRemote || !(e instanceof EntityLiving || e instanceof EntityHanging
            || e instanceof EntityBoat
            || e instanceof EntityModBoat
            || e instanceof EntityMinecart)) {
            return;
        }
        Map<UUID, WeakReference<Entity>> byId = this.seen.computeIfAbsent(world, w -> new HashMap<>());
        UUID id = e.getUniqueID();
        WeakReference<Entity> ref = byId.get(id);
        Entity old = ref == null ? null : ref.get();
        if (old != null && old != e
            && !old.isDead
            && old.worldObj == world
            && !PortalPassengers.isTravelling(old)
            && world.loadedEntityList.contains(old)
            && !((AccessorWorld) world).futureold$unloadedEntityList()
                .contains(old)) {
            FutureOld.LOGGER.warn(
                "Dropped a copy of {} ({}) at {}, {}, {}: the same UUID is already in the world",
                e.getClass()
                    .getSimpleName(),
                id,
                (int) e.posX,
                (int) e.posY,
                (int) e.posZ);
            // not let in, and dead: its chunk, which still lists it, does not save it again
            event.setCanceled(true);
            e.setDead();
            return;
        }
        byId.put(id, new WeakReference<>(e));
        if (byId.size() > 8192) {
            for (Iterator<WeakReference<Entity>> it = byId.values()
                .iterator(); it.hasNext();) {
                Entity x = it.next()
                    .get();
                if (x == null || x.isDead) {
                    it.remove();
                }
            }
        }
    }
}
