package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * 完成指定数量挑战的额外奖励（每个完成数量档位可完全自定义）：
 * 金币 / 经验 / 点券（走全局 settings.voucher-command 模板）/
 * 怪物币（coin，走全局 settings.coin-command 模板，2.0 新增）/ 自定义命令。
 */
public class ChallengeRewardConfig {

    private final double money;
    private final int exp;
    private final int points;
    private final long coin;
    private final List<String> commands;

    public ChallengeRewardConfig(double money, int exp, int points, List<String> commands) {
        this(money, exp, points, 0, commands);
    }

    public ChallengeRewardConfig(double money, int exp, int points, long coin, List<String> commands) {
        this.money = money;
        this.exp = exp;
        this.points = points;
        this.coin = Math.max(0, coin);
        this.commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
    }

    public static ChallengeRewardConfig parse(ConfigurationSection section) {
        if (section == null) {
            return new ChallengeRewardConfig(0, 0, 0, new ArrayList<>());
        }
        return new ChallengeRewardConfig(
                section.getDouble("money", 0.0),
                section.getInt("exp", 0),
                section.getInt("points", 0),
                section.getLong("coin", 0),
                section.getStringList("commands")
        );
    }

    public boolean isEmpty() {
        return money <= 0 && exp <= 0 && points <= 0 && coin <= 0 && commands.isEmpty();
    }

    public double getMoney() {
        return money;
    }

    public int getExp() {
        return exp;
    }

    public int getPoints() {
        return points;
    }

    public long getCoin() {
        return coin;
    }

    public List<String> getCommands() {
        return commands;
    }
}
