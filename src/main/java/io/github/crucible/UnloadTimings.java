package io.github.crucible;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import org.apache.logging.log4j.LogManager;
import org.bukkit.craftbukkit.v1_7_R4.util.LongHashSet;

import java.util.Iterator;

/** Optional per-world unload profiling. The original hash set still chooses every victim. */
public final class UnloadTimings extends LongHashSet {
    // The Bukkit and Minecraft coordinate overloads delegate to add/remove(long).
    // Insertion order gives an O(1) age sample without walking a growing backlog.
    private final Long2IntLinkedOpenHashMap since = new Long2IntLinkedOpenHashMap();
    private int clock, queued, attempted, attemptsThisTick, unloaded, recent, missing, cancelled;
    private int peakAge, peakPending, saturated, previousPending;
    private long saveTime, removeTime;

    @Override public boolean add(long value) {
        if (!super.add(value)) return false;
        since.put(value, clock);
        ++queued;
        return true;
    }

    @Override public boolean remove(long value) {
        if (!super.remove(value)) return false;
        since.remove(value);
        return true;
    }

    @Override public void clear() {
        super.clear();
        since.clear();
    }

    @Override public Iterator<Long> iterator() {
        final Iterator<?> delegate = super.iterator();
        return new Iterator<Long>() {
            private long last;
            public boolean hasNext() { return delegate.hasNext(); }
            public Long next() { return last = (Long) delegate.next(); }
            public void remove() {
                delegate.remove();
                since.remove(last);
            }
        };
    }

    @Override public long popFirst() {
        ++attemptsThisTick;
        return super.popFirst();
    }

    public void missing() { ++missing; }
    public void cancelled() { ++cancelled; }
    public void recent() { ++recent; }
    public void saved(long start) { saveTime += System.nanoTime() - start; }
    public void unloaded(long start) {
        removeTime += System.nanoTime() - start;
        ++unloaded;
    }

    int oldest() {
        return since.isEmpty() ? 0 : clock - since.get(since.firstLongKey());
    }

    public void tick(int dimension, int loaded) {
        ++clock;
        attempted += attemptsThisTick;
        if (attemptsThisTick >= 100 && !isEmpty()) ++saturated;
        attemptsThisTick = 0;
        peakAge = Math.max(peakAge, oldest());
        peakPending = Math.max(peakPending, size());
        if (clock % 200 != 0) return;
        if (queued != 0 || attempted != 0 || peakPending != 0 || previousPending != 0) {
            LogManager.getLogger("Crucible").info("Chunk unloads (us) dim=" + dimension +
                    " ticks=200 queued=" + queued + " attempts=" + attempted + " unloaded=" + unloaded +
                    " recent=" + recent + " missing=" + missing +
                    " cancelled=" + cancelled +
                    " startPending=" + previousPending + " pending=" + size() + " pendingMax=" + peakPending +
                    " oldestTicks=" + oldest() + " oldestMaxTicks=" + peakAge +
                    " cappedTicks=" + saturated + " loaded=" + loaded +
                    " saveTotal=" + saveTime / 1000 + " listRemove=" + removeTime / 1000);
        }
        previousPending = size();
        queued = attempted = unloaded = recent = missing = cancelled = 0;
        peakAge = peakPending = saturated = 0;
        saveTime = removeTime = 0;
    }
}
