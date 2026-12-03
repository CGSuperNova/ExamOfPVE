package com.examofpve.shop;

import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 商城核心业务纯逻辑测试（2.1）：价格计算、余额校验、数量解析、配置解析。
 */
class ShopPurchaseTest {

    private ShopItemConfig item(long price, int min, int max) {
        MemoryConfiguration s = new MemoryConfiguration();
        s.set("price", price);
        s.set("min-amount", min);
        s.set("max-amount", max);
        s.set("display-name", "测试商品");
        s.set("commands", List.of("give %player% stone %amount%"));
        return ShopItemConfig.parse("test", s);
    }

    @Test
    void parsesItemConfig() {
        ShopItemConfig item = item(20, 1, 64);
        assertNotNull(item);
        assertEquals(20, item.getPrice());
        assertEquals(1, item.getMinAmount());
        assertEquals(64, item.getMaxAmount());
        assertEquals("测试商品", item.getDisplayName());
    }

    @Test
    void rejectsItemWithoutCommandsOrNegativePrice() {
        MemoryConfiguration noCmd = new MemoryConfiguration();
        noCmd.set("price", 10);
        assertNull(ShopItemConfig.parse("a", noCmd), "无发货命令的商品应无效");

        MemoryConfiguration negPrice = new MemoryConfiguration();
        negPrice.set("price", -5);
        negPrice.set("commands", List.of("give %player% stone 1"));
        assertNull(ShopItemConfig.parse("b", negPrice), "负单价应无效");
    }

    @Test
    void parsesMaterialDeliveryModes() {
        // material 直发：无 commands 也有效
        MemoryConfiguration matOnly = new MemoryConfiguration();
        matOnly.set("price", 20);
        matOnly.set("material", "NETHERITE_INGOT");
        ShopItemConfig direct = ShopItemConfig.parse("direct", matOnly);
        assertNotNull(direct, "material 非 AIR 且无 commands 也应有效");
        assertEquals(org.bukkit.Material.NETHERITE_INGOT, direct.getMaterial());

        // material 填 AIR + commands：特殊物品模式
        MemoryConfiguration special = new MemoryConfiguration();
        special.set("price", 500);
        special.set("material", "air");
        special.set("commands", List.of("mythicmobs items give %player% sword %amount%"));
        ShopItemConfig air = ShopItemConfig.parse("special", special);
        assertNotNull(air);
        assertNull(air.getMaterial(), "AIR 应视为纯命令发货");
        assertEquals(1, air.getCommands().size(), "commands 应保留待执行");

        // material 省略 + commands：同样合法
        MemoryConfiguration noMat = new MemoryConfiguration();
        noMat.set("price", 100);
        noMat.set("commands", List.of("give %player% diamond 1"));
        assertNotNull(ShopItemConfig.parse("nomat", noMat));

        // material 省略 + 无 commands：无效
        assertNull(ShopItemConfig.parse("empty", new MemoryConfiguration() {{
            set("price", 10);
        }}));

        // material 小写自动转大写识别
        MemoryConfiguration lower = new MemoryConfiguration();
        lower.set("price", 5);
        lower.set("material", "diamond");
        assertEquals(org.bukkit.Material.DIAMOND,
                ShopItemConfig.parse("lower", lower).getMaterial());
    }

    @Test
    void computeTotalIsUnitPriceTimesAmount() {
        assertEquals(60, ShopPurchase.computeTotal(20, 3));
        assertEquals(0, ShopPurchase.computeTotal(0, 5));
        assertEquals(-1, ShopPurchase.computeTotal(20, 0));
        assertEquals(-1, ShopPurchase.computeTotal(-1, 3));
        // 长整型溢出防护
        assertEquals(-1, ShopPurchase.computeTotal(Long.MAX_VALUE / 2, 3));
    }

    @Test
    void parseAmountRejectsGarbage() {
        assertEquals(-1, ShopPurchase.parseAmount(null));
        assertEquals(-1, ShopPurchase.parseAmount(""));
        assertEquals(-1, ShopPurchase.parseAmount("abc"));
        assertEquals(-1, ShopPurchase.parseAmount("-3"));
        assertEquals(5, ShopPurchase.parseAmount(" 5 "));
    }

    @Test
    void checkEnforcesAmountBounds() {
        ShopItemConfig item = item(20, 1, 16);
        assertEquals(ShopPurchase.Result.INVALID_AMOUNT,
                ShopPurchase.check(item, 0, 1000).result());
        assertEquals(ShopPurchase.Result.INVALID_AMOUNT,
                ShopPurchase.check(item, 17, 1000).result());
        assertEquals(ShopPurchase.Result.OK,
                ShopPurchase.check(item, 16, 1000).result());
    }

