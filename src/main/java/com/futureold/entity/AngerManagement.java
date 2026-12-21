package com.futureold.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

/** Warden anger per suspect, decays every second, angriest first. */
public final class AngerManagement {

    public static final int MAX_ANGER = 150;
    /** AngerLevel: calm, agitated from 40, angry from 80. */
    public static final int AGITATED = 40;
    public static final int ANGRY = 80;

    private final Predicate<Entity> filter;
    private final List<Entity> suspects = new ArrayList<>();
    private final Map<Entity, Integer> angerBySuspect = new HashMap<>();
    private final Map<UUID, Integer> angerByUuid = new HashMap<>();
    private int conversionDelay;
    private int highestAnger;

    public AngerManagement(Predicate<Entity> filter, java.util.Random random) {
        this.filter = filter;
        this.conversionDelay = random.nextInt(3);
    }

    public static boolean isAngry(int anger) {
        return anger >= ANGRY;
    }

    public void tick(World world, Predicate<Entity> validEntity) {
        if (--this.conversionDelay <= 0) {
            convertFromUuids(world);
            this.conversionDelay = 2;
        }
        Iterator<Map.Entry<UUID, Integer>> serialized = this.angerByUuid.entrySet()
            .iterator();
        while (serialized.hasNext()) {
            Map.Entry<UUID, Integer> e = serialized.next();
            if (e.getValue() <= 1) {
                serialized.remove();
            } else {
                e.setValue(e.getValue() - 1);
            }
        }
        Iterator<Map.Entry<Entity, Integer>> it = this.angerBySuspect.entrySet()
            .iterator();
        while (it.hasNext()) {
            Map.Entry<Entity, Integer> e = it.next();
            int anger = e.getValue();
            Entity entity = e.getKey();
            if (anger > 1 && validEntity.test(entity) && !entity.isDead) {
                e.setValue(anger - 1);
            } else {
                this.suspects.remove(entity);
                it.remove();
                // RemovalReason UNLOADED_TO_CHUNK, UNLOADED_WITH_PLAYER, CHANGED_DIMENSION: a live one gone elsewhere
                if (anger > 1 && entity.isDead && entity instanceof EntityLivingBase
                    && ((EntityLivingBase) entity).getHealth() > 0.0F) {
                    this.angerByUuid.put(entity.getUniqueID(), anger - 1);
                }
            }
        }
        sortAndUpdateHighestAnger();
    }

    private void sortAndUpdateHighestAnger() {
        this.highestAnger = 0;
        this.suspects.sort(this::compare);
        if (this.suspects.size() == 1) {
            this.highestAnger = this.angerBySuspect.getOrDefault(this.suspects.get(0), 0);
        }
    }

    /** AngerManagement.Sorter (it keeps the highest anger it compares). */
    private int compare(Entity a, Entity b) {
        if (a.equals(b)) {
            return 0;
        }
        int angerA = this.angerBySuspect.getOrDefault(a, 0);
        int angerB = this.angerBySuspect.getOrDefault(b, 0);
        this.highestAnger = Math.max(this.highestAnger, Math.max(angerA, angerB));
        boolean angryA = isAngry(angerA);
        boolean angryB = isAngry(angerB);
        if (angryA != angryB) {
            return angryA ? -1 : 1;
        }
        boolean playerA = a instanceof EntityPlayer;
        boolean playerB = b instanceof EntityPlayer;
        if (playerA != playerB) {
            return playerA ? -1 : 1;
        }
        return Integer.compare(angerB, angerA);
    }

    private void convertFromUuids(World world) {
        if (this.angerByUuid.isEmpty()) {
            return;
        }
        Map<UUID, Entity> loaded = new HashMap<>();
        for (Object o : world.loadedEntityList) {
            Entity e = (Entity) o;
            if (this.angerByUuid.containsKey(e.getUniqueID())) {
                loaded.put(e.getUniqueID(), e);
            }
        }
        Iterator<Map.Entry<UUID, Integer>> it = this.angerByUuid.entrySet()
            .iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            Entity entity = loaded.get(e.getKey());
            if (entity != null) {
                this.angerBySuspect.put(entity, e.getValue());
                this.suspects.add(entity);
                it.remove();
            }
        }
    }

    public int increaseAnger(Entity entity, int increment) {
        boolean newSuspect = !this.angerBySuspect.containsKey(entity);
        int current = Math.min(MAX_ANGER, this.angerBySuspect.getOrDefault(entity, 0) + increment);
        if (newSuspect) {
            Integer serialized = this.angerByUuid.remove(entity.getUniqueID());
            current += serialized == null ? 0 : serialized;
            this.suspects.add(entity);
        }
        this.angerBySuspect.put(entity, current);
        sortAndUpdateHighestAnger();
        return current;
    }

    public void clearAnger(Entity entity) {
        this.angerBySuspect.remove(entity);
        this.suspects.remove(entity);
        sortAndUpdateHighestAnger();
    }

    private Entity getTopSuspect() {
        for (Entity e : this.suspects) {
            if (this.filter.test(e)) {
                return e;
            }
        }
        return null;
    }

    /** getActiveAnger: at the current target, or the highest. */
    public int getActiveAnger(Entity currentTarget) {
        return currentTarget == null ? this.highestAnger : this.angerBySuspect.getOrDefault(currentTarget, 0);
    }

    public EntityLivingBase getActiveEntity() {
        Entity e = getTopSuspect();
        return e instanceof EntityLivingBase ? (EntityLivingBase) e : null;
    }

    public NBTTagCompound save() {
        NBTTagList list = new NBTTagList();
        for (Entity e : this.suspects) {
            list.appendTag(pair(e.getUniqueID(), this.angerBySuspect.getOrDefault(e, 0)));
        }
        for (Map.Entry<UUID, Integer> e : this.angerByUuid.entrySet()) {
            list.appendTag(pair(e.getKey(), e.getValue()));
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("suspects", list);
        return tag;
    }

    private static NBTTagCompound pair(UUID uuid, int anger) {
        NBTTagCompound t = new NBTTagCompound();
        t.setLong("uuidMost", uuid.getMostSignificantBits());
        t.setLong("uuidLeast", uuid.getLeastSignificantBits());
        t.setInteger("anger", anger);
        return t;
    }

    public void load(NBTTagCompound tag) {
        NBTTagList list = tag.getTagList("suspects", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            this.angerByUuid.put(new UUID(t.getLong("uuidMost"), t.getLong("uuidLeast")), t.getInteger("anger"));
        }
    }
}
