package com.futureold.entity.ai.brain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.entity.EntityCreature;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.world.World;

/** 26.3 Brain: memories, sensors and behaviors by activity, saved as "Brain". */
public final class Brain<E extends EntityCreature> {

    /** A memory's value and its time to live (MemorySlot). */
    private static final class Slot {

        static final long NEVER_EXPIRE = Long.MAX_VALUE;
        Object value;
        long timeToLive = NEVER_EXPIRE;

        void tick() {
            if (this.value != null && this.timeToLive != NEVER_EXPIRE) {
                if (this.timeToLive <= 0L) {
                    clear();
                } else {
                    this.timeToLive--;
                }
            }
        }

        void clear() {
            this.value = null;
            this.timeToLive = NEVER_EXPIRE;
        }
    }

    private final Map<Memory<?>, Slot> memories = new HashMap<>();
    private final List<Sensor<? super E>> sensors = new ArrayList<>();
    private final TreeMap<Integer, Map<Activity, Set<BehaviorControl<? super E>>>> availableBehaviorsByPriority = new TreeMap<>();
    private final Map<Activity, Map<Memory<?>, Memory.Status>> activityRequirements = new EnumMap<>(Activity.class);
    private final Map<Activity, Set<Memory<?>>> activityMemoriesToEraseWhenStopped = new EnumMap<>(Activity.class);
    private Set<Activity> coreActivities = EnumSet.of(Activity.CORE);
    private final Set<Activity> activeActivities = EnumSet.noneOf(Activity.class);
    private Activity defaultActivity = Activity.IDLE;

    /** The brain of a mob run by one. */
    @SuppressWarnings("unchecked")
    public static <E extends EntityCreature> Brain<E> of(EntityCreature mob) {
        return (Brain<E>) ((BrainMob) mob).getBrain();
    }

    /** Brain.Provider.makeBrain: the sensors (each delayed a random part of its rate), then the activities. */
    public Brain(World world, List<Sensor<? super E>> sensors) {
        for (Sensor<? super E> sensor : sensors) {
            sensor.randomlyDelayStart(world.rand);
            this.sensors.add(sensor);
            for (Memory<?> type : sensor.requires()) {
                registerMemory(type);
            }
        }
        useDefaultActivity();
    }

    /** Brain.Provider's memories of the mob's own (none of its sensors' nor behaviors'). */
    public void registerMemories(Memory<?>... types) {
        for (Memory<?> type : types) {
            registerMemory(type);
        }
    }

    private void registerMemory(Memory<?> type) {
        this.memories.computeIfAbsent(type, k -> new Slot());
    }

    private Slot slot(Memory<?> type) {
        Slot s = this.memories.get(type);
        if (s == null) {
            throw new IllegalStateException("Unregistered memory fetched: " + type);
        }
        return s;
    }

    public boolean hasMemoryValue(Memory<?> type) {
        return checkMemory(type, Memory.Status.VALUE_PRESENT);
    }

    public void eraseMemory(Memory<?> type) {
        Slot s = this.memories.get(type);
        if (s != null) {
            s.clear();
        }
    }

    /** clearMemories: every memory forgotten (still registered). */
    public void clearMemories() {
        for (Slot s : this.memories.values()) {
            s.clear();
        }
    }

    public <U> void setMemory(Memory<U> type, U value) {
        setMemoryInternal(type, value, Slot.NEVER_EXPIRE);
    }

    public <U> void setMemoryWithExpiry(Memory<U> type, U value, long timeToLive) {
        setMemoryInternal(type, value, timeToLive);
    }

    /** setMemory of an Optional: its value, or the memory erased. */
    public <U> void setMemory(Memory<U> type, Optional<? extends U> value) {
        setMemoryInternal(type, value.orElse(null), Slot.NEVER_EXPIRE);
    }

    private void setMemoryInternal(Memory<?> type, Object value, long timeToLive) {
        Slot s = this.memories.get(type);
        if (s == null) {
            return;
        }
        if (value instanceof Collection && ((Collection<?>) value).isEmpty()) {
            value = null;
        }
        if (value == null) {
            s.clear();
        } else {
            s.value = value;
            s.timeToLive = timeToLive;
        }
    }

    @SuppressWarnings("unchecked")
    public <U> Optional<U> getMemory(Memory<U> type) {
        return Optional.ofNullable((U) slot(type).value);
    }

