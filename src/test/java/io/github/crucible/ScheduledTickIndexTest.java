package io.github.crucible;

import net.minecraft.world.NextTickListEntry;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

import static org.junit.Assert.*;

public class ScheduledTickIndexTest {
    private static NextTickListEntry entry(int x, int z, int time, int priority) {
        NextTickListEntry e = new NextTickListEntry(x, 64, z, null);
        e.setScheduledTime(time);
        e.setPriority(priority);
        return e;
    }

    private static void check(TreeSet<NextTickListEntry> tree, ScheduledTickIndex index, int x, int z) {
        int minX = (x << 4) - 2, minZ = (z << 4) - 2;
        List<NextTickListEntry> expected = new ArrayList<>();
        for (NextTickListEntry e : tree) {
            if (e.xCoord >= minX && e.xCoord < minX + 18 && e.zCoord >= minZ && e.zCoord < minZ + 18) {
                expected.add(e);
            }
        }
        assertEquals(tree.size(), index.size());
        List<NextTickListEntry> actual = index.copyForChunk(x, z);
        if (expected.isEmpty()) {
            assertNull(actual);
        } else {
            assertEquals(expected.size(), actual.size());
            for (int i = 0; i < expected.size(); ++i) assertSame(expected.get(i), actual.get(i));
            actual.clear();
            assertEquals(expected.size(), index.copyForChunk(x, z).size());
        }
    }

    @Test public void borderAndOrderingMatchTheWorldScan() {
        TreeSet<NextTickListEntry> tree = new TreeSet<>();
        for (int x = -36; x < 36; x++) {
            for (int z = -36; z < 36; z++) tree.add(entry(x, z, (x + z) & 3, x % 3));
        }
        ScheduledTickIndex index = new ScheduledTickIndex(tree);
        for (int x = -4; x <= 4; ++x) for (int z = -4; z <= 4; ++z) check(tree, index, x, z);
    }

    @Test public void addAndDrainAllFourCopiesAcrossZero() {
        TreeSet<NextTickListEntry> tree = new TreeSet<>();
        ScheduledTickIndex index = new ScheduledTickIndex(tree);
        NextTickListEntry e = entry(-2, -1, 10, -1);
        tree.add(e);
        index.add(e);
        for (int x = -2; x <= 1; ++x) for (int z = -2; z <= 1; ++z) check(tree, index, x, z);
        tree.remove(e);
        index.remove(e);
        for (int x = -2; x <= 1; ++x) for (int z = -2; z <= 1; ++z) check(tree, index, x, z);
    }

    @Test public void randomSchedulingAndDequeuePreserveVanillaOrder() {
        Random random = new Random(93062L);
        TreeSet<NextTickListEntry> tree = new TreeSet<>();
        ScheduledTickIndex index = new ScheduledTickIndex(tree);
        for (int i = 0; i < 4000; ++i) {
            if (!tree.isEmpty() && random.nextInt(3) == 0) {
                index.remove(tree.pollFirst());
            } else {
                NextTickListEntry next = entry(random.nextInt(256)-128, random.nextInt(256)-128,
                        random.nextInt(13), random.nextInt(7)-3);
                assertTrue(tree.add(next));
                index.add(next);
            }
            check(tree, index, random.nextInt(17)-8, random.nextInt(17)-8);
        }
        while (!tree.isEmpty()) index.remove(tree.pollFirst());
        for (int x = -8; x <= 8; ++x) for (int z = -8; z <= 8; ++z) check(tree, index, x, z);
    }
}
