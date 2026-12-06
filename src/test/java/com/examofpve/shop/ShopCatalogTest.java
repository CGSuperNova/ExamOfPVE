package com.examofpve.shop;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 内置 shop.yml 的策划数据回归测试（I 类原版物资，2026-12-04）：
 * 锁定每项单价/限购，并验证 material 在 Paper 1.21.11 的 Material 枚举中真实存在。
 */
class ShopCatalogTest {

    /** 期望表：id -> {材质名, 单价, 周期限购}（按策划案） */
    private static final Map<String, String[]> EXPECTED = new LinkedHashMap<>();

    static {
        EXPECTED.put("coal_block", new String[]{"COAL_BLOCK", "1", "999"});
        EXPECTED.put("copper_block", new String[]{"COPPER_BLOCK", "1", "999"});
        EXPECTED.put("iron_block", new String[]{"IRON_BLOCK", "2", "999"});
        EXPECTED.put("gold_block", new String[]{"GOLD_BLOCK", "3", "999"});
        EXPECTED.put("diamond_block", new String[]{"DIAMOND_BLOCK", "5", "999"});
        EXPECTED.put("emerald_block", new String[]{"EMERALD_BLOCK", "6", "999"});
        EXPECTED.put("redstone_block", new String[]{"REDSTONE_BLOCK", "3", "999"});
        EXPECTED.put("lapis_lazuli", new String[]{"LAPIS_LAZULI", "3", "999"});
        EXPECTED.put("netherite_ingot", new String[]{"NETHERITE_INGOT", "8", "64"});
        EXPECTED.put("elytra", new String[]{"ELYTRA", "80", "3"});
        EXPECTED.put("wither_skeleton_skull", new String[]{"WITHER_SKELETON_SKULL", "16", "64"});
        EXPECTED.put("ominous_bottle_5", new String[]{"OMINOUS_BOTTLE", "10", "64"});
        EXPECTED.put("wind_charge", new String[]{"WIND_CHARGE", "1", "999"});
        EXPECTED.put("heavy_core", new String[]{"HEAVY_CORE", "300", "3"});
        EXPECTED.put("spawner", new String[]{"SPAWNER", "240", "10"});
        EXPECTED.put("enchanted_golden_apple", new String[]{"ENCHANTED_GOLDEN_APPLE", "50", "64"});
        EXPECTED.put("totem_of_undying", new String[]{"TOTEM_OF_UNDYING", "35", "27"});
    }

    private YamlConfiguration loadBundled() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/shop.yml")) {
            assertNotNull(in, "jar/classpath 中必须含 shop.yml");
            YamlConfiguration yml = new YamlConfiguration();
            yml.loadFromString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            return yml;
        }
    }

    @Test
    void categoryOneMatchesPlanningTable() throws Exception {
        YamlConfiguration yml = loadBundled();
        ConfigurationSection items = yml.getConfigurationSection("items");
        assertNotNull(items);
        assertEquals(EXPECTED.size(), items.getKeys(false).size(), "I 类商品数应为 17");

        for (Map.Entry<String, String[]> e : EXPECTED.entrySet()) {
            String id = e.getKey();
            String[] want = e.getValue();
            ConfigurationSection node = items.getConfigurationSection(id);
            assertNotNull(node, "缺少商品 " + id);

            // 材质必须是 1.21.11 真实存在的枚举常量
            String matName = node.getString("material");
            assertNotNull(matName, id + " 必须配置 material");
            Material material = Material.matchMaterial(matName);
            assertNotNull(material, id + " 的 material 无效: " + matName);
            assertEquals(want[0], material.name(), id + " 的材质与策划不符");

            ShopItemConfig item = ShopItemConfig.parse(id, node);
            assertNotNull(item, id + " 应能解析为有效商品");
            assertEquals(Long.parseLong(want[1]), item.getPrice(), id + " 单价不符");
            assertTrue(item.hasBuyLimit(), id + " 必须配置周期限购");
            assertEquals(Long.parseLong(want[2]), item.getLimitAmount(), id + " 限购不符");
            assertEquals(ShopLimitPeriod.WEEKLY, item.getLimitPeriod(), id + " 限购周期应为 weekly");
            if (id.equals("ominous_bottle_5")) {
                // V 级不详之瓶必须靠数据组件发货，校验命令中包含 amplifier=5
                assertEquals(1, item.getCommands().size());
                assertTrue(item.getCommands().get(0).contains("ominous_bottle_amplifier=5"));
            } else {
                assertTrue(item.getCommands().isEmpty(), id + " 为原版物资，应走 material 直发");
            }
        }
    }
}
