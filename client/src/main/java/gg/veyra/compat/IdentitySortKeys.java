package gg.veyra.compat;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Freezes mutable keys for the lifetime of one comparator, without sharing keys between sorts. */
public final class IdentitySortKeys {
    private final Map<Object, Long> keys = new IdentityHashMap<>();

    public long get(Object value, LongSupplier read) {
        Long cached = keys.get(value);
        if (cached != null) return cached;
        long snapshot = read.getAsLong();
        keys.put(value, snapshot);
        return snapshot;
    }
}
