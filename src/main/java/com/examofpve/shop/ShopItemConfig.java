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
 * </pre>
 */
public class ShopItemConfig {

    private final String id;
    private final String displayName;
    private final long price;
    private final int minAmount;
    private final int maxAmount;
    private final List<String> commands;

    public ShopItemConfig(String id, String displayName, long price,
                          int minAmount, int maxAmount, List<String> commands) {
        this.id = id;
        this.displayName = displayName == null || displayName.isBlank() ? id : displayName;
        this.price = Math.max(0, price);
        this.minAmount = Math.max(1, minAmount);
        this.maxAmount = Math.max(this.minAmount, maxAmount);
        this.commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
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
        return new ShopItemConfig(
                id,
                s.getString("display-name", id),
                price,
                s.getInt("min-amount", 1),
                s.getInt("max-amount", 64),
                commands
        );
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
}
