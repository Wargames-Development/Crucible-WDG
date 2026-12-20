package io.github.crucible;

import org.apache.logging.log4j.LogManager;

/** Optional movement-only timings on the server thread, one summary per active world per 200 ticks. */
public final class WatcherTimings {
    public static final boolean ENABLED = Boolean.getBoolean("crucible.profileWatchers");
    private int ticks, moves, entering, queued;
    private long remove, filter, add, peak;

    public void record(long start, long removed, long filtered, int changed, int backlog) {
        long end = System.nanoTime();
        ++moves;
        entering += changed;
        queued += backlog;
        remove += removed - start;
        filter += filtered - removed;
        add += end - filtered;
        peak = Math.max(peak, end - start);
    }

    public void tick(int dimension) {
        if (++ticks < 200) return;
        ticks = 0;
        if (moves == 0) return;
        LogManager.getLogger("Crucible").info("Chunk watchers (us) dim=" + dimension +
                " ticks=200 moves=" + moves + " entering=" + entering + " queued=" + queued +
                " remove=" + remove / 1000 + " filter=" + filter / 1000 + " add=" + add / 1000 +
                " total=" + (remove + filter + add) / 1000 + " peakMove=" + peak / 1000);
        moves = entering = queued = 0;
        remove = filter = add = peak = 0;
    }
}
