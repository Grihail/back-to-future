package com.futureold.worldgen.nbt;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.serialization.Codec;
import com.futureold.worldgen.serialization.DataResult;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** Shim of 26.3's {@code CompoundTag}: codecs read it as JSON; {@link #store} writes only what generation stores. */
public final class CompoundTag implements Tag {

    /** 26.3's codec of a compound (a processor's static block entity data): from a JSON object. */
    public static final Codec<CompoundTag> CODEC = in -> in != null && in.isJsonObject()
        ? DataResult.success(fromJson(in.getAsJsonObject()))
        : DataResult.error(() -> "Not a compound: " + in);

    private final Map<String, Tag> tags;

    public CompoundTag() {
        this(new LinkedHashMap<>());
    }

    private CompoundTag(final Map<String, Tag> tags) {
        this.tags = tags;
    }

    public Set<String> keySet() {
        return this.tags.keySet();
    }

    public Set<Entry<String, Tag>> entrySet() {
        return this.tags.entrySet();
    }

    public Collection<Tag> values() {
        return this.tags.values();
    }

    public void forEach(final BiConsumer<String, Tag> consumer) {
        this.tags.forEach(consumer);
    }

    @Override
    public byte getId() {
        return TAG_COMPOUND;
    }

    public int size() {
        return this.tags.size();
    }

    public @Nullable Tag put(final String name, final Tag tag) {
        return this.tags.put(name, tag);
    }

    public void putByte(final String name, final byte value) {
        this.tags.put(name, ByteTag.valueOf(value));
    }

    public void putShort(final String name, final short value) {
        this.tags.put(name, ShortTag.valueOf(value));
    }

    public void putInt(final String name, final int value) {
        this.tags.put(name, IntTag.valueOf(value));
    }

    public void putLong(final String name, final long value) {
        this.tags.put(name, LongTag.valueOf(value));
    }

    public void putFloat(final String name, final float value) {
        this.tags.put(name, FloatTag.valueOf(value));
    }

    public void putDouble(final String name, final double value) {
        this.tags.put(name, DoubleTag.valueOf(value));
    }

    public void putString(final String name, final String value) {
        this.tags.put(name, StringTag.valueOf(value));
    }

    public void putIntArray(final String name, final int[] value) {
        this.tags.put(name, new IntArrayTag(value));
    }

    public void putBoolean(final String name, final boolean value) {
        this.tags.put(name, ByteTag.valueOf((byte) (value ? 1 : 0)));
    }

    public @Nullable Tag get(final String name) {
        return this.tags.get(name);
    }

    public boolean contains(final String name) {
        return this.tags.containsKey(name);
    }

    private Optional<Tag> getOptional(final String name) {
        return Optional.ofNullable(this.tags.get(name));
    }

    public Optional<Byte> getByte(final String name) {
        return this.getOptional(name).flatMap(Tag::asByte);
    }

    public byte getByteOr(final String name, final byte defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.byteValue() : defaultValue;
    }

    public Optional<Short> getShort(final String name) {
        return this.getOptional(name).flatMap(Tag::asShort);
    }

    public short getShortOr(final String name, final short defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.shortValue() : defaultValue;
    }

    public Optional<Integer> getInt(final String name) {
        return this.getOptional(name).flatMap(Tag::asInt);
    }

    public int getIntOr(final String name, final int defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.intValue() : defaultValue;
    }

    public Optional<Long> getLong(final String name) {
        return this.getOptional(name).flatMap(Tag::asLong);
    }

    public long getLongOr(final String name, final long defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.longValue() : defaultValue;
    }

    public Optional<Float> getFloat(final String name) {
        return this.getOptional(name).flatMap(Tag::asFloat);
    }

    public float getFloatOr(final String name, final float defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.floatValue() : defaultValue;
    }

    public Optional<Double> getDouble(final String name) {
        return this.getOptional(name).flatMap(Tag::asDouble);
    }

    public double getDoubleOr(final String name, final double defaultValue) {
        return this.tags.get(name) instanceof NumericTag tag ? tag.doubleValue() : defaultValue;
    }

    public Optional<String> getString(final String name) {
        return this.getOptional(name).flatMap(Tag::asString);
    }

    public String getStringOr(final String name, final String defaultValue) {
        return this.tags.get(name) instanceof StringTag(String value) ? value : defaultValue;
    }

    public Optional<int[]> getIntArray(final String name) {
        return this.tags.get(name) instanceof IntArrayTag tag ? Optional.of(tag.getAsIntArray()) : Optional.empty();
    }

