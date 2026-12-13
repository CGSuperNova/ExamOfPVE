package com.examofpve.config;

import com.examofpve.manager.CooldownManager;
import com.examofpve.util.ClearanceCheck;
import com.examofpve.util.CoinGainPolicy;
import com.examofpve.util.IdleTracker;
import com.examofpve.util.ResetCooldown;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2.4.0 纯逻辑单测：世界准备 / 无敌禁币 / 闲置询问 / 重置冷却 / 净空判定 / 双冷却 / 配置迁移。
 * 全部为无 Bukkit 运行时的静态方法或可注入时钟，沿用既有"判定抽纯函数"约定。
 */
class V240FeatureTest {

    // ---------------- R2：无敌模拟禁币 ----------------

    @Test
    void coinGainBlockedOnlyForGodSimWithoutForce() {
        assertFalse(CoinGainPolicy.shouldBlock(false, false, false)); // 正式考核
        assertFalse(CoinGainPolicy.shouldBlock(false, true, false));
        assertFalse(CoinGainPolicy.shouldBlock(true, false, false));  // 普通模拟
        assertTrue(CoinGainPolicy.shouldBlock(true, true, false));    // 无敌模拟 → 拦截
        assertFalse(CoinGainPolicy.shouldBlock(true, true, true));    // 管理员 force 覆盖
    }

    // ---------------- R4：30 秒未受击询问 ----------------

    @Test
    void idlePromptRequiresThresholdAlreadyPromptedBlocks() {
        assertFalse(IdleTracker.shouldPrompt(0, 1000, false, 30_000));   // 未开始计时
        assertFalse(IdleTracker.shouldPrompt(20_000, 1000, false, 30_000)); // 未到阈值
        assertTrue(IdleTracker.shouldPrompt(31_000, 1000, false, 30_000));  // 到阈值
        assertFalse(IdleTracker.shouldPrompt(60_000, 1000, true, 30_000));  // 已询问过本轮
        assertFalse(IdleTracker.shouldPrompt(60_000, 1000, false, 0));      // 阈值关闭
    }

    @Test
    void idleRemainingSecondsRoundsUp() {
        assertEquals(0, IdleTracker.remainingSeconds(31_000, 1000, 30_000));
        assertEquals(30, IdleTracker.remainingSeconds(1000, 1000, 30_000));
        assertEquals(1, IdleTracker.remainingSeconds(30_500, 1000, 30_000));
        assertEquals(0, IdleTracker.remainingSeconds(1000, 0, 30_000)); // 未开始计时
    }

    // ---------------- R4：重置冷却（无次数上限，仅间隔） ----------------

    @Test
    void resetCooldownAllowsFirstAndAfterInterval() {
        assertTrue(ResetCooldown.shouldAllow(1000, 0, 30_000));         // 首次
        assertFalse(ResetCooldown.shouldAllow(20_000, 1000, 30_000));   // 间隔内
        assertTrue(ResetCooldown.shouldAllow(31_000, 1000, 30_000));    // 间隔后
        assertTrue(ResetCooldown.shouldAllow(20_000, 1000, 0));         // 关闭冷却
    }

    @Test
    void resetCooldownRemainingRoundsUp() {
        assertEquals(0, ResetCooldown.remainingSeconds(31_000, 1000, 30_000));
        assertEquals(30, ResetCooldown.remainingSeconds(1000, 1000, 30_000));
        assertEquals(1, ResetCooldown.remainingSeconds(30_100, 1000, 30_000));
    }

    // ---------------- R4：3×3×2 净空判定 ----------------

    @Test
    void clearanceRequiresAllCellsOpen() {
        // radius=1, height=2 → 3×3×2 = 18 格全开放
        ClearanceCheck.BlockAccess allOpen = (x, y, z) -> true;
        assertTrue(ClearanceCheck.hasClearance(allOpen, 10, 64, 10, 1, 2));

        ClearanceCheck.BlockAccess oneBlocked = (x, y, z) -> !(x == 11 && y == 64 && z == 10);
        assertFalse(ClearanceCheck.hasClearance(oneBlocked, 10, 64, 10, 1, 2));

        // radius=0 → 只检查脚/头两格
        assertTrue(ClearanceCheck.hasClearance(oneBlocked, 10, 64, 10, 0, 2));
    }

    @Test
    void clearanceRejectsInvalidArgs() {
        assertFalse(ClearanceCheck.hasClearance(null, 0, 0, 0, 1, 2));
        assertFalse(ClearanceCheck.hasClearance((x, y, z) -> true, 0, 0, 0, -1, 2));
        assertFalse(ClearanceCheck.hasClearance((x, y, z) -> true, 0, 0, 0, 1, 0));
    }

    // ---------------- R5：双冷却（注入时钟，互不干扰） ----------------

    @Test
    void formalAndSimCooldownsAreIndependent() {
        AtomicLong clock = new AtomicLong(0);
        // data=null → 纯内存计时
        CooldownManager cm = new CooldownManager(null, null, clock::get);
        java.util.UUID id = java.util.UUID.randomUUID();

        assertEquals(0, cm.remainingFormal(id));
        assertEquals(0, cm.remainingSim(id));

        cm.markFormal(id, 300);
        assertEquals(300, cm.remainingFormal(id));
        assertEquals(0, cm.remainingSim(id)); // 正式冷却不影响模拟

        cm.markSim(id, 60);
        assertEquals(300, cm.remainingFormal(id));
        assertEquals(60, cm.remainingSim(id));

        clock.set(61_000);
        assertEquals(0, cm.remainingSim(id));   // 模拟已冷却完毕
        assertEquals(239, cm.remainingFormal(id)); // 正式仍有 239 秒
    }

