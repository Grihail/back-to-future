package com.futureold.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The coordinates of a position of Xaero's World Map (its own BlockPos, getX/getY/getZ) for the mixins into it
 * (mixins/late), which see it only as an Object: Xaero's classes are not on the mod's classpath.
 */
public final class XaeroPos {

    private static volatile Holder holder;

    private XaeroPos() {}

    private static final class Holder {

        final Class<?> type;
        final MethodHandle x, y, z;

        Holder(Class<?> type) throws ReflectiveOperationException {
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            MethodType t = MethodType.methodType(int.class);
            this.type = type;
            this.x = l.findVirtual(type, "getX", t);
            this.y = l.findVirtual(type, "getY", t);
            this.z = l.findVirtual(type, "getZ", t);
        }
    }

    /** x, y, z of the position into out; false when it has no such getters. */
    public static boolean read(Object pos, int[] out) {
        if (pos == null) {
            return false;
        }
        try {
            Holder h = holder;
            if (h == null || h.type != pos.getClass()) {
                h = new Holder(pos.getClass());
                holder = h;
            }
            out[0] = (int) h.x.invoke(pos);
            out[1] = (int) h.y.invoke(pos);
            out[2] = (int) h.z.invoke(pos);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
