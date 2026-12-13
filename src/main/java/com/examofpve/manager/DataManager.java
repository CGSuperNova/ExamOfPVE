package com.examofpve.manager;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ChallengeConfig;
import com.examofpve.session.PendingEffects;
import com.examofpve.util.DirtyFlag;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 持久化数据（data.yml）：
 * <ul>
 *   <li>排行榜（每场考核最快通过的前 10 名）</li>
 *   <li>玩家统计（参加次数 / 成功次数 / 最佳时间）</li>
 *   <li>玩家的挑战选择</li>
 * </ul>
 */
public class DataManager {

    private final ExamOfPVEPlugin plugin;
    private File file;
    private YamlConfiguration data;
    /** 排行榜容量（settings.leaderboard-size，10~50）。 */
    private int leaderboardSize = 10;
    /** 每玩家每考核的考核日志条数（settings.log-capacity）。 */
    private int logCapacity = 20;
    /** 2.3.3：未落盘变更标记。写盘由定时批量任务 / 关闭钩子统一触发。 */
    private final DirtyFlag dirty = new DirtyFlag();

    public DataManager(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        // 重载会重新从磁盘读入 data.yml，先把尚未落盘的变更写回，避免丢失
        flush();
        file = new File(plugin.getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(file);
        // 同步全局容量设置（ConfigManager 在 onEnable / /exam reload 中先于本方法完成解析）
        if (plugin.getConfigManager() != null) {
            this.leaderboardSize = Math.max(10, Math.min(50, plugin.getConfigManager().getLeaderboardSize()));
            this.logCapacity = Math.max(5, Math.min(100, plugin.getConfigManager().getLogCapacity()));
        }
        if (!file.exists()) {
            save(); // 首次创建文件：直接落盘，标记无争议
        }
        dirty.clear(); // 刚从磁盘读入，视为干净状态
    }

    /**
     * 2.3.3：标记数据已变更，由定时批量落盘统一写回，不再每次变更都同步写盘。
     * 所有数据修改方法调用本方法替代旧的 save()。
     */
    public void markDirty() {
        dirty.mark();
    }

    /**
     * 2.3.3：把未落盘的变更写回 data.yml。仅在有脏标记时实际写盘。
     * 写失败时保留脏标记，下一个周期自动重试。
     *
     * @return 本次是否实际写入了磁盘
     */
    public boolean flush() {
        if (!dirty.consume()) {
            return false;
        }
        try {
            data.save(file);
            return true;
        } catch (Exception e) {
            dirty.mark(); // 写失败，保留标记以便下个周期重试
            plugin.getLogger().warning("保存 data.yml 失败：" + e.getMessage());
            return false;
        }
    }

    /**
     * 立即写盘（不受脏标记约束）。仅用于首次创建文件等少数场景。
     */
    public void save() {
        try {
            data.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("保存 data.yml 失败：" + e.getMessage());
        }
    }

    // ---------------- 挑战选择 ----------------

    public Set<String> getSelectedChallenges(UUID playerId) {
        Set<String> result = new HashSet<>();
        for (String id : data.getStringList("challenges." + playerId)) {
            if (id != null && !id.isBlank()) {
                result.add(ChallengeConfig.canonicalId(id));
            }
        }
        return result;
    }

    public void setChallenge(UUID playerId, String id, boolean enabled) {
        String canonical = ChallengeConfig.canonicalId(id);
        if (canonical == null) {
            return;
        }
        String path = "challenges." + playerId;
        List<String> list = new ArrayList<>(data.getStringList(path));
        // 同时清理旧 ID，避免 no-sword-axe 与 no-weapon 并存
        list.removeIf(existing -> canonical.equals(ChallengeConfig.canonicalId(existing)));
        if (enabled) {
            list.add(canonical);
        }
        data.set(path, list);
        markDirty();
    }

    // ---------------- 个人设置 ----------------

    /**
     * 读取布尔型个人设置；不存在时返回默认值。
     */
    public boolean getBooleanSetting(UUID playerId, String key, boolean defaultValue) {
        return data.getBoolean("player-settings." + playerId + "." + key, defaultValue);
    }

    public void setBooleanSetting(UUID playerId, String key, boolean value) {
        data.set("player-settings." + playerId + "." + key, value);
        markDirty();
    }

    /**
     * 剩余怪物高亮：默认开启。
     */
    public boolean isMobGlowEnabled(UUID playerId) {
        return getBooleanSetting(playerId, "mob-glow", true);
    }

    public void setMobGlowEnabled(UUID playerId, boolean enabled) {
        setBooleanSetting(playerId, "mob-glow", enabled);
    }

    // ---------------- 玩家统计 ----------------

    public static class ExamStats {
        public int plays;
        public int wins;
        public double bestTime; // 秒，0 表示暂无
        public long coinEarned; // 累计通关获得怪物币（2.0）
    }

    /**
     * 记录玩家在某考核累计获得的怪物币（2.0；模拟考核不会调用本方法）。
     */
    public void recordCoinEarned(UUID playerId, String examId, long amount) {
        if (amount <= 0) {
            return;
        }
        String path = "stats." + playerId + "." + examId + ".coin-earned";
        data.set(path, data.getLong(path, 0) + amount);
        markDirty();
    }

    public ExamStats getStats(UUID playerId, String examId) {
        ExamStats stats = new ExamStats();
        String path = "stats." + playerId + "." + examId;
        stats.plays = data.getInt(path + ".plays", 0);
        stats.wins = data.getInt(path + ".wins", 0);
        stats.bestTime = data.getDouble(path + ".best-time", 0.0);
        stats.coinEarned = data.getLong(path + ".coin-earned", 0);
        return stats;
    }

    /**
     * 记录一次考核结果（无论成功失败均计入参加次数）。
     *
     * @return 是否首次通过该考核
     */
    public boolean recordAttempt(UUID playerId, String playerName, String examId,
                                 boolean success, double timeSeconds) {
        String path = "stats." + playerId + "." + examId;
        int plays = data.getInt(path + ".plays", 0) + 1;
        data.set(path + ".plays", plays);

        boolean firstWin = false;
        if (success) {
            int wins = data.getInt(path + ".wins", 0) + 1;
            data.set(path + ".wins", wins);
            firstWin = wins == 1;

            double best = data.getDouble(path + ".best-time", 0.0);
            if (best <= 0 || timeSeconds < best) {
                best = timeSeconds;
                data.set(path + ".best-time", best);
            }
            updateLeaderboard(playerId, playerName, examId, best);
        }
        markDirty();
        return firstWin;
    }

    /**
     * 玩家在全部考核中的总通关数（2.0，PAPI total_wins / 悬浮字用）。
     */
    public long getTotalWins(UUID playerId) {
        String base = "stats." + playerId;
        ConfigurationSection section = data.getConfigurationSection(base);
        if (section == null) {
            return 0;
        }
        long total = 0;
        for (String examId : section.getKeys(false)) {
            total += section.getLong(examId + ".wins", 0);
        }
        return total;
    }

    // ---------------- 怪物币账本（2.1：内置，不再依赖 CMI） ----------------

    /**
     * 怪物币余额（data.yml 的 coins.&lt;uuid&gt; 节）。
     * 账本操作全部在主线程执行（命令/事件回调），单线程下 check-then-set 天然原子。
     */
    public long getCoin(UUID playerId) {
        return data.getLong("coins." + playerId, 0);
    }

    /**
     * 增加怪物币（amount 必须为正；奖励发放用）。
     */
    public void addCoin(UUID playerId, long amount) {
        if (amount <= 0) {
            return;
        }
        String path = "coins." + playerId;
        data.set(path, data.getLong(path, 0) + amount);
        markDirty();
    }

    /**
     * 直接设置怪物币余额（管理命令用；负数视为 0）。
     */
    public void setCoin(UUID playerId, long amount) {
        data.set("coins." + playerId, Math.max(0, amount));
        markDirty();
    }

    /**
     * 扣除怪物币；余额不足时不做任何修改并返回 false（购买扣款用）。
     */
    public boolean tryDeductCoin(UUID playerId, long amount) {
        if (amount <= 0) {
            return false;
        }
        String path = "coins." + playerId;
        long balance = data.getLong(path, 0);
        if (balance < amount) {
            return false;
        }
        data.set(path, balance - amount);
        markDirty();
        return true;
    }

    /**
     * 玩家在全部考核中累计获得的怪物币（历史统计，悬浮字用）。
     */
    public long getTotalCoinEarned(UUID playerId) {
        String base = "stats." + playerId;
        ConfigurationSection section = data.getConfigurationSection(base);
        if (section == null) {
            return 0;
        }
        long total = 0;
        for (String examId : section.getKeys(false)) {
            total += section.getLong(examId + ".coin-earned", 0);
        }
        return total;
    }

    // ---------------- 考核冷却（2.4：持久化，重启不绕过） ----------------

    private static String cooldownPath(String type, UUID playerId) {
        String safeType = "sim".equals(type) ? "sim" : "formal";
        return "cooldowns." + safeType + "." + playerId;
    }

    public long getCooldownEnd(String type, UUID playerId) {
        return data.getLong(cooldownPath(type, playerId), 0L);
    }

    /** 写入冷却到期时间（epoch millis）；走脏标记，由定时批量落盘统一写回。 */
    public void setCooldownEnd(String type, UUID playerId, long untilMillis) {
        data.set(cooldownPath(type, playerId), untilMillis);
        markDirty();
    }

    public void clearCooldownEnd(String type, UUID playerId) {
        data.set(cooldownPath(type, playerId), null);
        markDirty();
    }

    /** 启动时载入某类冷却（UUID 字符串 → 到期时间）。非法条目直接忽略。 */
    public Map<String, Long> loadCooldowns(String type) {
        Map<String, Long> result = new LinkedHashMap<>();
        String safeType = "sim".equals(type) ? "sim" : "formal";
        ConfigurationSection section = data.getConfigurationSection("cooldowns." + safeType);
        if (section == null) {
            return result;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID.fromString(key); // 校验，防止脏键导致 CooldownManager 启动时抛错
                result.put(key, section.getLong(key, 0L));
            } catch (IllegalArgumentException ignored) {
                // 忽略非法 UUID 条目
            }
        }
        return result;
    }

