package com.futureold.worldgen.serialization;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import com.futureold.worldgen.datafixers.util.Either;
import com.futureold.worldgen.datafixers.util.Pair;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** Shim of DataFixerUpper's {@code Codec}: reads JSON only, no encoding. */
public interface Codec<A> {

    /** The only primitive: the value of a JSON element. */
    DataResult<A> decodeJson(JsonElement input);

    default <T> DataResult<A> parse(DynamicOps<T> ops, T input) {
        return decodeJson((JsonElement) input);
    }

    /** DFU's: the value and the rest of the input (all of it here). */
    default <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
        return decodeJson((JsonElement) input).map(a -> Pair.of(a, input));
    }

    /** Writing is not in the shim. */
    default <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
        throw new UnsupportedOperationException("The mod's codecs only read");
    }

    // ---- primitives ----

    Codec<Boolean> BOOL = in -> in != null && in.isJsonPrimitive() && in.getAsJsonPrimitive().isBoolean()
        ? DataResult.success(in.getAsBoolean())
        : DataResult.error(() -> "Not a boolean: " + in);
    Codec<Byte> BYTE = number(Number::byteValue);
    Codec<Short> SHORT = number(Number::shortValue);
    Codec<Integer> INT = number(Number::intValue);
    Codec<Long> LONG = number(Number::longValue);
    Codec<Float> FLOAT = number(Number::floatValue);
    Codec<Double> DOUBLE = number(Number::doubleValue);
    Codec<String> STRING = in -> in != null && in.isJsonPrimitive() && in.getAsJsonPrimitive().isString()
        ? DataResult.success(in.getAsString())
        : DataResult.error(() -> "Not a string: " + in);
    Codec<IntStream> INT_STREAM = INT.listOf().xmap(l -> l.stream().mapToInt(Integer::intValue), s -> null);
    Codec<LongStream> LONG_STREAM = LONG.listOf().xmap(l -> l.stream().mapToLong(Long::longValue), s -> null);

    static <N> Codec<N> number(Function<Number, N> convert) {
        return in -> {
            if (in != null && in.isJsonPrimitive()) {
                JsonPrimitive p = in.getAsJsonPrimitive();
                if (p.isNumber()) {
                    return DataResult.success(convert.apply(p.getAsNumber()));
                }
                if (p.isBoolean()) {
                    return DataResult.success(convert.apply(p.getAsBoolean() ? 1 : 0));
                }
            }
            return DataResult.error(() -> "Not a number: " + in);
        };
    }

    // ---- ranges ----

    static Codec<Integer> intRange(int min, int max) {
        return INT.validate(v -> v >= min && v <= max ? DataResult.success(v)
            : DataResult.error(() -> "Value " + v + " outside of range [" + min + ":" + max + "]", v));
    }

    static Codec<Float> floatRange(float min, float max) {
        return FLOAT.validate(v -> v >= min && v <= max ? DataResult.success(v)
            : DataResult.error(() -> "Value " + v + " outside of range [" + min + ":" + max + "]", v));
    }

    static Codec<Double> doubleRange(double min, double max) {
        return DOUBLE.validate(v -> v >= min && v <= max ? DataResult.success(v)
            : DataResult.error(() -> "Value " + v + " outside of range [" + min + ":" + max + "]", v));
    }

    // ---- combinators ----

    static <F, S> Codec<Either<F, S>> either(Codec<F> first, Codec<S> second) {
        return in -> {
            DataResult<F> a = first.decodeJson(in);
            if (a.isSuccess()) {
                return a.map(Either::left);
            }
            DataResult<S> b = second.decodeJson(in);
            if (b.isSuccess()) {
                return b.map(Either::right);
            }
            return DataResult.error(() -> "Failed to parse either. First: " + a.error().get().message() + "; Second: "
                + b.error().get().message());
        };
    }

    static <F, S> Codec<Either<F, S>> xor(Codec<F> first, Codec<S> second) {
        return either(first, second);
    }

    static <T> Codec<T> withAlternative(Codec<T> primary, Codec<? extends T> alternative) {
        return in -> {
            DataResult<T> a = primary.decodeJson(in);
            return a.isSuccess() ? a : alternative.decodeJson(in).map(v -> (T) v);
        };
    }

    static <T, U> Codec<T> withAlternative(Codec<T> primary, Codec<U> alternative, Function<U, T> converter) {
        return in -> {
            DataResult<T> a = primary.decodeJson(in);
            return a.isSuccess() ? a : alternative.decodeJson(in).map(converter);
        };
    }

    static <F, S> MapCodec<Either<F, S>> mapEither(MapCodec<F> first, MapCodec<S> second) {
        return new MapCodec<Either<F, S>>() {

            @Override
            public DataResult<Either<F, S>> decodeMap(JsonObject in) {
                DataResult<F> a = first.decodeMap(in);
                if (a.isSuccess()) {
                    return a.map(Either::left);
                }
                DataResult<S> b = second.decodeMap(in);
                return b.isSuccess() ? b.map(Either::right)
                    : DataResult.error(() -> "Failed to parse either: " + a.error().get().message());
            }
        };
    }

    static <F, S> MapCodec<Pair<F, S>> mapPair(MapCodec<F> first, MapCodec<S> second) {
        return new MapCodec<Pair<F, S>>() {

            @Override
            public DataResult<Pair<F, S>> decodeMap(JsonObject in) {
                return first.decodeMap(in).flatMap(a -> second.decodeMap(in).map(b -> Pair.of(a, b)));
            }
        };
    }

    static <F, S> Codec<Pair<F, S>> pair(Codec<F> first, Codec<S> second) {
        return in -> first.decodeJson(in).flatMap(a -> second.decodeJson(in).map(b -> Pair.of(a, b)));
    }

    static <E> Codec<List<E>> list(Codec<E> element) {
        return element.listOf();
    }

    static <E> Codec<List<E>> list(Codec<E> element, int min, int max) {
        return element.listOf(min, max);
    }

    static <K, V> Codec<Map<K, V>> unboundedMap(Codec<K> key, Codec<V> value) {
        return in -> {
            if (in == null || !in.isJsonObject()) {
                return DataResult.error(() -> "Not a map: " + in);
            }
            Map<K, V> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : in.getAsJsonObject().entrySet()) {
                DataResult<K> k = key.decodeJson(new JsonPrimitive(e.getKey()));
                if (k.isError()) {
                    return DataResult.error(() -> "Bad key " + e.getKey() + ": " + k.error().get().message());
                }
                DataResult<V> v = value.decodeJson(e.getValue());
                if (v.isError()) {
                    return DataResult.error(() -> "Bad value of " + e.getKey() + ": " + v.error().get().message());
                }
                out.put(k.getOrThrow(), v.getOrThrow());
            }
            return DataResult.success(out);
        };
    }

    static <K, V> Codec<Map<K, V>> simpleMap(Codec<K> key, Codec<V> value, Keyable keys) {
        return unboundedMap(key, value);
    }

    static <A> Codec<A> unit(A value) {
        return unit(() -> value);
    }

    /** DFU's: a codec of an encoder and a decoder (the decoder here: the shim only reads). */
    static <A> Codec<A> of(final Encoder<A> encoder, final Codec<A> decoder) {
        return decoder;
    }

    /** DFU's Decoder.map: the value read, mapped. */
    default <S> Codec<S> map(final Function<? super A, ? extends S> function) {
        return in -> this.decodeJson(in).map(function);
    }

    static <A> Codec<A> unit(Supplier<A> value) {
        return MapCodec.unit(value).codec();
    }

    static <A> Codec<A> lazyInitialized(Supplier<Codec<A>> delegate) {
        Codec<A>[] memo = new Codec[1];
        return in -> {
            Codec<A> c = memo[0];
            if (c == null) {
                memo[0] = c = delegate.get();
            }
            return c.decodeJson(in);
        };
    }

    static <A> Codec<A> stringResolver(Function<A, String> toString, Function<String, A> fromString) {
        return STRING.flatXmap(name -> {
            A value = fromString.apply(name);
            return value != null ? DataResult.success(value) : DataResult.error(() -> "Unknown element name: " + name);
        }, null);
    }

    static <A> Codec<A> unitCodec(A value) {
        return unit(value);
    }

    static <A> Codec<A> recursive(String name, Function<Codec<A>, Codec<A>> wrapped) {
        Codec<A>[] self = new Codec[1];
        Codec<A> ref = in -> self[0].decodeJson(in);
        self[0] = wrapped.apply(ref);
        return ref;
    }

    static <A> MapCodec<A> fieldOf(String name, Codec<A> codec) {
        return codec.fieldOf(name);
    }

    static <A> Codec<A> error(String message) {
        return in -> DataResult.error(() -> message);
    }

    // ---- instance ----

    default <S> Codec<S> xmap(Function<? super A, ? extends S> to, Function<? super S, ? extends A> from) {
        return in -> decodeJson(in).map(to);
    }

    default <S> Codec<S> comapFlatMap(Function<? super A, ? extends DataResult<? extends S>> to,
        Function<? super S, ? extends A> from) {
        return in -> decodeJson(in).flatMap(a -> (DataResult<S>) to.apply(a));
    }

    default <S> Codec<S> flatComapMap(Function<? super A, ? extends S> to,
        Function<? super S, ? extends DataResult<? extends A>> from) {
        return xmap(to, null);
    }

    default <S> Codec<S> flatXmap(Function<? super A, ? extends DataResult<? extends S>> to,
        Function<? super S, ? extends DataResult<? extends A>> from) {
        return in -> decodeJson(in).flatMap(a -> (DataResult<S>) to.apply(a));
    }

    default Codec<A> validate(Function<A, DataResult<A>> checker) {
        return in -> decodeJson(in).flatMap(checker);
    }

    default <B> Codec<B> dispatch(Function<? super B, ? extends A> type,
        Function<? super A, ? extends MapCodec<? extends B>> codec) {
        return dispatch("type", type, codec);
    }

    default <B> Codec<B> dispatch(String typeKey, Function<? super B, ? extends A> type,
        Function<? super A, ? extends MapCodec<? extends B>> codec) {
        return partialDispatch(typeKey, t -> DataResult.success(codec.apply(t)));
    }

    default <B> Codec<B> partialDispatch(String typeKey,
        Function<? super A, ? extends DataResult<? extends MapCodec<? extends B>>> codec) {
        Codec<A> self = this;
        return in -> {
            if (in == null || !in.isJsonObject()) {
                return DataResult.error(() -> "Not a map: " + in);
            }
            JsonObject map = in.getAsJsonObject();
            JsonElement key = map.get(typeKey);
            if (key == null) {
                return DataResult.error(() -> "No key " + typeKey + " in " + in);
            }
            return self.decodeJson(key).flatMap(t -> codec.apply(t).flatMap(c -> c.decodeMap(map).map(b -> (B) b)));
        };
    }

    default <B> MapCodec<B> dispatchMap(Function<? super B, ? extends A> type,
        Function<? super A, ? extends MapCodec<? extends B>> codec) {
        return dispatchMap("type", type, codec);
    }

    default <B> MapCodec<B> dispatchMap(String typeKey, Function<? super B, ? extends A> type,
        Function<? super A, ? extends MapCodec<? extends B>> codec) {
        Codec<B> d = dispatch(typeKey, type, codec);
        return new MapCodec<B>() {

            @Override
            public DataResult<B> decodeMap(JsonObject in) {
                return d.decodeJson(in);
            }
        };
    }

    default <B> Codec<B> dispatchStable(Function<? super B, ? extends A> type,
        Function<? super A, ? extends MapCodec<? extends B>> codec) {
        return dispatch(type, codec);
    }

    default MapCodec<A> fieldOf(String name) {
        Codec<A> self = this;
        return new MapCodec<A>() {

            @Override
            public DataResult<A> decodeMap(JsonObject in) {
                JsonElement e = in.get(name);
                if (e == null) {
                    return DataResult.error(() -> "No key " + name + " in " + in);
                }
                return self.decodeJson(e).mapError(m -> name + ": " + m);
            }
        };
    }

    default MapCodec<Optional<A>> optionalFieldOf(String name) {
        return optional(name, false);
    }

    default MapCodec<Optional<A>> lenientOptionalFieldOf(String name) {
        return optional(name, true);
    }

    default MapCodec<A> optionalFieldOf(String name, A defaultValue) {
        return optional(name, false).xmap(o -> o.orElse(defaultValue), Optional::ofNullable);
    }

    default MapCodec<A> optionalFieldOf(String name, A defaultValue, Lifecycle lifecycle) {
        return optionalFieldOf(name, defaultValue);
    }

    default MapCodec<A> lenientOptionalFieldOf(String name, A defaultValue) {
        return optional(name, true).xmap(o -> o.orElse(defaultValue), Optional::ofNullable);
    }

    default MapCodec<Optional<A>> optional(String name, boolean lenient) {
        Codec<A> self = this;
        return new MapCodec<Optional<A>>() {

            @Override
            public DataResult<Optional<A>> decodeMap(JsonObject in) {
                JsonElement e = in.get(name);
                if (e == null || e.isJsonNull()) {
                    return DataResult.success(Optional.empty());
                }
                DataResult<A> r = self.decodeJson(e);
                if (r.isError()) {
                    return lenient ? DataResult.success(Optional.empty())
                        : DataResult.error(() -> name + ": " + r.error().get().message());
                }
                return r.map(Optional::of);
            }
        };
    }

    default Codec<List<A>> listOf() {
        Codec<A> self = this;
        return in -> {
            if (in == null || !in.isJsonArray()) {
                return DataResult.error(() -> "Not a list: " + in);
            }
            JsonArray array = in.getAsJsonArray();
            List<A> out = new ArrayList<>(array.size());
            for (int i = 0; i < array.size(); i++) {
                int at = i;
                DataResult<A> r = self.decodeJson(array.get(i));
                if (r.isError()) {
                    return DataResult.error(() -> "[" + at + "]: " + r.error().get().message());
                }
                out.add(r.getOrThrow());
            }
            return DataResult.success(Collections.unmodifiableList(out));
        };
    }

    default Codec<List<A>> listOf(int min, int max) {
        return listOf().validate(l -> l.size() >= min && l.size() <= max ? DataResult.success(l)
            : DataResult.error(() -> "List size " + l.size() + " outside of [" + min + ", " + max + "]"));
    }

    default Codec<List<A>> sizeLimitedListOf(int max) {
        return listOf(0, max);
    }

    default Codec<A> orElse(A value) {
        return in -> {
            DataResult<A> r = decodeJson(in);
            return r.isSuccess() ? r : DataResult.success(value);
        };
    }

    default Codec<A> orElse(Consumer<String> onError, A value) {
        return orElse(value);
    }

    default Codec<A> orElseGet(Supplier<? extends A> value) {
        return in -> {
            DataResult<A> r = decodeJson(in);
            return r.isSuccess() ? r : DataResult.success(value.get());
        };
    }

    default Codec<A> promotePartial(Consumer<String> onError) {
        return in -> decodeJson(in).promotePartial(onError);
    }

    default Codec<A> stable() {
        return this;
    }

    default Codec<A> deprecated(int since) {
        return this;
    }

    default Codec<A> withLifecycle(Lifecycle lifecycle) {
        return this;
    }

    default Codec<A> mapResult(ResultFunction<A> function) {
        return in -> function.apply(decodeJson(in));
    }

    interface ResultFunction<A> {

        DataResult<A> apply(DataResult<A> result);
    }
}
