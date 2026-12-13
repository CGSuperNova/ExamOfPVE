package com.examofpve.placeholderapi;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ExamConfig;
import com.examofpve.manager.DataManager;
import com.examofpve.manager.ExamManager;
import com.examofpve.session.ExamSession;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PlaceholderAPI 扩展：注册 %examofpve_*% 变量。
 *
 * <pre>
 * 玩家相关（%examofpve_xxx% 需由在线玩家触发，或用 PAPI 的 %xxx_player% 指定目标）：
 *   in_exam                  是否正在考核（true/false）
 *   exam_id                  当前考核 id
 *   multiplier               当前考核最终挑战倍率（未考核时为 1）
 *   current_multiplier       当前玩家已选择挑战的最终倍率（未考核也可用）
 *   selectedchallenges       已选挑战数量
 *   selectedchallenges_list  已选挑战 id 列表（逗号分隔）
 *   selectedchallenges_names 已选挑战中文名列表（2.3.4，逗号分隔）
 *   cooldown_formal          正式考核剩余冷却秒数（2.4.0，0 = 无冷却）
 *   cooldown_sim             模拟考核剩余冷却秒数（2.4.0，0 = 无冷却）
 *   challenge_&lt;id&gt;           玩家是否已启用挑战 &lt;id&gt;（true/false）
 *   challenge_name_&lt;id&gt;      某挑战的中文显示名（2.3.4，未配置用内置默认）
 *   stats_&lt;id&gt;_plays        某考核参加次数
 *   stats_&lt;id&gt;_wins         某考核成功次数
 *   stats_&lt;id&gt;_best         某考核最佳用时（秒）
 *   stats_&lt;id&gt;_best_fmt      某考核最佳用时（格式化 mm:ss，无则为"无"）
 *   stats_&lt;id&gt;_coin_earned   某考核累计通关怪物币
 *   coin                     怪物币余额（2.1 原生账本）
 *   coin_earned              全部考核累计通关怪物币（2.1）
 *   shop_&lt;商品id&gt;_price       商城商品单价（2.2；商品不存在为空）
 *   shop_&lt;商品id&gt;_limit       商城商品周期购买上限（2.2；无上限为 -1）
 *   shop_&lt;商品id&gt;_remaining   当前周期剩余可购数量（2.2；= 上限-已购，随购买减少、周期切换回满，无上限 -1）
 *
 * 全局：
 *   available_exams          当前可参加（开放中）的考核 id 列表（逗号分隔，无则空；不含模拟考核）
 *   total_playing            所有考核进行中总人数
 *   playing_&lt;id&gt;             某考核当前人数
 *   open_&lt;id&gt;               某考核是否开放（true/false）
 *   top_&lt;id&gt;_&lt;rank&gt;_name     某考核排行榜第 rank 名玩家名（rank 1~10）
 *   top_&lt;id&gt;_&lt;rank&gt;_time     某考核排行榜第 rank 名成绩（秒）
 * </pre>
 */
public class PlaceholderAPIExpansion extends PlaceholderExpansion {

    /**
     * 排行榜变量：top_&lt;id&gt;_&lt;rank&gt;_&lt;field&gt;。
     * 2.0 起容量可配（settings.leaderboard-size，最多 50），rank 支持两位数。
     */
    private static final Pattern TOP_PATTERN =
            Pattern.compile("top_(.+)_([1-9][0-9]?)_(name|time|fmt)");
    /** 个人名次变量：rank_&lt;id&gt;_pos（2.0，悬浮字"你的排名"用）。 */
    private static final Pattern RANK_PATTERN =
            Pattern.compile("rank_(.+)_pos");

    private final ExamOfPVEPlugin plugin;

    public PlaceholderAPIExpansion(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "examofpve";
    }

