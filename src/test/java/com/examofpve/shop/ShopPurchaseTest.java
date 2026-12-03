package com.examofpve.shop;

import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
