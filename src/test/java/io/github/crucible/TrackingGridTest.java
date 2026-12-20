package io.github.crucible;

import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.util.IntHashMap;
import net.minecraft.world.chunk.Chunk;

import java.util.List;
import java.util.BitSet;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackingGridTest {
    @Test public void inclusiveEdgesNegativesAndDistantDepartures() {
        TrackingGrid g = new TrackingGrid();
        g.reset(6);
        g.add(-256, 0, false);
        g.add(-128, 128, false);
        g.add(0, 0, false);
        g.add(4096, 1024, true);
        g.add(-256.01, -0.5, false);
        g.add(-128.1, 0, true);
        BitSet expected = new BitSet();
        expected.set(0, 4);
        expected.set(5);
        assertEquals(expected, g.query(-128, 0, 128));
        assertEquals(6, g.query(0, 0, Integer.MAX_VALUE).cardinality());
        assertEquals(6, g.query(Double.NaN, 0, 32).cardinality());
        g.reset(1);
        g.add(2000, -2000, false);
        assertTrue(g.query(-128, 0, 128).isEmpty());
        assertFalse(g.spreadOut());
    }

    @Test public void noRequiredPairMissedAcrossRebuilds() {
        Random random = new Random(44771);
        TrackingGrid grid = new TrackingGrid();
        for (int tick = 0; tick < 80; tick++) {
            int n = random.nextInt(800) + 1;
            grid.reset(n);
            double[] x = new double[n], z = new double[n];
            for (int i = 0; i < n; ++i) {
                x[i] = (random.nextInt(8192) - 4096) / 2.0;
                z[i] = (random.nextInt(8192) - 4096) / 2.0;
                grid.add(x[i], z[i], i % 17 == 0);
            }
            for (int j = 0; j < 60; ++j) {
                double px = random.nextInt(4096) - 2048;
                double pz = random.nextInt(4096) - 2048;
                int r = random.nextInt(513);
                BitSet candidates = grid.query(px, pz, r);
                assertTrue(candidates.length() <= n);
                for (int i = 0; i < n; ++i) {
                    if (i % 17 == 0 || (Math.abs(x[i] - px) <= r && Math.abs(z[i] - pz) <= r))
                        assertTrue(candidates.get(i));
                }
            }
        }
    }

    @Test public void chunkSnapshotFiltersStaleRemovedAndUntrackedEntities() {
        TrackingCandidates candidates = new TrackingCandidates();
        Chunk chunk = new Chunk(null, -9, 4);
        IntHashMap ids = new IntHashMap();
        EntityBoat boat = new EntityBoat(null);
        boat.chunkCoordX = -9;
        boat.chunkCoordZ = 4;
        EntityTrackerEntry entry = new EntityTrackerEntry(boat, 32, 2, false);
        chunk.entityLists[15].add(boat);
        assertTrue(candidates.inChunk(chunk, ids, null).isEmpty());
        ids.addKey(boat.getEntityId(), entry);
        List<EntityTrackerEntry> found = candidates.inChunk(chunk, ids, null);
        chunk.entityLists[15].clear();
        assertEquals(1, found.size());
        assertSame(entry, found.get(0));
        chunk.entityLists[0].add(boat);
        boat.chunkCoordX = -8;
        assertTrue(candidates.inChunk(chunk, ids, null).isEmpty());
        boat.chunkCoordX = -9;
        ids.removeObject(boat.getEntityId());
        ids.addKey(boat.getEntityId(), new EntityTrackerEntry(new EntityBoat(null), 32, 2, false));
        assertTrue(candidates.inChunk(chunk, ids, null).isEmpty());
    }

    @Test public void sparseFlightSkipsUnrelatedCells() {
        TrackingGrid grid = new TrackingGrid();
        grid.reset(100);
        for (int i = 0; i < 100; ++i) grid.add(i * 512, i * -512, false);
        for (int i = 0; i < 100; ++i) {
            BitSet result = grid.query(i * 512, -i * 512, 160);
            assertTrue(result.get(i));
            assertEquals(1, result.cardinality());
        }
    }
}
