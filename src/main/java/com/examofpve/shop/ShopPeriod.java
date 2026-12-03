package com.examofpve.shop;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;

/**
 * 周期购买上限的纯计算（2.2）：当前周期 ID、下次重置时间。
 * 全部基于 JVM 本地时区（与考核开放时间窗口一致），不触碰 Bukkit 对象，便于单测。
 */
public final class ShopPeriod {

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private ShopPeriod() {
    }

    /**
     * 当前周期 ID（data.yml 中按此键累计已购数量；周期切换 → ID 变化 → 自动从 0 重新计数）。
     * TOTAL 永远返回 "total"。
     */
    public static String currentPeriodId(ShopLimitPeriod period, Instant now, ZoneId zone) {
        LocalDate d = LocalDate.ofInstant(now, zone);
        return switch (period) {
            case DAILY -> "d-" + DAY_FMT.format(d);
            case WEEKLY -> {
                WeekFields wf = WeekFields.ISO;
                yield "w-" + d.get(wf.weekBasedYear()) + "-W"
                        + String.format("%02d", d.get(wf.weekOfWeekBasedYear()));
            }
            case MONTHLY -> "m-" + MONTH_FMT.format(d);
            case TOTAL -> "total";
        };
    }

    /** 便捷重载：使用 JVM 默认时区与当前时间。 */
    public static String currentPeriodId(ShopLimitPeriod period) {
        return currentPeriodId(period, Instant.now(), ZoneId.systemDefault());
    }

    /**
     * 下次重置时间（epoch 毫秒）；TOTAL 返回 -1（永不重置）。
     */
    public static long nextResetMillis(ShopLimitPeriod period, Instant now, ZoneId zone) {
        LocalDate d = LocalDate.ofInstant(now, zone);
        LocalDate next = switch (period) {
            case DAILY -> d.plusDays(1);
            case WEEKLY -> d.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            case MONTHLY -> d.with(TemporalAdjusters.firstDayOfNextMonth());
            case TOTAL -> null;
        };
        return next == null ? -1 : next.atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /**
     * 重置说明文案（提示信息里展示）；TOTAL 返回"永不重置"。
     */
    public static String resetText(ShopLimitPeriod period, Instant now, ZoneId zone) {
        long millis = nextResetMillis(period, now, zone);
        if (millis < 0) {
            return "永不重置";
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                .format(java.time.LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone))
                + " 重置";
    }

    /** 解析配置里的周期字符串；非法返回 null。 */
    public static ShopLimitPeriod parse(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "daily", "day", "每日" -> ShopLimitPeriod.DAILY;
            case "weekly", "week", "每周" -> ShopLimitPeriod.WEEKLY;
            case "monthly", "month", "每月" -> ShopLimitPeriod.MONTHLY;
            case "total", "forever", "总量", "累计" -> ShopLimitPeriod.TOTAL;
            default -> null;
        };
    }
}
