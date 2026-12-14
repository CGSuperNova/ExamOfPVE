package com.examofpve.config;

import com.examofpve.util.WorldCompatPolicy;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2.4.1 纯逻辑单测：第三方附魔插件（CrazyEnchantments）兼容判定与配置迁移。
 * 沿用既有“判定抽纯函数、用单测覆盖全分支”的约定。
 */
class V241FeatureTest {

    // ---------------- 外部生物（召唤物）清除 ----------------

    @Test
    void removeForeignOnlyForUntrackedNonPlayerMob() {
        assertTrue(WorldCompatPolicy.shouldRemoveForeignMob(true, false, false, true));  // 未追踪的普通生物
        assertFalse(WorldCompatPolicy.shouldRemoveForeignMob(true, false, true, true));  // 本场考核怪
        assertFalse(WorldCompatPolicy.shouldRemoveForeignMob(true, true, false, true));  // 玩家
        assertFalse(WorldCompatPolicy.shouldRemoveForeignMob(false, false, false, true)); // 盔甲架等非 Mob
        assertFalse(WorldCompatPolicy.shouldRemoveForeignMob(true, false, false, false)); // 总开关关闭
    }

    // ---------------- 外部生物伤害拦截 ----------------

    @Test
    void cancelDamageOnlyForUntrackedForeignMob() {
        assertTrue(WorldCompatPolicy.shouldCancelForeignDamage(false, true, false, true));  // 召唤物攻击
        assertFalse(WorldCompatPolicy.shouldCancelForeignDamage(true, false, false, true)); // 玩家攻击
        assertFalse(WorldCompatPolicy.shouldCancelForeignDamage(false, true, true, true));  // 考核怪攻击
        assertFalse(WorldCompatPolicy.shouldCancelForeignDamage(false, true, false, false)); // 开关关闭
    }

    // ---------------- 实体改方块拦截 ----------------

    @Test
    void cancelSilverfishInfestAlwaysWhenEnabled() {
        // 蠹虫虫蚀：即便它被本场追踪（考核怪本身是蠹虫）也必须拦截，否则地图会损坏
        assertTrue(WorldCompatPolicy.shouldCancelBlockChange(true, true, true, true, false));
        assertTrue(WorldCompatPolicy.shouldCancelBlockChange(true, true, false, true, true));
    }

    @Test
    void cancelForeignMobBlockChangeButAllowTracked() {
        // 未追踪的外部生物改方块 → 拦截
        assertTrue(WorldCompatPolicy.shouldCancelBlockChange(false, true, false, true, true));
        // 本场追踪的考核怪改方块 → 放行（仍走记录后恢复）
        assertFalse(WorldCompatPolicy.shouldCancelBlockChange(false, true, true, true, true));
        // 非生物（如落沙）→ 放行
        assertFalse(WorldCompatPolicy.shouldCancelBlockChange(false, false, false, true, true));
    }

    @Test
    void silverfishDisabledLeavesForeignRule() {
        assertFalse(WorldCompatPolicy.shouldCancelBlockChange(true, true, true, false, false));
        assertTrue(WorldCompatPolicy.shouldCancelBlockChange(true, true, false, false, true));
    }

    // ---------------- 配置解析 ----------------

    @Test
    void parseUsesDefaultsForEmptyConfig() {
        V241Settings settings = V241Settings.parse(new YamlConfiguration());
        assertEquals(V241Settings.DEFAULTS, settings);
        assertTrue(settings.compatEnabled());
        assertTrue(settings.removeForeignMobs());
        assertTrue(settings.denyMobGriefing());
        assertTrue(settings.blockSilverfishInfest());
        assertTrue(settings.blockForeignDamage());
    }

    @Test
    void parseReadsCustomValues() {
        YamlConfiguration config = V241ConfigMigrator.fromString(
                "settings:\n"
                        + "  compatibility:\n"
                        + "    enabled: false\n"
                        + "    remove-foreign-mobs: false\n"
                        + "    deny-mob-griefing: false\n"
                        + "    block-silverfish-infest: false\n"
                        + "    block-foreign-damage: false\n");
        V241Settings settings = V241Settings.parse(config);
        assertFalse(settings.compatEnabled());
        assertFalse(settings.removeForeignMobs());
        assertFalse(settings.denyMobGriefing());
        assertFalse(settings.blockSilverfishInfest());
        assertFalse(settings.blockForeignDamage());
    }

    @Test
    void parseFillsMissingKeysWithDefaults() {
        YamlConfiguration config = V241ConfigMigrator.fromString(
                "settings:\n  compatibility:\n    remove-foreign-mobs: false\n");
        V241Settings settings = V241Settings.parse(config);
        assertFalse(settings.removeForeignMobs());          // 已配置
        assertTrue(settings.blockSilverfishInfest());       // 缺失 → 默认 true
        assertTrue(settings.denyMobGriefing());
    }

    // ---------------- 配置迁移 ----------------

    @Test
    void migratorAddsAllKeysAndIsIdempotent() {
        YamlConfiguration config = V241ConfigMigrator.fromString("debug: false\n");
        assertTrue(V241ConfigMigrator.migrateInMemory(config));
        for (String path : V241ConfigMigrator.defaultPaths()) {
            assertTrue(config.isSet(path), "缺少迁移键: " + path);
        }
        // 第二次不再改动
        assertFalse(V241ConfigMigrator.migrateInMemory(config));
    }

    @Test
    void migratorKeepsExistingValues() {
        YamlConfiguration config = V241ConfigMigrator.fromString(
                "settings:\n  compatibility:\n    deny-mob-griefing: false\n");
        V241ConfigMigrator.migrateInMemory(config);
        assertFalse(config.getBoolean("settings.compatibility.deny-mob-griefing"));
        assertTrue(config.getBoolean("settings.compatibility.enabled"));
    }
}
