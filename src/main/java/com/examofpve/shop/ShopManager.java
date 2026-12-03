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

        ShopPurchase.PurchaseCheck check = ShopPurchase.check(item, amount, balance);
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

        // ② 发货：控制台执行命令，占位符 %player% / %amount% / %total%
        for (String command : item.getCommands()) {
            String cmd = command
                    .replace("%player%", player.getName())
                    .replace("%amount%", String.valueOf(check.amount()))
                    .replace("%total%", String.valueOf(check.total()));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }

        // ③ 成功提示
        cfg.send(player, "shop-buy-success", Map.of(
                "item", item.getDisplayName(),
                "amount", String.valueOf(check.amount()),
                "total", String.valueOf(check.total()),
                "balance", String.valueOf(plugin.getDataManager().getCoin(player.getUniqueId()))));
        return true;
    }
}
