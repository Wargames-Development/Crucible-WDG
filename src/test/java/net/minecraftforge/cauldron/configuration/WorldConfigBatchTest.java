package net.minecraftforge.cauldron.configuration;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class WorldConfigBatchTest {
    private static final class CountingConfig extends ConfigBase {
        int writes;

        CountingConfig(File file) {
            super(file.getPath(), "test");
        }

        @Override protected void addCommands() {}
        @Override protected void load() {}

        @Override public void save() {
            ++writes;
            super.save();
        }
    }

    @Test
    public void sharedConfigsAreWrittenOnceWithTheFinalStateOnEveryPass() throws IOException {
        File root = Files.createTempDirectory("crucible-save").toFile();
        CountingConfig[] configs = {
            new CountingConfig(new File(root, "cauldron.yml")),
            new CountingConfig(new File(root, "tileentities.yml")),
            new CountingConfig(new File(root, "entities.yml"))
        };
        try {
            for (int pass = 1; pass <= 2; pass++) {
                try (WorldConfigBatch batch = new WorldConfigBatch()) {
                    for (int dimension = 0; dimension < 14; dimension++) {
                        for (CountingConfig config : configs) {
                            WorldConfig view = new WorldConfig("dim" + dimension, config);
                            view.set("worlds.dim" + dimension, pass);
                            batch.include(view);
                            assertEquals(pass - 1, config.writes);
                        }
                    }
                }

                for (CountingConfig config : configs) {
                    assertEquals(pass, config.writes);
                    YamlConfiguration saved = YamlConfiguration.loadConfiguration(config.configFile);
                    for (int dimension = 0; dimension < 14; dimension++) {
                        assertEquals(pass, saved.getInt("worlds.dim" + dimension));
                    }
                }
            }
        } finally {
            for (CountingConfig config : configs) Files.deleteIfExists(config.configFile.toPath());
            Files.deleteIfExists(root.toPath());
        }
    }

    @Test
    public void aLaterFailureStillFlushesEarlierWorldsAndPropagates() throws IOException {
        File file = Files.createTempFile("crucible-save", ".yml").toFile();
        CountingConfig config = new CountingConfig(file);
        RuntimeException failure = new RuntimeException("world save failed");
        try {
            try (WorldConfigBatch batch = new WorldConfigBatch()) {
                batch.include(null);
                batch.include(new WorldConfig("overworld", config));
                config.set("updated", true);
                throw failure;
            } catch (RuntimeException caught) {
                assertSame(failure, caught);
            }
            assertEquals(1, config.writes);
            assertTrue(YamlConfiguration.loadConfiguration(file).getBoolean("updated"));
        } finally {
            Files.deleteIfExists(file.toPath());
        }
    }
}
