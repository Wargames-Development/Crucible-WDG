package io.github.crucible;

import net.minecraft.world.ChunkCoordIntPair;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class ChunkWatchWindowTest {
    private static ChunkCoordIntPair pair(int x, int z) {
        return new ChunkCoordIntPair(x, z);
    }

    // Independent reference walk from the 1.7.10 queue filter.
    private static List<ChunkCoordIntPair> spiral(int r) {
        int[][] steps = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        int x = 0, z = 0, direction = 0;
        List<ChunkCoordIntPair> result = new ArrayList<>();
        result.add(pair(0, 0));
        for (int length = 1; length <= 2 * r; ++length) {
            for (int turn = 0; turn < 2; ++turn) {
                int[] step = steps[direction++ % 4];
                for (int i = 0; i < length; ++i) result.add(pair(x += step[0], z += step[1]));
            }
        }
        for (int i = 0; i < 2 * r; ++i) result.add(pair(++x, z));
        return result;
    }

    private static boolean outside(int x, int z, int radius) {
        return Math.abs(x) > radius || Math.abs(z) > radius;
    }

    private static void checkMove(ChunkWatchWindow window, int r, int dx, int dz) {
        List<ChunkCoordIntPair> oldAdd = new ArrayList<>();
        List<ChunkCoordIntPair> oldRemove = new ArrayList<>();
        for (int x = -r; x <= r; ++x) {
            for (int z = -r; z <= r; ++z) {
                if (outside(x + dx, z + dz, r)) oldAdd.add(pair(x, z));
                if (outside(x - dx, z - dz, r)) oldRemove.add(pair(x, z));
            }
        }
        List<ChunkCoordIntPair> entering = window.outside(-dx, -dz);
        assertEquals(oldAdd, entering);
        assertEquals(oldRemove.size(), entering.size());
        for (int i = 0; i < entering.size(); ++i) {
            ChunkCoordIntPair offset = entering.get(entering.size() - 1 - i);
            assertEquals(oldRemove.get(i), pair(-offset.chunkXPos, -offset.chunkZPos));
        }
    }

    @Test public void everyDirectionAndOverlapBoundaryMatchesFullScan() {
        for (int r = 3; r <= 20; ++r) {
            ChunkWatchWindow window = new ChunkWatchWindow(r);
            int[] deltas = {-2000000, -2*r-1, -2*r, -r, -2, -1, 0, 1, 2, r, 2*r, 2*r+1, 2000000};
            for (int dx : deltas) for (int dz : deltas) checkMove(window, r, dx, dz);
        }
    }

    @Test public void fullFilterAndMovementPreserveSpiralAndQueueMembership() {
        Random random = new Random(14291727L);
        for (int r = 3; r <= 20; ++r) {
            ChunkWatchWindow window = new ChunkWatchWindow(r);
            List<ChunkCoordIntPair> walk = spiral(r);
            for (int i = 0; i < walk.size(); ++i) assertEquals(walk.get(i), window.offset(i));
            for (int trial = 0; trial < 45; ++trial) {
                int centerX = random.nextInt(1000) - 500, centerZ = random.nextInt(1000) - 500;
                int dx = trial < 9 ? trial % 3 - 1 : random.nextInt(4*r+3) - 2*r-1;
                int dz = trial < 9 ? trial / 3 - 1 : random.nextInt(4*r+3) - 2*r-1;
                boolean full = trial == 44;
                List<ChunkCoordIntPair> queue = new ArrayList<>();
                if (trial >= 9) {
                    for (ChunkCoordIntPair offset : walk) {
                        if (trial == 10 || random.nextInt(4) == 0) {
                            queue.add(pair(centerX + offset.chunkXPos, centerZ + offset.chunkZPos));
                        }
                    }
                    Collections.shuffle(queue, random);
                    queue.addAll(Arrays.asList(null, pair(centerX + r + 1, centerZ),
                            pair(centerX, centerZ), pair(centerX, centerZ)));
                }
                Set<ChunkCoordIntPair> queued = new HashSet<>(queue);
                BitSet pending = window.pending(queue, centerX, centerZ);
                BitSet visits = window.visits(pending, full ? null : window.outside(-dx, -dz));
                assertTrue(visits.length() <= walk.size());
                for (int i = 0; i < walk.size(); ++i) {
                    ChunkCoordIntPair offset = walk.get(i);
                    int x = offset.chunkXPos, z = offset.chunkZPos;
                    boolean expected = queued.contains(pair(centerX + x, centerZ + z));
                    assertEquals(expected, pending.get(i));
                    assertEquals(full || expected || outside(x + dx, z + dz, r), visits.get(i));
                }
            }
        }
    }

    @Test public void noBacklogVisitsOnlyNewWatchers() {
        ChunkWatchWindow window = new ChunkWatchWindow(10);
        BitSet empty = window.pending(Collections.<ChunkCoordIntPair>emptyList(), -87, 0);
        assertEquals(21, window.visits(empty, window.outside(-1, 0)).cardinality());
        assertEquals(41, window.visits(empty, window.outside(-1, 1)).cardinality());
        assertEquals(441, window.visits(empty, window.outside(21, 0)).cardinality());
        assertTrue(empty.isEmpty());
    }
}
