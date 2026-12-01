package com.examofpve.sim;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimSettingsTest {

    private SimSettings load(String yaml) throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString(yaml);
        SimSettings s = new SimSettings();
        s.reload(cfg);
        return s;
    }

    @Test
    void defaultsWithoutSimulationSection() throws Exception {
        SimSettings s = load("debug: false");
        assertTrue(s.isEnabled());
        assertEquals(4, s.getMaxConcurrent());
        assertEquals(3600, s.getMaxSeconds());
        assertEquals(60, s.getMinSeconds());
        assertEquals(30, s.getGodBufferSeconds());
        assertEquals("sim-", s.getIdPrefix());
        assertEquals(SimSettings.CommandsMode.ALL, s.getCommandsMode());
    }

    @Test
    void maxSecondsIsHardCappedAt3600() throws Exception {
        SimSettings s = load("""
                simulation:
                  duration:
                    max-seconds: 999999
                    min-seconds: 30
                """);
        assertEquals(3600, s.getMaxSeconds());
        // min-seconds 下限 10
        assertTrue(s.getMinSeconds() >= 10);
    }

    @Test
    void clampDurationBoundsRequests() throws Exception {
        SimSettings s = load("""
                simulation:
                  duration:
                    min-seconds: 60
                    max-seconds: 3600
                """);
        assertEquals(60, s.clampDuration(10));
        assertEquals(1800, s.clampDuration(1800));
        assertEquals(3600, s.clampDuration(7200));
    }

    @Test
    void idPrefixMatchingIsCaseInsensitive() throws Exception {
        SimSettings s = load("simulation:\n  id-prefix: \"SIM-\"");
        assertTrue(s.isSimExamId("SIM-l1-30m"));
        assertTrue(s.isSimExamId("sim-l1-30m"));
        assertFalse(s.isSimExamId("exam1"));
        assertFalse(s.isSimExamId(null));
    }

    @Test
    void commandsModeParsesWhitelist() throws Exception {
        assertEquals(SimSettings.CommandsMode.WHITELIST,
                load("simulation:\n  allowed-commands-mode: whitelist").getCommandsMode());
        assertEquals(SimSettings.CommandsMode.ALL,
                load("simulation:\n  allowed-commands-mode: ALL").getCommandsMode());
        // 非法值回退 all
        assertEquals(SimSettings.CommandsMode.ALL,
                load("simulation:\n  allowed-commands-mode: banana").getCommandsMode());
    }
}
