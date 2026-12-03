package com.examofpve.shop;

/**
 * 商品周期购买上限的周期类型（2.2）。
 */
public enum ShopLimitPeriod {
    /** 每日（本地时区每天 00:00 重置）。 */
    DAILY,
    /** 每周（本地时区每周一 00:00 重置，ISO 周）。 */
    WEEKLY,
    /** 每月（本地时区每月 1 日 00:00 重置）。 */
    MONTHLY,
    /** 永不重置（累计总量上限）。 */
    TOTAL
}
