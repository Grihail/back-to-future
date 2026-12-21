package com.futureold.worldgen.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.platform.DataPack;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.serialization.Codec;
import com.futureold.worldgen.serialization.DataResult;
import com.futureold.worldgen.tags.TagKey;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Registry shim: entries by id, data entries read from 26.3 files on first use. */
public class Registry<T> implements HolderGetter<T>, Iterable<T> {

    private final ResourceKey<? extends Registry<T>> key;
    private final @Nullable Function<Identifier, T> loader;
    private final Map<Identifier, Holder.Reference<T>> byId = new ConcurrentHashMap<>();
    private final Map<Identifier, HolderSet.Named<T>> tags = new ConcurrentHashMap<>();
    private final Map<Object, Identifier> idOfValue = new ConcurrentHashMap<>();
    private final Map<T, Holder.Reference<T>> intrusiveHolders = new java.util.IdentityHashMap<>();

    /** A data registry's: whether there is a data file of the id (26.3's registry has no entry for one without). */
    private java.util.function.@Nullable Predicate<Identifier> exists;

    public Registry(ResourceKey<? extends Registry<T>> key, @Nullable Function<Identifier, T> loader) {
        this.key = key;
        this.loader = loader;
    }

    /** A registry whose entries are 26.3's data files of the registry's folder, read with the codec. */
    public static <T> Registry<T> data(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
        String folder = key.identifier().getPath();
        Registry<T> registry = new Registry<>(key, id -> {
            JsonElement json = DataPack.read(id.getNamespace(), folder + "/" + id.getPath() + ".json");
            if (json == null) {
                throw new IllegalStateException("No data file for " + id + " in " + folder);
            }
            return codec.decodeJson(json).getOrThrow(m -> new IllegalStateException("Bad " + folder + " " + id + ": " + m));
        });
        registry.exists = id -> DataPack.exists(id.getNamespace(), folder + "/" + id.getPath() + ".json");
        return registry;
    }

    public ResourceKey<? extends Registry<T>> key() {
        return key;
    }

    /** 26.3's: the holder a block or a fluid makes for itself; its key comes with {@link #register}. */
    public Holder.Reference<T> createIntrusiveHolder(final T value) {
        Holder.Reference<T> ref = new Holder.Reference<>(this, null, () -> value);
        ref.bind(value);
        synchronized (intrusiveHolders) {
            intrusiveHolders.put(value, ref);
        }
        return ref;
    }

    // ---- 26.3's static helpers ----

    public static <V, T extends V> T register(Registry<V> registry, String name, T value) {
        return register(registry, Identifier.withDefaultNamespace(name), value);
    }

    public static <V, T extends V> T register(Registry<V> registry, Identifier id, T value) {
        Holder.Reference<V> ref;
        synchronized (registry.intrusiveHolders) {
            ref = registry.intrusiveHolders.remove(value);
        }
        if (ref != null) {
            ref.bindKey(ResourceKey.create(registry.key, id));
        } else {
            ref = new Holder.Reference<>(registry, ResourceKey.create(registry.key, id), () -> value);
        }
        ref.bind(value);
        registry.byId.put(id, ref);
        registry.idOfValue.put(value, id);
        return value;
    }

    public static <V, T extends V> T register(Registry<V> registry, ResourceKey<V> key, T value) {
        return register(registry, key.identifier(), value);
    }

    public static <T> Holder.Reference<T> registerForHolder(Registry<T> registry, ResourceKey<T> key, T value) {
        register(registry, key, value);
        return registry.byId.get(key.identifier());
    }

    // ---- lookup ----

    public Optional<Holder.Reference<T>> get(Identifier id) {
        Holder.Reference<T> ref = byId.get(id);
        if (ref == null && loader != null && (exists == null || exists.test(id))) {
            ref = byId.computeIfAbsent(id, i -> new Holder.Reference<>(this, ResourceKey.create(key, i), () -> {
                T v = loader.apply(i);
                // Keep a default's own id, or air would be named and tagged as the missing block
                idOfValue.putIfAbsent(v, i);
                return v;
            }));
        }
        return Optional.ofNullable(ref);
    }

