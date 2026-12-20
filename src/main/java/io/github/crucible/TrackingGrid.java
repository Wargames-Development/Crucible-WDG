package io.github.crucible;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import java.util.BitSet;

/**
 * Reusable, world-thread-only broad phase. Ordinals refer to the current pass,
 * never to entity IDs. Returning candidates in input order preserves packet and
 * event order even when neighboring cells overlap the search square.
 */
final class TrackingGrid {
    static final int MAX_RADIUS = 512;
    private static final int SHIFT = 7;
    private final Long2IntOpenHashMap heads = new Long2IntOpenHashMap();
    private int[] next = new int[16];
    private final BitSet required = new BitSet();
    private final BitSet result = new BitSet();
    private int size;

    TrackingGrid() {
        heads.defaultReturnValue(-1);
    }

    void reset(int capacity) {
        heads.clear();
        required.clear();
        size = 0;
        if (next.length < capacity) next = new int[Math.max(capacity, next.length * 2)];
    }

    private static long key(int x, int z) {
        return ((long)x << 32) | (z & 0xffffffffL);
    }

    private static int cell(double coordinate) {
        return ((int)Math.floor(coordinate)) >> SHIFT;
    }

    void add(double x, double z, boolean alwaysVisit) {
        next[size] = heads.put(key(cell(x), cell(z)), size);
        if (alwaysVisit) required.set(size);
        ++size;
    }

    boolean spreadOut() {
        return heads.size() > 1;
    }

    // The next query reuses this bit set. Callers may add prior observers.
    BitSet query(double x, double z, int radius) {
        result.clear();
        if (radius < 0 || radius > MAX_RADIUS || !Double.isFinite(x) || !Double.isFinite(z)) {
            result.set(0, size);
            return result;
        }
        result.or(required);
        int minX = cell(x - radius), maxX = cell(x + radius);
        int minZ = cell(z - radius), maxZ = cell(z + radius);
        for (int cx = minX; cx <= maxX; ++cx) {
            for (int cz = minZ; cz <= maxZ; ++cz) {
                for (int i = heads.get(key(cx, cz)); i >= 0; i = next[i]) result.set(i);
            }
        }
        return result;
    }
}
