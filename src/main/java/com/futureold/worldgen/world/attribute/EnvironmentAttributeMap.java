package com.futureold.worldgen.world.attribute;

import com.futureold.worldgen.serialization.Codec;
import com.futureold.worldgen.serialization.DataResult;
import com.google.gson.JsonElement;

/** Shim of EnvironmentAttributeMap: keeps the JSON for the mod's biomes. */
public final class EnvironmentAttributeMap {

    public static final EnvironmentAttributeMap EMPTY = new EnvironmentAttributeMap(null);
    public static final Codec<EnvironmentAttributeMap> CODEC_ONLY_POSITIONAL = json -> DataResult.success(new EnvironmentAttributeMap(json));
    public static final Codec<EnvironmentAttributeMap> NETWORK_CODEC = CODEC_ONLY_POSITIONAL;

    private final JsonElement json;

    private EnvironmentAttributeMap(final JsonElement json) {
        this.json = json;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 26.3's builder, for Biome's data builder: nothing of it is generation's. */
    public static final class Builder {

        public Builder putAll(final EnvironmentAttributeMap map) {
            return this;
        }

        public EnvironmentAttributeMap build() {
            return EMPTY;
        }
    }

    /** The attributes as 26.3's data file has them (null for none). */
    public JsonElement json() {
        return json;
    }
}
