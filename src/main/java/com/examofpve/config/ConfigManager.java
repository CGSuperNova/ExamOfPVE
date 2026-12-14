package com.examofpve.config;

import com.examofpve.ExamOfPVEPlugin;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 负责加载 / 重载全局 config.yml、messages.yml、Exams/*.yml 与 mob_pools/*.yml。
 */
public class ConfigManager {

    private final ExamOfPVEPlugin plugin;
    private FileConfiguration config;
    private FileConfiguration messages;
    private final Map<String, ExamConfig> exams = new LinkedHashMap<>();
    private final Map<String, MobPool> mobPools = new LinkedHashMap<>();
    private final ChallengeConfig challenges = new ChallengeConfig();
    private boolean debug = false;
    private List<String> allowedCommandsDuringExam = new ArrayList<>();
    private String voucherCommand = "";       // 点券发放命令模板
    private int leaderboardSize = 10;         // 排行榜容量（2.0，可扩到 50）
    private int logCapacity = 20;             // 每玩家每考核考核日志条数（2.0）
    private int dataSaveIntervalSeconds = com.examofpve.util.SaveIntervals.DEFAULT_SECONDS; // 2.3.3 定时落盘间隔
    private boolean hideClosedInList = false; // 列表中隐藏未开放考核
    private double voidY = -64.0;             // 虚空传送 Y 阈值
    private boolean pauseEnabled = true;      // 考核暂停开关
    private String pauseKey = "SNEAK";        // 暂停触发键：SNEAK / SPRINT / SWAP
    private int pauseClicksRequired = 3;      // 触发暂停所需连按次数（默认三击，避免误触）
    private int pauseDurationSeconds = 60;    // 每次暂停时长
    private int maxPauses = 2;                // 每场最多暂停次数
    private long pauseDoubleClickMs = 700;    // 连按判定窗口（毫秒）
    private List<Integer> timeWarningAt = List.of(60, 30, 10, 5); // 考核剩余时间提醒点（秒）
    private int pauseWarningAt = 5;           // 暂停剩余时间提醒点（秒）
    private List<Integer> lowHealthWarningAt = List.of(20, 10);   // 低血量提醒阈值（最大生命百分比）
    private int prepTimeSeconds = 5;          // 考核预备阶段时长（秒），0 = 关闭
    private boolean examNotificationEnabled = true;
    private boolean notificationSoundEnabled = true;
    private Sound notificationOpenSound = Sound.BLOCK_NOTE_BLOCK_PLING;
    private Sound notificationCloseSound = Sound.BLOCK_NOTE_BLOCK_BASS;
    private float notificationSoundVolume = 1.0f;
    private float notificationSoundPitch = 1.0f;
    /** 2.4.0 新增全局设置（世界准备 / 冷却 / 查询权限 / 重置）。 */
    private V240Settings v240 = V240Settings.DEFAULTS;
    /** 2.4.1 新增：第三方附魔插件（CrazyEnchantments 等）兼容设置。 */
    private V241Settings v241 = V241Settings.DEFAULTS;

    public ConfigManager(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        File dataFolder = plugin.getDataFolder();
        File configFile = new File(dataFolder, "config.yml");
        boolean freshInstall = !configFile.exists();

        saveDefault("config.yml");
        saveDefault("messages.yml");
        config = YamlConfiguration.loadConfiguration(configFile);
        messages = YamlConfiguration.loadConfiguration(new File(dataFolder, "messages.yml"));
        // 旧版 messages.yml 可能缺少新增的键：用内置资源作为默认值兜底
        InputStream defaultsStream = plugin.getResource("messages.yml");
        if (defaultsStream != null) {
            try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
                messages.setDefaults(YamlConfiguration.loadConfiguration(reader));
            } catch (Exception e) {
                plugin.getLogger().warning("加载内置 messages.yml 默认值失败：" + e.getMessage());
            }
        }