    @Override
    public Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
        return get(key.identifier());
    }

    public Optional<T> getOptional(Identifier id) {
        return get(id).map(Holder::value);
    }

    public Optional<T> getOptional(final ResourceKey<T> key) {
        return getOptional(key.identifier());
    }

    public @Nullable T getValue(Identifier id) {
        return getOptional(id).orElse(null);
    }

    public @Nullable T getValue(ResourceKey<T> key) {
        return getValue(key.identifier());
    }

    public T getValueOrThrow(ResourceKey<T> key) {
        return getOrThrow(key).value();
    }

    public @Nullable Identifier getKey(T value) {
        return idOfValue.get(value);
    }

    public Optional<ResourceKey<T>> getResourceKey(T value) {
        Identifier id = idOfValue.get(value);
        return id == null ? Optional.empty() : Optional.of(ResourceKey.create(key, id));
    }

    public boolean containsKey(Identifier id) {
        return byId.containsKey(id) || loader != null && (exists == null || exists.test(id));
    }

    public Set<Identifier> keySet() {
        return Collections.unmodifiableSet(byId.keySet());
    }

    public Stream<Holder.Reference<T>> listElements() {
        return new ArrayList<>(byId.values()).stream();
    }

    /** The registered values (26.3's registry is Iterable): blocks and fluids made so far. */
    @Override
    public java.util.Iterator<T> iterator() {
        return byId.values().stream().filter(Holder.Reference::isBound).map(Holder.Reference::value).iterator();
    }

    public Holder<T> wrapAsHolder(T value) {
        Identifier id = idOfValue.get(value);
        return id == null ? Holder.direct(value) : byId.get(id);
    }

    // ---- tags ----

    @Override
    public Optional<HolderSet.Named<T>> get(TagKey<T> tag) {
        return Optional.of(getOrCreateTag(tag));
    }

    public HolderSet.Named<T> getOrCreateTag(TagKey<T> tag) {
        return tags.computeIfAbsent(tag.location(), id -> new HolderSet.Named<>(tag, () -> readTag(id, new ArrayList<>())));
    }

    public Optional<HolderSet.Named<T>> getTag(TagKey<T> tag) {
        return get(tag);
    }

    public HolderSet<T> getTagOrEmpty(TagKey<T> tag) {
        return getOrCreateTag(tag);
    }

    boolean isInTag(TagKey<T> tag, Holder<T> holder) {
        return getOrCreateTag(tag).contains(holder);
    }

    Stream<TagKey<T>> tagsOf(Holder<T> holder) {
        List<TagKey<T>> out = new ArrayList<>();
        for (HolderSet.Named<T> named : tags.values()) {
            if (named.contains(holder)) {
                out.add(named.key());
            }
        }
        return out.stream();
    }

    /** 26.3's tag file: its values, "#tag" for another tag, {"id", "required"} for an optional entry. */
    private List<Holder<T>> readTag(Identifier id, List<Identifier> seen) {
        List<Holder<T>> out = new ArrayList<>();
        if (seen.contains(id)) {
            return out;
        }
        seen.add(id);
        String folder = "tags/" + tagFolder();
        JsonElement json = DataPack.read(id.getNamespace(), folder + "/" + id.getPath() + ".json");
        if (json == null) {
            return out;
        }
        JsonArray values = json.getAsJsonObject().getAsJsonArray("values");
        for (JsonElement v : values) {
            String entry = v.isJsonObject() ? ((JsonObject) v).get("id").getAsString() : v.getAsString();
            if (entry.startsWith("#")) {
                out.addAll(readTag(Identifier.parse(entry.substring(1)), seen));
            } else {
                get(Identifier.parse(entry)).ifPresent(out::add);
            }
        }
        return out;
    }

    /** 26.3's tag folder of the registry: tags/block, tags/worldgen/biome. */
    private String tagFolder() {
        return key.identifier().getPath();
    }

    // ---- codecs ----

    public Codec<T> byNameCodec() {
        return Identifier.CODEC.comapFlatMap(id -> {
            Optional<Holder.Reference<T>> ref = get(id);
            return ref.isPresent() ? DataResult.success(ref.get().value())
                : DataResult.error(() -> "Unknown registry key in " + key + ": " + id);
        }, this::getKey);
    }

    public Codec<Holder<T>> holderByNameCodec() {
        return Identifier.CODEC.comapFlatMap(id -> {
            Optional<Holder.Reference<T>> ref = get(id);
            return ref.isPresent() ? DataResult.success((Holder<T>) ref.get())
                : DataResult.error(() -> "Unknown registry key in " + key + ": " + id);
        }, h -> null);
    }

    /** Entries registered so far, by id, in registration order (built-in registries). */
    public Map<Identifier, T> entries() {
        Map<Identifier, T> out = new LinkedHashMap<>();
        byId.forEach((id, ref) -> out.put(id, ref.value()));
        return out;
    }
}