    @Test
    void cooldownMarkAndExpiryUseClock() {
        AtomicLong clock = new AtomicLong(1000);
        CooldownManager cm = new CooldownManager(null, null, clock::get);
        java.util.UUID id = java.util.UUID.randomUUID();

        cm.markFormal(id, 0); // 0 = 不设置
        assertEquals(0, cm.remainingFormal(id));

        cm.markFormal(id, 10);
        assertEquals(10, cm.remainingFormal(id));
        clock.set(5000);
        assertEquals(6, cm.remainingFormal(id));
        clock.set(11_000);
        assertEquals(0, cm.remainingFormal(id)); // 过期惰性清理
    }

    @Test
    void cooldownPureRemainingSeconds() {
        assertEquals(0, CooldownManager.remainingSeconds(1000, 1000));
        assertEquals(5, CooldownManager.remainingSeconds(6000, 1000));
        assertEquals(1, CooldownManager.remainingSeconds(1500, 1000));
    }

    // ---------------- 配置解析与旧配置迁移 ----------------

    @Test
    void v240SettingsUseDefaultsWhenMissing() {
        YamlConfiguration empty = new YamlConfiguration();
        V240Settings s = V240Settings.parse(empty);
        assertEquals(V240Settings.DEFAULTS, s);
    }

    @Test
    void v240SettingsParseAllKeys() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("settings.world-preparation.set-difficulty-hard", false);
        cfg.set("settings.cooldown.formal-seconds", "120"); // 带引号数字
        cfg.set("settings.coin-query-public", false);
        cfg.set("settings.reset.idle-prompt-seconds", 45);
        cfg.set("settings.reset.cooldown-seconds", 15);
        cfg.set("settings.reset.clearance-radius", 2);
        cfg.set("simulation.cooldown-seconds", 90);

        V240Settings s = V240Settings.parse(cfg);
        assertFalse(s.setDifficultyHard());
        assertEquals(120, s.formalCooldownSeconds());
        assertFalse(s.coinQueryPublic());
        assertEquals(45, s.resetIdlePromptSeconds());
        assertEquals(15, s.resetCooldownSeconds());
        assertEquals(2, s.resetClearanceRadius());
        assertEquals(90, V240Settings.parseSimCooldownSeconds(cfg));
    }

    @Test
    void v240SettingsClampBoundaries() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("settings.cooldown.formal-seconds", 999999);
        cfg.set("simulation.cooldown-seconds", -5);
        cfg.set("settings.reset.idle-prompt-seconds", 1);
        cfg.set("settings.reset.clearance-radius", 9);
        V240Settings s = V240Settings.parse(cfg);
        assertEquals(86400, s.formalCooldownSeconds()); // 上限 24h
        assertEquals(0, V240Settings.parseSimCooldownSeconds(cfg));
        assertEquals(5, s.resetIdlePromptSeconds());    // 下限 5
        assertEquals(2, s.resetClearanceRadius());      // 上限 2
    }

    @Test
    void migratorAddsMissingKeysAndIsIdempotent() {
        YamlConfiguration cfg = V240ConfigMigrator.fromString("settings:\n  list-hide-closed: false\n");
        assertTrue(V240ConfigMigrator.migrateInMemory(cfg));
        for (String path : V240ConfigMigrator.defaultPaths()) {
            assertTrue(cfg.isSet(path), "缺少迁移键：" + path);
        }
        assertFalse(V240ConfigMigrator.migrateInMemory(cfg)); // 幂等

        V240Settings s = V240Settings.parse(cfg);
        assertEquals(V240Settings.DEFAULTS, s);
    }

    @Test
    void migratorPreservesExistingValues() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("settings.cooldown.formal-seconds", 77);
        V240ConfigMigrator.migrateInMemory(cfg);
        assertEquals(77, cfg.getInt("settings.cooldown.formal-seconds"));
        assertEquals(77, V240Settings.parse(cfg).formalCooldownSeconds());
    }

    // ---------------- 单场考核冷却覆盖 ----------------

    @Test
    void examCooldownOverrideParsedAndDefaultIsMinusOne() {
        ExamConfig noOverride = ExamConfig.parse("e1", minimalExam(), LOG, Map.of());
        assertEquals(-1, noOverride.getCooldownSeconds());

        YamlConfiguration yml = minimalExam();
        yml.set("cooldown-seconds", 42);
        ExamConfig withOverride = ExamConfig.parse("e2", yml, LOG, Map.of());
        assertEquals(42, withOverride.getCooldownSeconds());
    }

    private static YamlConfiguration minimalExam() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("worlds", java.util.List.of("test_world"));
        yml.set("mobs", java.util.List.of(Map.of(
                "type", "ZOMBIE", "amount", 1, "x", 0, "y", 64, "z", 0)));
        return yml;
    }

    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger("V240FeatureTest");
    static {
        LOG.setLevel(java.util.logging.Level.OFF);
    }
}
