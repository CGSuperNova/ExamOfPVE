package com.examofpve.reset;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ConfigManager;
import com.examofpve.config.MobSpawnConfig;
import com.examofpve.config.V240Settings;
import com.examofpve.mob.MobSpawner;
import com.examofpve.session.ExamSession;
import com.examofpve.util.ClearanceCheck;
import com.examofpve.util.ResetCooldown;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 2.4.0：{@code /exam reset} 场上怪物随机重排。
 *
 * <p>核心策略是"传送存活怪到新随机点"而非销毁重建：UUID、血量、药水效果、
 * MythicMobs 内部状态、发光与所有追踪映射天然不变，击杀进度不受影响。
 * 无每场次数上限，仅按配置做两次之间的时间间隔（默认 30 秒）限制。</p>
 */
public final class ResetManager {

    /** 固定点怪物在原点附近重新取点时的最大水平偏移（格）。 */
    private static final int NEARBY_RANGE = 4;
    private static final int NEARBY_ATTEMPTS = 60;

    private final ExamOfPVEPlugin plugin;

    public ResetManager(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 重排当前场上的追踪怪物，并把结果消息发给玩家。
     *
     * @return 是否至少移动了一只怪物
     */
    public boolean reset(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        ExamSession session = plugin.getExamManager().getSession(player.getUniqueId());
        if (session == null) {
            cfg.send(player, "reset-not-in-exam");
            return false;
        }
        V240Settings settings = cfg.getV240();
        if (!settings.resetEnabled()) {
            cfg.send(player, "reset-disabled");
            return false;
        }
        if (session.isFinished() || session.isPaused() || session.isInPrep()) {
            cfg.send(player, "reset-unavailable");
            return false;
        }
        long now = System.currentTimeMillis();
        long cooldownMillis = settings.resetCooldownSeconds() * 1000L;
        if (!ResetCooldown.shouldAllow(now, session.getLastResetMillis(), cooldownMillis)) {
            cfg.send(player, "reset-cooldown", Map.of("seconds", String.valueOf(
                    ResetCooldown.remainingSeconds(now, session.getLastResetMillis(), cooldownMillis))));
            return false;
        }

        World world = Bukkit.getWorld(session.getWorldName());
        if (world == null) {
            cfg.send(player, "reset-failed");
            return false;
        }

        int moved = 0;
        int kept = 0;
        int failed = 0;
        int clearanceRadius = settings.resetClearanceRadius();
        List<Location> used = new ArrayList<>();

        for (UUID uuid : new ArrayList<>(session.getAliveMobs())) {
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof LivingEntity living) || entity.isDead() || !entity.isValid()) {
                failed++;
                continue;
            }
            MobSpawnConfig mobCfg = session.getEntityConfig(uuid);
            Location target = null;
            Location previous = living.getLocation().clone();
            try {
                if (mobCfg != null && mobCfg.isRegionSpawn()) {
                    List<Location> points = session.getRegionSpawnPoints(mobCfg);
                    target = plugin.getMobSpawner().pickRegionLocation(mobCfg, world, points);
                    if (target != null && !hasClearance(world, target, clearanceRadius)) {
                        target = null; // 落在封闭空间：本只保留原位
                    }
                } else {
                    target = findNearby(world, previous, clearanceRadius, used);
                }
            } catch (RuntimeException ignored) {
                target = null;
            }
            if (target == null) {
                kept++;
                continue;
            }
            try {
                world.getChunkAt(target).load();
                living.teleport(target);
            } catch (RuntimeException e) {
                failed++;
                continue;
            }

            if (mobCfg != null && mobCfg.isRegionSpawn()) {
                Location oldPoint = session.getEntitySpawnLocation(uuid);
                if (oldPoint != null) {
                    session.removeRegionSpawnPoint(mobCfg, oldPoint);
                }
                session.addRegionSpawnPoint(mobCfg, target);
                session.putEntitySpawnLocation(uuid, target);
            }
            session.clearMissingMobCheck(uuid);
            used.add(target);
            moved++;
        }

        session.setLastResetMillis(now);
        session.markResetPrompted(); // 重新计时下一轮 30 秒闲置询问
        cfg.send(player, "reset-success", Map.of(
                "moved", String.valueOf(moved),
                "kept", String.valueOf(kept),
                "failed", String.valueOf(failed)));
        return moved > 0;
    }

    /** 3×3×2 净空判定（radius=0 时退化为只检查脚下位置本身）。 */
    private boolean hasClearance(World world, Location location, int radius) {
        if (radius <= 0) {
            return true;
        }
        return ClearanceCheck.hasClearance(
                (x, y, z) -> MobSpawner.isOpenBlock(world.getBlockAt(x, y, z)),
                location.getBlockX(), location.getBlockY(), location.getBlockZ(), radius, 2);
    }

    /**
     * 固定点怪物：在原位置附近 ±4 格内找安全点（脚/头开放、脚下实心、3×3×2 净空、彼此 2 格间距）。
     * 找不到就返回 null，调用方保留其原位。
     */
    private Location findNearby(World world, Location base, int clearanceRadius, List<Location> used) {
        MobSpawner spawner = plugin.getMobSpawner();
        for (int i = 0; i < NEARBY_ATTEMPTS; i++) {
            int dx = ThreadLocalRandom.current().nextInt(-NEARBY_RANGE, NEARBY_RANGE + 1);
            int dz = ThreadLocalRandom.current().nextInt(-NEARBY_RANGE, NEARBY_RANGE + 1);
            int dy = ThreadLocalRandom.current().nextInt(-1, 2);
            Location candidate = new Location(world,
                    base.getBlockX() + dx + 0.5,
                    base.getBlockY() + dy,
                    base.getBlockZ() + dz + 0.5);
            if (!spawner.isSpawnable(candidate) || !hasClearance(world, candidate, clearanceRadius)) {
                continue;
            }
            boolean spacing = true;
            for (Location point : used) {
                if (point.getWorld().equals(world) && point.distanceSquared(candidate) < 4.0) {
                    spacing = false;
                    break;
                }
            }
            if (spacing) {
                return candidate;
            }
        }
        return null;
    }
}
