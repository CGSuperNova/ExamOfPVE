package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 挑战类型与奖励倍率（全局配置，可在 config.yml 的 challenges 节覆盖默认倍率）。
 * 多个挑战的倍率相乘叠加，例如两个 x1.2 叠加为 x1.44。
 */
public class ChallengeConfig {

    public static final String HALF_HEALTH = "half-health";             // 生命值减半 x1.4
    public static final String DOUBLE_MOBS = "double-mobs";             // 怪物数量x2 x1.7
    public static final String NO_NATURAL_REGEN = "no-natural-regen";   // 禁止自然回血 x1.7
    public static final String NO_REGEN = "no-regen";                   // 禁止任意形式回血 x3.2
    public static final String NO_VANILLA_TOOLS = "no-vanilla-tools";   // 禁用原版辅助道具 x1.5
    public static final String HALF_TIME = "half-time";                 // 考核时间减半 x2
    public static final String NO_WEAPON = "no-weapon";                 // 禁用武器（剑/斧/重锤/矛） x2
    public static final String LEGACY_NO_SWORD_AXE = "no-sword-axe";    // 旧 ID，仅用于配置/数据迁移
    public static final String NO_ARMOR = "no-armor";                   // 不允许穿戴护甲 x5

    private final Map<String, Double> multipliers = new LinkedHashMap<>();
    /** 2.3.4：挑战显示名（中文），缺省回退到内置默认名。 */
    private final Map<String, String> displayNames = new LinkedHashMap<>();

    public ChallengeConfig() {
        resetDefaults();
    }

    /**
     * 将旧挑战 ID 统一为新 ID；未知 ID 仅做小写处理。
     */
    public static String canonicalId(String id) {
        if (id == null) {
            return null;
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        return normalized.equals(LEGACY_NO_SWORD_AXE) ? NO_WEAPON : normalized;
    }

    /** 2.3.4：内置中文默认名（无配置 name 时显示），与 messages.yml 中同名键一致。 */
    public static String defaultDisplayName(String id) {
        String canonical = canonicalId(id);
        if (canonical == null) {
            return id;
        }
        return switch (canonical) {
            case HALF_HEALTH -> "生命值减半";
            case DOUBLE_MOBS -> "怪物数量x2";
            case NO_NATURAL_REGEN -> "禁止自然回血";
            case NO_REGEN -> "禁止任意形式回血";
            case NO_VANILLA_TOOLS -> "禁用原版辅助道具";
            case HALF_TIME -> "考核时间减半";
            case NO_WEAPON -> "禁用武器（剑/斧/重锤/矛）";
            case NO_ARMOR -> "不允许穿戴护甲";
            default -> id;
        };
    }

    private void resetDefaults() {
        multipliers.clear();
        displayNames.clear();
        multipliers.put(HALF_HEALTH, 1.4);
        multipliers.put(DOUBLE_MOBS, 1.7);
        multipliers.put(NO_NATURAL_REGEN, 1.7);
        multipliers.put(NO_REGEN, 3.2);
        multipliers.put(NO_VANILLA_TOOLS, 1.5);
        multipliers.put(HALF_TIME, 2.0);
        multipliers.put(NO_WEAPON, 2.0);
        multipliers.put(NO_ARMOR, 5.0);
        for (String id : multipliers.keySet()) {
            displayNames.put(id, defaultDisplayName(id));
        }
    }

    /**
     * 从配置节覆盖默认倍率与显示名（只读正值项）。
     * 每次加载先恢复默认值，确保 reload 后已删除的挑战不会残留旧倍率。
     * 旧的 no-sword-axe 会自动迁移为 no-weapon；若两者同时存在，以 no-weapon 为准。
     *
     * <p>2.3.4 兼容两种写法：
     * <pre>
     *   half-health: 1.4                              # 旧：纯倍率数字，名称取内置中文
     *   half-health: {multiplier: 1.4, name: "生命减半"}  # 新：倍率 + 自定义中文名
     * </pre>
     */
    public void load(ConfigurationSection section) {
        resetDefaults();
        if (section == null) {
            return;
        }
        boolean hasNewWeaponId = section.isSet(NO_WEAPON);
        for (String key : section.getKeys(false)) {
            if (hasNewWeaponId && key.equalsIgnoreCase(LEGACY_NO_SWORD_AXE)) {
                continue;
            }
            String canonical = canonicalId(key);
            if (canonical == null) {
                continue;
            }
            ConfigurationSection child = section.getConfigurationSection(key);
            double value;
            String name = null;
            if (child != null) {
                // 新格式：{multiplier: x, name: "..."}
                value = child.getDouble("multiplier", 0.0);
                String configuredName = child.getString("name");
                if (configuredName != null && !configuredName.isBlank()) {
                    name = configuredName.trim();
                }
            } else {
                // 旧格式：纯数字倍率
                value = section.getDouble(key, 0.0);
            }
            if (value > 0) {
                multipliers.put(canonical, value);
                displayNames.put(canonical, name == null ? defaultDisplayName(canonical) : name);
            }
        }
    }

    public boolean exists(String id) {
        String canonical = canonicalId(id);
        return canonical != null && multipliers.containsKey(canonical);
    }

    public double getMultiplier(String id) {
        String canonical = canonicalId(id);
        return canonical == null ? 1.0 : multipliers.getOrDefault(canonical, 1.0);
    }

    /**
     * 计算一组已选择挑战的最终倍率（多个挑战相乘）。
     * 空集合或未知 ID 按 1.0 处理。
     */
    public double calculateMultiplier(Iterable<String> ids) {
        double result = 1.0;
        if (ids != null) {
            for (String id : ids) {
                result *= getMultiplier(id);
            }
        }
        return result;
    }

    public Map<String, Double> getMultipliers() {
        return multipliers;
    }

    /**
     * 2.3.4：挑战的显示名（中文）。优先配置里的 name，其次内置中文默认名，
     * 未知 ID 回退为传入的原值。
     */
    public String getDisplayName(String id) {
        String canonical = canonicalId(id);
        if (canonical == null) {
            return id;
        }
        return displayNames.getOrDefault(canonical, defaultDisplayName(canonical));
    }
}
