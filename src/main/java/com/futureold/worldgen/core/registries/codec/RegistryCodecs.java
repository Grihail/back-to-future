package com.futureold.worldgen.core.registries.codec;

import java.util.ArrayList;
import java.util.List;

import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.HolderSet;
import com.futureold.worldgen.core.Registry;
import com.futureold.worldgen.platform.WorldgenRegistries;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.serialization.Codec;
import com.futureold.worldgen.serialization.DataResult;
import com.futureold.worldgen.tags.TagKey;
import com.google.gson.JsonElement;

/** Shim of 26.3's RegistryCodecs: an entry is an id or an inline value, a set is "#tag", one id or a list. */
public final class RegistryCodecs {

    private RegistryCodecs() {}

    public static <E> Codec<Holder<E>> holder(ResourceKey<? extends Registry<E>> registryKey) {
        return holder(registryKey, null, false);
    }

    public static <E> Codec<Holder<E>> holder(ResourceKey<? extends Registry<E>> registryKey, Codec<E> elementCodec) {
        return holder(registryKey, elementCodec, true);
    }

    public static <E> Codec<Holder<E>> holder(ResourceKey<? extends Registry<E>> registryKey, Codec<E> elementCodec,
        boolean allowInline) {
        return in -> {
            if (in != null && in.isJsonPrimitive() && in.getAsJsonPrimitive().isString()) {
                return reference(registryKey, in.getAsString());
            }
            if (!allowInline || elementCodec == null) {
                return DataResult.error(() -> "Inline value not allowed for " + registryKey + ": " + in);
            }
            return elementCodec.decodeJson(in).map(Holder::direct);
        };
    }

    public static <E> Codec<HolderSet<E>> holderSet(ResourceKey<? extends Registry<E>> registryKey, Codec<E> elementCodec) {
        return holderSet(registryKey, elementCodec, false);
    }

    public static <E> Codec<HolderSet<E>> holderSet(ResourceKey<? extends Registry<E>> registryKey, Codec<E> elementCodec,
        boolean alwaysUseList) {
        Codec<Holder<E>> one = holder(registryKey, elementCodec, true);
        return in -> set(registryKey, one, in);
    }

    public static <E> Codec<HolderSet<E>> holderSet(ResourceKey<? extends Registry<E>> registryKey) {
        return holderSet(registryKey, false);
    }

    public static <E> Codec<HolderSet<E>> holderSet(ResourceKey<? extends Registry<E>> registryKey, boolean alwaysUseList) {
        Codec<Holder<E>> one = holder(registryKey);
        return in -> set(registryKey, one, in);
    }

    private static <E> DataResult<HolderSet<E>> set(ResourceKey<? extends Registry<E>> registryKey, Codec<Holder<E>> one,
        JsonElement in) {
        if (in != null && in.isJsonPrimitive() && in.getAsString().startsWith("#")) {
            Registry<E> registry = WorldgenRegistries.registry(registryKey);
            TagKey<E> tag = TagKey.create(registryKey, Identifier.parse(in.getAsString().substring(1)));
            return DataResult.success(registry.getOrCreateTag(tag));
        }
        if (in != null && in.isJsonArray()) {
            List<Holder<E>> out = new ArrayList<>();
            for (JsonElement e : in.getAsJsonArray()) {
                DataResult<Holder<E>> r = one.decodeJson(e);
                if (r.isError()) {
                    return DataResult.error(r.error().get().messageSupplier());
                }
                out.add(r.getOrThrow());
            }
            return DataResult.success(HolderSet.direct(out));
        }
        return one.decodeJson(in).map(h -> HolderSet.direct(h));
    }

    private static <E> DataResult<Holder<E>> reference(ResourceKey<? extends Registry<E>> registryKey, String id) {
        Registry<E> registry = WorldgenRegistries.registry(registryKey);
        return registry.get(Identifier.parse(id)).<DataResult<Holder<E>>>map(DataResult::success)
            .orElseGet(() -> DataResult.error(() -> "Unknown " + registryKey + " entry " + id));
    }
}
