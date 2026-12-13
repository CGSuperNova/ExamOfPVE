package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2.3.4：挑战名汉化 + 考核进入权限 + 旧配置迁移的纯逻辑验证。 */
class V234FeatureTest {

    private static final Logger LOG = Logger.getLogger("V234FeatureTest");

    static {
        LOG.setLevel(Level.OFF);
    }

    private static YamlConfiguration minimalExam(String extraYaml) {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("worlds", List.of("test_world"));
        yml.set("mobs", List.of(Map.of(
                "type", "ZOMBIE", "amount", 1, "x", 0, "y", 64, "z", 0)));
        if (extraYaml != null && !extraYaml.isBlank()) {
            try {
                for (String line : extraYaml.split("\n")) {
                    int idx = line.indexOf('=');
                    if (idx > 0) {
                        yml.set(line.substring(0, idx).trim(),
                                line.substring(idx + 1).trim());
                    }
                }
            } catch (Exception ignored) {
                // 测试夹具，忽略
            }
        }
        return yml;
    }

    // ---------------- 挑战名汉化 ----------------

    @Test
    void oldNumericChallengeGetsBuiltInChineseName() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("challenges.half-health", 1.4);
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(config.getConfigurationSection("challenges"));
        assertEquals(1.4, challenges.getMultiplier("half-health"), 1e-9);
        assertEquals("生命值减半", challenges.getDisplayName("half-health"));
        // 旧 ID 也返回同一中文名
        assertEquals("禁用武器（剑/斧/重锤/矛）", challenges.getDisplayName("no-sword-axe"));
    }

    @Test
    void newChallengeConfigUsesCustomName() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("challenges.half-health.multiplier", 2.2);
        config.set("challenges.half-health.name", "自定义·生命减半");
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(config.getConfigurationSection("challenges"));
        assertEquals(2.2, challenges.getMultiplier("half-health"), 1e-9);
        assertEquals("自定义·生命减半", challenges.getDisplayName("half-health"));
    }

    @Test
    void newChallengeConfigWithoutNameFallsBackToBuiltIn() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("challenges.no-armor.multiplier", 5.0);
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(config.getConfigurationSection("challenges"));
        assertEquals(5.0, challenges.getMultiplier("no-armor"), 1e-9);
        assertEquals("不允许穿戴护甲", challenges.getDisplayName("no-armor"));
    }

    @Test
    void unknownChallengeNameFallsBackToId() {
        ChallengeConfig challenges = new ChallengeConfig();
        assertEquals("mystery", challenges.getDisplayName("mystery"));
    }

    // ---------------- 迁移器 ----------------

    @Test
    void migratorConvertsOldNumericFormatAndIsIdempotent() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("challenges.half-health", 1.4);
        config.set("challenges.no-armor", 5.0);

        assertTrue(ChallengeConfigMigrator.migrateInMemory(config));

        ConfigurationSection c = config.getConfigurationSection("challenges");
        assertNotNull(c);
        assertTrue(c.isConfigurationSection("half-health"));
        assertEquals(1.4, c.getConfigurationSection("half-health").getDouble("multiplier"), 1e-9);
        assertEquals("生命值减半", c.getConfigurationSection("half-health").getString("name"));
        assertEquals("不允许穿戴护甲", c.getConfigurationSection("no-armor").getString("name"));

        // 第二次运行不应再改动
        assertFalse(ChallengeConfigMigrator.migrateInMemory(config));

        // 迁移后的配置能被 ChallengeConfig 正确读取
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(config.getConfigurationSection("challenges"));
        assertEquals(1.4, challenges.getMultiplier("half-health"), 1e-9);
        assertEquals("生命值减半", challenges.getDisplayName("half-health"));
    }

    @Test
    void migratedConfigRoundTripsThroughYamlString() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("challenges.half-health", 1.4);
        ChallengeConfigMigrator.migrateInMemory(config);

        YamlConfiguration reloaded = new YamlConfiguration();
        try {
            reloaded.loadFromString(config.saveToString());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(reloaded.getConfigurationSection("challenges"));
        assertEquals(1.4, challenges.getMultiplier("half-health"), 1e-9);
        assertEquals("生命值减半", challenges.getDisplayName("half-health"));
    }

    // ---------------- 考核进入权限 ----------------

    @Test
    void examWithoutPermissionRequiresNothing() {
        ExamConfig exam = ExamConfig.parse("e1", minimalExam(null), LOG, Map.of());
        assertNotNull(exam);
        assertFalse(exam.requiresPermission());
        assertNull(exam.getPermissionHint());
    }

    @Test
    void examPermissionUsesDescriptionWhenPresent() {
        YamlConfiguration yml = minimalExam(null);
        yml.set("permission", "examofpve.vip");
        yml.set("permission-description", "VIP 专属考核");
        ExamConfig exam = ExamConfig.parse("e1", yml, LOG, Map.of());
        assertNotNull(exam);
        assertTrue(exam.requiresPermission());
        assertEquals("examofpve.vip", exam.getRequiredPermission());
        assertEquals("VIP 专属考核", exam.getPermissionHint());
    }

    @Test
    void examPermissionFallsBackToNodeWithoutDescription() {
        YamlConfiguration yml = minimalExam(null);
        yml.set("permission", "examofpve.vip");
        ExamConfig exam = ExamConfig.parse("e1", yml, LOG, Map.of());
        assertNotNull(exam);
        // 未配置介绍时直接显示权限节点名
        assertEquals("examofpve.vip", exam.getPermissionHint());
    }

    @Test
    void blankPermissionMeansNoRequirement() {
        YamlConfiguration yml = minimalExam(null);
        yml.set("permission", "   ");
        ExamConfig exam = ExamConfig.parse("e1", yml, LOG, Map.of());
        assertNotNull(exam);
        assertFalse(exam.requiresPermission());
    }

    @Test
    void bundledChineseChallengeNamesMatchDefaults() {
        // 内置默认名保证即便不配 name、不读 messages.yml 也是中文
        assertEquals("怪物数量x2", ChallengeConfig.defaultDisplayName("double-mobs"));
        assertEquals("禁止任意形式回血", ChallengeConfig.defaultDisplayName("no-regen"));
        assertEquals("考核时间减半", ChallengeConfig.defaultDisplayName("half-time"));
    }
}
