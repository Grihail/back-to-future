package com.futureold.worldgen.serialization;

import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Shim of DataFixerUpper's DataResult: a value or an error. */
public abstract class DataResult<R> {

    private DataResult() {}

    public static <R> DataResult<R> success(R result) {
        return new Success<>(result);
    }

    public static <R> DataResult<R> success(R result, Lifecycle lifecycle) {
        return new Success<>(result);
    }

    public static <R> DataResult<R> error(Supplier<String> message) {
        return new Error<>(message, null);
    }

    public static <R> DataResult<R> error(Supplier<String> message, R partial) {
        return new Error<>(message, partial);
    }

    public static <R> DataResult<R> error(Supplier<String> message, R partial, Lifecycle lifecycle) {
        return new Error<>(message, partial);
    }

    public static <R> DataResult<R> error(Supplier<String> message, Lifecycle lifecycle) {
        return new Error<>(message, null);
    }

    public abstract Optional<R> result();

    public abstract Optional<Error<R>> error();

    public abstract Optional<R> resultOrPartial();

    public boolean isSuccess() {
        return this instanceof Success;
    }

    public boolean isError() {
        return this instanceof Error;
    }

    public Optional<R> resultOrPartial(Consumer<String> onError) {
        error().ifPresent(e -> onError.accept(e.message()));
        return resultOrPartial();
    }

    public abstract <T> DataResult<T> map(Function<? super R, ? extends T> function);

    public abstract <T> DataResult<T> flatMap(Function<? super R, ? extends DataResult<T>> function);

    public abstract DataResult<R> mapError(UnaryOperator<String> function);

    public abstract DataResult<R> promotePartial(Consumer<String> onError);

    public abstract DataResult<R> setPartial(R partial);

    public DataResult<R> setPartial(Supplier<R> partial) {
        return setPartial(partial.get());
    }

    public DataResult<R> setLifecycle(Lifecycle lifecycle) {
        return this;
    }

    public DataResult<R> addLifecycle(Lifecycle lifecycle) {
        return this;
    }

    public Lifecycle lifecycle() {
        return Lifecycle.stable();
    }

    public DataResult<R> ifSuccess(Consumer<? super R> consumer) {
        result().ifPresent(consumer);
        return this;
    }

    public DataResult<R> ifError(Consumer<? super Error<R>> consumer) {
        error().ifPresent(consumer);
        return this;
    }

    public R getOrThrow() {
        return getOrThrow(IllegalStateException::new);
    }

    public <E extends Throwable> R getOrThrow(Function<String, E> exception) throws E {
        Optional<Error<R>> e = error();
        if (e.isPresent()) {
            throw exception.apply(e.get().message());
        }
        return result().get();
    }

    public R getPartialOrThrow() {
        return resultOrPartial().orElseThrow(() -> new IllegalStateException(error().get().message()));
    }

    public <R2, S> DataResult<S> apply2(BiFunction<R, R2, S> function, DataResult<R2> second) {
        return flatMap(a -> second.map(b -> function.apply(a, b)));
    }

    public <R2, S> DataResult<S> apply2stable(BiFunction<R, R2, S> function, DataResult<R2> second) {
        return apply2(function, second);
    }

    public static final class Success<R> extends DataResult<R> {

        private final R value;

        Success(R value) {
            this.value = value;
        }

        public R value() {
            return value;
        }

        @Override
        public Optional<R> result() {
            return Optional.ofNullable(value);
        }

        @Override
        public Optional<Error<R>> error() {
            return Optional.empty();
        }

        @Override
        public Optional<R> resultOrPartial() {
            return Optional.ofNullable(value);
        }

        @Override
        public <T> DataResult<T> map(Function<? super R, ? extends T> function) {
            return new Success<>(function.apply(value));
        }

        @Override
        public <T> DataResult<T> flatMap(Function<? super R, ? extends DataResult<T>> function) {
            return function.apply(value);
        }

        @Override
        public DataResult<R> mapError(UnaryOperator<String> function) {
            return this;
        }

        @Override
        public DataResult<R> promotePartial(Consumer<String> onError) {
            return this;
        }

        @Override
        public DataResult<R> setPartial(R partial) {
            return this;
        }
    }

    public static final class Error<R> extends DataResult<R> {

        private final Supplier<String> message;
        private final R partial;

        Error(Supplier<String> message, R partial) {
            this.message = message;
            this.partial = partial;
        }

        public String message() {
            return message.get();
        }

        public Supplier<String> messageSupplier() {
            return message;
        }

        public Optional<R> partialValue() {
            return Optional.ofNullable(partial);
        }

        @Override
        public Optional<R> result() {
            return Optional.empty();
        }

        @Override
        public Optional<Error<R>> error() {
            return Optional.of(this);
        }

        @Override
        public Optional<R> resultOrPartial() {
            return Optional.ofNullable(partial);
        }

        @Override
        public <T> DataResult<T> map(Function<? super R, ? extends T> function) {
            return new Error<>(message, partial == null ? null : function.apply(partial));
        }

        @Override
        public <T> DataResult<T> flatMap(Function<? super R, ? extends DataResult<T>> function) {
            if (partial == null) {
                return new Error<>(message, null);
            }
            DataResult<T> second = function.apply(partial);
            Supplier<String> both = second.error().isPresent()
                ? () -> message.get() + "; " + second.error().get().message()
                : message;
            return new Error<>(both, second.resultOrPartial().orElse(null));
        }

        @Override
        public DataResult<R> mapError(UnaryOperator<String> function) {
            return new Error<>(() -> function.apply(message.get()), partial);
        }

        @Override
        public DataResult<R> promotePartial(Consumer<String> onError) {
            onError.accept(message.get());
            return partial == null ? this : new Success<>(partial);
        }

        @Override
        public DataResult<R> setPartial(R partial) {
            return new Error<>(message, partial);
        }

        @Override
        public String toString() {
            return "DataResult.Error[" + message.get() + "]";
        }
    }
}
