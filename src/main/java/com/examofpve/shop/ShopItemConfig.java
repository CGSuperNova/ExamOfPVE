package com.examofpve.shop;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个商城商品配置（shop.yml 的 items.&lt;id&gt; 节）。
 *
 * <pre>
 * items:
 *   netherite_ingot:
 *     display-name: "下界合金锭"
 *     price: 20              # 单价（怪物币）
 *     min-amount: 1          # 单次最少购买数量（默认 1）
 *     max-amount: 64         # 单次最多购买数量（默认 64）
 *     commands:              # 发货命令（控制台执行；%player% / %amount% / %total%）
 *       - "give %player% netherite_ingot %amount%"
 *     buy-limit:             # 可选：周期购买上限（2.2 新增）
 *       amount: 64           # 每个周期最多可购总量
 *       period: weekly       # daily / weekly / monthly / total（默认 weekly）
 * </pre>
 */
public class ShopItemConfig {

    private final String id;
    private final String displayName;
    private final long price;
    private final int minAmount;
    private final int maxAmount;
    private final List<String> commands;
    /** 周期购买上限总量；0 表示无上限。 */
    private final long limitAmount;
    /** 周期类型；无上限时为 null。 */
    private final ShopLimitPeriod limitPeriod;

    public ShopItemConfig(String id, String displayName, long price,
                          int minAmount, int maxAmount, List<String> commands) {
        this(id, displayName, price, minAmount, maxAmount, commands, 0, null);
    }

    public ShopItemConfig(String id, String displayName, long price,
                          int minAmount, int maxAmount, List<String> commands,
                          long limitAmount, ShopLimitPeriod limitPeriod) {
        this.id = id;
        this.displayName = displayName == null || displayName.isBlank() ? id : displayName;
        this.price = Math.max(0, price);
        this.minAmount = Math.max(1, minAmount);
        this.maxAmount = Math.max(this.minAmount, maxAmount);
        this.commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
        if (limitAmount > 0 && limitPeriod != null) {
            this.limitAmount = limitAmount;
            this.limitPeriod = limitPeriod;
        } else {
            this.limitAmount = 0;
            this.limitPeriod = null;
        }
    }

    /**
     * 解析商品；非法（无有效发货命令或价格为负）返回 null。
     */
    public static ShopItemConfig parse(String id, ConfigurationSection s) {
        if (s == null) {
            return null;
        }
        long price = s.getLong("price", -1);
        if (price < 0) {
            return null;
        }
        List<String> commands = new ArrayList<>();
        for (String cmd : s.getStringList("commands")) {
            if (cmd != null && !cmd.isBlank()) {
                commands.add(cmd.trim());
            }
        }
        if (commands.isEmpty()) {
            return null; // 没有发货命令的商品视为无效配置
        }
        ShopItemConfig item = new ShopItemConfig(
                id,
                s.getString("display-name", id),
                price,
                s.getInt("min-amount", 1),
                s.getInt("max-amount", 64),
                commands,
                parseLimitAmount(s),
                parseLimitPeriod(s)
        );
        return item;
    }

    /**
     * 解析 buy-limit.amount（2.2）；未配置或非法返回 0（无上限）。
     */
    private static long parseLimitAmount(ConfigurationSection s) {
        ConfigurationSection limit = s.getConfigurationSection("buy-limit");
        if (limit == null) {
            return 0;
        }
        long amount = limit.getLong("amount", 0);
        return amount > 0 ? amount : 0;
    }

    /**
     * 解析 buy-limit.period（2.2）；默认 weekly，非法值回退 weekly。
     */
    private static ShopLimitPeriod parseLimitPeriod(ConfigurationSection s) {
        ConfigurationSection limit = s.getConfigurationSection("buy-limit");
        if (limit == null) {
            return null;
        }
        ShopLimitPeriod period = ShopPeriod.parse(limit.getString("period"));
        return period == null ? ShopLimitPeriod.WEEKLY : period;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public long getPrice() {
        return price;
    }

    public int getMinAmount() {
        return minAmount;
    }

    public int getMaxAmount() {
        return maxAmount;
    }

    public List<String> getCommands() {
        return commands;
    }

    /**
     * 是否配置了周期购买上限（2.2）。
     */
    public boolean hasBuyLimit() {
        return limitAmount > 0;
    }

    /** 周期上限总量；无上限时为 0。 */
    public long getLimitAmount() {
        return limitAmount;
    }

    /** 周期类型；无上限时为 null。 */
    public ShopLimitPeriod getLimitPeriod() {
        return limitPeriod;
    }
}