    // ---------------- 商城周期购买统计（2.2） ----------------

    /**
     * 玩家在指定统计周期内购买某商品的总量。
     * 键结构：shop-purchases.&lt;uuid&gt;.&lt;itemId&gt;.&lt;periodId&gt;，
     * periodId 由 ShopPeriod 生成（如 d-2026-12-03 / w-2026-W49 / total），周期切换后旧键自然失效。
     */
    public long getPeriodBought(UUID playerId, String itemId, String periodId) {
        return data.getLong("shop-purchases." + playerId + "." + itemId + "." + periodId, 0);
    }

    /**
     * 记录一次成功购买的周期累计（购买成功后调用）。
     * 同时清理该商品已过期的周期键，避免 data.yml 无限膨胀。
     */
    public void recordPurchase(UUID playerId, String itemId, String periodId, int amount) {
        String base = "shop-purchases." + playerId + "." + itemId;
        long current = data.getLong(base + "." + periodId, 0);
        data.set(base + "." + periodId, current + amount);
        // 清理除当前周期外的所有旧周期键（TOTAL 周期的键就是 "total" 自身，不受影响）
        ConfigurationSection itemSection = data.getConfigurationSection(base);
        if (itemSection != null) {
            for (String key : new ArrayList<>(itemSection.getKeys(false))) {
                if (!key.equals(periodId)) {
                    itemSection.set(key, null);
                }
            }
        }
        markDirty();
    }

