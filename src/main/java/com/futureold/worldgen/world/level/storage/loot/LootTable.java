package com.futureold.worldgen.world.level.storage.loot;

/** Shim of 26.3's {@code LootTable}: just the key; the game rolls it. */
public final class LootTable {

    public static final com.futureold.worldgen.serialization.Codec<com.futureold.worldgen.resources.ResourceKey<LootTable>> KEY_CODEC =
        com.futureold.worldgen.resources.ResourceKey.codec(com.futureold.worldgen.core.registries.Registries.LOOT_TABLE);

    private LootTable() {}
}