    public Optional<CompoundTag> getCompound(final String name) {
        return this.tags.get(name) instanceof CompoundTag tag ? Optional.of(tag) : Optional.empty();
    }

    public CompoundTag getCompoundOrEmpty(final String name) {
        return this.getCompound(name).orElseGet(CompoundTag::new);
    }

    public Optional<ListTag> getList(final String name) {
        return this.tags.get(name) instanceof ListTag tag ? Optional.of(tag) : Optional.empty();
    }

    public ListTag getListOrEmpty(final String name) {
        return this.getList(name).orElseGet(ListTag::new);
    }

    public Optional<Boolean> getBoolean(final String name) {
        return this.getOptional(name).flatMap(Tag::asBoolean);
    }

    public boolean getBooleanOr(final String string, final boolean defaultValue) {
        return this.getByteOr(string, (byte) (defaultValue ? 1 : 0)) != 0;
    }

    public @Nullable Tag remove(final String name) {
        return this.tags.remove(name);
    }

    public boolean isEmpty() {
        return this.tags.isEmpty();
    }

    @Override
    public CompoundTag copy() {
        Map<String, Tag> copy = new LinkedHashMap<>();
        this.tags.forEach((k, v) -> copy.put(k, v.copy()));
        return new CompoundTag(copy);
    }

    @Override
    public Optional<CompoundTag> asCompound() {
        return Optional.of(this);
    }

    public CompoundTag merge(final CompoundTag other) {
        for (String tagName : other.tags.keySet()) {
            Tag otherTag = other.tags.get(tagName);
            if (otherTag instanceof CompoundTag otherCompound && this.tags.get(tagName) instanceof CompoundTag selfCompound) {
                selfCompound.merge(otherCompound);
            } else {
                this.put(tagName, otherTag.copy());
            }
        }
        return this;
    }

    /** 26.3's, for what generation stores: a resource key or an id (a string), a position (three ints). */
    public <T> void store(final String name, final Codec<T> codec, final T value) {
        if (value instanceof ResourceKey<?> key) {
            this.putString(name, key.identifier().toString());
        } else if (value instanceof Identifier id) {
            this.putString(name, id.toString());
        } else if (value instanceof BlockPos pos) {
            this.putIntArray(name, new int[] {pos.getX(), pos.getY(), pos.getZ()});
        } else if (value instanceof String s) {
            this.putString(name, s);
        } else {
            throw new UnsupportedOperationException("futureold: the codecs only read; cannot store " + value);
        }
    }

    public <T> Optional<T> read(final String name, final Codec<T> codec) {
        Tag tag = this.get(name);
        return tag == null ? Optional.empty() : codec.decodeJson(tag.toJson()).result();
    }

    @Override
    public JsonElement toJson() {
        JsonObject out = new JsonObject();
        this.tags.forEach((k, v) -> out.add(k, v.toJson()));
        return out;
    }

    /** A JSON object as tags: whole numbers as ints (longs when they do not fit), others as doubles. */
    public static CompoundTag fromJson(final JsonObject json) {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            tag.put(e.getKey(), fromJson(e.getValue()));
        }
        return tag;
    }

    private static Tag fromJson(final JsonElement json) {
        if (json.isJsonObject()) {
            return fromJson(json.getAsJsonObject());
        }
        if (json.isJsonArray()) {
            ListTag list = new ListTag();
            for (JsonElement e : (JsonArray) json) {
                list.add(fromJson(e));
            }
            return list;
        }
        JsonPrimitive p = json.getAsJsonPrimitive();
        if (p.isBoolean()) {
            return ByteTag.valueOf((byte) (p.getAsBoolean() ? 1 : 0));
        }
        if (p.isNumber()) {
            double d = p.getAsDouble();
            if (d == Math.rint(d) && !p.getAsString().contains(".")) {
                long l = p.getAsLong();
                return l == (int) l ? IntTag.valueOf((int) l) : LongTag.valueOf(l);
            }
            return DoubleTag.valueOf(d);
        }
        return StringTag.valueOf(p.getAsString());
    }

    @Override
    public boolean equals(final Object o) {
        return this == o || o instanceof CompoundTag t && t.tags.equals(this.tags);
    }

    @Override
    public int hashCode() {
        return this.tags.hashCode();
    }

    @Override
    public String toString() {
        return this.toJson().toString();
    }
}
