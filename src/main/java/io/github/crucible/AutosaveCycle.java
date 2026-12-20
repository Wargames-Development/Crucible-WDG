package io.github.crucible;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.MinecraftException;
import net.minecraft.world.WorldServer;
import net.minecraftforge.cauldron.configuration.WorldConfigBatch;
import net.minecraftforge.common.DimensionManager;
import org.bukkit.event.world.WorldSaveEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** One scheduled pass. Only the server tick thread advances it or uses its world references. */
public final class AutosaveCycle<W> {
    // A dimension save is indivisible. Avoid starting one late in a tick, but guarantee progress.
    private static final long BUSY_TICK_NANOS = 20_000_000L;
    private static final int MAX_DEFERRALS = 2;

    interface WorldSaver<W> {
        void save(W world, WorldConfigBatch configs) throws MinecraftException;
    }

    private final List<W> worlds;
    private final Runnable savePlayers;
    private final Predicate<W> isLoaded;
    private final WorldSaver<W> save;
    private final WorldConfigBatch configs = new WorldConfigBatch();
    private final SaveTimings timings = SaveTimings.create();
    private int next = -1;
    private int deferrals;

    public static AutosaveCycle<WorldServer> start(MinecraftServer server) {
        return new AutosaveCycle<>(server.worlds,
                () -> server.getConfigurationManager().saveAllPlayerData(),
                world -> DimensionManager.getWorld(world.provider.dimensionId) == world,
                (world, configs) -> saveWorld(server, world, configs));
    }

    AutosaveCycle(List<W> loaded, Runnable savePlayers, Predicate<W> isLoaded, WorldSaver<W> save) {
        // Preserve the world order even if a plugin changes the live list between saves.
        this.worlds = new ArrayList<>(loaded);
        this.savePlayers = savePlayers;
        this.isLoaded = isLoaded;
        this.save = save;
    }

    /** Every call consumes at most one stage. True means the final config flush has finished. */
    public boolean advance(int tick, long tickNanos) throws MinecraftException {
        if (tickNanos >= BUSY_TICK_NANOS && deferrals < MAX_DEFERRALS) {
            ++deferrals;
            if (timings != null) timings.deferred();
            return false;
        }
        deferrals = 0;

        if (timings != null) timings.beginStep(tick);
        boolean finished = false;
        try {
            if (next < 0) {
                ++next;
                savePlayers.run();
                if (timings != null) timings.playersSaved();
            } else if (next < worlds.size()) {
                // Advance first so a checked session-lock failure cannot strand the other worlds.
                W world = worlds.set(next++, null);
                if (world != null && isLoaded.test(world)) {
                    save.save(world, configs);
                } else if (timings != null) {
                    timings.skipped();
                }
            } else {
                configs.close();
                finished = true;
            }
            return finished;
        } catch (MinecraftException failure) {
            if (timings != null) timings.failed();
            throw failure;
        } finally {
            if (timings != null) timings.endStep(finished);
        }
    }

    /** An immediate full save takes ownership of any configs queued by earlier callbacks. */
    public WorldConfigBatch pendingConfigs() {
        return configs;
    }

    /** The same synchronous Forge and Bukkit save sequence for scheduled and full saves. */
    public static void saveWorld(MinecraftServer server, WorldServer world, WorldConfigBatch configs)
            throws MinecraftException {
        SaveTimings profile = SaveTimings.current();
        if (profile != null) profile.startWorld();
        world.timings.worldSave.startTiming();
        try {
            world.saveAllChunks(true, null);
            server.server.getPluginManager().callEvent(new WorldSaveEvent(world.getWorld()));
            configs.include(world.cauldronConfig);
            configs.include(world.tileentityConfig);
            configs.include(world.sushchestvoConfig);
        } finally {
            world.timings.worldSave.stopTiming();
            if (profile != null) profile.finishWorld(world.provider.dimensionId);
        }
    }
}
