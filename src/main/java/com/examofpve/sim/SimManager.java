package com.examofpve.sim;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ExamConfig;
import com.examofpve.session.ExamSession;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 模拟考核管理（2.0 原生模块）。
 *
 * <p>负责三件正式考核不需要、模拟考核必需的事：</p>
 * <ol>
 *   <li><b>全局并发闸门</b>：限制全服同时进行的模拟考核数量，超出则排队，保护世界加载数量；</li>
 *   <li><b>时长上限</b>：任何模拟请求的时长都被夹到 [minSeconds, maxSeconds]（硬上限 60 分钟）；</li>
 *   <li><b>无敌生命周期</b>：把 CMI 的 tgod 与模拟会话绑定，会话结束立即清除，杜绝残留无敌。</li>
 * </ol>
 *
 * <p>设计取舍（详见 SIMULATION-设计文档.md / ExamOfPVE-2.0-开发大纲.md）：</p>
 * <ul>
 *   <li>只统计"模拟"会话；正式考核完全不受影响，也不占用闸门名额；</li>
 *   <li>排队不加载世界；世界占用发生在 ExamManager 真正 startExam 之后；</li>
 *   <li>全局计数而非每关计数：瓶颈是"同时加载的世界数量"，不是单关人数；</li>
 *   <li>模拟会话由 ExamManager 在 startExam 重载中打标记，零结算（无奖励/统计/排行）。</li>
 * </ul>
 */
public final class SimManager {

    /** 一条排队请求。 */
    public record SimRequest(UUID playerId, String examId, int durationSeconds, boolean god) {}

    private final ExamOfPVEPlugin plugin;
    private final SimSettings settings;

    /** 当前进行中的模拟会话：playerId -> session（由 ExamManager.endExam 回调注销）。 */
    private final Map<UUID, ExamSession> activeSim = new ConcurrentHashMap<>();
    /** 等待队列（FIFO）。 */
    private final Deque<SimRequest> queue = new ArrayDeque<>();
    /** 当前真正进行中的模拟考核数量。 */
    private final AtomicInteger running = new AtomicInteger(0);

    private BukkitTask queueTask;

    public SimManager(ExamOfPVEPlugin plugin, SimSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    // ================= 准入 =================

    /**
     * 请求开始一场模拟考核。
     *
     * @return 结果枚举：STARTED 已开始 / QUEUED 已排队 / DENIED 被拒绝 / DENIED_FULL 名额满且未启用排队
     */
    public StartResult request(Player player, String examId, int requestedSeconds, boolean god) {
        if (!settings.isEnabled()) {
            return StartResult.DENIED;
        }

        // 2.4.0 R5：模拟考核独立冷却（只拦模拟入口，不影响正式考核）。
        if (plugin.getCooldownManager() != null) {
            int remaining = plugin.getCooldownManager().remainingSim(player.getUniqueId());
            if (remaining > 0) {
                plugin.getConfigManager().send(player, "sim-cooldown",
                        Map.of("seconds", String.valueOf(remaining)));
                return StartResult.DENIED;
            }
        }

        // 时长夹取：上限 60 分钟（3600s），下限取配置。
        int seconds = clampDuration(requestedSeconds);

        ExamConfig exam = plugin.getConfigManager().getExam(examId);
        if (exam == null) {
            // 交给调用方走标准的 exam-not-found 提示
            return StartResult.DENIED;
        }

        // 只接受 id-prefix 前缀的考核作为模拟考核（防止把正式关卡当模拟开、绕过奖励）。
        if (!settings.isSimExamId(examId)) {
            return StartResult.DENIED;
        }

        SimRequest req = new SimRequest(player.getUniqueId(), examId, seconds, god);

        // 并发闸门：名额充足则立即开始，否则入队。
        if (running.get() < settings.getMaxConcurrent()) {
            if (tryBegin(player, req)) {
                return StartResult.STARTED;
            }
            // tryBegin 失败（例如玩家已在正式考核中）不排队，直接拒绝。
            return StartResult.DENIED;
        }

        if (!settings.isQueueEnabled()) {
            return StartResult.DENIED_FULL;
        }
        synchronized (queue) {
            queue.addLast(req);
        }
        plugin.getConfigManager().send(player, "sim-queued", Map.of(
                "pos", String.valueOf(queue.size()),
                "limit", String.valueOf(settings.getMaxConcurrent())));
        return StartResult.QUEUED;
    }

    /**
     * 真正开始一场模拟：调用 ExamManager（force=true，时长覆盖），随后应用无敌。
     * 会话的 simulation 标记由 ExamManager.startExam 的重载负责。
     */
    private boolean tryBegin(Player player, SimRequest req) {
        // force=true：无视时段与费用，但仍受空闲世界限制。
        boolean started = plugin.getExamManager().startExam(player, req.examId(), true, req.durationSeconds());
        if (!started) {
            return false;
        }

        running.incrementAndGet();

        ExamSession session = plugin.getExamManager().getSession(player.getUniqueId());
        if (session != null) {
            activeSim.put(player.getUniqueId(), session);
            // 2.4.0 R2：把无敌标记写入会话，供发币闸门（ExaminCommand.coin give）判定。
            // 必须在任何击杀发生前设置，故紧跟 startExam 之后。
            session.setGodEnabled(req.god());
        }

        if (req.god()) {
            applyGod(player, req.durationSeconds() + settings.getGodBufferSeconds());
        }
        return true;
    }

    // ================= 结束 =================

    /**
     * 由 ExamManager.endExam 末尾回调：释放闸门名额、清无敌、唤醒队列。
     * 必须在会话从 sessions 移除后调用。
     */
    public void onSimEnded(UUID playerId) {
        ExamSession removed = activeSim.remove(playerId);
        if (removed == null) {
            return; // 不是模拟会话
        }
        running.decrementAndGet();

        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            clearGod(player);
        }
        pumpQueue();
    }

