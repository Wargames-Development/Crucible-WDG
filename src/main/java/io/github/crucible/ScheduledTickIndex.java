package io.github.crucible;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.NextTickListEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * World-thread-only secondary index for the sorted, not-yet-due updates.
 * WorldServer's original sets still own deduplication and execution.
 */
public final class ScheduledTickIndex {
    public static final boolean ENABLED = !Boolean.getBoolean("crucible.disableTickIndex");

    private final Long2ObjectOpenHashMap<TreeSet<NextTickListEntry>> bySaveChunk =
            new Long2ObjectOpenHashMap<>();
    private int size;

    public ScheduledTickIndex(Iterable<NextTickListEntry> scheduled) {
        for (NextTickListEntry entry : scheduled) add(entry);
    }

    public int size() {
        return size;
    }

    public void add(NextTickListEntry entry) {
        update(entry, true);
        ++size;
    }

    public void remove(NextTickListEntry entry) {
        update(entry, false);
        --size;
    }

    private void update(NextTickListEntry entry, boolean add) {
        // 1.7.10 saves [origin - 2, origin + 16) on both axes. The last two columns
        // also belong to the next chunk's save, including diagonals and negative coordinates.
        int x = entry.xCoord >> 4;
        int z = entry.zCoord >> 4;
        int lastX = x + ((entry.xCoord & 15) >= 14 ? 1 : 0);
        int lastZ = z + ((entry.zCoord & 15) >= 14 ? 1 : 0);
        for (int cx = x; cx <= lastX; ++cx) {
            for (int cz = z; cz <= lastZ; ++cz) {
                long key = ChunkCoordIntPair.chunkXZ2Int(cx, cz);
                TreeSet<NextTickListEntry> bucket = bySaveChunk.get(key);
                if (add) {
                    if (bucket == null) {
                        bucket = new TreeSet<>();
                        bySaveChunk.put(key, bucket);
                    }
                    bucket.add(entry);
                } else if (bucket != null) {
                    bucket.remove(entry);
                    if (bucket.isEmpty()) bySaveChunk.remove(key);
                }
            }
        }
    }

    /** Return a detached, mutable list in vanilla time, priority and entry-ID order. */
    public List<NextTickListEntry> copyForChunk(int x, int z) {
        TreeSet<NextTickListEntry> bucket = bySaveChunk.get(ChunkCoordIntPair.chunkXZ2Int(x, z));
        return bucket == null ? null : new ArrayList<>(bucket);
    }
}
