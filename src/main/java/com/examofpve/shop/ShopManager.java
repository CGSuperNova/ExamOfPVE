package com.examofpve.shop;

import com.examofpve.ExamOfPVEPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 怪物币商城（2.1 原生）：商品配置加载 + 购买业务逻辑。
 *
 * <p>核心业务全部在本插件内完成：价格校验（服务端单价 × 数量）、
 * 余额检查（内置账本）、扣款、发货命令、结果提示。TrMenu 等 GUI
 * 只需调用 {@code /exam shop buy <id> <amount>} 并读取
 * {@code %examofpve_coin%} 展示余额，不承载任何业务逻辑。</p>
 */
public class ShopManager {

    private final ExamOfPVEPlugin plugin;
    private final Map<String, ShopItemConfig> items = new LinkedHashMap<>();

    public ShopManager(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    /** 加载 / 重载 shop.yml。 */
    public void reload() {
        File file = new File(plugin.getDataFolder(), "shop.yml");
        if (!file.exists()) {
            try {
                plugin.saveResource("shop.yml", false);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("缺少内置 shop.yml，商城将保持为空。");
                items.clear();
                return;
            }
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        items.clear();
        var section = yml.getConfigurationSection("items");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ShopItemConfig item = ShopItemConfig.parse(id, section.getConfigurationSection(id));
                if (item != null) {
                    items.put(id.toLowerCase(Locale.ROOT), item);
                } else {
                    plugin.getLogger().warning("商城商品 " + id + " 配置无效（需要 price 与非空 commands），已跳过。");
                }
            }
        }
        plugin.getLogger().info("已加载 " + items.size() + " 个商城商品。");
    }

    public ShopItemConfig getItem(String id) {
        return id == null ? null : items.get(id.toLowerCase(Locale.ROOT));
    }

    public List<ShopItemConfig> getItems() {
        return new ArrayList<>(items.values());
    }

    /**
     * 购买：完整业务链 校验 → 扣款 → 发货 → 提示，全部在主线程单 tick 内完成。
     *
     * @return 是否购买成功
     */
    public boolean buy(Player player, String itemId, String amountRaw) {
        var cfg = plugin.getConfigManager();
        ShopItemConfig item = getItem(itemId);
        int amount = ShopPurchase.parseAmount(amountRaw);
        long balance = plugin.getDataManager().getCoin(player.getUniqueId());

        // 周期购买上限（2.2）：按商品周期取当前周期 ID 与本期已购数量
        String periodId = null;
        long boughtInPeriod = 0;
        long limitAmount = 0;
        if (item != null && item.hasBuyLimit()) {
            periodId = ShopPeriod.currentPeriodId(item.getLimitPeriod());
            boughtInPeriod = plugin.getDataManager()
                    .getPeriodBought(player.getUniqueId(), item.getId(), periodId);
            limitAmount = item.getLimitAmount();
        }

        ShopPurchase.PurchaseCheck check = ShopPurchase.check(item, amount, balance, boughtInPeriod, limitAmount);
        switch (check.result()) {
            case ITEM_NOT_FOUND -> {
                cfg.send(player, "shop-item-not-found", Map.of("item", itemId));
                return false;
            }
            case INVALID_AMOUNT -> {
                cfg.send(player, "shop-amount-invalid", Map.of(
                        "min", String.valueOf(item.getMinAmount()),
                        "max", String.valueOf(item.getMaxAmount())));
                return false;
            }
            case INSUFFICIENT -> {
                // 余额不足时展示本单所需与当前余额，便于玩家决策
                cfg.send(player, "shop-insufficient", Map.of(
                        "need", String.valueOf(check.total()),
                        "have", String.valueOf(balance)));
                return false;
            }
            case LIMIT_EXCEEDED -> {
                // 超出周期上限：展示上限/已购/剩余与重置时间，阻止购买
                cfg.send(player, "shop-limit-exceeded", Map.of(
                        "item", item.getDisplayName(),
                        "limit", String.valueOf(limitAmount),
                        "bought", String.valueOf(boughtInPeriod),
                        "remaining", String.valueOf(check.remaining()),
                        "reset", ShopPeriod.resetText(item.getLimitPeriod(),
                                java.time.Instant.now(), java.time.ZoneId.systemDefault())));
                return false;
            }
            default -> {
                // 继续执行购买
            }
        }

        // ① 扣款（账本 tryDeductCoin 自带余额复查，双保险）
        if (!plugin.getDataManager().tryDeductCoin(player.getUniqueId(), check.total())) {
            cfg.send(player, "shop-insufficient", Map.of(
                    "need", String.valueOf(check.total()),
                    "have", String.valueOf(balance)));
            return false;
        }

        // ② 周期累计（2.2）：写在发货之前，确保即便发货命令异常也不会绕过限额
        if (periodId != null) {
            plugin.getDataManager().recordPurchase(player.getUniqueId(), item.getId(), periodId, check.amount());
        }

        // ③ 发货：控制台执行命令，占位符 %player% / %amount% / %total%
        for (String command : item.getCommands()) {
            String cmd = command
                    .replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(check.amount()))
                    .replace("%total%", String.valueOf(check.total()));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }

        // ④ 成功提示（含本期剩余可购数量：无上限显示"无限"）
        cfg.send(player, "shop-buy-success", Map.of(
                "item", item.getDisplayName(),
                "amount", String.valueOf(check.amount()),
                "total", String.valueOf(check.total()),
                "balance", String.valueOf(plugin.getDataManager().getCoin(player.getUniqueId())),
                "remaining", item.hasBuyLimit()
                        ? String.valueOf(Math.max(0, limitAmount - boughtInPeriod - check.amount()))
                        : "无限"));
        return true;
    }

    /**
     * 玩家某商品当前周期的剩余可购数量（2.2，供 PAPI 变量查询）。
     * 无上限返回 -1；商品不存在返回 Integer.MIN_VALUE（调用方可判空处理）。
     */
    public long getRemaining(Player player, String itemId) {
        ShopItemConfig item = getItem(itemId);
        if (item == null) {
            return Long.MIN_VALUE;
        }
        if (!item.hasBuyLimit()) {
            return -1;
        }
        String periodId = ShopPeriod.currentPeriodId(item.getLimitPeriod());
        long bought = plugin.getDataManager()
                .getPeriodBought(player.getUniqueId(), item.getId(), periodId);
        return Math.max(0, item.getLimitAmount() - bought);
    }
}
