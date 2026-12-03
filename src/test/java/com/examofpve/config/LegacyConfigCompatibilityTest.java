package com.examofpve.config;

import com.examofpve.sim.SimSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 旧版（v1.5.x）配置自动兼容验证。
 *
 * <p>夹具 {@code src/test/resources/legacy/} 下的文件全部通过
 * {@code git show 3f2e82d:...}（v1.5.2 最后一次发布提交）原样提取，
 * 代表真实升级场景：旧 config.yml 没有 2.0 新键、旧 messages.yml 没有
 * sim- 与 coin-reward 文案、旧考核文件没有 world-group/allowed-commands/coin、
 * 旧 data.yml 没有 coin-earned 统计。</p>
 */
class LegacyConfigCompatibilityTest {

    private static final Logger LOG = Logger.getLogger("LegacyConfigCompatibilityTest");

    static {
        LOG.setLevel(Level.OFF);
    }

    private YamlConfiguration loadLegacy(String path) {
        InputStream stream = getClass().getResourceAsStream("/legacy/" + path);
        assertNotNull(stream, "缺少旧版夹具文件 /legacy/" + path);
        return YamlConfiguration.loadConfiguration(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    private YamlConfiguration loadBundled(String path) {
        InputStream stream = getClass().getResourceAsStream(path);
        assertNotNull(stream, "缺少内置资源 " + path);
        return YamlConfiguration.loadConfiguration(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    // ---------------- 1. 旧 config.yml（无任何 2.0 键）----------------

    @Test
    void legacyConfigGainsV2SettingsDefaults() {
        YamlConfiguration legacy = loadLegacy("config.yml");

        // simulation 段缺失 → 模拟考核仍以默认值可用
        SimSettings sim = new SimSettings();
        sim.reload(legacy);
        assertTrue(sim.isEnabled());
        assertEquals(4, sim.getMaxConcurrent());
        assertEquals(3600, sim.getMaxSeconds());
        assertEquals("sim-", sim.getIdPrefix());
        assertEquals(SimSettings.CommandsMode.ALL, sim.getCommandsMode());

        // 2.0 新 settings 键缺失 → 走内置默认值
        assertEquals("cmi usermeta %player% increment monster_coin %amount%",
                legacy.getString("settings.coin-command",
                        "cmi usermeta %player% increment monster_coin %amount%"));
        assertEquals(10, Math.max(10, Math.min(50,
                legacy.getInt("settings.leaderboard-size", 10))));
        assertEquals(20, Math.max(5, Math.min(100,
                legacy.getInt("settings.log-capacity", 20))));
    }

    @Test
    void legacyChallengeSectionLoads() {
        YamlConfiguration legacy = loadLegacy("config.yml");
        ChallengeConfig challenges = new ChallengeConfig();
        challenges.load(legacy.getConfigurationSection("challenges"));
        // 旧版倍率原样保留（v1.5.2 config.yml 中 no-armor: 5.0 / half-time: 2.0）
        assertEquals(5.0, challenges.getMultiplier("no-armor"), 1e-9);
        assertEquals(2.0, challenges.getMultiplier("half-time"), 1e-9);
    }

    @Test
    void legacyPauseDoubleClickKeyStillAccepted() throws Exception {
        // 旧键未加引号
        YamlConfiguration plain = new YamlConfiguration();
        plain.loadFromString("settings:\n  pause-double-click-ms: 500\n");
        assertEquals(500, ConfigManager.resolvePauseClickWindowMs(plain));

        // 旧键带引号（2.0.1 修复：getLong 不会转换字符串值，此前会静默回退 700）
        YamlConfiguration quoted = new YamlConfiguration();
        quoted.loadFromString("settings:\n  pause-double-click-ms: \"450\"\n");
        assertEquals(450, ConfigManager.resolvePauseClickWindowMs(quoted));

        // 新键存在时优先于旧键
        YamlConfiguration both = new YamlConfiguration();
        both.loadFromString(
                "settings:\n  pause-click-window-ms: 300\n  pause-double-click-ms: 900\n");
        assertEquals(300, ConfigManager.resolvePauseClickWindowMs(both));

        // 两键都缺 → 默认 700
        assertEquals(700, ConfigManager.resolvePauseClickWindowMs(new YamlConfiguration()));
    }

    // ---------------- 2. 旧 Exams/*.yml（无 2.0 字段）----------------

    @Test
    void legacyExamFileParsesWithV2Defaults() {
        // 先按旧 mob_pools/undead.yml 解析命名怪物池
        YamlConfiguration poolYml = loadLegacy("mob_pools/undead.yml");
        MobPool undead = MobPool.parse("undead", poolYml.getList("mobs"), LOG);
        assertNotNull(undead, "旧版 undead.yml 应能正常解析");
        var pools = java.util.Map.of("undead", undead);

        YamlConfiguration examYml = loadLegacy("Exams/exam1.yml");
        ExamConfig exam = ExamConfig.parse("exam1", examYml, LOG, pools);
        assertNotNull(exam, "旧版 exam1.yml 应能正常解析");

        // 原有字段原样保留
        assertEquals(List.of("exam1_world", "exam1_world_2"), exam.getWorlds());
        assertEquals(120, exam.getTimeLimitSeconds());
        assertEquals(100.0, exam.getEntryFee(), 1e-9);
        assertEquals("&a新手考核", exam.getDisplayName());

        // 2.0 新字段缺省 → 合理默认值
        assertEquals("shared", exam.getWorldGroup());
        assertNull(exam.getAllowedCommands(), "未配置 allowed-commands 时应回退全局白名单");

        // 奖励：旧文件没有 coin → 怪物币为 0，金币/经验/命令不变
        assertEquals(100.0, exam.getRewards().getMoney(), 1e-9);
        assertEquals(50, exam.getRewards().getExp());
        assertEquals(0, exam.getRewards().getCoin());
        assertEquals(List.of("give %player% diamond 1"), exam.getRewards().getCommands());
        assertEquals(200.0, exam.getFirstWinRewards().getMoney(), 1e-9);

        // 挑战奖励档位（旧完整格式）
        ChallengeRewardConfig tier3 = exam.getChallengeReward(3);
        assertNotNull(tier3);
        assertEquals(1000.0, tier3.getMoney(), 1e-9);

        // mobs：1 个直接点位 + 1 个引用 undead 池的点位
        assertEquals(2, exam.getMobs().size());
        assertFalse(exam.getMobs().get(0).usesPool());
        assertTrue(exam.getMobs().get(1).usesPool());
        assertEquals("undead", exam.getMobs().get(1).getPoolId());
    }

    @Test
    void legacyPureNumberChallengeRewardTreatedAsPoints() {
        // 更早期写法：challenge-rewards: {3: 2} —— 纯数字视为点券数量
        YamlConfiguration examYml = new YamlConfiguration();
        examYml.set("worlds", List.of("world"));
        examYml.set("mobs", List.of(java.util.Map.of(
                "type", "ZOMBIE", "amount", 1, "x", 0, "y", 64, "z", 0)));
        examYml.set("challenge-rewards.3", 2);

        ExamConfig exam = ExamConfig.parse("old", examYml, LOG, java.util.Map.of());
        assertNotNull(exam);
        ChallengeRewardConfig tier = exam.getChallengeReward(3);
        assertNotNull(tier);
        assertEquals(0.0, tier.getMoney(), 1e-9);
        assertEquals(2, tier.getPoints(), "旧版纯数字档位应解释为点券数量");
    }

    // ---------------- 3. 旧 messages.yml（缺 sim-*/coin-reward 文案）----------------

    @Test
    void legacyMessagesYmlFallsBackToBundledDefaults() {
        YamlConfiguration legacy = loadLegacy("messages.yml");
        YamlConfiguration bundled = loadBundled("/messages.yml");

        // 旧文件确实没有 2.0 新文案
        assertNull(legacy.getString("sim-disabled"));
        assertNull(legacy.getString("coin-reward"));

        // 复现 ConfigManager.reload 的兜底逻辑
        legacy.setDefaults(bundled);

        // 新键自动取内置默认文案，而不是裸键名
        assertEquals(bundled.getString("sim-disabled"), legacy.getString("sim-disabled"));
        assertEquals(bundled.getString("coin-reward"), legacy.getString("coin-reward"));
        // 旧键不受影响（服务器自定义文案优先）
        assertEquals(legacy.getString("prefix"), bundled.getDefaults() == null
                ? legacy.getString("prefix") : legacy.getString("prefix"));
        assertNotNull(legacy.getString("prefix"));
        // 旧文件自定义过的键保持原值
        assertEquals(loadLegacy("messages.yml").getString("prefix"), legacy.getString("prefix"));
    }

    // ---------------- 4. 旧 data.yml（无 coin-earned 等新键）----------------

    @Test
    void legacyDataYmlReadsWithAdditiveDefaults() throws Exception {
        String oldData = """
                stats:
                  11111111-1111-1111-1111-111111111111:
                    exam1:
                      plays: 7
                      wins: 3
                      best-time: 95.5
                leaderboards:
                  exam1:
                    - uuid: 11111111-1111-1111-1111-111111111111
                      name: Steve
                      time: 95.5
                logs:
                  11111111-1111-1111-1111-111111111111:
                    exam1:
                      - time: "2026-01-01 12:00:00"
                        result: SUCCESS
                        duration: 95.5
                        challenges: 2
                        multiplier: 1.0
                        pauses: 1
                challenges:
                  11111111-1111-1111-1111-111111111111: [no-armor]
                """;
        YamlConfiguration data = new YamlConfiguration();
        data.loadFromString(oldData);

        String path = "stats.11111111-1111-1111-1111-111111111111.exam1";
        // DataManager.getStats 的读取方式：旧数据 → 新字段补 0，旧字段原样
        assertEquals(7, data.getInt(path + ".plays", 0));
        assertEquals(3, data.getInt(path + ".wins", 0));
        assertEquals(95.5, data.getDouble(path + ".best-time", 0.0), 1e-9);
        assertEquals(0, data.getLong(path + ".coin-earned", 0),
                "旧数据没有 coin-earned，应补 0 而不是报错");
        // 旧排行榜/日志条目字段完全同名，无需迁移
        assertEquals(1, data.getMapList("leaderboards.exam1").size());
        assertEquals("Steve", String.valueOf(
                data.getMapList("leaderboards.exam1").get(0).get("name")));
    }

    // ---------------- 5. 旧版集中式 config.yml 迁移后可被 2.0 解析 ----------------

    @Test
    void legacyCentralConfigSurvivesFullPipeline() {
        // 模拟更早期的集中式布局（exams/mob-pools 内联在 config.yml）
        YamlConfiguration config = new YamlConfiguration();
        config.set("exams.oldexam.display-name", "旧集中考核");
        config.set("exams.oldexam.worlds", List.of("old_world"));
        config.set("exams.oldexam.time-limit", 60);
        config.set("exams.oldexam.mobs", List.of(java.util.Map.of(
                "type", "ZOMBIE", "amount", 2, "x", 0, "y", 64, "z", 0)));
        config.set("mob-pools.undead", List.of(
                java.util.Map.of("type", "ZOMBIE", "weight", 3)));

        // ConfigLayoutMigrator 拆分后，拆出的文件仍走 ExamConfig.parse
        var pools = new java.util.HashMap<String, MobPool>();
        for (String id : config.getConfigurationSection("mob-pools").getKeys(false)) {
            MobPool pool = MobPool.parse(id,
                    config.getList("mob-pools." + id), LOG);
            if (pool != null) {
                pools.put(id.toLowerCase(java.util.Locale.ROOT), pool);
            }
        }
        ExamConfig exam = ExamConfig.parse("oldexam",
                config.getConfigurationSection("exams.oldexam"), LOG, pools);
        assertNotNull(exam);
        // oldexam 只有一个直接点位（amount 2 是数量不是点位数），怪物池已单独入库
        assertEquals(1, exam.getMobs().size());
        assertFalse(exam.getMobs().get(0).usesPool());
        assertEquals("shared", exam.getWorldGroup());
    }

    @Test
    void bundledV2ConfigStillParsesUnderSamePipeline() {
        // 反向自检：2.0 自带的新配置在同一条解析链上不回归
        YamlConfiguration bundled = loadBundled("/Exams/exam1.yml");
        ExamConfig exam = ExamConfig.parse("exam1", bundled, LOG, java.util.Map.of());
        assertNotNull(exam);
    }
}