    /** getTimeUntilExpiry: the ticks its value has left (Long.MAX_VALUE: it never expires). */
    public long getTimeUntilExpiry(Memory<?> type) {
        return slot(type).timeToLive;
    }

    public boolean isMemoryValue(Memory<?> type, Object value) {
        Slot s = this.memories.get(type);
        return s != null && Objects.equals(value, s.value);
    }

    public boolean checkMemory(Memory<?> type, Memory.Status status) {
        Slot s = this.memories.get(type);
        if (s == null) {
            return false;
        }
        return status == Memory.Status.REGISTERED || status == Memory.Status.VALUE_PRESENT && s.value != null
            || status == Memory.Status.VALUE_ABSENT && s.value == null;
    }

    public void setCoreActivities(Set<Activity> activities) {
        this.coreActivities = activities;
    }

    public void setDefaultActivity(Activity activity) {
        this.defaultActivity = activity;
    }

    public void useDefaultActivity() {
        setActiveActivity(this.defaultActivity);
    }

    public boolean isActive(Activity activity) {
        return this.activeActivities.contains(activity);
    }

    /** getActiveNonCoreActivity: the active one that is not a core activity, if any. */
    public java.util.Optional<Activity> getActiveNonCoreActivity() {
        for (Activity activity : this.activeActivities) {
            if (!this.coreActivities.contains(activity)) {
                return java.util.Optional.of(activity);
            }
        }
        return java.util.Optional.empty();
    }

    private void setActiveActivity(Activity activity) {
        if (!isActive(activity)) {
            eraseMemoriesForOtherActivitesThan(activity);
            this.activeActivities.clear();
            this.activeActivities.addAll(this.coreActivities);
            this.activeActivities.add(activity);
        }
    }

    private void eraseMemoriesForOtherActivitesThan(Activity activity) {
        for (Activity old : this.activeActivities) {
            if (old != activity) {
                Set<Memory<?>> erase = this.activityMemoriesToEraseWhenStopped.get(old);
                if (erase != null) {
                    for (Memory<?> m : erase) {
                        eraseMemory(m);
                    }
                }
            }
        }
    }

    /** setActiveActivityIfPossible: the activity if its memories are as it needs, else the default one. */
    public void setActiveActivityIfPossible(Activity activity) {
        if (activityRequirementsAreMet(activity)) {
            setActiveActivity(activity);
        } else {
            useDefaultActivity();
        }
    }

    public void setActiveActivityToFirstValid(List<Activity> activities) {
        for (Activity activity : activities) {
            if (activityRequirementsAreMet(activity)) {
                setActiveActivity(activity);
                break;
            }
        }
    }

    private boolean activityRequirementsAreMet(Activity activity) {
        Map<Memory<?>, Memory.Status> req = this.activityRequirements.get(activity);
        if (req == null) {
            return false;
        }
        for (Map.Entry<Memory<?>, Memory.Status> e : req.entrySet()) {
            if (!checkMemory(e.getKey(), e.getValue())) {
                return false;
            }
        }
        return true;
    }

    /** Adds an activity's behaviors by priority, with the memories it needs and those it erases. */
    @SuppressWarnings("unchecked")
    public void addActivity(Activity activity, Map<Memory<?>, Memory.Status> conditions,
        Set<Memory<?>> memoriesToEraseWhenStopped, Object... prioritiesAndBehaviors) {
        this.activityRequirements.put(activity, conditions);
        if (!memoriesToEraseWhenStopped.isEmpty()) {
            this.activityMemoriesToEraseWhenStopped.put(activity, memoriesToEraseWhenStopped);
        }
        for (int i = 0; i < prioritiesAndBehaviors.length; i += 2) {
            int priority = (Integer) prioritiesAndBehaviors[i];
            BehaviorControl<? super E> behavior = (BehaviorControl<? super E>) prioritiesAndBehaviors[i + 1];
            for (Memory<?> m : behavior.getRequiredMemories()) {
                registerMemory(m);
            }
            this.availableBehaviorsByPriority.computeIfAbsent(priority, k -> new EnumMap<>(Activity.class))
                .computeIfAbsent(activity, k -> new LinkedHashSet<>())
                .add(behavior);
        }
    }

