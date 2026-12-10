package com.examofpve.util;

/** 定时落盘间隔的边界约束（2.3.3），纯逻辑便于单测。 */
public final class SaveIntervals {

    /** 默认 30 秒；下限 5 秒防止高频写盘，上限 600 秒防止掉电丢失过多数据。 */
    public static final int DEFAULT_SECONDS = 30;
    public static final int MIN_SECONDS = 5;
    public static final int MAX_SECONDS = 600;

    private SaveIntervals() {
    }

    public static int clampSeconds(int raw) {
        return Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, raw));
    }

    /** 秒 → tick（20 tick = 1 秒）。 */
    public static long toTicks(int seconds) {
        return Math.max(1L, (long) seconds * 20L);
    }
}