        // 旧版 exams / mob-pools 集中式配置：拆分到独立文件并备份
        ConfigLayoutMigrator.migrate(config, configFile, dataFolder, plugin.getLogger());
        // 2.3.4：旧版挑战倍率（纯数字）迁移为带中文显示名的对象格式
        ChallengeConfigMigrator.migrate(config, configFile, plugin.getLogger());
        // 2.4.0：把新增的可选设置键补写进旧配置（带备份、幂等；失败也能靠默认值运行）
        V240ConfigMigrator.migrate(config, configFile, plugin.getLogger());
        // 2.4.1：第三方附魔插件兼容键（同样带备份、幂等，失败也能靠默认值运行）
        V241ConfigMigrator.migrate(config, configFile, plugin.getLogger());
        if (freshInstall) {
            saveExampleFiles();
        }
        // 迁移可能修改了 config.yml（移除旧节 / 升级挑战格式），重新读取全局设置
        config = YamlConfiguration.loadConfiguration(configFile);
        parse();
    }

    private void saveExampleFiles() {
        saveResourceIfMissing(ConfigLayoutMigrator.EXAMS_DIR + "/exam1.yml");
        saveResourceIfMissing(ConfigLayoutMigrator.EXAMS_DIR + "/exam2.yml");
        saveResourceIfMissing(ConfigLayoutMigrator.MOB_POOLS_DIR + "/undead.yml");
    }

    private void saveResourceIfMissing(String name) {
        File target = new File(plugin.getDataFolder(), name);
        if (target.exists()) {
            return;
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            plugin.getLogger().warning("无法创建配置文件夹：" + parent.getAbsolutePath());
            return;
        }
        try {
            plugin.saveResource(name, false);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("缺少内置配置资源：" + name);
        }
    }

    public String format(String key) {
        return format(key, null);
    }

    private void saveDefault(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
    }

    private void parse() {
        exams.clear();
        debug = config.getBoolean("debug", false);
        allowedCommandsDuringExam = config.getStringList("settings.allowed-commands-during-exam");
        voucherCommand = config.getString("settings.voucher-command", "");
        leaderboardSize = Math.max(10, Math.min(50, config.getInt("settings.leaderboard-size", 10)));
        logCapacity = Math.max(5, Math.min(100, config.getInt("settings.log-capacity", 20)));
        dataSaveIntervalSeconds = com.examofpve.util.SaveIntervals.clampSeconds(
                config.getInt("settings.data-save-interval-seconds", com.examofpve.util.SaveIntervals.DEFAULT_SECONDS));
        hideClosedInList = config.getBoolean("settings.list-hide-closed", false);
        voidY = config.getDouble("settings.void-teleport-y", -64.0);
        pauseEnabled = config.getBoolean("settings.pause-enabled", true);
        pauseKey = config.getString("settings.pause-key", "SNEAK").toUpperCase(Locale.ROOT);
        pauseClicksRequired = Math.max(2, Math.min(8, config.getInt("settings.pause-clicks-required", 3)));
        pauseDurationSeconds = Math.max(1, config.getInt("settings.pause-duration-seconds", 60));
        maxPauses = Math.max(0, config.getInt("settings.max-pauses", 2));
        // 兼容旧配置键 pause-double-click-ms，新键 pause-click-window-ms 优先
        // （2.0.1：显式数字解析，兼容旧配置中带引号的数字写法）
        pauseDoubleClickMs = resolvePauseClickWindowMs(config);
        timeWarningAt = parseSortedIntList(config, "settings.time-warning-at",
                List.of(60, 30, 10, 5), Integer.MAX_VALUE);
        pauseWarningAt = Math.max(1, config.getInt("settings.pause-warning-at", 5));
        lowHealthWarningAt = parseSortedIntList(config, "settings.low-health-warning-at",
                List.of(20, 10), 100);
        prepTimeSeconds = Math.max(0, config.getInt("settings.prep-time-seconds", 5));
        examNotificationEnabled = config.getBoolean("settings.exam-notifications.enabled", true);
        notificationSoundEnabled = config.getBoolean("settings.exam-notifications.sound.enabled", true);
        notificationOpenSound = parseNotificationSound(
                config.getString("settings.exam-notifications.sound.open", "BLOCK_NOTE_BLOCK_PLING"),
                Sound.BLOCK_NOTE_BLOCK_PLING, "open");
        notificationCloseSound = parseNotificationSound(
                config.getString("settings.exam-notifications.sound.close", "BLOCK_NOTE_BLOCK_BASS"),
                Sound.BLOCK_NOTE_BLOCK_BASS, "close");
        notificationSoundVolume = (float) Math.max(0.0,
                Math.min(4.0, config.getDouble("settings.exam-notifications.sound.volume", 1.0)));
        notificationSoundPitch = (float) Math.max(0.5,
                Math.min(2.0, config.getDouble("settings.exam-notifications.sound.pitch", 1.0)));
        v240 = V240Settings.parse(config);
        v241 = V241Settings.parse(config);
        challenges.load(config.getConfigurationSection("challenges"));
        parseMobPools();
        parseExams();
        plugin.getLogger().info("已加载 " + exams.size() + " 个考核、" + mobPools.size() + " 个怪物池。");
    }

    /**
     * 从 mob_pools/*.yml 加载命名怪物池；文件名为池名。
     */
    private void parseMobPools() {
        mobPools.clear();
        File dir = new File(plugin.getDataFolder(), ConfigLayoutMigrator.MOB_POOLS_DIR);
        ensureDirectory(dir);
        for (File file : yamlFiles(dir)) {
            String id = idOf(file);
            if (id.isBlank()) {
                continue;
            }
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            List<?> entries = firstList(yml, "mobs", "entries", "pool", id);
            if (entries == null || entries.isEmpty()) {
                plugin.getLogger().warning("怪物池文件 " + file.getName()
                        + " 缺少 mobs 列表，已跳过。");
                continue;
            }
            MobPool pool = MobPool.parse(id, entries, plugin.getLogger());
            if (pool != null) {
                MobPool previous = mobPools.put(id.toLowerCase(Locale.ROOT), pool);
                if (previous != null) {
                    plugin.getLogger().warning("怪物池 ID 重复（不区分大小写）：" + id);
                }
            }
        }

        // 迁移失败导致旧节仍存在时，补齐文件夹中尚未加载的条目
        ConfigurationSection legacyPools = config.getConfigurationSection(
                ConfigLayoutMigrator.LEGACY_MOB_POOLS);
        if (legacyPools != null) {
            plugin.getLogger().warning("检测到未迁移的旧 mob-pools 节，正在兼容读取。");
            parseLegacyMobPools(legacyPools);
        }
    }

    private void parseLegacyMobPools(ConfigurationSection section) {
        for (String key : section.getKeys(false)) {
            String lower = key.toLowerCase(Locale.ROOT);
            if (mobPools.containsKey(lower)) {
                continue; // 新文件夹优先
            }
            List<?> entries = section.getList(key);
            if (entries == null || entries.isEmpty()) {
                plugin.getLogger().warning("mob-pools." + key + " 不是有效的怪物列表，已忽略该怪物池。");
                continue;
            }
            MobPool pool = MobPool.parse(key, entries, plugin.getLogger());
            if (pool != null) {
                mobPools.put(lower, pool);
            }
        }
    }

    /**
     * 从 Exams/*.yml 加载考核；文件名为考核 ID，文件根节点即考核配置。
     */
    private void parseExams() {
        exams.clear();
        File dir = new File(plugin.getDataFolder(), ConfigLayoutMigrator.EXAMS_DIR);
        ensureDirectory(dir);
        for (File file : yamlFiles(dir)) {
            String id = idOf(file);
            if (id.isBlank()) {
                continue;
            }
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection section = unwrapExamSection(yml, id);
            ExamConfig exam = ExamConfig.parse(id, section, plugin.getLogger(), mobPools);
            if (exam != null) {
                ExamConfig previous = exams.put(id.toLowerCase(Locale.ROOT), exam);
                if (previous != null) {
                    plugin.getLogger().warning("考核 ID 重复（不区分大小写）：" + id);
                }
            }
        }

        // 迁移失败或旧配置尚未处理时的兼容补齐
        ConfigurationSection legacyExams = config.getConfigurationSection(
                ConfigLayoutMigrator.LEGACY_EXAMS);
        if (legacyExams != null) {
            plugin.getLogger().warning("检测到未迁移的旧 exams 节，正在兼容读取。");
            parseLegacyExams(legacyExams);
        }

        warnDuplicateWorldReferences();
    }

    /**
     * 检测多个考核引用同一世界名的情况（2.0）。
     * 世界挑选始终以各考核自己的 worlds 列表为准，同一世界被两个考核引用时
     * 仍可正常运行（acquireWorld 会挑空闲副本），但意味着两个考核共享同一张
     * 地图副本池——如果这不符合预期（如正式与模拟应物理隔离），管理员需要调整。
     */
    private void warnDuplicateWorldReferences() {
        Map<String, List<String>> worldOwners = new LinkedHashMap<>();
        for (ExamConfig exam : exams.values()) {
            for (String world : exam.getWorlds()) {
                worldOwners.computeIfAbsent(world.toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                        .add(exam.getId());
            }
        }
        for (Map.Entry<String, List<String>> e : worldOwners.entrySet()) {
            if (e.getValue().size() > 1) {
                plugin.getLogger().warning("世界 " + e.getKey() + " 被多个考核引用："
                        + String.join(", ", e.getValue())
                        + "（这些考核共享同一副本池；如需隔离请检查 world-group 与 worlds 配置）");
            }
        }
    }

    private void parseLegacyExams(ConfigurationSection section) {
        for (String key : section.getKeys(false)) {
            String lower = key.toLowerCase(Locale.ROOT);
            if (exams.containsKey(lower)) {
                continue; // 新文件夹优先
            }
            ConfigurationSection examSection = section.getConfigurationSection(key);
            if (examSection == null) {
                continue;
            }
            ExamConfig exam = ExamConfig.parse(key, examSection, plugin.getLogger(), mobPools);
            if (exam != null) {
                exams.put(lower, exam);
            }
        }
    }

    /**
     * 兼容误把考核包在 {@code exam1:} 下创建的文件；正常文件根节点直接是配置。
     */
    private ConfigurationSection unwrapExamSection(YamlConfiguration yml, String id) {
        if (!yml.isSet("worlds") && yml.getKeys(false).size() == 1) {
            String key = yml.getKeys(false).iterator().next();
            if (key.equalsIgnoreCase(id) && yml.isConfigurationSection(key)) {
                return yml.getConfigurationSection(key);
            }
        }
        return yml;
    }

    private List<?> firstList(YamlConfiguration yml, String... paths) {
        for (String path : paths) {
            if (yml.isList(path)) {
                return yml.getList(path);
            }
        }
        return null;
    }

    private List<File> yamlFiles(File dir) {
        File[] files = dir.listFiles(file -> file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            return List.of();
        }
        Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return Arrays.asList(files);
    }

    private String idOf(File file) {
        String name = file.getName();
        return name.substring(0, name.length() - 4);
    }

    private void ensureDirectory(File dir) {
        if (!dir.exists() && !dir.mkdirs()) {
            plugin.getLogger().warning("无法创建配置文件夹：" + dir.getAbsolutePath());
        }
    }

    /**
     * 解析公告音效名（Bukkit Sound 枚举名，如 BLOCK_NOTE_BLOCK_PLING）。
     * 留空返回 null（该事件不播放音效）；非法名称回退默认值并输出警告。
     */
    private Sound parseNotificationSound(String raw, Sound fallback, String key) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Sound.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("无效的考核公告音效 " + key + "：" + raw
                    + "，已回退为 " + fallback.name());
            return fallback;
        }
    }

    /**
     * 解析暂停连按判定窗口（2.0.1 抽为静态方法以便对旧配置做兼容性单测）。
     * 新键 pause-click-window-ms 优先，缺省时回退旧键 pause-double-click-ms。
     * 数值显式解析（Number 或数字字符串均可），兼容旧配置带引号的写法。
     */
    static long resolvePauseClickWindowMs(FileConfiguration config) {
        return Math.max(200, compatLong(config, "settings.pause-click-window-ms",
                compatLong(config, "settings.pause-double-click-ms", 700)));
    }

    /**
     * 宽松读取 long：支持数字与数字字符串（getLong 不会转换字符串值，旧配置
     * 中带引号的 "700" 会被静默回退为默认值，2.0.1 修复）。
     */
    static long compatLong(ConfigurationSection config, String path, long def) {
        Object value = config.get(path);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                // 非数字字符串走默认值
            }
        }
        return def;
    }

    /** 2.4.0：同 compatLong，但返回 int；兼容旧配置中带引号的数字。 */
    static int compatInt(ConfigurationSection config, String path, int def) {
        long value = compatLong(config, path, def);
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE
                : value < Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) value;
    }

    public ExamConfig getExam(String id) {
        return id == null ? null : exams.get(id.toLowerCase(Locale.ROOT));
    }

    /**
     * 已解析的命名怪物池（键为小写池名）。
     */
    public Map<String, MobPool> getMobPools() {
        return mobPools;
    }

    /**
     * 解析正整数列表（如提醒阈值），按降序排列；非法或为空时使用默认值。
     *
     * @param maxValue 允许的最大值（如低血量百分比不超过 100）
     */
    private List<Integer> parseSortedIntList(FileConfiguration c, String path,
                                             List<Integer> def, int maxValue) {
        List<Integer> out = new ArrayList<>();
        List<?> raw = c.getList(path);
        if (raw != null) {
            for (Object o : raw) {
                try {
                    int v = (int) Math.round(Double.parseDouble(String.valueOf(o)));
                    if (v > 0) {
                        out.add(Math.min(maxValue, v));
                    }
                } catch (NumberFormatException ignored) {
                    // 忽略非法项
                }
            }
        }
        if (out.isEmpty()) {
            out = new ArrayList<>(def);
        }
        out.sort(Comparator.reverseOrder());
        return out;
    }

    public Collection<ExamConfig> getExams() {
        return exams.values();
    }

    public boolean isDebug() {
        return debug;
    }

    public List<String> getAllowedCommandsDuringExam() {
        return allowedCommandsDuringExam;
    }

    public ChallengeConfig getChallengeConfig() {
        return challenges;
    }

    public String getVoucherCommand() {
        return voucherCommand;
    }

    public int getLeaderboardSize() {
        return leaderboardSize;
    }

    public int getLogCapacity() {
        return logCapacity;
    }

    /** 2.3.3：data.yml 定时批量落盘间隔（秒，已夹取到 5~600）。 */
    public int getDataSaveIntervalSeconds() {
        return dataSaveIntervalSeconds;
    }

    /**
     * 已解析的全局配置（2.0：供 SimSettings 等 2.0 模块在 reload 时复用同一份解析结果）。
     */
    public FileConfiguration getConfig() {
        return config;
    }

    public boolean isHideClosedInList() {
        return hideClosedInList;
    }

    public double getVoidY() {
        return voidY;
    }

    public boolean isPauseEnabled() {
        return pauseEnabled;
    }

    public String getPauseKey() {
        return pauseKey;
    }

    public int getPauseClicksRequired() {
        return pauseClicksRequired;
    }

    public int getPauseDurationSeconds() {
        return pauseDurationSeconds;
    }

    public int getMaxPauses() {
        return maxPauses;
    }

    public long getPauseDoubleClickMs() {
        return pauseDoubleClickMs;
    }

    public List<Integer> getTimeWarningAt() {
        return timeWarningAt;
    }

    public int getPauseWarningAt() {
        return pauseWarningAt;
    }

    public List<Integer> getLowHealthWarningAt() {
        return lowHealthWarningAt;
    }

    public int getPrepTimeSeconds() {
        return prepTimeSeconds;
    }

    public boolean isExamNotificationEnabled() {
        return examNotificationEnabled;
    }

    public boolean isNotificationSoundEnabled() {
        return notificationSoundEnabled;
    }

    public Sound getNotificationOpenSound() {
        return notificationOpenSound;
    }

    public Sound getNotificationCloseSound() {
        return notificationCloseSound;
    }

    public float getNotificationSoundVolume() {
        return notificationSoundVolume;
    }

    public float getNotificationSoundPitch() {
        return notificationSoundPitch;
    }

    /** 2.4.0 全局设置（缺省值可直接从 V240Settings.DEFAULTS 读取）。 */
    public V240Settings getV240() {
        return v240;
    }

    /** 2.4.1 第三方插件兼容设置（缺省值可直接从 V241Settings.DEFAULTS 读取）。 */
    public V241Settings getV241() {
        return v241;
    }

    // ---------------- 消息工具 ----------------

    public String getMessage(String key) {
        String value = messages.getString(key);
        return value == null ? key : value;
    }

    public String getPrefix() {
        return ChatColor.translateAlternateColorCodes('&', getMessage("prefix"));
    }

    /**
     * 先替换占位符 {key}，再翻译 & 颜色代码。
     */
    public String format(String key, Map<String, String> placeholders) {
        String text = getMessage(key);
        if (placeholders != null) {
            for (Map.Entry<String, String> e : placeholders.entrySet()) {
                text = text.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
            }
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public void send(CommandSender target, String key) {
        send(target, key, null);
    }

    public void send(CommandSender target, String key, Map<String, String> placeholders) {
        target.sendMessage(getPrefix() + format(key, placeholders));
    }

    /**
     * 2.4.0：发送带可点击按钮的聊天消息（Paper 自带 Adventure，无新依赖）。
     * 点击执行命令，悬停显示命令本身。
     */
    public void sendClickable(Player target, String key, Map<String, String> placeholders, String command) {
        if (target == null || command == null) {
            return;
        }
        Component text = LegacyComponentSerializer.legacyAmpersand()
                .deserialize(getPrefix() + format(key, placeholders))
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(LegacyComponentSerializer.legacyAmpersand()
                        .deserialize("&a点击执行 &f" + command)));
        target.sendMessage(text);
    }
}