    // ---------------- 排行榜 ----------------

    private void updateLeaderboard(UUID playerId, String playerName, String examId, double time) {
        String path = "leaderboards." + examId;
        List<Map<?, ?>> list = new ArrayList<>(data.getMapList(path));
        String uuid = playerId.toString();

        list.removeIf(m -> uuid.equals(String.valueOf(m.get("uuid"))));

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("uuid", uuid);
        entry.put("name", playerName);
        entry.put("time", time);
        list.add(entry);

        list.sort((a, b) -> Double.compare(toDouble(a.get("time")), toDouble(b.get("time"))));
        if (list.size() > leaderboardSize) {
            list = new ArrayList<>(list.subList(0, leaderboardSize));
        }
        data.set(path, list);
    }

    public record LeaderboardEntry(String name, String uuid, double timeSeconds) {
    }

    /**
     * 排行榜（已按完成时间升序，最快在前）。
     */
    public List<LeaderboardEntry> getLeaderboard(String examId) {
        List<LeaderboardEntry> result = new ArrayList<>();
        for (Map<?, ?> m : data.getMapList("leaderboards." + examId)) {
            result.add(new LeaderboardEntry(
                    String.valueOf(m.get("name")),
                    String.valueOf(m.get("uuid")),
                    toDouble(m.get("time"))
            ));
        }
        return result;
    }

