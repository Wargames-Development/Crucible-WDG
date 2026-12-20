package io.github.crucible;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.IntHashMap;
import net.minecraft.world.chunk.Chunk;
import org.apache.logging.log4j.LogManager;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** One per world. Only narrows candidates, never decides visibility or sends packets. */
public final class TrackingCandidates {
    public static final boolean ENABLED = !Boolean.getBoolean("crucible.disableTrackingIndex");
    public static final boolean PROFILE = Boolean.getBoolean("crucible.profileTracking");
    static {
        LogManager.getLogger("Crucible").info("Crucible entity tracking installed (index=" +
                ENABLED + ", profiling=" + PROFILE + ")");
    }

    private final TrackingGrid grid = new TrackingGrid();
    private final IdentityHashMap<EntityPlayerMP, Integer> observers = new IdentityHashMap<>();
    private final ArrayList<EntityTrackerEntry> chunkEntries = new ArrayList<>();
    private final ArrayList<EntityTrackerEntry> entries = new ArrayList<>();
    private final ArrayList<EntityPlayerMP> nearby = new ArrayList<>();
    private int maxRange;
    private int ticks;
    private long chunks, chunkScans, chunkChecks, playerChecks, playerPairs, entityChecks, entityPairs;
    private long updateTime, chunkTime, peakUpdate, peakChunk;

    // Take a snapshot before any plugin or Forge tracking callback can modify a section.
    public List<EntityTrackerEntry> inChunk(Chunk chunk, IntHashMap tracked, EntityPlayerMP player) {
        chunkEntries.clear();
        for (List section : chunk.entityLists) {
            for (int i = 0; i < section.size(); i++) {
                Entity entity = (Entity)section.get(i);
                if (entity == player || entity.chunkCoordX != chunk.xPosition || entity.chunkCoordZ != chunk.zPosition) continue;
                EntityTrackerEntry entry = (EntityTrackerEntry)tracked.lookup(entity.getEntityId());
                if (entry != null && entry.myEntity == entity) chunkEntries.add(entry);
            }
            if (PROFILE) chunkScans += section.size();
        }
        return chunkEntries;
    }

    public void clearChunk() {
        chunkEntries.clear();
    }

    public void clear() {
        entries.clear();
        observers.clear();
        nearby.clear();
    }

    // Small populations are cheaper to scan directly than to build and query grids.
    private static final int MIN_PLAYERS = 16;
    private static final int MIN_MOVED = 8;
    private static final int MIN_ENTRIES = 128;

    // Phase 1. Each moving entity needs a subset of the original world player list.
    public void indexPlayers(List<EntityPlayerMP> players) {
        if (!ENABLED || players.size() < MIN_PLAYERS) return;
        grid.reset(players.size());
        for (int i = 0; i < players.size(); i++) {
            EntityPlayerMP player = players.get(i);
            grid.add(player.posX, player.posZ, false);
            observers.put(player, i);
        }
        if (!grid.spreadOut()) observers.clear();
    }

    public List<EntityPlayerMP> forEntity(EntityTrackerEntry entry, List<EntityPlayerMP> players) {
        if (PROFILE) entityPairs += players.size();
        if (observers.isEmpty() || observers.size() != players.size()) {
            if (PROFILE) entityChecks += players.size();
            return players;
        }
        // Match tryStartWachingThis exactly, including integer truncation for negative coordinates.
        BitSet found = grid.query(entry.lastScaledXPosition / 32, entry.lastScaledZPosition / 32,
                entry.blocksDistanceThreshold);
        // An observer left behind by a fast entity still needs its stop-tracking event.
        if (!entry.trackingPlayers.isEmpty()) {
            for (Object viewer : entry.trackingPlayers) {
                Integer i = observers.get(viewer);
                if (i != null) found.set(i);
            }
        }
        nearby.clear();
        for (int i = found.nextSetBit(0); i >= 0; i = found.nextSetBit(i + 1)) nearby.add(players.get(i));
        if (PROFILE) entityChecks += nearby.size();
        return nearby;
    }

    // Phase 2. Rebuild from the positions actually sent by phase 1. Never walk or load world chunks.
    public boolean indexEntities(Set<EntityTrackerEntry> tracked, int moved) {
        if (PROFILE) playerPairs += (long)moved * tracked.size();
        // Once the ordinals refer to entries, even a nested mod call must not read them as players.
        observers.clear();
        if (!ENABLED || moved < MIN_MOVED || tracked.size() < MIN_ENTRIES) return false;
        grid.reset(tracked.size());
        maxRange = 0;
        for (EntityTrackerEntry entry : tracked) {
            int x = entry.lastScaledXPosition / 32, z = entry.lastScaledZPosition / 32;
            int range = entry.blocksDistanceThreshold;
            boolean required = range < 0 || range > TrackingGrid.MAX_RADIUS;
            if (!required) maxRange = Math.max(maxRange, range);
            // Include departures even after a teleport. Also covers visibility changes made
            // by plugins, without keeping a second persistent copy of trackingPlayers.
            if (!required && !entry.trackingPlayers.isEmpty()) {
                for (Object viewer : entry.trackingPlayers) {
                    EntityPlayerMP player = (EntityPlayerMP)viewer;
                    if (!(Math.abs(player.posX - x) <= range && Math.abs(player.posZ - z) <= range)) {
                        required = true;
                        break;
                    }
                }
            }
            grid.add(x, z, required);
            entries.add(entry);
        }
        return grid.spreadOut();
    }

    public void updatePlayer(EntityPlayerMP player) {
        BitSet found = grid.query(player.posX, player.posZ, maxRange);
        if (PROFILE) playerChecks += found.cardinality();
        for (int i = found.nextSetBit(0); i >= 0; i = found.nextSetBit(i + 1)) {
            EntityTrackerEntry entry = entries.get(i);
            if (entry.myEntity != player) entry.tryStartWachingThis(player);
        }
    }

    public void recordChunk(long start, int scanned, int checks) {
        long elapsed = System.nanoTime() - start;
        ++chunks;
        chunkTime += elapsed;
        peakChunk = Math.max(peakChunk, elapsed);
        chunkScans += scanned;
        chunkChecks += checks;
    }

    public void recordUpdate(long start, int dim, boolean indexed, int moved, int tracked) {
        if (!indexed) playerChecks += (long)moved * tracked;
        long elapsed = System.nanoTime() - start;
        updateTime += elapsed;
        peakUpdate = Math.max(peakUpdate, elapsed);
        if (++ticks < 200) return;
        if (tracked != 0 || chunks != 0 || playerPairs != 0 || entityPairs != 0) {
            LogManager.getLogger("Crucible").info("Entity tracking (us) dim=" + dim +
                    " ticks=200 updateTotal=" + updateTime / 1000 + " peakUpdate=" + peakUpdate / 1000 +
                    " chunks=" + chunks + " chunkTotal=" + chunkTime / 1000 + " peakChunk=" + peakChunk / 1000 +
                    " chunkScans=" + chunkScans + " chunkChecks=" + chunkChecks +
                    " playerCandidates=" + playerChecks + " playerPairs=" + playerPairs +
                    " entityCandidates=" + entityChecks + " entityPairs=" + entityPairs);
        }
        ticks = 0;
        chunks = chunkScans = chunkChecks = playerChecks = playerPairs = entityChecks = entityPairs = 0;
        updateTime = chunkTime = peakUpdate = peakChunk = 0;
    }
}