    @Test
    void checkEnforcesBalance() {
        ShopItemConfig item = item(20, 1, 64);
        // 3 个 × 20 = 60：余额 59 不够，60 刚好
        ShopPurchase.PurchaseCheck insufficient =
                ShopPurchase.check(item, 3, 59);
        assertEquals(ShopPurchase.Result.INSUFFICIENT, insufficient.result());
        assertEquals(60, insufficient.total());

        ShopPurchase.PurchaseCheck ok = ShopPurchase.check(item, 3, 60);
        assertEquals(ShopPurchase.Result.OK, ok.result());
        assertEquals(3, ok.amount());
        assertEquals(60, ok.total());
    }

    @Test
    void checkMissingItemAndNullItem() {
        assertEquals(ShopPurchase.Result.ITEM_NOT_FOUND,
                ShopPurchase.check(null, 1, 100).result());
    }

    @Test
    void totalsAreServerSideOnly() {
        // 防御性回归：总价永远由单价×数量计算，不存在"玩家传入金额"的通道
        ShopItemConfig item = item(20, 1, 64);
        ShopPurchase.PurchaseCheck check = ShopPurchase.check(item, 10, 10000);
        assertEquals(200, check.total());
    }

    // ---------------- 周期购买上限（2.2） ----------------

    private ShopItemConfig limitedItem(long price, int min, int max, long limitAmount,
                                       ShopLimitPeriod period) {
        MemoryConfiguration s = new MemoryConfiguration();
        s.set("price", price);
        s.set("min-amount", min);
        s.set("max-amount", max);
        s.set("display-name", "限购商品");
        s.set("commands", List.of("give %player% stone %amount%"));
        s.set("buy-limit.amount", limitAmount);
        s.set("buy-limit.period", period.name().toLowerCase(java.util.Locale.ROOT));
        return ShopItemConfig.parse("limited", s);
    }

    @Test
    void parsesBuyLimitConfig() {
        ShopItemConfig item = limitedItem(20, 1, 64, 64, ShopLimitPeriod.WEEKLY);
        assertEquals(true, item.hasBuyLimit());
        assertEquals(64, item.getLimitAmount());
        assertEquals(ShopLimitPeriod.WEEKLY, item.getLimitPeriod());

        // 不配 buy-limit → 无上限；只配 amount 缺 period → 默认 weekly
        ShopItemConfig noLimit = item(20, 1, 64);
        assertEquals(false, noLimit.hasBuyLimit());

        MemoryConfiguration onlyAmount = new MemoryConfiguration();
        onlyAmount.set("price", 10);
        onlyAmount.set("commands", List.of("give %player% stone %amount%"));
        onlyAmount.set("buy-limit.amount", 5);
        ShopItemConfig def = ShopItemConfig.parse("d", onlyAmount);
        assertEquals(true, def.hasBuyLimit());
        assertEquals(ShopLimitPeriod.WEEKLY, def.getLimitPeriod(), "缺 period 默认 weekly");

        // amount <= 0 → 视为无上限
        MemoryConfiguration zero = new MemoryConfiguration();
        zero.set("price", 10);
        zero.set("commands", List.of("give %player% stone %amount%"));
        zero.set("buy-limit.amount", 0);
        assertEquals(false, ShopItemConfig.parse("z", zero).hasBuyLimit());
    }

    @Test
    void checkEnforcesPeriodLimit() {
        ShopItemConfig item = limitedItem(20, 1, 64, 64, ShopLimitPeriod.WEEKLY);
        // 本期已购 60：还能买 4 个；买 5 个 → 超限（剩余 4）
        ShopPurchase.PurchaseCheck ok =
                ShopPurchase.check(item, 4, 1000, 60, 64);
        assertEquals(ShopPurchase.Result.OK, ok.result());
        assertEquals(4, ok.remaining());

        ShopPurchase.PurchaseCheck exceeded =
                ShopPurchase.check(item, 5, 1000, 60, 64);
        assertEquals(ShopPurchase.Result.LIMIT_EXCEEDED, exceeded.result());
        assertEquals(4, exceeded.remaining());

        // 本期已购 64（满额）：买 1 个也拒绝，剩余 0
        ShopPurchase.PurchaseCheck full =
                ShopPurchase.check(item, 1, 1000, 64, 64);
        assertEquals(ShopPurchase.Result.LIMIT_EXCEEDED, full.result());
        assertEquals(0, full.remaining());

        // 本期已购超出上限（如上限调小）：剩余取 0，同样拒绝
        ShopPurchase.PurchaseCheck over =
                ShopPurchase.check(item, 1, 1000, 70, 64);
        assertEquals(ShopPurchase.Result.LIMIT_EXCEEDED, over.result());
        assertEquals(0, over.remaining());

        // 上限校验优先于余额校验：买不起且超限时按超限提示
        ShopPurchase.PurchaseCheck both =
                ShopPurchase.check(item, 64, 10, 0, 64);
        assertEquals(ShopPurchase.Result.INSUFFICIENT, both.result());

        // 无上限（limit=0）时不受影响
        assertEquals(ShopPurchase.Result.OK,
                ShopPurchase.check(item, 64, 10000, 0, 0).result());
        assertEquals(-1, ShopPurchase.check(item, 64, 10000, 0, 0).remaining());
    }

