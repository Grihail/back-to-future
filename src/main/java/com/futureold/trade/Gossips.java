package com.futureold.trade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Villager gossips about entities, decaying over time; reputation is their weighted sum. */
public final class Gossips {

    /** GossipType: id, weight, max, decay per day, decay per transfer. */
    public enum Type {

        MAJOR_NEGATIVE("major_negative", -5, 100, 10, 10),
        MINOR_NEGATIVE("minor_negative", -1, 200, 20, 20),
        MINOR_POSITIVE("minor_positive", 1, 25, 1, 5),
        MAJOR_POSITIVE("major_positive", 5, 20, 0, 20),
        TRADING("trading", 1, 25, 2, 20);

        public final String id;
        public final int weight;
        public final int max;
        public final int decayPerDay;
        public final int decayPerTransfer;

        Type(String id, int weight, int max, int decayPerDay, int decayPerTransfer) {
            this.id = id;
            this.weight = weight;
            this.max = max;
            this.decayPerDay = decayPerDay;
            this.decayPerTransfer = decayPerTransfer;
        }

        static Type byId(String id) {
            for (Type t : values()) {
                if (t.id.equals(id)) {
                    return t;
                }
            }
            return null;
        }
    }

    /** DISCARD_THRESHOLD: a value below it is forgotten. */
    private static final int DISCARD_THRESHOLD = 2;

    private final Map<UUID, Map<Type, Integer>> gossips = new HashMap<>();

    private static final class Entry {

        final UUID target;
        final Type type;
        final int value;

        Entry(UUID target, Type type, int value) {
            this.target = target;
            this.type = type;
            this.value = value;
        }

        int weightedValue() {
            return this.value * this.type.weight;
        }
    }

    private Map<Type, Integer> getOrCreate(UUID target) {
        return this.gossips.computeIfAbsent(target, u -> new EnumMap<>(Type.class));
    }

    public void decay() {
        Iterator<Map<Type, Integer>> it = this.gossips.values()
            .iterator();
        while (it.hasNext()) {
            Map<Type, Integer> e = it.next();
            Iterator<Map.Entry<Type, Integer>> gi = e.entrySet()
                .iterator();
            while (gi.hasNext()) {
                Map.Entry<Type, Integer> g = gi.next();
                int v = g.getValue() - g.getKey().decayPerDay;
                if (v < DISCARD_THRESHOLD) {
                    gi.remove();
                } else {
                    g.setValue(v);
                }
            }
            if (e.isEmpty()) {
                it.remove();
            }
        }
    }

    private List<Entry> unpack() {
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<UUID, Map<Type, Integer>> e : this.gossips.entrySet()) {
            for (Map.Entry<Type, Integer> g : e.getValue()
                .entrySet()) {
                out.add(new Entry(e.getKey(), g.getKey(), g.getValue()));
            }
        }
        return out;
    }

    private Collection<Entry> selectGossipsForTransfer(Random random, int maxCount) {
        List<Entry> entries = unpack();
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        int[] ranges = new int[entries.size()];
        int rangesEnd = 0;
        for (int i = 0; i < entries.size(); i++) {
            rangesEnd += Math.abs(entries.get(i)
                .weightedValue());
            ranges[i] = rangesEnd - 1;
        }
        Map<Entry, Boolean> results = new IdentityHashMap<>();
        for (int i = 0; i < maxCount; i++) {
            int choice = random.nextInt(rangesEnd);
            int selected = Arrays.binarySearch(ranges, choice);
            results.put(entries.get(selected < 0 ? -selected - 1 : selected), Boolean.TRUE);
        }
        return results.keySet();
    }

    /** Hears up to maxCount gossips of another, each less its transfer's decay; how many it heard. */
    public int transferFrom(Gossips source, Random random, int maxCount) {
        Collection<Entry> heard = source.selectGossipsForTransfer(random, maxCount);
        for (Entry g : heard) {
            int decayed = g.value - g.type.decayPerTransfer;
            if (decayed >= DISCARD_THRESHOLD) {
                getOrCreate(g.target).merge(g.type, decayed, Math::max);
            }
        }
        return heard.size();
    }

    /** The reputation of an entity: its values times their types' weights. */
    public int getReputation(UUID entity) {
        Map<Type, Integer> e = this.gossips.get(entity);
        if (e == null) {
            return 0;
        }
        int sum = 0;
        for (Map.Entry<Type, Integer> g : e.entrySet()) {
            sum += g.getValue() * g.getKey().weight;
        }
        return sum;
    }

    /** How many entities' gossip of a type, weighted, passes the test (getCountForType). */
    public long getCountForType(Type type, java.util.function.IntPredicate test) {
        long n = 0;
        for (Map<Type, Integer> e : this.gossips.values()) {
            if (test.test(e.getOrDefault(type, 0) * type.weight)) {
                n++;
            }
        }
        return n;
    }

    public void add(UUID target, Type type, int amount) {
        Map<Type, Integer> e = getOrCreate(target);
        e.merge(type, amount, (o, n) -> {
            int sum = o + n;
            return sum > type.max ? Math.max(type.max, o) : sum;
        });
        int value = e.getOrDefault(type, 0);
        if (value > type.max) {
            e.put(type, type.max);
        }
        if (value < DISCARD_THRESHOLD) {
            e.remove(type);
        }
        if (e.isEmpty()) {
            this.gossips.remove(target);
        }
    }

    public void remove(UUID target, Type type) {
        Map<Type, Integer> e = this.gossips.get(target);
        if (e != null) {
            e.remove(type);
            if (e.isEmpty()) {
                this.gossips.remove(target);
            }
        }
    }

    public void clear() {
        this.gossips.clear();
    }

    public void putAll(Gossips other) {
        for (Map.Entry<UUID, Map<Type, Integer>> e : other.gossips.entrySet()) {
            getOrCreate(e.getKey()).putAll(e.getValue());
        }
    }

    public Gossips copy() {
        Gossips g = new Gossips();
        g.putAll(this);
        return g;
    }

    // ------------------------------------------------------------------ save

    public NBTTagList save() {
        NBTTagList list = new NBTTagList();
        for (Entry g : unpack()) {
            NBTTagCompound t = new NBTTagCompound();
            long most = g.target.getMostSignificantBits();
            long least = g.target.getLeastSignificantBits();
            t.setIntArray("Target", new int[] { (int) (most >> 32), (int) most, (int) (least >> 32), (int) least });
            t.setString("Type", g.type.id);
            t.setInteger("Value", g.value);
            list.appendTag(t);
        }
        return list;
    }

    public void load(NBTTagList list) {
        this.gossips.clear();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            int[] u = t.getIntArray("Target");
            Type type = Type.byId(t.getString("Type"));
            int value = t.getInteger("Value");
            if (u.length != 4 || type == null || value <= 0) {
                continue;
            }
            UUID target = new UUID((long) u[0] << 32 | u[1] & 0xFFFFFFFFL, (long) u[2] << 32 | u[3] & 0xFFFFFFFFL);
            getOrCreate(target).put(type, value);
        }
    }
}
