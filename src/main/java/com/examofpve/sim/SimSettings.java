package com.examofpve.sim;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Locale;

/**
 * 模拟考核配置（config.yml 的 simulation 段）。
 *
 * <p>2.0 起为原生模块（1.x 时代由 SIMULATION-source-patch 提供）。所有数值都有
 * 安全默认值：未配置 simulation 段时本功能仍可用（enabled 默认 true）。</p>
 */
public final class SimSettings {

    /** 模拟考核中的命令放行模式。 */
    public enum CommandsMode {
        /** 放行全部命令（默认，练习场语义）。 */
        ALL,
        /** 仍按命令白名单拦截（沿用全局白名单 / 考核级 allowed-commands）。 */
        WHITELIST
    }

    private boolean enabled;
    private int maxConcurrent;
    private boolean queueEnabled;
    private long queueCheckTicks;
    private int maxSeconds;
    private int minSeconds;
    private int godBufferSeconds;
    private String idPrefix;
    private CommandsMode commandsMode;

    public void reload(FileConfiguration cfg) {
        String p = "simulation.";
        this.enabled = cfg.getBoolean(p + "enabled", true);
        this.maxConcurrent = Math.max(1, cfg.getInt(p + "max-concurrent", 4));
        this.queueEnabled = cfg.getBoolean(p + "queue.enabled", true);
        this.queueCheckTicks = Math.max(20L, cfg.getLong(p + "queue.check-ticks", 40L));
        // 硬上限 3600 秒（60 分钟）：即使管理员配得更大也不放开。
        this.maxSeconds = Math.min(3600, Math.max(60, cfg.getInt(p + "duration.max-seconds", 3600)));
        this.minSeconds = Math.max(10, cfg.getInt(p + "duration.min-seconds", 60));
        this.godBufferSeconds = Math.max(0, cfg.getInt(p + "god-buffer-seconds", 30));
        this.idPrefix = cfg.getString(p + "id-prefix", "sim-");
        String mode = cfg.getString(p + "allowed-commands-mode", "all");
        this.commandsMode = "whitelist".equalsIgnoreCase(mode) ? CommandsMode.WHITELIST : CommandsMode.ALL;
    }

    public boolean isEnabled() { return enabled; }
    public int getMaxConcurrent() { return maxConcurrent; }
    public boolean isQueueEnabled() { return queueEnabled; }
    public long getQueueCheckTicks() { return queueCheckTicks; }
    public int getMaxSeconds() { return maxSeconds; }
    public int getMinSeconds() { return minSeconds; }
    public int getGodBufferSeconds() { return godBufferSeconds; }
    public String getIdPrefix() { return idPrefix; }
    public CommandsMode getCommandsMode() { return commandsMode; }

    /**
     * 把玩家请求的时长收敛到 [minSeconds, maxSeconds] 区间。
     */
    public int clampDuration(int requested) {
        return Math.max(minSeconds, Math.min(maxSeconds, requested));
    }

    /**
     * 某考核 ID 是否属于模拟考核（按配置的 id-prefix 判断，不区分大小写）。
     */
    public boolean isSimExamId(String examId) {
        return examId != null
                && examId.toLowerCase(Locale.ROOT).startsWith(idPrefix.toLowerCase(Locale.ROOT));
    }
}
