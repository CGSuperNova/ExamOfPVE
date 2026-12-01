package com.examofpve.sim;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ConfigManager;
import com.examofpve.config.ExamConfig;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /exam sim 子命令（2.0 原生模块）。
 *
 * <pre>
 *   /exam sim start &lt;模拟考核ID&gt; [秒数] [god|nogod]
 *   /exam sim queue                    查看排队情况
 *   /exam sim duration &lt;秒数&gt;          查看该秒数经夹取后的实际时长
 * </pre>
 *
 * <p>本类不注册独立命令，而是挂到 ExamCommand 的 switch 里，保持 /exam 一个入口。</p>
 */
public final class SimCommand {

    private final ExamOfPVEPlugin plugin;
    private final SimManager sim;
    private final SimSettings settings;

    public SimCommand(ExamOfPVEPlugin plugin, SimManager sim, SimSettings settings) {
        this.plugin = plugin;
        this.sim = sim;
        this.settings = settings;
    }

    /** 由 ExamCommand 转发进来，args 是去掉 "sim" 之后的参数。 */
    public boolean handle(CommandSender sender, String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!(sender instanceof Player player)) {
            cfg.send(sender, "only-player");
            return true;
        }
        if (!player.hasPermission("examofpve.use")) {
            cfg.send(player, "no-permission");
            return true;
        }
        if (args.length == 0) {
            usage(player);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "start" -> start(player, args);
            case "queue" -> cfg.send(player, "sim-queue-status", Map.of(
                    "running", String.valueOf(sim.getRunningCount()),
                    "waiting", String.valueOf(sim.getQueueSize())));
            case "duration" -> {
                if (args.length < 2) {
                    usage(player);
                    return true;
                }
                try {
                    int raw = Integer.parseInt(args[1]);
                    cfg.send(player, "sim-duration", Map.of(
                            "raw", String.valueOf(raw),
                            "applied", String.valueOf(sim.clampDuration(raw))));
                } catch (NumberFormatException e) {
                    cfg.send(player, "sim-duration-invalid");
                }
            }
            default -> usage(player);
        }
        return true;
    }

    private void start(Player player, String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (args.length < 2) {
            usage(player);
            return;
        }

        String examId = args[1];
        ExamConfig exam = cfg.getExam(examId);
        if (exam == null) {
            cfg.send(player, "exam-not-found", Map.of("exam", examId));
            return;
        }
        if (!settings.isSimExamId(examId)) {
            cfg.send(player, "sim-not-sim", Map.of("prefix", settings.getIdPrefix()));
            return;
        }

        // 秒数：缺省用配置里的最大时长（60 分钟）；非法直接提示。
        int seconds = settings.getMaxSeconds();
        if (args.length >= 3) {
            try {
                seconds = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                cfg.send(player, "sim-duration-invalid");
                return;
            }
        }

        // 无敌：必须显式传 god/nogod。个人偏好由菜单层（TrMenu/CMI alias）读取，
        // 本命令不引入 PlaceholderAPI 依赖，保持零硬依赖。
        boolean god = args.length >= 4 && args[3].equalsIgnoreCase("god");

        SimManager.StartResult result = sim.request(player, examId, seconds, god);
        switch (result) {
            case STARTED, QUEUED -> { /* SimManager 已发送对应提示 */ }
            case DENIED_FULL -> cfg.send(player, "sim-server-full");
            case DENIED -> cfg.send(player, "sim-denied");
        }
    }

    private void usage(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        cfg.send(player, "sim-usage-1");
        cfg.send(player, "sim-usage-2");
        cfg.send(player, "sim-usage-3");
    }

    /**
     * 由 ExamCommand.onTabComplete 转发进来，args 是去掉 "sim" 之后的参数。
     */
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return filter(List.of("start", "queue", "duration"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            List<String> ids = new ArrayList<>();
            for (ExamConfig exam : plugin.getConfigManager().getExams()) {
                if (settings.isSimExamId(exam.getId())) {
                    ids.add(exam.getId());
                }
            }
            return filter(ids, args[1]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("start")) {
            return filter(List.of("god", "nogod"), args[3]);
        }
        return List.of();
    }

    private List<String> filter(List<String> opts, String prefix) {
        List<String> r = new ArrayList<>();
        for (String o : opts) {
            if (o.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) {
                r.add(o);
            }
        }
        return r;
    }
}
