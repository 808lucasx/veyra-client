package gg.veyra.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class IdentitySortKeysTest {
    private static final class Entry {
        private final int id;
        private volatile long used;

        private Entry(int id) { this.id = id; this.used = id; }
    }

    @Test
    void freezesEachIdentityAndRefreshesForTheNextSort() {
        Object first = new String("same");
        Object second = new String("same");
        IdentitySortKeys keys = new IdentitySortKeys();
        assertEquals(0, keys.get(first, () -> 0));
        assertEquals(0, keys.get(first, () -> { throw new AssertionError("Read twice"); }));
        assertEquals(Long.MAX_VALUE, keys.get(second, () -> Long.MAX_VALUE));
        assertEquals(Long.MIN_VALUE, new IdentitySortKeys().get(first, () -> Long.MIN_VALUE));
    }

    @Test
    void sortStaysConsistentWhileRenderWorkersUpdateTimestamps() throws InterruptedException {
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < 2048; i++) entries.add(new Entry(i));
        IdentitySortKeys keys = new IdentitySortKeys();
        Comparator<Entry> order = Comparator.comparingLong(entry -> keys.get(entry, () -> entry.used));
        for (Entry entry : entries) order.compare(entry, entry);
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            Random random = new Random(42);
            try {
                while (running.get()) for (Entry entry : entries) entry.used = random.nextLong();
            } catch (Throwable problem) {
                failure.set(problem);
            }
        });
        worker.start();
        try {
            Random random = new Random(73);
            for (int pass = 0; pass < 100; pass++) {
                List<Entry> shuffled = new ArrayList<>(entries);
                Collections.shuffle(shuffled, random);
                shuffled.sort(order);
                for (int i = 0; i < shuffled.size(); i++) assertEquals(i, shuffled.get(i).id);
            }
        } finally {
            running.set(false);
            worker.join();
        }
        assertNull(failure.get());
    }
}
