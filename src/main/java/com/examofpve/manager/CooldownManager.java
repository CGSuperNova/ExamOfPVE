package com.examofpve.manager;

import com.examofpve.ExamOfPVEPlugin;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 2.4.0：正式 / 模拟考核各自独立的冷却。
 *
 * <p>数据写入 data.yml 的 {@code cooldowns.formal.<uuid>} 与 {@code cooldowns.sim.<uuid>}
 * （epoch millis），因此重启后不会绕过冷却；变更走 DataManager 的脏标记 + 定时落盘，
 * 不引入额外同步写盘。两 Map 完全独立，正式与模拟互不阻塞。</p>
 */
public final class CooldownManager {

    public static final String FORMAL = "formal";
    public static final String SIM = "sim";

    private final ExamOfPVEPlugin plugin;
    private final DataManager data;
    private final LongSupplier clock;

    private final Map<UUID, Long> formalUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> simUntil = new ConcurrentHashMap<>();

    public CooldownManager(ExamOfPVEPlugin plugin, DataManager data) {
        this(plugin, data, System::currentTimeMillis);
    }

    /** 可注入时钟的构造：便于单测时间边界。data 为 null 时仅内存计时。 */
    public CooldownManager(ExamOfPVEPlugin plugin, DataManager data, LongSupplier clock) {
        this.plugin = plugin;
        this.data = data;
        this.clock = clock == null ? System::currentTimeMillis : clock;
        reload();
    }

    /** 从 data.yml 重新载入（启动时 / /exam reload 时调用）。 */
    public void reload() {
        formalUntil.clear();
        simUntil.clear();
        if (data == null) {
            return;
        }
        for (Map.Entry<String, Long> e : data.loadCooldowns(FORMAL).entrySet()) {
            formalUntil.put(UUID.fromString(e.getKey()), e.getValue());
        }
        for (Map.Entry<String, Long> e : data.loadCooldowns(SIM).entrySet()) {
            simUntil.put(UUID.fromString(e.getKey()), e.getValue());
        }
    }

    /** 正式考核剩余冷却秒数，0 = 可进入。 */
    public int remainingFormal(UUID playerId) {
        return remaining(formalUntil, FORMAL, playerId);
    }

    /** 模拟考核剩余冷却秒数，0 = 可进入。 */
    public int remainingSim(UUID playerId) {
        return remaining(simUntil, SIM, playerId);
    }

    /** 正式考核结束后写入；seconds &lt;= 0 表示不设置冷却。 */
    public void markFormal(UUID playerId, int seconds) {
        mark(formalUntil, FORMAL, playerId, seconds);
    }

    /** 模拟考核结束后写入；seconds &lt;= 0 表示不设置冷却。 */
    public void markSim(UUID playerId, int seconds) {
        mark(simUntil, SIM, playerId, seconds);
    }

    /** 清理指定玩家的过期条目（惰性，日常由 remaining 自动完成）。 */
    public void cleanupExpired(UUID playerId) {
        remainingFormal(playerId);
        remainingSim(playerId);
    }

    public int getFormalCount() {
        return formalUntil.size();
    }

    public int getSimCount() {
        return simUntil.size();
    }

    // ---------------- 内部 ----------------

    private void mark(Map<UUID, Long> target, String type, UUID playerId, int seconds) {
        if (playerId == null || seconds <= 0) {
            return;
        }
        long until = clock.getAsLong() + seconds * 1000L;
        target.put(playerId, until);
        if (data != null) {
            data.setCooldownEnd(type, playerId, until);
        }
    }

    private int remaining(Map<UUID, Long> target, String type, UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        Long until = target.get(playerId);
        if (until == null) {
            return 0;
        }
        long left = until - clock.getAsLong();
        if (left <= 0) {
            target.remove(playerId);
            if (data != null) {
                data.clearCooldownEnd(type, playerId);
            }
            return 0;
        }
        return (int) Math.ceil(left / 1000.0);
    }

    /** 纯时间判定，供单测与内部复用。 */
    public static int remainingSeconds(long until, long now) {
        long left = until - now;
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }

    /** 供命令/提示复用：把 UUID 解析为展示名。 */
    public String playerName(UUID playerId) {
        if (playerId == null) {
            return "?";
        }
        Player online = org.bukkit.Bukkit.getPlayer(playerId);
        if (online != null) {
            return online.getName();
        }
        return playerId.toString();
    }
}