    /** ActivityData.create(activity, priorityOfFirstBehavior, behaviors): priorities from the first one up. */
    public void addActivity(Activity activity, int priorityOfFirstBehavior, Map<Memory<?>, Memory.Status> conditions,
        Set<Memory<?>> memoriesToEraseWhenStopped, BehaviorControl<?>... behaviors) {
        Object[] pairs = new Object[behaviors.length * 2];
        for (int i = 0; i < behaviors.length; i++) {
            pairs[i * 2] = priorityOfFirstBehavior + i;
            pairs[i * 2 + 1] = behaviors[i];
        }
        addActivity(activity, conditions, memoriesToEraseWhenStopped, pairs);
    }

    public void tick(World level, E body) {
        for (Slot s : this.memories.values()) {
            s.tick();
        }
        for (Sensor<? super E> sensor : this.sensors) {
            sensor.tick(level, body);
        }
        startEachNonRunningBehavior(level, body);
        tickEachRunningBehavior(level, body);
    }

    @SuppressWarnings("unchecked")
    private void startEachNonRunningBehavior(World level, E body) {
        long time = level.getTotalWorldTime();
        for (Map<Activity, Set<BehaviorControl<? super E>>> byActivity : this.availableBehaviorsByPriority.values()) {
            for (Map.Entry<Activity, Set<BehaviorControl<? super E>>> e : byActivity.entrySet()) {
                if (this.activeActivities.contains(e.getKey())) {
                    for (BehaviorControl<? super E> behavior : e.getValue()) {
                        if (behavior.getStatus() == BehaviorControl.Status.STOPPED) {
                            ((BehaviorControl<E>) behavior).tryStart(level, body, time);
                        }
                    }
                }
            }
        }
    }

    private List<BehaviorControl<? super E>> getRunningBehaviors() {
        List<BehaviorControl<? super E>> running = new ArrayList<>();
        for (Map<Activity, Set<BehaviorControl<? super E>>> byActivity : this.availableBehaviorsByPriority.values()) {
            for (Set<BehaviorControl<? super E>> behaviors : byActivity.values()) {
                for (BehaviorControl<? super E> behavior : behaviors) {
                    if (behavior.getStatus() == BehaviorControl.Status.RUNNING) {
                        running.add(behavior);
                    }
                }
            }
        }
        return running;
    }

    @SuppressWarnings("unchecked")
    private void tickEachRunningBehavior(World level, E body) {
        long timestamp = level.getTotalWorldTime();
        for (BehaviorControl<? super E> behavior : getRunningBehaviors()) {
            ((BehaviorControl<E>) behavior).tickOrStop(level, body, timestamp);
        }
    }

    /** stopAll: every running behavior stopped. */
    @SuppressWarnings("unchecked")
    public void stopAll(World level, E body) {
        long timestamp = level.getTotalWorldTime();
        for (BehaviorControl<? super E> behavior : getRunningBehaviors()) {
            ((BehaviorControl<E>) behavior).doStop(level, body, timestamp);
        }
    }

    // ------------------------------------------------------------------ saving (Brain.Packed)

