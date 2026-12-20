package io.github.crucible;

import net.minecraft.world.ChunkCoordIntPair;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Per-world geometry. Only relative coordinates are retained, never players or live chunks. */
public final class ChunkWatchWindow {
    private final int radius;
    private final int width;
    private final ChunkCoordIntPair[] spiral;
    private final int[] ranks;

    public ChunkWatchWindow(int radius) {
        if (radius < 3 || radius > 20) throw new IllegalArgumentException("Invalid view radius " + radius);
        this.radius = radius;
        this.width = radius * 2 + 1;
        this.spiral = new ChunkCoordIntPair[width * width];
        this.ranks = new int[spiral.length];

        // Match PlayerManager's outward walk, starting east and turning towards positive Z.
        int index = 0;
        put(index++, 0, 0);
        for (int r = 1; r <= radius; ++r) {
            for (int z = 1 - r; z <= r; ++z) put(index++, r, z);
            for (int x = r - 1; x >= -r; --x) put(index++, x, r);
            for (int z = r - 1; z >= -r; --z) put(index++, -r, z);
            for (int x = 1 - r; x <= r; ++x) put(index++, x, -r);
        }
    }

    private void put(int index, int x, int z) {
        spiral[index] = new ChunkCoordIntPair(x, z);
        ranks[(x + radius) * width + z + radius] = index;
    }

    public ChunkCoordIntPair offset(int index) {
        return spiral[index];
    }

    /** Offsets in this square outside the square centered at (dx,dz), in original X/Z order. */
    public List<ChunkCoordIntPair> outside(int dx, int dz) {
        int sharedX = Math.max(0, width - Math.abs(dx));
        int sharedZ = Math.max(0, width - Math.abs(dz));
        List<ChunkCoordIntPair> result = new ArrayList<>(spiral.length - sharedX * sharedZ);
        for (int x = -radius; x <= radius; ++x) {
            int first = -radius;
            int last = radius;
            // A column in the X overlap can only lose a strip at one end.
            if (x >= dx - radius && x <= dx + radius) {
                if (dz > 0) last -= sharedZ;
                else first += sharedZ;
            }
            for (int z = first; z <= last; ++z) {
                result.add(spiral[ranks[(x + radius) * width + z + radius]]);
            }
        }
        return result;
    }

    /** Ignore stale queue entries and coalesce duplicates, just like the original contains test. */
    public BitSet pending(List<ChunkCoordIntPair> queue, int centerX, int centerZ) {
        BitSet result = new BitSet(spiral.length);
        for (ChunkCoordIntPair pair : queue) {
            if (pair == null) continue;
            int x = pair.chunkXPos - centerX;
            int z = pair.chunkZPos - centerZ;
            if (x >= -radius && x <= radius && z >= -radius && z <= radius) {
                result.set(ranks[(x + radius) * width + z + radius]);
            }
        }
        return result;
    }

    /** Watcher creation starts Forge chunk I/O. Visit new positions even with an empty send queue. */
    public BitSet visits(BitSet pending, List<ChunkCoordIntPair> entering) {
        BitSet result = (BitSet) pending.clone();
        if (entering == null) {
            // The public filter can be called independently of a movement or join.
            result.set(0, spiral.length);
        } else {
            for (ChunkCoordIntPair offset : entering) {
                result.set(ranks[(offset.chunkXPos + radius) * width + offset.chunkZPos + radius]);
            }
        }
        return result;
    }
}
