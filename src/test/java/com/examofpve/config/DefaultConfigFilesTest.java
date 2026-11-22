package com.examofpve.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultConfigFilesTest {

    private static final Logger LOG = Logger.getLogger("DefaultConfigFilesTest");

    static {
        LOG.setLevel(Level.OFF);
    }

    @Test
    void bundledExamAndPoolFilesParse() {
        YamlConfiguration poolYaml = load("/mob_pools/undead.yml");
        MobPool pool = MobPool.parse("undead", poolYaml.getList("mobs"), LOG);
        assertNotNull(pool);
        assertFalse(pool.getEntries().isEmpty());

        YamlConfiguration examYaml = load("/Exams/exam1.yml");
        ExamConfig exam = ExamConfig.parse("exam1", examYaml, LOG, Map.of("undead", pool));
        assertNotNull(exam);
        assertTrue(exam.getWorlds().contains("exam1_world"));
        assertFalse(exam.getMobs().isEmpty());
    }

    private YamlConfiguration load(String resource) {
        InputStream stream = getClass().getResourceAsStream(resource);
        assertNotNull(stream, "缺少资源：" + resource);
        return YamlConfiguration.loadConfiguration(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
    }
}
