package com.futureold.worldgen.datafixers;

import com.futureold.worldgen.serialization.DataResult;
import com.futureold.worldgen.serialization.MapCodec;
import com.futureold.worldgen.datafixers.kinds.App;
import com.futureold.worldgen.serialization.codecs.RecordCodecBuilder;
import com.google.gson.JsonObject;

/** Shim of DataFixerUpper's Products: record codec fields grouped, apply builds the record. */
@SuppressWarnings({"unchecked", "rawtypes"})
public final class Products {

    private Products() {}

    /** The values of the fields, or the first error. */
    static DataResult<Object[]> decodeAll(JsonObject input, RecordCodecBuilder<?, ?>[] fields) {
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            DataResult<?> r = ((MapCodec<?>) fields[i].decoder()).decodeMap(input);
            if (r.isError()) {
                DataResult.Error<?> e = r.error().get();
                return DataResult.error(e.messageSupplier());
            }
            values[i] = r.getOrThrow();
        }
        return DataResult.success(values);
    }

    public static final class P1<F, T1> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        public <T2, T3, T4, T5, T6, T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(P6<F, T2, T3, T4, T5, T6, T7> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 7);
            System.arraycopy(more.fields, 0, all, 1, 6);
            return new P7<>(all);
        }

        public <T2, T3, T4, T5, T6> P6<F, T1, T2, T3, T4, T5, T6> and(P5<F, T2, T3, T4, T5, T6> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 6);
            System.arraycopy(more.fields, 0, all, 1, 5);
            return new P6<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P1(RecordCodecBuilder<?, T1> t1) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1 };
        }

        P1(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T2> P2<F, T1, T2> and(App<F, T2> t2) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 2);
            more[1] = (RecordCodecBuilder<?, ?>) t2;
            return new P2<>(more);
        }

        public <T2, T3> P3<F, T1, T2, T3> and(P2<F, T2, T3> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 3);
            System.arraycopy(more.fields, 0, all, 1, 2);
            return new P3<>(all);
        }

        public <T2, T3, T4> P4<F, T1, T2, T3, T4> and(P3<F, T2, T3, T4> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 4);
            System.arraycopy(more.fields, 0, all, 1, 3);
            return new P4<>(all);
        }

        public <T2, T3, T4, T5> P5<F, T1, T2, T3, T4, T5> and(P4<F, T2, T3, T4, T5> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 5);
            System.arraycopy(more.fields, 0, all, 1, 4);
            return new P5<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            java.util.function.Function<T1, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0]));
                }
            });
        }
    }

    public static final class P2<F, T1, T2> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        public <T3, T4, T5, T6, T7, T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(P6<F, T3, T4, T5, T6, T7, T8> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 8);
            System.arraycopy(more.fields, 0, all, 2, 6);
            return new P8<>(all);
        }

        public <T3, T4, T5, T6, T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(P5<F, T3, T4, T5, T6, T7> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 7);
            System.arraycopy(more.fields, 0, all, 2, 5);
            return new P7<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P2(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2 };
        }

        P2(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T3> P3<F, T1, T2, T3> and(App<F, T3> t3) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 3);
            more[2] = (RecordCodecBuilder<?, ?>) t3;
            return new P3<>(more);
        }

        public <T3, T4> P4<F, T1, T2, T3, T4> and(P2<F, T3, T4> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 4);
            System.arraycopy(more.fields, 0, all, 2, 2);
            return new P4<>(all);
        }

        public <T3, T4, T5> P5<F, T1, T2, T3, T4, T5> and(P3<F, T3, T4, T5> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 5);
            System.arraycopy(more.fields, 0, all, 2, 3);
            return new P5<>(all);
        }

        public <T3, T4, T5, T6> P6<F, T1, T2, T3, T4, T5, T6> and(P4<F, T3, T4, T5, T6> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 6);
            System.arraycopy(more.fields, 0, all, 2, 4);
            return new P6<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            java.util.function.BiFunction<T1, T2, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1]));
                }
            });
        }
    }

    public static final class P3<F, T1, T2, T3> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        public <T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(P6<F, T4, T5, T6, T7, T8, T9> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 9);
            System.arraycopy(more.fields, 0, all, 3, 6);
            return new P9<>(all);
        }

        public <T4, T5, T6, T7, T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(P5<F, T4, T5, T6, T7, T8> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 8);
            System.arraycopy(more.fields, 0, all, 3, 5);
            return new P8<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P3(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3 };
        }

        P3(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T4> P4<F, T1, T2, T3, T4> and(App<F, T4> t4) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 4);
            more[3] = (RecordCodecBuilder<?, ?>) t4;
            return new P4<>(more);
        }

        public <T4, T5> P5<F, T1, T2, T3, T4, T5> and(P2<F, T4, T5> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 5);
            System.arraycopy(more.fields, 0, all, 3, 2);
            return new P5<>(all);
        }

        public <T4, T5, T6> P6<F, T1, T2, T3, T4, T5, T6> and(P3<F, T4, T5, T6> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 6);
            System.arraycopy(more.fields, 0, all, 3, 3);
            return new P6<>(all);
        }

        public <T4, T5, T6, T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(P4<F, T4, T5, T6, T7> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 7);
            System.arraycopy(more.fields, 0, all, 3, 4);
            return new P7<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function3<T1, T2, T3, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2]));
                }
            });
        }
    }

    public static final class P4<F, T1, T2, T3, T4> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        public <T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(P6<F, T5, T6, T7, T8, T9, T10> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 10);
            System.arraycopy(more.fields, 0, all, 4, 6);
            return new P10<>(all);
        }

        public <T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(P5<F, T5, T6, T7, T8, T9> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 9);
            System.arraycopy(more.fields, 0, all, 4, 5);
            return new P9<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P4(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4 };
        }

        P4(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T5> P5<F, T1, T2, T3, T4, T5> and(App<F, T5> t5) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 5);
            more[4] = (RecordCodecBuilder<?, ?>) t5;
            return new P5<>(more);
        }

        public <T5, T6> P6<F, T1, T2, T3, T4, T5, T6> and(P2<F, T5, T6> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 6);
            System.arraycopy(more.fields, 0, all, 4, 2);
            return new P6<>(all);
        }

        public <T5, T6, T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(P3<F, T5, T6, T7> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 7);
            System.arraycopy(more.fields, 0, all, 4, 3);
            return new P7<>(all);
        }

        public <T5, T6, T7, T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(P4<F, T5, T6, T7, T8> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 8);
            System.arraycopy(more.fields, 0, all, 4, 4);
            return new P8<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function4<T1, T2, T3, T4, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3]));
                }
            });
        }
    }

    public static final class P5<F, T1, T2, T3, T4, T5> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        public <T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(P6<F, T6, T7, T8, T9, T10, T11> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 11);
            System.arraycopy(more.fields, 0, all, 5, 6);
            return new P11<>(all);
        }

        public <T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(P5<F, T6, T7, T8, T9, T10> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 10);
            System.arraycopy(more.fields, 0, all, 5, 5);
            return new P10<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P5(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5 };
        }

        P5(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T6> P6<F, T1, T2, T3, T4, T5, T6> and(App<F, T6> t6) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 6);
            more[5] = (RecordCodecBuilder<?, ?>) t6;
            return new P6<>(more);
        }

        public <T6, T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(P2<F, T6, T7> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 7);
            System.arraycopy(more.fields, 0, all, 5, 2);
            return new P7<>(all);
        }

        public <T6, T7, T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(P3<F, T6, T7, T8> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 8);
            System.arraycopy(more.fields, 0, all, 5, 3);
            return new P8<>(all);
        }

        public <T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(P4<F, T6, T7, T8, T9> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 9);
            System.arraycopy(more.fields, 0, all, 5, 4);
            return new P9<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function5<T1, T2, T3, T4, T5, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4]));
                }
            });
        }
    }

    public static final class P6<F, T1, T2, T3, T4, T5, T6> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        public <T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(P6<F, T7, T8, T9, T10, T11, T12> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 12);
            System.arraycopy(more.fields, 0, all, 6, 6);
            return new P12<>(all);
        }

        public <T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(P5<F, T7, T8, T9, T10, T11> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 11);
            System.arraycopy(more.fields, 0, all, 6, 5);
            return new P11<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P6(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6 };
        }

        P6(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T7> P7<F, T1, T2, T3, T4, T5, T6, T7> and(App<F, T7> t7) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 7);
            more[6] = (RecordCodecBuilder<?, ?>) t7;
            return new P7<>(more);
        }

        public <T7, T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(P2<F, T7, T8> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 8);
            System.arraycopy(more.fields, 0, all, 6, 2);
            return new P8<>(all);
        }

        public <T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(P3<F, T7, T8, T9> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 9);
            System.arraycopy(more.fields, 0, all, 6, 3);
            return new P9<>(all);
        }

        public <T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(P4<F, T7, T8, T9, T10> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 10);
            System.arraycopy(more.fields, 0, all, 6, 4);
            return new P10<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function6<T1, T2, T3, T4, T5, T6, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5]));
                }
            });
        }
    }

    public static final class P7<F, T1, T2, T3, T4, T5, T6, T7> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        public <T8, T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(P6<F, T8, T9, T10, T11, T12, T13> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 13);
            System.arraycopy(more.fields, 0, all, 7, 6);
            return new P13<>(all);
        }

        public <T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(P5<F, T8, T9, T10, T11, T12> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 12);
            System.arraycopy(more.fields, 0, all, 7, 5);
            return new P12<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P7(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7 };
        }

        P7(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T8> P8<F, T1, T2, T3, T4, T5, T6, T7, T8> and(App<F, T8> t8) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 8);
            more[7] = (RecordCodecBuilder<?, ?>) t8;
            return new P8<>(more);
        }

        public <T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(P2<F, T8, T9> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 9);
            System.arraycopy(more.fields, 0, all, 7, 2);
            return new P9<>(all);
        }

        public <T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(P3<F, T8, T9, T10> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 10);
            System.arraycopy(more.fields, 0, all, 7, 3);
            return new P10<>(all);
        }

        public <T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(P4<F, T8, T9, T10, T11> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 11);
            System.arraycopy(more.fields, 0, all, 7, 4);
            return new P11<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function7<T1, T2, T3, T4, T5, T6, T7, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6]));
                }
            });
        }
    }

    public static final class P8<F, T1, T2, T3, T4, T5, T6, T7, T8> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        public <T9, T10, T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(P6<F, T9, T10, T11, T12, T13, T14> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 14);
            System.arraycopy(more.fields, 0, all, 8, 6);
            return new P14<>(all);
        }

        public <T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(P5<F, T9, T10, T11, T12, T13> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 13);
            System.arraycopy(more.fields, 0, all, 8, 5);
            return new P13<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P8(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8 };
        }

        P8(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(App<F, T9> t9) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 9);
            more[8] = (RecordCodecBuilder<?, ?>) t9;
            return new P9<>(more);
        }

        public <T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(P2<F, T9, T10> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 10);
            System.arraycopy(more.fields, 0, all, 8, 2);
            return new P10<>(all);
        }

        public <T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(P3<F, T9, T10, T11> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 11);
            System.arraycopy(more.fields, 0, all, 8, 3);
            return new P11<>(all);
        }

        public <T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(P4<F, T9, T10, T11, T12> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 12);
            System.arraycopy(more.fields, 0, all, 8, 4);
            return new P12<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function8<T1, T2, T3, T4, T5, T6, T7, T8, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7]));
                }
            });
        }
    }

    public static final class P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        public <T10, T11, T12, T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(P6<F, T10, T11, T12, T13, T14, T15> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 15);
            System.arraycopy(more.fields, 0, all, 9, 6);
            return new P15<>(all);
        }

        public <T10, T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(P5<F, T10, T11, T12, T13, T14> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 14);
            System.arraycopy(more.fields, 0, all, 9, 5);
            return new P14<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P9(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9 };
        }

        P9(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(App<F, T10> t10) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 10);
            more[9] = (RecordCodecBuilder<?, ?>) t10;
            return new P10<>(more);
        }

        public <T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(P2<F, T10, T11> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 11);
            System.arraycopy(more.fields, 0, all, 9, 2);
            return new P11<>(all);
        }

        public <T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(P3<F, T10, T11, T12> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 12);
            System.arraycopy(more.fields, 0, all, 9, 3);
            return new P12<>(all);
        }

        public <T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(P4<F, T10, T11, T12, T13> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 13);
            System.arraycopy(more.fields, 0, all, 9, 4);
            return new P13<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function9<T1, T2, T3, T4, T5, T6, T7, T8, T9, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8]));
                }
            });
        }
    }

    public static final class P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        public <T11, T12, T13, T14, T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(P6<F, T11, T12, T13, T14, T15, T16> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 16);
            System.arraycopy(more.fields, 0, all, 10, 6);
            return new P16<>(all);
        }

        public <T11, T12, T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(P5<F, T11, T12, T13, T14, T15> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 15);
            System.arraycopy(more.fields, 0, all, 10, 5);
            return new P15<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P10(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10 };
        }

        P10(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(App<F, T11> t11) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 11);
            more[10] = (RecordCodecBuilder<?, ?>) t11;
            return new P11<>(more);
        }

        public <T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(P2<F, T11, T12> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 12);
            System.arraycopy(more.fields, 0, all, 10, 2);
            return new P12<>(all);
        }

        public <T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(P3<F, T11, T12, T13> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 13);
            System.arraycopy(more.fields, 0, all, 10, 3);
            return new P13<>(all);
        }

        public <T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(P4<F, T11, T12, T13, T14> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 14);
            System.arraycopy(more.fields, 0, all, 10, 4);
            return new P14<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9]));
                }
            });
        }
    }

    public static final class P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        public <T12, T13, T14, T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(P5<F, T12, T13, T14, T15, T16> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 16);
            System.arraycopy(more.fields, 0, all, 11, 5);
            return new P16<>(all);
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P11(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11 };
        }

        P11(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(App<F, T12> t12) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 12);
            more[11] = (RecordCodecBuilder<?, ?>) t12;
            return new P12<>(more);
        }

        public <T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(P2<F, T12, T13> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 13);
            System.arraycopy(more.fields, 0, all, 11, 2);
            return new P13<>(all);
        }

        public <T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(P3<F, T12, T13, T14> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 14);
            System.arraycopy(more.fields, 0, all, 11, 3);
            return new P14<>(all);
        }

        public <T12, T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(P4<F, T12, T13, T14, T15> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 15);
            System.arraycopy(more.fields, 0, all, 11, 4);
            return new P15<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10]));
                }
            });
        }
    }

    public static final class P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        /** DataFixerUpper's: the field 12. */
        public RecordCodecBuilder<?, T12> t12() {
            return (RecordCodecBuilder<?, T12>) fields[11];
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P12(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11, RecordCodecBuilder<?, T12> t12) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12 };
        }

        P12(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(App<F, T13> t13) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 13);
            more[12] = (RecordCodecBuilder<?, ?>) t13;
            return new P13<>(more);
        }

        public <T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(P2<F, T13, T14> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 14);
            System.arraycopy(more.fields, 0, all, 12, 2);
            return new P14<>(all);
        }

        public <T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(P3<F, T13, T14, T15> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 15);
            System.arraycopy(more.fields, 0, all, 12, 3);
            return new P15<>(all);
        }

        public <T13, T14, T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(P4<F, T13, T14, T15, T16> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 16);
            System.arraycopy(more.fields, 0, all, 12, 4);
            return new P16<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10], (T12) v[11]));
                }
            });
        }
    }

    public static final class P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        /** DataFixerUpper's: the field 12. */
        public RecordCodecBuilder<?, T12> t12() {
            return (RecordCodecBuilder<?, T12>) fields[11];
        }

        /** DataFixerUpper's: the field 13. */
        public RecordCodecBuilder<?, T13> t13() {
            return (RecordCodecBuilder<?, T13>) fields[12];
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P13(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11, RecordCodecBuilder<?, T12> t12, RecordCodecBuilder<?, T13> t13) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13 };
        }

        P13(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(App<F, T14> t14) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 14);
            more[13] = (RecordCodecBuilder<?, ?>) t14;
            return new P14<>(more);
        }

        public <T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(P2<F, T14, T15> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 15);
            System.arraycopy(more.fields, 0, all, 13, 2);
            return new P15<>(all);
        }

        public <T14, T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(P3<F, T14, T15, T16> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 16);
            System.arraycopy(more.fields, 0, all, 13, 3);
            return new P16<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function13<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10], (T12) v[11], (T13) v[12]));
                }
            });
        }
    }

    public static final class P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        /** DataFixerUpper's: the field 12. */
        public RecordCodecBuilder<?, T12> t12() {
            return (RecordCodecBuilder<?, T12>) fields[11];
        }

        /** DataFixerUpper's: the field 13. */
        public RecordCodecBuilder<?, T13> t13() {
            return (RecordCodecBuilder<?, T13>) fields[12];
        }

        /** DataFixerUpper's: the field 14. */
        public RecordCodecBuilder<?, T14> t14() {
            return (RecordCodecBuilder<?, T14>) fields[13];
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P14(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11, RecordCodecBuilder<?, T12> t12, RecordCodecBuilder<?, T13> t13, RecordCodecBuilder<?, T14> t14) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14 };
        }

        P14(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(App<F, T15> t15) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 15);
            more[14] = (RecordCodecBuilder<?, ?>) t15;
            return new P15<>(more);
        }

        public <T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(P2<F, T15, T16> more) {
            RecordCodecBuilder<?, ?>[] all = java.util.Arrays.copyOf(fields, 16);
            System.arraycopy(more.fields, 0, all, 14, 2);
            return new P16<>(all);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function14<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10], (T12) v[11], (T13) v[12], (T14) v[13]));
                }
            });
        }
    }

    public static final class P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        /** DataFixerUpper's: the field 12. */
        public RecordCodecBuilder<?, T12> t12() {
            return (RecordCodecBuilder<?, T12>) fields[11];
        }

        /** DataFixerUpper's: the field 13. */
        public RecordCodecBuilder<?, T13> t13() {
            return (RecordCodecBuilder<?, T13>) fields[12];
        }

        /** DataFixerUpper's: the field 14. */
        public RecordCodecBuilder<?, T14> t14() {
            return (RecordCodecBuilder<?, T14>) fields[13];
        }

        /** DataFixerUpper's: the field 15. */
        public RecordCodecBuilder<?, T15> t15() {
            return (RecordCodecBuilder<?, T15>) fields[14];
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P15(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11, RecordCodecBuilder<?, T12> t12, RecordCodecBuilder<?, T13> t13, RecordCodecBuilder<?, T14> t14, RecordCodecBuilder<?, T15> t15) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15 };
        }

        P15(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(App<F, T16> t16) {
            RecordCodecBuilder<?, ?>[] more = java.util.Arrays.copyOf(fields, 16);
            more[15] = (RecordCodecBuilder<?, ?>) t16;
            return new P16<>(more);
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function15<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10], (T12) v[11], (T13) v[12], (T14) v[13], (T15) v[14]));
                }
            });
        }
    }

    public static final class P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> {

        /** DataFixerUpper's: the field 1. */
        public RecordCodecBuilder<?, T1> t1() {
            return (RecordCodecBuilder<?, T1>) fields[0];
        }

        /** DataFixerUpper's: the field 2. */
        public RecordCodecBuilder<?, T2> t2() {
            return (RecordCodecBuilder<?, T2>) fields[1];
        }

        /** DataFixerUpper's: the field 3. */
        public RecordCodecBuilder<?, T3> t3() {
            return (RecordCodecBuilder<?, T3>) fields[2];
        }

        /** DataFixerUpper's: the field 4. */
        public RecordCodecBuilder<?, T4> t4() {
            return (RecordCodecBuilder<?, T4>) fields[3];
        }

        /** DataFixerUpper's: the field 5. */
        public RecordCodecBuilder<?, T5> t5() {
            return (RecordCodecBuilder<?, T5>) fields[4];
        }

        /** DataFixerUpper's: the field 6. */
        public RecordCodecBuilder<?, T6> t6() {
            return (RecordCodecBuilder<?, T6>) fields[5];
        }

        /** DataFixerUpper's: the field 7. */
        public RecordCodecBuilder<?, T7> t7() {
            return (RecordCodecBuilder<?, T7>) fields[6];
        }

        /** DataFixerUpper's: the field 8. */
        public RecordCodecBuilder<?, T8> t8() {
            return (RecordCodecBuilder<?, T8>) fields[7];
        }

        /** DataFixerUpper's: the field 9. */
        public RecordCodecBuilder<?, T9> t9() {
            return (RecordCodecBuilder<?, T9>) fields[8];
        }

        /** DataFixerUpper's: the field 10. */
        public RecordCodecBuilder<?, T10> t10() {
            return (RecordCodecBuilder<?, T10>) fields[9];
        }

        /** DataFixerUpper's: the field 11. */
        public RecordCodecBuilder<?, T11> t11() {
            return (RecordCodecBuilder<?, T11>) fields[10];
        }

        /** DataFixerUpper's: the field 12. */
        public RecordCodecBuilder<?, T12> t12() {
            return (RecordCodecBuilder<?, T12>) fields[11];
        }

        /** DataFixerUpper's: the field 13. */
        public RecordCodecBuilder<?, T13> t13() {
            return (RecordCodecBuilder<?, T13>) fields[12];
        }

        /** DataFixerUpper's: the field 14. */
        public RecordCodecBuilder<?, T14> t14() {
            return (RecordCodecBuilder<?, T14>) fields[13];
        }

        /** DataFixerUpper's: the field 15. */
        public RecordCodecBuilder<?, T15> t15() {
            return (RecordCodecBuilder<?, T15>) fields[14];
        }

        /** DataFixerUpper's: the field 16. */
        public RecordCodecBuilder<?, T16> t16() {
            return (RecordCodecBuilder<?, T16>) fields[15];
        }

        final RecordCodecBuilder<?, ?>[] fields;

        public P16(RecordCodecBuilder<?, T1> t1, RecordCodecBuilder<?, T2> t2, RecordCodecBuilder<?, T3> t3, RecordCodecBuilder<?, T4> t4, RecordCodecBuilder<?, T5> t5, RecordCodecBuilder<?, T6> t6, RecordCodecBuilder<?, T7> t7, RecordCodecBuilder<?, T8> t8, RecordCodecBuilder<?, T9> t9, RecordCodecBuilder<?, T10> t10, RecordCodecBuilder<?, T11> t11, RecordCodecBuilder<?, T12> t12, RecordCodecBuilder<?, T13> t13, RecordCodecBuilder<?, T14> t14, RecordCodecBuilder<?, T15> t15, RecordCodecBuilder<?, T16> t16) {
            this.fields = new RecordCodecBuilder<?, ?>[] { t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16 };
        }

        P16(RecordCodecBuilder<?, ?>[] fields) {
            this.fields = fields;
        }

        public <O, R> RecordCodecBuilder<O, R> apply(RecordCodecBuilder.Instance<O> instance,
            com.futureold.worldgen.datafixers.util.Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, R> function) {
            RecordCodecBuilder<?, ?>[] f = fields;
            return RecordCodecBuilder.fromDecoder(new MapCodec<R>() {

                @Override
                public DataResult<R> decodeMap(JsonObject input) {
                    return decodeAll(input, f).map(v -> function.apply((T1) v[0], (T2) v[1], (T3) v[2], (T4) v[3], (T5) v[4], (T6) v[5], (T7) v[6], (T8) v[7], (T9) v[8], (T10) v[9], (T11) v[10], (T12) v[11], (T13) v[12], (T14) v[13], (T15) v[14], (T16) v[15]));
                }
            });
        }
    }

}
