package com.examofpve.shop;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 单个商城商品配置（shop.yml 的 items.&lt;id&gt; 节）。
 *
 * <p>支持原版物品与任意特殊物品（2.3 结构）：</p>
 *
 * <pre>
 * items:
 *   netherite_ingot:                  # 商品注册名称（购买命令用的 ID）
 *     material: NETHERITE_INGOT       # 购买的物品；特殊物品可填 AIR（或省略），纯命令发货
 *     price: 20                       # 单价（怪物币）
 *     min-amount: 1                   # 单次最少购买数量（默认 1）
 *     max-amount: 64                  # 单次最多购买数量（默认 64）
 *     buy-limit:                      # 可选：周期购买上限（2.2 新增）
 *       amount: 64
 *       period: weekly                # daily / weekly / monthly / total
 *     commands:                       # 可选：发货命令（控制台执行，支持多条；
 *       - "give %player% netherite_ingot %amount%"   #  %player% / %amount% / %total%）
 * </pre>
 *
 * <p>发货规则：{@code commands} 非空时逐条由控制台执行（可发 MythicMobs /
 * ItemsAdder 等任意插件物品）；否则若 {@code material} 为有效非 AIR 材质，
 * 由插件直接把 {@code material × 数量} 发放进背包（背包满则掉落原地）。
 * 两者皆缺的商品视为无效配置。</p>
 */
public class ShopItemConfig {

    private final String id;
    private final String displayName;
    /** 购买的原版材质；AIR / 未配置（特殊物品）为 null。 */
    private final Material material;
    private final long price;
    private final int minAmount;
    private final int maxAmount;
    private final List<String> commands;
    /** 周期购买上限总量；0 表示无上限。 */
    private final long limitAmount;
    /** 周期类型；无上限时为 null。 */
    private final ShopLimitPeriod limitPeriod;

    public ShopItemConfig(String id, String displayName, Material material, long price,
                          int minAmount, int maxAmount, List<String> commands) {
        this(id, displayName, material, price, minAmount, maxAmount, commands, 0, null);
    }

    public ShopItemConfig(String id, String displayName, Material material, long price,
                          int minAmount, int maxAmount, List<String> commands,
                          long limitAmount, ShopLimitPeriod limitPeriod) {
        this.id = id;
        this.displayName = displayName == null || displayName.isBlank() ? id : displayName;
        this.material = (material == Material.AIR) ? null : material;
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
     * 解析商品；非法（价格缺失/为负，或既无发货命令也无有效材质）返回 null。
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
        Material material = parseMaterial(s.getString("material"));
        // 有效性：有命令（可发任意特殊物品）或材质可直发（原版物品），二选一即可
        if (commands.isEmpty() && material == null) {
            return null;
        }
        return new ShopItemConfig(
                id,
                s.getString("display-name", id),
                material,
                price,
                s.getInt("min-amount", 1),
                s.getInt("max-amount", 64),
                commands,
                parseLimitAmount(s),
                parseLimitPeriod(s)
        );
    }

    /**
     * 解析 material 字段（2.3）；"air" / 未配置 / 非法材质名返回 null。
     * 非法材质名时由调用方打日志提示（此处静默回退为纯命令发货）。
     */
    private static Material parseMaterial(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String name = raw.trim().toUpperCase(Locale.ROOT);
        if (name.equals("AIR")) {
            return null;
        }
        return Material.matchMaterial(name);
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

    /** 购买的原版材质；AIR / 未配置（特殊物品）为 null。 */
    public Material getMaterial() {
        return material;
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
