package com.examofpve.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLayoutMigratorTest {

    private static final Logger LOG = Logger.getLogger("ConfigLayoutMigratorTest");

    static {
        LOG.setLevel(Level.OFF);
    }

    @Test
    void migratesLegacyExamsAndPoolsAndBacksUpConfig(@TempDir Path temp) throws Exception {
        Path configFile = temp.resolve("config.yml");
        YamlConfiguration config = new YamlConfiguration();
        config.set("exams.exam1.display-name", "旧考核");
        config.set("exams.exam1.worlds", List.of("world"));
        config.set("exams.exam1.mobs", List.of(Map.of(
                "type", "ZOMBIE", "amount", 1, "x", 0, "y", 64, "z", 0)));
        config.set("exams.exam1.challenge-rewards.3.money", 1000.0);
        config.set("mob-pools.undead", List.of(Map.of("type", "ZOMBIE", "weight", 3)));
        config.save(configFile.toFile());

        assertTrue(ConfigLayoutMigrator.migrate(
                config, configFile.toFile(), temp.toFile(), LOG));
        assertFalse(config.isSet("exams"));
        assertFalse(config.isSet("mob-pools"));

        Path examFile = temp.resolve("Exams/exam1.yml");
        Path poolFile = temp.resolve("mob_pools/undead.yml");
        assertTrue(Files.isRegularFile(examFile));
        assertTrue(Files.isRegularFile(poolFile));

        YamlConfiguration exam = YamlConfiguration.loadConfiguration(examFile.toFile());
        assertEquals("旧考核", exam.getString("display-name"));
        assertEquals(List.of("world"), exam.getStringList("worlds"));
        assertEquals(1, exam.getMapList("mobs").size());
        assertEquals(1000.0, exam.getDouble("challenge-rewards.3.money"), 1e-9);

        YamlConfiguration pool = YamlConfiguration.loadConfiguration(poolFile.toFile());
        assertEquals(1, pool.getMapList("mobs").size());

        try (var files = Files.list(temp)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString()
                    .startsWith("config.yml.legacy-")
                    && p.getFileName().toString().endsWith(".bak")));
        }
    }

    @Test
    void keepsExistingNewFormatFileWhenMigratingLegacy(@TempDir Path temp) throws Exception {
        Path examsDir = temp.resolve("Exams");
        Files.createDirectories(examsDir);
        Path existing = examsDir.resolve("exam1.yml");
        YamlConfiguration newExam = new YamlConfiguration();
        newExam.set("display-name", "新文件");
        newExam.set("worlds", List.of("new-world"));
        newExam.save(existing.toFile());

        Path configFile = temp.resolve("config.yml");
        YamlConfiguration config = new YamlConfiguration();
        config.set("exams.exam1.display-name", "旧文件");
        config.set("exams.exam1.worlds", List.of("old-world"));
        config.save(configFile.toFile());

        ConfigLayoutMigrator.migrate(config, configFile.toFile(), temp.toFile(), LOG);

        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(existing.toFile());
        assertEquals("新文件", loaded.getString("display-name"));
        assertFalse(config.isSet("exams"));
    }
}
