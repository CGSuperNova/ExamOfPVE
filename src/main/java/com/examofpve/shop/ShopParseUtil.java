package com.examofpve.shop;

/**
 * 商城/账本共用的宽松数字解析（2.1）。
 */
public final class ShopParseUtil {

    private ShopParseUtil() {
    }

    /**
     * 解析非负整数；非法（null / 空白 / 非数字 / 负数）返回 -1。
     */
    public static long parseNonNegative(String raw) {
        if (raw == null || raw.isBlank()) {
            return -1;
        }
        try {
            long value = Long.parseLong(raw.trim());
            return value >= 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