    /** The memories 26.3 saves: {"memories": {"minecraft:<name>": {"value": ..., "ttl": ...}}}. */
    public NBTTagCompound save() {
        NBTTagCompound memoriesTag = new NBTTagCompound();
        for (Map.Entry<Memory<?>, Slot> e : this.memories.entrySet()) {
            Memory<?> type = e.getKey();
            Slot s = e.getValue();
            if (type.codec == Memory.Codec.NONE || s.value == null) {
                continue;
            }
            NBTTagCompound m = new NBTTagCompound();
            switch (type.codec) {
                case INT:
                    m.setInteger("value", (Integer) s.value);
                    break;
                case BOOL:
                    m.setBoolean("value", (Boolean) s.value);
                    break;
                case LONG:
                    m.setLong("value", (Long) s.value);
                    break;
                case UUID:
                    m.setIntArray("value", com.futureold.entity.EntityLlama.uuidToInts((java.util.UUID) s.value));
                    break;
                case POS:
                    m.setIntArray("value", ((int[]) s.value).clone());
                    break;
                case GLOBAL_POS: {
                    int[] g = (int[]) s.value;
                    NBTTagCompound gp = new NBTTagCompound();
                    gp.setString("dimension", dimensionKey(g[0]));
                    gp.setIntArray("pos", new int[] { g[1], g[2], g[3] });
                    m.setTag("value", gp);
                    break;
                }
                case GLOBAL_POS_LIST: {
                    net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
                    for (Object o : (List<?>) s.value) {
                        int[] g = (int[]) o;
                        NBTTagCompound gp = new NBTTagCompound();
                        gp.setString("dimension", dimensionKey(g[0]));
                        gp.setIntArray("pos", new int[] { g[1], g[2], g[3] });
                        list.appendTag(gp);
                    }
                    m.setTag("value", list);
                    break;
                }
                default:
                    m.setTag("value", new NBTTagCompound());
                    break;
            }
            if (s.timeToLive != Slot.NEVER_EXPIRE) {
                m.setLong("ttl", s.timeToLive);
            }
            memoriesTag.setTag(type.toString(), m);
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("memories", memoriesTag);
        return tag;
    }

    public void load(NBTTagCompound tag) {
        NBTTagCompound memoriesTag = tag.getCompoundTag("memories");
        for (Map.Entry<Memory<?>, Slot> e : this.memories.entrySet()) {
            Memory<?> type = e.getKey();
            if (type.codec == Memory.Codec.NONE || !memoriesTag.hasKey(type.toString())) {
                continue;
            }
            NBTTagCompound m = memoriesTag.getCompoundTag(type.toString());
            NBTBase v = m.getTag("value");
            Object value;
            switch (type.codec) {
                case INT:
                    value = v instanceof NBTTagInt ? ((NBTTagInt) v).func_150287_d() : null;
                    break;
                case BOOL:
                    value = v instanceof NBTTagByte ? ((NBTTagByte) v).func_150290_f() != 0 : null;
                    break;
                case LONG:
                    value = v instanceof net.minecraft.nbt.NBTTagLong ? ((net.minecraft.nbt.NBTTagLong) v).func_150291_c()
                        : null;
                    break;
                case UUID:
                    value = v instanceof net.minecraft.nbt.NBTTagIntArray
                        ? com.futureold.entity.EntityLlama.uuidFromInts(((net.minecraft.nbt.NBTTagIntArray) v).func_150302_c())
                        : null;
                    break;
                case POS:
                    value = v instanceof net.minecraft.nbt.NBTTagIntArray
                        && ((net.minecraft.nbt.NBTTagIntArray) v).func_150302_c().length == 3
                            ? ((net.minecraft.nbt.NBTTagIntArray) v).func_150302_c()
                                .clone()
                            : null;
                    break;
                case GLOBAL_POS: {
                    value = null;
                    if (v instanceof NBTTagCompound) {
                        NBTTagCompound gp = (NBTTagCompound) v;
                        int[] p = gp.getIntArray("pos");
                        Integer dim = dimensionOf(gp.getString("dimension"));
                        if (p.length == 3 && dim != null) {
                            value = new int[] { dim, p[0], p[1], p[2] };
                        }
                    }
                    break;
                }
                case GLOBAL_POS_LIST: {
                    List<int[]> list = new java.util.ArrayList<>();
                    if (v instanceof net.minecraft.nbt.NBTTagList) {
                        net.minecraft.nbt.NBTTagList l = (net.minecraft.nbt.NBTTagList) v;
                        for (int i = 0; i < l.tagCount(); i++) {
                            NBTTagCompound gp = l.getCompoundTagAt(i);
                            int[] p = gp.getIntArray("pos");
                            Integer dim = dimensionOf(gp.getString("dimension"));
                            if (p.length == 3 && dim != null) {
                                list.add(new int[] { dim, p[0], p[1], p[2] });
                            }
                        }
                    }
                    value = list;
                    break;
                }
                default:
                    value = v != null ? Boolean.TRUE : null;
                    break;
            }
            setMemoryInternal(type, value, m.hasKey("ttl") ? m.getLong("ttl") : Slot.NEVER_EXPIRE);
        }
    }

    /** A dimension's key (Level.OVERWORLD, NETHER, END; the others as the mod's of their id). */
    static String dimensionKey(int id) {
        switch (id) {
            case 0:
                return "minecraft:overworld";
            case -1:
                return "minecraft:the_nether";
            case 1:
                return "minecraft:the_end";
            default:
                return "futureold:dimension_" + id;
        }
    }

    static Integer dimensionOf(String key) {
        switch (key) {
            case "minecraft:overworld":
                return 0;
            case "minecraft:the_nether":
                return -1;
            case "minecraft:the_end":
                return 1;
            default:
                if (key.startsWith("futureold:dimension_")) {
                    try {
                        return Integer.valueOf(key.substring("futureold:dimension_".length()));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
                return null;
        }
    }

    /** An empty set of memories, for activities that erase none. */
    public static Set<Memory<?>> none() {
        return Collections.emptySet();
    }
}