    private static double toDouble(Object o) {
        try {
            return o == null ? 0.0 : Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    // ---------------- 考核日志（每玩家每考核最近 20 条） ----------------

    private static final java.time.format.DateTimeFormatter LOG_FORMAT =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public record ExamLog(String time, String result, double duration, int challenges,
                          double multiplier, int pauses) {
    }

    /**
     * 记录一次考核情况（最新的在最前，最多保留 20 条）。
     */
    public void recordLog(UUID playerId, String examId, String result,
                          double durationSeconds, int challenges, double multiplier, int pauses) {
        String path = "logs." + playerId + "." + examId;
        List<Map<?, ?>> list = new ArrayList<>(data.getMapList(path));

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("time", java.time.LocalDateTime.now().format(LOG_FORMAT));
        entry.put("result", result);
        entry.put("duration", durationSeconds);
        entry.put("challenges", challenges);
        entry.put("multiplier", multiplier);
        entry.put("pauses", pauses);
        list.add(0, entry);
        while (list.size() > logCapacity) {
            list.remove(list.size() - 1);
        }
        data.set(path, list);
        markDirty();
    }

    /**
     * 某玩家在某考核的最近考核记录（最新的在前）。
     */
    public List<ExamLog> getLogs(UUID playerId, String examId) {
        List<ExamLog> result = new ArrayList<>();
        for (Map<?, ?> m : data.getMapList("logs." + playerId + "." + examId)) {
            result.add(new ExamLog(
                    String.valueOf(m.get("time")),
                    String.valueOf(m.get("result")),
                    toDouble(m.get("duration")),
                    (int) toDouble(m.get("challenges")),
                    toDouble(m.get("multiplier")),
                    (int) toDouble(m.get("pauses"))
            ));
        }
        return result;
    }

    // ---------------- 退出时尚未还原的考核效果 ----------------

    /**
     * 将玩家退出考核时未能立即还原的效果（护甲 / 游戏模式 / 生命上限 / 飞行权限）
     * 持久化到 data.yml，待其下次进入服务器时补做。
     */
    public void savePendingEffects(UUID playerId, PendingEffects effects) {
        if (effects == null || effects.isEmpty()) {
            return;
        }
        String base = "pending-effects." + playerId;
        data.set(base, null);

        if (effects.armor() != null) {
            List<String> encoded = new ArrayList<>();
            boolean armorValid = true;
            for (ItemStack item : effects.armor()) {
                if (item == null) {
                    encoded.add("");
                    continue;
                }
                try {
                    encoded.add(Base64.getEncoder().encodeToString(item.serializeAsBytes()));
                } catch (RuntimeException e) {
                    armorValid = false;
                    plugin.getLogger().warning("保存退出前护甲失败：" + e.getMessage());
                    break;
                }
            }
            if (armorValid) {
                data.set(base + ".armor", encoded);
            } else {
                plugin.getLogger().warning("护甲数据无法完整序列化，已跳过护甲补偿（避免覆盖已还原的装备）。");
            }
        }
        if (effects.gameMode() != null) {
            data.set(base + ".game-mode", effects.gameMode().name());
        }
        if (effects.maxHealth() != null) {
            data.set(base + ".max-health", effects.maxHealth());
        }
        if (effects.allowFlight() != null) {
            data.set(base + ".allow-flight", effects.allowFlight());
        }
        data.set(base + ".saved-at", System.currentTimeMillis());
        markDirty();
    }

    /**
     * 读取并清除玩家待恢复的效果；没有记录时返回 null。
     */
    public PendingEffects consumePendingEffects(UUID playerId) {
        String base = "pending-effects." + playerId;
        if (!data.isConfigurationSection(base)) {
            return null;
        }

        ItemStack[] armor = null;
        if (data.isSet(base + ".armor")) {
            List<String> encoded = data.getStringList(base + ".armor");
            // 护甲恒为 4 个槽位；损坏/旧数据也不会导致 setArmorContents 抛错
            ItemStack[] decoded = new ItemStack[4];
            boolean armorValid = true;
            for (int i = 0; i < Math.min(encoded.size(), decoded.length); i++) {
                String value = encoded.get(i);
                if (value == null || value.isBlank()) {
                    continue;
                }
                try {
                    decoded[i] = ItemStack.deserializeBytes(Base64.getDecoder().decode(value));
                } catch (RuntimeException e) {
                    armorValid = false;
                    plugin.getLogger().warning("恢复退出前护甲失败：" + e.getMessage());
                    break;
                }
            }
            if (armorValid) {
                armor = decoded;
            } else {
                plugin.getLogger().warning("护甲数据不完整，已跳过护甲补偿。");
            }
        }

        GameMode gameMode = null;
        String gameModeName = data.getString(base + ".game-mode");
        if (gameModeName != null) {
            try {
                gameMode = GameMode.valueOf(gameModeName);
            } catch (IllegalArgumentException ignored) {
                // 非法游戏模式直接跳过
            }
        }
        Double maxHealth = data.isSet(base + ".max-health")
                ? data.getDouble(base + ".max-health") : null;
        Boolean allowFlight = data.isSet(base + ".allow-flight")
                ? data.getBoolean(base + ".allow-flight") : null;

        data.set(base, null);
        markDirty();
        return new PendingEffects(armor, gameMode, maxHealth, allowFlight);
    }
}
