package io.github.crucible;

import org.apache.logging.log4j.LogManager;

/**
 * Optional -Dcrucible.profileSaves=true diagnostic. Only active during a scheduled save.
 * The thread-local scope keeps concurrent saves and normal chunk I/O out of the totals.
 */
public final class SaveTimings {
    private static final boolean ENABLED = Boolean.getBoolean("crucible.profileSaves");
    private static final ThreadLocal<SaveTimings> ACTIVE = new ThreadLocal<>();

    private final long start = System.nanoTime();
    private final StringBuilder details = new StringBuilder();
    private long players, worldStart, level, maps, scoreboard, chunks, configs;
    private long configStart, serialization;
    private int chunkAttempts, worlds, files;
    private int tick, steps, deferred, skipped, failed;
    private long stepStart, total, peak;

    private SaveTimings() {}

    static SaveTimings create() {
        return ENABLED ? new SaveTimings() : null;
    }

    void beginStep(int tick) {
        this.tick = tick;
        stepStart = System.nanoTime();
        ACTIVE.set(this);
    }

    void deferred() { ++deferred; }
    void skipped() { ++skipped; }
    void failed() { ++failed; }

    public static SaveTimings current() {
        return ENABLED ? ACTIVE.get() : null;
    }

    public void playersSaved() {
        players = System.nanoTime() - stepStart;
    }

    public void startWorld() {
        level = maps = scoreboard = chunks = 0;
        chunkAttempts = 0;
        worldStart = System.nanoTime();
    }

    public void recordLevel(long nanos) { level += nanos; }
    public void recordMaps(long nanos) { maps += nanos; }
    public void recordScoreboard(long nanos) { scoreboard += nanos; }
    public void recordChunks(long nanos) { chunks += nanos; }
    public void recordChunkAttempts(int count) { chunkAttempts += count; }

    public void finishWorld(int dimension) {
        long elapsed = System.nanoTime() - worldStart;
        ++worlds;
        details.append(" dim=").append(dimension).append("[total=").append(elapsed / 1000)
                .append(",level=").append(level / 1000).append(",maps=").append(maps / 1000)
                .append(",scoreboardNBT=").append(scoreboard / 1000)
                .append(",chunks=").append(chunks / 1000).append(",attempts=").append(chunkAttempts)
                .append(",tick=").append(tick).append(']');
    }

    public void startConfig() {
        serialization = 0;
        configStart = System.nanoTime();
    }

    public void recordSerialization(long nanos) {
        serialization += nanos;
    }

    public void finishConfig(String file) {
        long elapsed = System.nanoTime() - configStart;
        ++files;
        configs += elapsed;
        details.append(' ').append(file).append('=').append(elapsed / 1000)
                .append("[serialize=").append(serialization / 1000).append(']');
    }

    void endStep(boolean finished) {
        ACTIVE.remove();
        long now = System.nanoTime();
        long elapsed = now - stepStart;
        ++steps;
        total += elapsed;
        peak = Math.max(peak, elapsed);
        if (!finished) return;

        // Total and peak exclude the gaps between ticks. Span includes those gaps and deferrals.
        LogManager.getLogger("Crucible").info("Autosave (us) total=" + total / 1000
                + " players=" + players / 1000 + " worlds=" + worlds + " configFiles=" + files
                + " configTime=" + configs / 1000 + " peakStep=" + peak / 1000 + " span=" + (now - start) / 1000
                + " steps=" + steps + " deferred=" + deferred + " skipped=" + skipped + " failed=" + failed
                + (failed == 0 ? "" : " incomplete") + details);
    }
}
