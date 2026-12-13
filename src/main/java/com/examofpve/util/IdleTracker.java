package com.examofpve.util;

/** 2.4.0：30 秒未受击询问的触发判定（纯逻辑，便于单测）。 */
public final class IdleTracker {

    private IdleTracker() {
    }

    /**
     * 是否应当发出一次"是否重置怪物"询问。
     *
     * <p>{@code prompted} 为 true 表示本轮已询问过；受击时会由调用方复位，
     * 因此下一次闲置可再次询问。{@code last} &lt;= 0 表示尚未开始计时。</p>
     */
    public static boolean shouldPrompt(long now, long last, boolean prompted, long thresholdMillis) {
        if (prompted || thresholdMillis <= 0 || last <= 0) {
            return false;
        }
        return now - last >= thresholdMillis;
    }

    /** 距离下一次可询问还剩多少秒（向上取整），已满足时返回 0。 */
    public static int remainingSeconds(long now, long last, long thresholdMillis) {
        if (last <= 0 || thresholdMillis <= 0) {
            return 0;
        }
        long left = thresholdMillis - (now - last);
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }
}
