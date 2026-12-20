package io.github.crucible;

import org.apache.logging.log4j.LogManager;

/** Optional -Dcrucible.profileChunks=true. One accumulator per Anvil loader. */
public final class ChunkSaveTimings {
    public static final boolean ENABLED = Boolean.getBoolean("crucible.profileChunks");

    private int ticks, saves, failures, peakUnloadQueue, peakRemaining;
    private int indexed, lookups, matches, peakScheduled, replacements, peakWriteQueue;
    private long unload, lock, blocks, entities, tiles, lookup, tickTags, forge, enqueue, total, peak;
    private int writes, writeFailures;
    private long writeTime;

    public void serialized(long start, long sectionsDone, long entitiesDone, long tilesDone) {
        blocks += sectionsDone - start;
        entities += entitiesDone - sectionsDone;
        tiles += tilesDone - entitiesDone;
    }

    public void queried(int scheduled, boolean usedIndex, int count) {
        ++lookups;
        if (usedIndex) ++indexed;
        peakScheduled = Math.max(peakScheduled, scheduled);
        matches += count;
    }

    public void scheduledTicks(long start, long found, long end) {
        lookup += found - start;
        tickTags += end - found;
    }

    public void queued(int size, boolean replaced) {
        if (replaced) ++replacements;
        peakWriteQueue = Math.max(peakWriteQueue, size);
    }

    public void saved(long start, long checked, long built, long posted) {
        long end = System.nanoTime();
        ++saves;
        lock += checked - start;
        forge += posted - built;
        enqueue += end - posted;
        total += end - start;
        peak = Math.max(peak, end - start);
    }

    public void failed() {
        ++failures;
    }

    // The existing file worker and synchronous flush can both complete writes.
    public synchronized void written(long nanos, boolean success) {
        if (success) ++writes;
        else ++writeFailures;
        writeTime += nanos;
    }

    public void tick(int dimension, long elapsed, int before, int after) {
        unload += elapsed;
        peakUnloadQueue = Math.max(peakUnloadQueue, before);
        peakRemaining = Math.max(peakRemaining, after);
        if (++ticks < 200) return;
        ticks = 0;
        int completed, errors;
        long disk;
        synchronized (this) {
            completed = writes;
            errors = writeFailures;
            disk = writeTime;
            writes = writeFailures = 0;
            writeTime = 0;
        }
        if (saves != 0 || failures != 0 || peakUnloadQueue != 0 || completed != 0 || errors != 0 || lookups != 0) {
            LogManager.getLogger("Crucible").info("Chunk saves (us) dim=" + dimension +
                    " ticks=200 saves=" + saves + " failed=" + failures +
                    " saveTotal=" + total / 1000 + " peakSave=" + peak / 1000 +
                    " sessionLock=" + lock / 1000 + " sections=" + blocks / 1000 +
                    " entities=" + entities / 1000 + " tiles=" + tiles / 1000 +
                    " lookup=" + lookup / 1000 + " tickNBT=" + tickTags / 1000 +
                    " forge=" + forge / 1000 + " enqueue=" + enqueue / 1000 +
                    " indexed=" + indexed + " lookups=" + lookups + " scheduledMax=" + peakScheduled +
                    " matched=" + matches + " unloadTotal=" + unload / 1000 +
                    " unloadQueueMax=" + peakUnloadQueue + " remainingMax=" + peakRemaining +
                    " writeQueueMax=" + peakWriteQueue + " replaced=" + replacements +
                    " writes=" + completed + " writeFailed=" + errors + " writeTotal=" + disk / 1000);
        }
        saves = failures = peakUnloadQueue = peakRemaining = 0;
        indexed = lookups = matches = peakScheduled = replacements = peakWriteQueue = 0;
        unload = lock = blocks = entities = tiles = lookup = tickTags = forge = enqueue = total = peak = 0;
    }
}