    @Override
    public String getAuthor() {
        return "ExamOfPVE";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (params == null) {
            return "";
        }
        String p = params.toLowerCase(Locale.ROOT);
        DataManager dm = plugin.getDataManager();
        ExamManager em = plugin.getExamManager();

        // ---- 玩家相关变量 ----
        if (player != null) {
            ExamSession session = em.getSession(player.getUniqueId());
            switch (p) {
                case "in_exam" -> {
                    return session != null ? "true" : "false";
                }
                case "exam_id" -> {
                    return session != null ? session.getExam().getId() : "";
                }
                case "multiplier" -> {
                    return session != null
                            ? ExamManager.formatMultiplier(session.getMultiplier()) : "1";
                }
                case "current_multiplier" -> {
                    return ExamManager.formatMultiplier(plugin.getConfigManager()
                            .getChallengeConfig()
                            .calculateMultiplier(dm.getSelectedChallenges(player.getUniqueId())));
                }
                case "selectedchallenges" -> {
                    return String.valueOf(dm.getSelectedChallenges(player.getUniqueId()).size());
                }
                case "selectedchallenges_list" -> {
                    return String.join(", ", dm.getSelectedChallenges(player.getUniqueId()));
                }
                case "selectedchallenges_names" -> {
                    // 2.3.4：已选挑战的中文显示名列表（逗号分隔）
                    var cfg = plugin.getConfigManager().getChallengeConfig();
                    return dm.getSelectedChallenges(player.getUniqueId()).stream()
                            .map(cfg::getDisplayName)
                            .collect(java.util.stream.Collectors.joining(", "));
                }
                case "total_wins" -> {
                    // 全考核总通关数（2.0，悬浮字总进度用）
                    return String.valueOf(dm.getTotalWins(player.getUniqueId()));
                }
                case "coin" -> {
                    // 怪物币余额（2.1 原生账本，商城/悬浮字用）
                    return String.valueOf(dm.getCoin(player.getUniqueId()));
                }
                case "coin_earned" -> {
                    // 累计通关获得怪物币（2.1，全部考核合计）
                    return String.valueOf(dm.getTotalCoinEarned(player.getUniqueId()));
                }
                case "cooldown_formal" -> {
                    // 2.4.0 R5：正式考核剩余冷却秒数（0 = 无冷却，便于 TrMenu 条件展示）
                    return plugin.getCooldownManager() == null
                            ? "0" : String.valueOf(plugin.getCooldownManager()
                            .remainingFormal(player.getUniqueId()));
                }
                case "cooldown_sim" -> {
                    // 2.4.0 R5：模拟考核剩余冷却秒数
                    return plugin.getCooldownManager() == null
                            ? "0" : String.valueOf(plugin.getCooldownManager()
                            .remainingSim(player.getUniqueId()));
                }
                default -> {
                    // 继续向下处理 challenge_* / stats_*
                }
            }

            if (p.startsWith("challenge_name_")) {
                // 2.3.4：某挑战的中文显示名，id 中下划线/连字符均兼容
                String id = p.substring("challenge_name_".length()).replace('_', '-');
                return plugin.getConfigManager().getChallengeConfig().getDisplayName(id);
            }

            if (p.startsWith("challenge_")) {
                // 挑战 id 使用连字符（如 half-health），占位符中下划线/连字符均兼容
                String id = p.substring("challenge_".length()).replace('_', '-');
                return dm.getSelectedChallenges(player.getUniqueId()).contains(id)
                        ? "true" : "false";
            }

            if (p.startsWith("stats_")) {
                String rest = p.substring("stats_".length());
                if (rest.endsWith("_plays")) {
                    String id = rest.substring(0, rest.length() - "_plays".length());
                    return String.valueOf(dm.getStats(player.getUniqueId(), id).plays);
                }
                if (rest.endsWith("_wins")) {
                    String id = rest.substring(0, rest.length() - "_wins".length());
                    return String.valueOf(dm.getStats(player.getUniqueId(), id).wins);
                }
                if (rest.endsWith("_best_fmt")) {
                    String id = rest.substring(0, rest.length() - "_best_fmt".length());
                    double t = dm.getStats(player.getUniqueId(), id).bestTime;
                    return t > 0 ? formatTime(t) : "无";
                }
                if (rest.endsWith("_best")) {
                    String id = rest.substring(0, rest.length() - "_best".length());
                    return String.valueOf(dm.getStats(player.getUniqueId(), id).bestTime);
                }
                if (rest.endsWith("_coin_earned")) {
                    // 累计通关获得怪物币（2.0）
                    String id = rest.substring(0, rest.length() - "_coin_earned".length());
                    return String.valueOf(dm.getStats(player.getUniqueId(), id).coinEarned);
                }
            }

            if (p.startsWith("shop_")) {
                // 商城商品变量（2.2）：shop_<商品ID>_price / _limit / _remaining
                // 商品 ID 可含下划线，按后缀切分；商品不存在返回空串。
                String rest = p.substring("shop_".length());
                com.examofpve.shop.ShopManager shop = plugin.getShopManager();
                if (rest.endsWith("_price")) {
                    var item = shop.getItem(rest.substring(0, rest.length() - "_price".length()));
                    return item == null ? "" : String.valueOf(item.getPrice());
                }
                if (rest.endsWith("_limit")) {
                    var item = shop.getItem(rest.substring(0, rest.length() - "_limit".length()));
                    // 无上限返回 -1（与 remaining 的"无上限"语义一致）
                    return item == null ? "" : String.valueOf(
                            item.hasBuyLimit() ? item.getLimitAmount() : -1);
                }
                if (rest.endsWith("_remaining")) {
                    var item = shop.getItem(rest.substring(0, rest.length() - "_remaining".length()));
                    if (item == null) {
                        return "";
                    }
                    // 当前周期内：上限 - 已购；随购买即时减少、周期切换后自动回满（无上限 -1）
                    return String.valueOf(shop.getRemaining(player, item.getId()));
                }
            }
        }

        // ---- 全局变量 ----
        if (p.equals("available_exams")) {
            List<String> ids = new ArrayList<>();
            for (ExamConfig exam : plugin.getConfigManager().getExams()) {
                if (plugin.getSimSettings().isSimExamId(exam.getId())) {
                    continue; // 模拟考核不进"可参加"列表（2.3.2，玩家无感知）
                }
                if (exam.getOpenWindow() == null || exam.getOpenWindow().isOpenNow()) {
                    ids.add(exam.getId());
                }
            }
            return String.join(", ", ids);
        }
        if (p.equals("total_playing")) {
            return String.valueOf(em.getTotalPlaying());
        }
        if (p.startsWith("playing_")) {
            return String.valueOf(em.countPlaying(p.substring("playing_".length())));
        }
        if (p.startsWith("open_")) {
            ExamConfig exam = plugin.getConfigManager().getExam(p.substring("open_".length()));
            if (exam == null) {
                return "false";
            }
            return exam.getOpenWindow() == null || exam.getOpenWindow().isOpenNow()
                    ? "true" : "false";
        }
        Matcher m = TOP_PATTERN.matcher(p);
        if (m.matches()) {
            String examId = m.group(1);
            int rank = Integer.parseInt(m.group(2));
            String field = m.group(3);
            List<DataManager.LeaderboardEntry> lb = dm.getLeaderboard(examId);
            if (rank < 1 || rank > lb.size()) {
                return "";
            }
            DataManager.LeaderboardEntry entry = lb.get(rank - 1);
            return switch (field) {
                case "name" -> entry.name();
                case "fmt" -> entry.timeSeconds() > 0 ? formatTime(entry.timeSeconds()) : "";
                default -> String.valueOf(entry.timeSeconds());
            };
        }
        // 个人名次：rank_<id>_pos（悬浮字"你的排名"；无成绩返回空）
        Matcher rankMatcher = RANK_PATTERN.matcher(p);
        if (rankMatcher.matches() && player != null) {
            String examId = rankMatcher.group(1);
            List<DataManager.LeaderboardEntry> lb = dm.getLeaderboard(examId);
            String uuid = player.getUniqueId().toString();
            for (int i = 0; i < lb.size(); i++) {
                if (uuid.equals(lb.get(i).uuid())) {
                    return String.valueOf(i + 1);
                }
            }
            return "";
        }
        return "";
    }

    private String formatTime(double seconds) {
        int total = (int) Math.round(seconds);
        return String.format("%d:%02d", total / 60, total % 60);
    }
}
