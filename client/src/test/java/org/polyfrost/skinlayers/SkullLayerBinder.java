package org.polyfrost.skinlayers;

import java.util.Comparator;
import java.util.Map;

/** Minimal bytecode fixture for testing Veyra's optional compatibility mixin without the mod. */
public final class SkullLayerBinder {
    private SkullLayerBinder() {}

    public static final class Baked {
        private volatile long used;

        public Baked(long used) { this.used = used; }
        public long getUsed() { return used; }
        public void setUsed(long used) { this.used = used; }
    }

    public static final class trimReady$$inlined$sortedBy$1 implements Comparator<Object> {
        @Override
        @SuppressWarnings("unchecked")
        public int compare(Object left, Object right) {
            Map.Entry<Integer, Baked> first = (Map.Entry<Integer, Baked>) left;
            Map.Entry<Integer, Baked> second = (Map.Entry<Integer, Baked>) right;
            return Long.compare(first.getValue().getUsed(), second.getValue().getUsed());
        }
    }
}
