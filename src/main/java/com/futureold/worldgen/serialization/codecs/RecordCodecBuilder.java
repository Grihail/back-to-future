package com.futureold.worldgen.serialization.codecs;

import com.futureold.worldgen.datafixers.kinds.App;
import java.util.function.Function;

import com.futureold.worldgen.datafixers.Products;
import com.futureold.worldgen.serialization.Codec;
import com.futureold.worldgen.serialization.DataResult;
import com.futureold.worldgen.serialization.MapCodec;
import com.google.gson.JsonObject;

/** Shim of RecordCodecBuilder: reads a record from a JSON object's fields. */
public final class RecordCodecBuilder<O, F> implements App<RecordCodecBuilder.Mu<O>, F> {

    private final MapCodec<F> decoder;

    private RecordCodecBuilder(MapCodec<F> decoder) {
        this.decoder = decoder;
    }

    public MapCodec<F> decoder() {
        return decoder;
    }

    public static <O, F> RecordCodecBuilder<O, F> fromDecoder(MapCodec<F> decoder) {
        return new RecordCodecBuilder<>(decoder);
    }

    public static <O, F> RecordCodecBuilder<O, F> of(Function<O, F> getter, MapCodec<F> codec) {
        return new RecordCodecBuilder<>(codec);
    }

    public static <O, F> RecordCodecBuilder<O, F> point(F value) {
        return new RecordCodecBuilder<>(MapCodec.unit(value));
    }

    public static <O> Instance<O> instance() {
        return new Instance<>();
    }

    public static <O> Codec<O> create(Function<Instance<O>, ? extends RecordCodecBuilder<O, O>> builder) {
        return mapCodec(builder).codec();
    }

    public static <O> MapCodec<O> mapCodec(Function<Instance<O>, ? extends RecordCodecBuilder<O, O>> builder) {
        return builder.apply(new Instance<>()).decoder();
    }

    public <R> RecordCodecBuilder<O, R> map(Function<? super F, ? extends R> function) {
        return new RecordCodecBuilder<>(decoder.xmap(function, null));
    }

    public <R> RecordCodecBuilder<O, R> flatMap(Function<? super F, ? extends DataResult<R>> function) {
        MapCodec<F> d = decoder;
        return new RecordCodecBuilder<>(new MapCodec<R>() {

            @Override
            public DataResult<R> decodeMap(JsonObject input) {
                return d.decodeMap(input).flatMap(function);
            }
        });
    }

    public RecordCodecBuilder<O, F> dependent(Function<O, F> getter, MapCodec<F> codec) {
        return this;
    }

    /** Marker of DFU's kinds. */
    public static final class Mu<O> {}

    public static final class Instance<O> {

        public <A> RecordCodecBuilder<O, A> point(A value) {
            return RecordCodecBuilder.point(value);
        }

        public <A> A stable(A function) {
            return function;
        }

        public <T1> Products.P1<Mu<O>, T1> group(RecordCodecBuilder<O, T1> t1) {
            return new Products.P1<>(t1);
        }

        public <T1, T2> Products.P2<Mu<O>, T1, T2> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2) {
            return new Products.P2<>(t1, t2);
        }

        public <T1, T2, T3> Products.P3<Mu<O>, T1, T2, T3> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3) {
            return new Products.P3<>(t1, t2, t3);
        }

        public <T1, T2, T3, T4> Products.P4<Mu<O>, T1, T2, T3, T4> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4) {
            return new Products.P4<>(t1, t2, t3, t4);
        }

        public <T1, T2, T3, T4, T5> Products.P5<Mu<O>, T1, T2, T3, T4, T5> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5) {
            return new Products.P5<>(t1, t2, t3, t4, t5);
        }

        public <T1, T2, T3, T4, T5, T6> Products.P6<Mu<O>, T1, T2, T3, T4, T5, T6> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6) {
            return new Products.P6<>(t1, t2, t3, t4, t5, t6);
        }

        public <T1, T2, T3, T4, T5, T6, T7> Products.P7<Mu<O>, T1, T2, T3, T4, T5, T6, T7> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7) {
            return new Products.P7<>(t1, t2, t3, t4, t5, t6, t7);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8> Products.P8<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8) {
            return new Products.P8<>(t1, t2, t3, t4, t5, t6, t7, t8);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9> Products.P9<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9) {
            return new Products.P9<>(t1, t2, t3, t4, t5, t6, t7, t8, t9);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> Products.P10<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10) {
            return new Products.P10<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> Products.P11<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11) {
            return new Products.P11<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> Products.P12<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11, RecordCodecBuilder<O, T12> t12) {
            return new Products.P12<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> Products.P13<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11, RecordCodecBuilder<O, T12> t12, RecordCodecBuilder<O, T13> t13) {
            return new Products.P13<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> Products.P14<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11, RecordCodecBuilder<O, T12> t12, RecordCodecBuilder<O, T13> t13, RecordCodecBuilder<O, T14> t14) {
            return new Products.P14<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> Products.P15<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11, RecordCodecBuilder<O, T12> t12, RecordCodecBuilder<O, T13> t13, RecordCodecBuilder<O, T14> t14, RecordCodecBuilder<O, T15> t15) {
            return new Products.P15<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15);
        }

        public <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> Products.P16<Mu<O>, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> group(RecordCodecBuilder<O, T1> t1, RecordCodecBuilder<O, T2> t2, RecordCodecBuilder<O, T3> t3, RecordCodecBuilder<O, T4> t4, RecordCodecBuilder<O, T5> t5, RecordCodecBuilder<O, T6> t6, RecordCodecBuilder<O, T7> t7, RecordCodecBuilder<O, T8> t8, RecordCodecBuilder<O, T9> t9, RecordCodecBuilder<O, T10> t10, RecordCodecBuilder<O, T11> t11, RecordCodecBuilder<O, T12> t12, RecordCodecBuilder<O, T13> t13, RecordCodecBuilder<O, T14> t14, RecordCodecBuilder<O, T15> t15, RecordCodecBuilder<O, T16> t16) {
            return new Products.P16<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16);
        }
    }
}
