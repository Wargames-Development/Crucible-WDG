package io.github.crucible;

import java.util.Iterator;
import org.bukkit.craftbukkit.v1_7_R4.util.LongHashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class UnloadTimingsTest {
    @Test public void queueAgeTracksCancellationDuplicatesAndReentry() {
        UnloadTimings q = new UnloadTimings();
        q.add(-1, 12);
        q.tick(0, 20);
        assertFalse(q.add(-1, 12));
        q.add(3, 4);
        q.tick(0, 20);
        assertEquals(2, q.oldest());
        q.remove(-1, 12);
        assertEquals(1, q.oldest());
        q.add(-1, 12);
        q.remove(3, 4);
        assertEquals(0, q.oldest());
        q.tick(0, 20);
        Iterator<Long> it = q.iterator();
        it.next();
        it.remove();
        assertEquals(0, q.oldest());
        q.add(5L);
        q.tick(0, 20);
        q.clear();
        assertEquals(0, q.oldest());
    }

    @Test public void popOrderUnchangedAcrossRehashAndLogWindow() {
        LongHashSet original = new LongHashSet();
        UnloadTimings q = new UnloadTimings();
        for (int i = 1; i <= 237; i++) {
            original.add(i);
            q.add(i);
        }
        for (int i = 0; i < 100; i++) assertEquals(original.popFirst(), q.popFirst());
        for (int tick = 0; tick < 201; tick++) q.tick(0, 237);
        assertEquals(201, q.oldest());
        while (!q.isEmpty()) assertEquals(original.popFirst(), q.popFirst());
        assertEquals(0, q.oldest());
    }
}
