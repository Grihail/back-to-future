package com.futureold.worldgen.core;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.futureold.worldgen.datafixers.util.Either;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.tags.TagKey;

/** Shim of 26.3's Holder: a direct value or a registry reference bound on first use. */
public interface Holder<T> {

    T value();

    boolean isBound();

    boolean is(Identifier id);

    boolean is(ResourceKey<T> key);

    boolean is(TagKey<T> tag);

    default boolean is(Holder<T> other) {
        return this == other || unwrapKey().isPresent() && other.unwrapKey().equals(unwrapKey());
    }

    Stream<TagKey<T>> tags();

    Either<ResourceKey<T>, T> unwrap();

    Optional<ResourceKey<T>> unwrapKey();

    default String getRegisteredName() {
        return unwrapKey().map(k -> k.identifier().toString()).orElse("[unregistered]");
    }

    static <T> Holder<T> direct(T value) {
        return new Direct<>(value);
    }

    record Direct<T>(T value) implements Holder<T> {

        @Override
        public boolean isBound() {
            return true;
        }

        @Override
        public boolean is(Identifier id) {
            return false;
        }

        @Override
        public boolean is(ResourceKey<T> key) {
            return false;
        }

        @Override
        public boolean is(TagKey<T> tag) {
            return false;
        }

        @Override
        public Stream<TagKey<T>> tags() {
            return Stream.empty();
        }

        @Override
        public Either<ResourceKey<T>, T> unwrap() {
            return Either.right(value);
        }

        @Override
        public Optional<ResourceKey<T>> unwrapKey() {
            return Optional.empty();
        }
    }

    class Reference<T> implements Holder<T> {

        private final Registry<T> owner;
        private ResourceKey<T> key;
        private final Supplier<T> loader;
        private volatile T value;

        public Reference(Registry<T> owner, ResourceKey<T> key, Supplier<T> loader) {
            this.owner = owner;
            this.key = key;
            this.loader = loader;
        }

        public ResourceKey<T> key() {
            return key;
        }

        @Override
        public T value() {
            T v = value;
            if (v == null) {
                synchronized (this) {
                    if (value == null) {
                        value = loader.get();
                        if (value == null) {
                            throw new IllegalStateException("Unbound value for " + key);
                        }
                    }
                    v = value;
                }
            }
            return v;
        }

        /** For entries registered with their value. */
        void bind(T value) {
            this.value = value;
        }

        /** An intrusive holder (made by its value, as 26.3's blocks and fluids) learns its key when registered. */
        void bindKey(ResourceKey<T> key) {
            this.key = key;
        }

        @Override
        public boolean isBound() {
            return value != null;
        }

        @Override
        public boolean is(Identifier id) {
            return key.identifier().equals(id);
        }

        @Override
        public boolean is(ResourceKey<T> key) {
            return this.key.equals(key);
        }

        @Override
        public boolean is(TagKey<T> tag) {
            return owner.isInTag(tag, this);
        }

        @Override
        public Stream<TagKey<T>> tags() {
            return owner.tagsOf(this);
        }

        @Override
        public Either<ResourceKey<T>, T> unwrap() {
            return Either.left(key);
        }

        @Override
        public Optional<ResourceKey<T>> unwrapKey() {
            return Optional.of(key);
        }

        @Override
        public String toString() {
            return "Reference{" + key + "}";
        }
    }
}
