package com.examofpve.shop;

/**
 * 购买校验的纯逻辑（2.1）：数量与总价计算、余额判断。
 * 不触碰任何 Bukkit 对象，便于单元测试；调用方（ShopManager）
 * 在主线程按此结果执行扣款与发货，保证校验-扣款-发货同 tick 原子。
 */
public final class ShopPurchase {

    /** 购买校验结果。 */
    public enum Result {
        /** 可以购买。 */
        OK,
        /** 商品不存在。 */
        ITEM_NOT_FOUND,
        /** 数量非法（非数字 / 超出商品 min~max）。 */
        INVALID_AMOUNT,
        /** 余额不足。 */
        INSUFFICIENT,
        /** 超出当前周期购买上限（2.2）。 */
        LIMIT_EXCEEDED
    }

    /** 校验通过后的购买意向：数量与总价。 */
    public record Intent(int amount, long total) {
    }

    private ShopPurchase() {
    }

    /**
     * 解析数量输入；非数字或负数返回 -1（统一非法哨兵值）。
     */
    public static int parseAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return -1;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return value >= 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * 完整购买校验（无周期上限版本，等价于 limit=0）。
     *
     * @param item    商品配置（可为 null → ITEM_NOT_FOUND）
     * @param amount  数量（非数字请先经 {@link #parseAmount} 转成 -1）
     * @param balance 当前怪物币余额
     */
    public static PurchaseCheck check(ShopItemConfig item, int amount, long balance) {
        return check(item, amount, balance, 0, 0);
    }

    /**
     * 完整购买校验（含周期购买上限，2.2）。
     *
     * @param item            商品配置（可为 null → ITEM_NOT_FOUND）
     * @param amount          数量（非数字请先经 {@link #parseAmount} 转成 -1）
     * @param balance         当前怪物币余额
     * @param boughtInPeriod  当前周期内已购数量
     * @param limitAmount     周期上限（0 或负数 = 无上限）
     */
    public static PurchaseCheck check(ShopItemConfig item, int amount, long balance,
                                      long boughtInPeriod, long limitAmount) {
        if (item == null) {
            return new PurchaseCheck(Result.ITEM_NOT_FOUND, 0, 0, null, -1);
        }
        if (amount < item.getMinAmount() || amount > item.getMaxAmount()) {
            return new PurchaseCheck(Result.INVALID_AMOUNT, 0, 0, null, -1);
        }
        // 周期上限校验：剩余 = 上限 - 本期已购；不足或为 0 → LIMIT_EXCEEDED
        long remaining = -1;
        if (limitAmount > 0) {
            remaining = Math.max(0, limitAmount - boughtInPeriod);
            if (amount > remaining) {
                return new PurchaseCheck(Result.LIMIT_EXCEEDED, amount,
                        computeTotal(item.getPrice(), amount), balance, remaining);
            }
        }
        long total = computeTotal(item.getPrice(), amount);
        if (total < 0 || balance < total) {
            return new PurchaseCheck(Result.INSUFFICIENT, amount, total, balance, remaining);
        }
        return new PurchaseCheck(Result.OK, amount, total, balance, remaining);
    }

    /**
     * 总价 = 单价 × 数量；溢出时返回 -1（视为买不起）。
     */
    public static long computeTotal(long unitPrice, int amount) {
        if (unitPrice < 0 || amount <= 0) {
            return -1;
        }
        long total = unitPrice * (long) amount;
        return total < 0 ? -1 : total;
    }

    /**
     * 校验结果明细。
     *
     * @param remaining 购买后/当前周期剩余可购数量；无上限为 -1
     */
    public record PurchaseCheck(Result result, int amount, long total, Long balance, long remaining) {
    }
}
