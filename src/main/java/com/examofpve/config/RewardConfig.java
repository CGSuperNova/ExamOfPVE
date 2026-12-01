package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * 考核成功后的奖励配置：金币（Vault）、经验值、怪物币（coin，走 settings.coin-command
 * 模板，2.0 新增）、自定义命令。
 */
public class RewardConfig {

    private final double money;
    private final int exp;
    private final long coin;
    private final List<String> commands;

    public RewardConfig(double money, int exp, List<String> commands) {
        this(money, exp, 0, commands);
    }

    public RewardConfig(double money, int exp, long coin, List<String> commands) {
        this.money = money;
        this.exp = exp;
        this.coin = Math.max(0, coin);
        this.commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
    }

    public static RewardConfig parse(ConfigurationSection section) {
        if (section == null) {
            return new RewardConfig(0.0, 0, new ArrayList<>());
        }
        return new RewardConfig(
                section.getDouble("money", 0.0),
                section.getInt("exp", 0),
                section.getLong("coin", 0),
                section.getStringList("commands")
        );
    }

    public double getMoney() {
        return money;
    }

    public int getExp() {
        return exp;
    }

    public long getCoin() {
        return coin;
    }

    public List<String> getCommands() {
        return commands;
    }
}