    @Test
    void periodIdChangesAcrossBoundaries() {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        Instant thu = java.time.LocalDateTime.of(2026, 12, 3, 12, 0)
                .atZone(zone).toInstant();          // 周四
        Instant sat = java.time.LocalDateTime.of(2026, 12, 5, 23, 0)
                .atZone(zone).toInstant();          // 周六（同一 ISO 周）
        Instant nextMon = java.time.LocalDateTime.of(2026, 12, 7, 1, 0)
                .atZone(zone).toInstant();          // 下周一

        assertEquals("d-2026-12-03", ShopPeriod.currentPeriodId(ShopLimitPeriod.DAILY, thu, zone));
        assertEquals("m-2026-12", ShopPeriod.currentPeriodId(ShopLimitPeriod.MONTHLY, thu, zone));
        assertEquals("total", ShopPeriod.currentPeriodId(ShopLimitPeriod.TOTAL, thu, zone));

        // 周四与周六同周期，下周一是新周期
        String thuWeek = ShopPeriod.currentPeriodId(ShopLimitPeriod.WEEKLY, thu, zone);
        assertEquals(thuWeek, ShopPeriod.currentPeriodId(ShopLimitPeriod.WEEKLY, sat, zone));
        assertNotEquals(thuWeek, ShopPeriod.currentPeriodId(ShopLimitPeriod.WEEKLY, nextMon, zone));

        // 日周期跨天即变
        assertNotEquals(
                ShopPeriod.currentPeriodId(ShopLimitPeriod.DAILY, thu, zone),
                ShopPeriod.currentPeriodId(ShopLimitPeriod.DAILY, sat, zone));
    }

    @Test
    void nextResetMillisComputesNaturalBoundaries() {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        Instant thu = java.time.LocalDateTime.of(2026, 12, 3, 12, 0)
                .atZone(zone).toInstant();          // 周四 12:00

        // 每日 → 次日 00:00
        assertEquals(java.time.LocalDateTime.of(2026, 12, 4, 0, 0)
                        .atZone(zone).toInstant().toEpochMilli(),
                ShopPeriod.nextResetMillis(ShopLimitPeriod.DAILY, thu, zone));
        // 每周 → 下周一 00:00（2026-12-07）
        assertEquals(java.time.LocalDateTime.of(2026, 12, 7, 0, 0)
                        .atZone(zone).toInstant().toEpochMilli(),
                ShopPeriod.nextResetMillis(ShopLimitPeriod.WEEKLY, thu, zone));
        // 每月 → 下月 1 日 00:00
        assertEquals(java.time.LocalDateTime.of(2027, 1, 1, 0, 0)
                        .atZone(zone).toInstant().toEpochMilli(),
                ShopPeriod.nextResetMillis(ShopLimitPeriod.MONTHLY, thu, zone));
        // 累计 → 永不重置
        assertEquals(-1, ShopPeriod.nextResetMillis(ShopLimitPeriod.TOTAL, thu, zone));
    }

    @Test
    void parsesPeriodNames() {
        assertEquals(ShopLimitPeriod.DAILY, ShopPeriod.parse("daily"));
        assertEquals(ShopLimitPeriod.WEEKLY, ShopPeriod.parse("Weekly"));
        assertEquals(ShopLimitPeriod.MONTHLY, ShopPeriod.parse("month"));
        assertEquals(ShopLimitPeriod.TOTAL, ShopPeriod.parse("总量"));
        assertNull(ShopPeriod.parse("banana"));
        assertNull(ShopPeriod.parse(null));
    }
}