    /**
     * 玩家掉线兜底：endExam(QUIT) 会正常回调 onSimEnded 释放名额，
     * 这里只负责给已离线玩家清无敌（按 UUID 下发，离线也安全）。
     */
    public void onQuit(UUID playerId) {
        if (activeSim.containsKey(playerId)) {
            Plugin cmi = Bukkit.getPluginManager().getPlugin("CMI");
            if (cmi != null) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        "cmi god " + playerId + " false -s");
            }
        }
    }

    // ================= 队列 =================

    /** 启动周期任务，每隔一段时间尝试把队列里的请求拉进来。 */
    public void startQueueTask() {
        stopQueueTask();
        this.queueTask = Bukkit.getScheduler().runTaskTimer(plugin, this::pumpQueue,
                settings.getQueueCheckTicks(), settings.getQueueCheckTicks());
    }

    public void stopQueueTask() {
        if (queueTask != null) {
            queueTask.cancel();
            queueTask = null;
        }
    }

    private void pumpQueue() {
        if (!settings.isQueueEnabled()) {
            return;
        }
        while (running.get() < settings.getMaxConcurrent() && !queue.isEmpty()) {
            SimRequest req;
            synchronized (queue) {
                req = queue.pollFirst();
            }
            if (req == null) {
                break;
            }
            Player player = Bukkit.getPlayer(req.playerId());
            if (player == null || !player.isOnline()) {
                continue; // 玩家已离线，丢弃请求
            }
            tryBegin(player, req);
        }
    }

    /** 关服 / reload 时清空队列。 */
    public void shutdown() {
        stopQueueTask();
        synchronized (queue) {
            queue.clear();
        }
        // 进行中的模拟会话由 ExamManager.shutdown() 统一 endExam，会回调 onSimEnded。
    }

    // ================= 无敌 =================

    private void applyGod(Player player, int seconds) {
        Plugin cmi = Bukkit.getPluginManager().getPlugin("CMI");
        if (cmi == null) {
            plugin.getLogger().warning("未检测到 CMI，模拟考核无敌不可用。");
            return;
        }
        // tgod = 定时无敌；到秒自动失效，掉线重连也按剩余时间继续，天然防残留。
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "cmi tgod " + player.getName() + " " + seconds + " -s");
    }

    private void clearGod(Player player) {
        Plugin cmi = Bukkit.getPluginManager().getPlugin("CMI");
        if (cmi == null) {
            return;
        }
        // 会话结束立即取消无敌；用 uuid 更稳妥（玩家可能已改名）。
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "cmi god " + player.getUniqueId() + " false -s");
    }

    // ================= 工具 =================

    public int clampDuration(int requested) {
        return Math.max(settings.getMinSeconds(), Math.min(requested, settings.getMaxSeconds()));
    }

    public boolean isSim(UUID playerId) {
        return activeSim.containsKey(playerId);
    }

    public int getRunningCount() {
        return running.get();
    }

    public int getQueueSize() {
        synchronized (queue) {
            return queue.size();
        }
    }

    public enum StartResult { STARTED, QUEUED, DENIED, DENIED_FULL }
}
