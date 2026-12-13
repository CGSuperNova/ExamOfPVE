package com.examofpve.config;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * 2.4.0 新增全局设置的集中解析结果。
 *
 * <p>所有键都是可选的：旧版 config.yml 未配置时直接使用这里的默认值，
 * 配合 {@link V240ConfigMigrator} 在 reload 时把缺省键写回文件，管理员可直接看到并修改。</p>
 */
public record V240Settings(
        boolean setDifficultyHard,
        boolean restoreDifficultyOnEnd,
        boolean clearMobsOnStart,
        boolean healPlayerOnStart,
        boolean suppressBlockDrops,
        int formalCooldownSeconds,
        boolean coinQueryPublic,
        boolean resetEnabled,
        int resetIdlePromptSeconds,
        int resetCooldownSeconds,
        int resetClearanceRadius) {

    /** 2.4.0 全部默认值（同时供迁移器写回旧配置使用）。 */
    public static final V240Settings DEFAULTS = new V240Settings(
            true, false, true, true, true,
            300, true, true, 30, 30, 1);

    public static V240Settings parse(FileConfiguration config) {
        if (config == null) {
            return DEFAULTS;
        }
        String wp = "settings.world-preparation.";
        String cd = "settings.cooldown.";
        String rs = "settings.reset.";
        return new V240Settings(
                config.getBoolean(wp + "set-difficulty-hard", DEFAULTS.setDifficultyHard),
                config.getBoolean(wp + "restore-difficulty-on-end", DEFAULTS.restoreDifficultyOnEnd),
                config.getBoolean(wp + "clear-mobs-on-start", DEFAULTS.clearMobsOnStart),
                config.getBoolean(wp + "heal-player-on-start", DEFAULTS.healPlayerOnStart),
                config.getBoolean(wp + "suppress-block-drops", DEFAULTS.suppressBlockDrops),
                clampSeconds(ConfigManager.compatInt(config, cd + "formal-seconds",
                        DEFAULTS.formalCooldownSeconds)),
                config.getBoolean("settings.coin-query-public", DEFAULTS.coinQueryPublic),
                config.getBoolean(rs + "enabled", DEFAULTS.resetEnabled),
                Math.max(5, ConfigManager.compatInt(config, rs + "idle-prompt-seconds",
                        DEFAULTS.resetIdlePromptSeconds)),
                Math.max(0, ConfigManager.compatInt(config, rs + "cooldown-seconds",
                        DEFAULTS.resetCooldownSeconds)),
                Math.max(0, Math.min(2, ConfigManager.compatInt(config, rs + "clearance-radius",
                        DEFAULTS.resetClearanceRadius)))
        );
    }

    /** 冷却时长上限 24 小时，0 = 关闭。 */
    private static int clampSeconds(int raw) {
        return Math.max(0, Math.min(86400, raw));
    }

    /** 模拟考核冷却时长（config.yml 的 simulation.cooldown-seconds）。 */
    public static int parseSimCooldownSeconds(FileConfiguration config) {
        return clampSeconds(ConfigManager.compatInt(config, "simulation.cooldown-seconds", 300));
    }
}
