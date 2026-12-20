package io.github.crucible;

import net.minecraft.world.MinecraftException;
import net.minecraftforge.cauldron.configuration.ConfigBase;
import net.minecraftforge.cauldron.configuration.WorldConfig;
import net.minecraftforge.cauldron.configuration.WorldConfigBatch;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class AutosaveCycleTest {
    private static final class CountingConfig extends ConfigBase {
        int writes;

        CountingConfig() { super("autosave-unit-test.yml", "test"); }

        @Override protected void addCommands() {}
        @Override protected void load() {}
        @Override public void save() { ++writes; }
    }

    @Test
    public void fourteenWorldsUseSixteenDistinctTicksWithOneConfigFlush() throws MinecraftException {
        List<Integer> worlds = new ArrayList<>();
        for (int i = 0; i < 14; ++i) worlds.add(i);
        List<Integer> calls = new ArrayList<>();
        CountingConfig config = new CountingConfig();
        AutosaveCycle<Integer> cycle = new AutosaveCycle<>(worlds, () -> calls.add(-1),
                worlds::contains, (world, configs) -> {
                    calls.add(world);
                    configs.include(new WorldConfig("dim" + world, config));
                });

        for (int i = 0; i <= 14; ++i) {
            assertFalse(cycle.advance(6000 + i, 0));
            assertEquals(i + 1, calls.size());
            assertEquals(i - 1, calls.get(i).intValue());
            assertEquals(0, config.writes);
            assertNull(SaveTimings.current());
        }
        assertTrue(cycle.advance(6015, 0));
        assertEquals(1, config.writes);
        assertEquals(15, calls.size());
    }

    @Test
    public void aBusyServerCannotStarveAnyStage() throws MinecraftException {
        List<String> calls = new ArrayList<>();
        AutosaveCycle<String> cycle = new AutosaveCycle<>(Collections.singletonList("world"),
                () -> calls.add("players"), w -> true, (w, configs) -> calls.add(w));
        for (int tick = 1; tick <= 9; ++tick) {
            assertEquals(tick == 9, cycle.advance(tick, 20_000_000L));
            assertEquals(Math.min(2, tick / 3), calls.size());
        }
        assertEquals(Arrays.asList("players", "world"), calls);
    }

    @Test
    public void unloadAndSameIdReplacementDoNotRetargetPendingSaves() throws MinecraftException {
        Object[] registered = { new Object(), new Object(), new Object() };
        Object last = registered[2];
        List<Object> worlds = new ArrayList<>(Arrays.asList(registered));
        List<Object> saved = new ArrayList<>();
        AutosaveCycle<Object> cycle = new AutosaveCycle<>(worlds, () -> {},
                world -> Arrays.asList(registered).contains(world), (world, configs) -> {
                    saved.add(world);
                    registered[1] = new Object();
                    worlds.clear();
                    worlds.add(registered[1]);
                });
        assertFalse(cycle.advance(1, 0));
        assertFalse(cycle.advance(2, 0));
        assertFalse(cycle.advance(3, 0));
        assertFalse(cycle.advance(4, 0));
        assertTrue(cycle.advance(5, 0));
        assertEquals(Arrays.asList(registered[0], last), saved);
    }

    @Test
    public void sessionFailureDoesNotRetryOrLoseRemainingWorldsOrConfigs() throws MinecraftException {
        List<String> calls = new ArrayList<>();
        CountingConfig config = new CountingConfig();
        AutosaveCycle<String> cycle = new AutosaveCycle<>(Arrays.asList("a", "b", "c"),
                () -> {}, w -> true, (w, configs) -> {
                    calls.add(w);
                    if ("b".equals(w)) throw new MinecraftException("session lock");
                    if ("a".equals(w)) configs.include(new WorldConfig(w, config));
                });
        cycle.advance(1, 0);
        cycle.advance(2, 0);
        try {
            cycle.advance(3, 0);
            fail("Expected session failure");
        } catch (MinecraftException expected) {
            assertEquals("session lock", expected.getMessage());
        }
        assertNull(SaveTimings.current());
        assertFalse(cycle.advance(4, 0));
        assertTrue(cycle.advance(5, 0));
        assertEquals(Arrays.asList("a", "b", "c"), calls);
        assertEquals(1, config.writes);
    }

    @Test
    public void fullSaveTakesOverThePartiallyCollectedConfigs() throws MinecraftException {
        CountingConfig first = new CountingConfig();
        CountingConfig last = new CountingConfig();
        AutosaveCycle<String> cycle = new AutosaveCycle<>(Arrays.asList("a", "b"),
                () -> {}, w -> true, (w, configs) -> configs.include(new WorldConfig(w, first)));
        cycle.advance(1, 0);
        cycle.advance(2, 0);
        try (WorldConfigBatch fullSave = cycle.pendingConfigs()) {
            fullSave.include(new WorldConfig("b", last));
        }
        assertEquals(1, first.writes);
        assertEquals(1, last.writes);
    }
}
