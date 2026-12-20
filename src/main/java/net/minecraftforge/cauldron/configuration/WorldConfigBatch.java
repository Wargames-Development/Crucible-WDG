package net.minecraftforge.cauldron.configuration;

import io.github.crucible.SaveTimings;

import java.util.ArrayList;
import java.util.List;

/** A single saveAllWorlds pass, on the server thread. Worlds normally share three backing configs. */
public final class WorldConfigBatch implements AutoCloseable {
    private final List<ConfigBase> pending = new ArrayList<>(3);

    public void include(WorldConfig worldConfig) {
        if (worldConfig == null) return;

        // Different objects can have the same filename. Only collapse the same backing object.
        for (ConfigBase config : pending) {
            if (config == worldConfig.baseConfig) return;
        }
        pending.add(worldConfig.baseConfig);
    }

    @Override
    public void close() {
        // Keep the final state after the callbacks, even if a subsequent world failed to save.
        SaveTimings timings = SaveTimings.current();
        for (ConfigBase config : pending) {
            if (timings != null) timings.startConfig();
            config.save();
            if (timings != null) timings.finishConfig(config.configFile.getName());
        }
        pending.clear();
    }
}
