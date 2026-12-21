package com.futureold.worldgen.util.monomorphizer;

import java.lang.invoke.MethodHandles.Lookup;

/** MonomorphizableDelegate shim: just the delegate, without generated classes. */
public abstract class MonomorphizableDelegate<Interface, Target extends Interface> {
    protected final Target target;

    protected MonomorphizableDelegate(final Target target) {
        this.target = target;
    }

    @SuppressWarnings("unchecked")
    public Interface asInterface() {
        return (Interface) this;
    }

    public Interface makeMonomorphic(final Lookup lookup) {
        return this.asInterface();
    }

    @Override
    public final boolean equals(final Object obj) {
        return super.equals(obj);
    }

    @Override
    public final int hashCode() {
        return super.hashCode();
    }

    @Override
    public final String toString() {
        return "MonomorphizableDelegate[" + this.target + "]";
    }
}
