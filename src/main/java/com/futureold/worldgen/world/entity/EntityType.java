package com.futureold.worldgen.world.entity;

import java.util.Optional;
import java.util.Set;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.world.level.ServerLevelAccessor;
import com.futureold.worldgen.world.level.storage.TagValueInput;

/** Shim of 26.3's EntityType: mob ids and entities made by generation. */
public final class EntityType<T> {

    /** 26.3's entities of a template that are not mobs (no finalizeSpawn). */
    private static final Set<String> NOT_MOBS = Set.of(
        "minecraft:armor_stand", "minecraft:item_frame", "minecraft:glow_item_frame", "minecraft:painting", "minecraft:item",
        "minecraft:minecart", "minecraft:chest_minecart", "minecraft:falling_block", "minecraft:end_crystal", "minecraft:leash_knot",
        "minecraft:marker", "minecraft:block_display", "minecraft:item_display", "minecraft:text_display", "minecraft:interaction",
        "minecraft:cushion"
    );

    private final String id;
    private final @Nullable EntityFactory<T> factory;

    private EntityType(final String id, final @Nullable EntityFactory<T> factory) {
        this.id = id;
        this.factory = factory;
    }

    /** A type generation only names (a spawner's mob). */
    public static <T> EntityType<T> of(final String id) {
        return new EntityType<>(id, null);
    }

    /** A type generation makes (a mineshaft's chest minecart: its shim keeps what the game makes it with). */
    public static <T> EntityType<T> of(final String id, final EntityFactory<T> factory) {
        return new EntityType<>(id, factory);
    }

    /** 26.3's EntityType.create(level, reason): a new entity of the type, or null for one generation only names. */
    public @Nullable T create(final ServerLevelAccessor.Level level, final EntitySpawnReason reason) {
        return this.factory == null ? null : this.factory.create(this, level);
    }

    /** 26.3's id, e.g. minecraft:silverfish. */
    public String id() {
        return this.id;
    }

    /** 26.3's EntityType.create(input, level, request): the entity of a saved tag (its "id"), or none without an id. */
    public static Optional<Entity> create(final TagValueInput input, final ServerLevelAccessor level, final EntitySpawnRequest request) {
        CompoundTag tag = input.tag();
        Optional<String> id = tag.getString("id");
        if (id.isEmpty()) {
            return Optional.empty();
        }
        EntityType<?> type = of(Identifier.parse(id.get()).toString());
        return Optional.of(NOT_MOBS.contains(type.id) ? new Entity(type, tag) : new Mob(type, tag));
    }

    @Override
    public String toString() {
        return this.id;
    }

    /** 26.3's EntityType.EntityFactory. */
    public interface EntityFactory<T> {

        @Nullable
        T create(EntityType<T> entityType, ServerLevelAccessor.Level level);
    }
}
