package com.examofpve.util;

/** 2.4.0：/exam reset 每 30 秒一次的时间闸门（纯逻辑，便于单测）。 */
public final class ResetCooldown {

    private ResetCooldown() {
    }

    /** 是否允许重置（无次数上限，仅时间间隔限制）。 */
    public static boolean shouldAllow(long now, long lastResetMillis, long cooldownMillis) {
        if (cooldownMillis <= 0) {
            return true;
        }
        return lastResetMillis <= 0 || now - lastResetMillis >= cooldownMillis;
    }

    /** 剩余冷却秒数（向上取整），可使用时为 0。 */
    public static int remainingSeconds(long now, long lastResetMillis, long cooldownMillis) {
        if (cooldownMillis <= 0 || lastResetMillis <= 0) {
            return 0;
        }
        long left = cooldownMillis - (now - lastResetMillis);
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }
}
