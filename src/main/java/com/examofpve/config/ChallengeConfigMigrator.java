package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * 2.3.4：把旧版 config.yml 的 challenges 节从纯数字写法迁移为带显示名的对象写法。
 *
 * <p>旧：{@code half-health: 1.4} → 新：{@code half-health: {name: "生命减半", multiplier: 1.4}}。
 * 迁移前备份 config.yml，且幂等（已是对象写法的项跳过）。即使迁移失败，
 * {@link ChallengeConfig#load(ConfigurationSection)} 也能直接读旧格式，不影响运行。</p>
 */
public final class ChallengeConfigMigrator {

    private ChallengeConfigMigrator() {
    }

    /**
     * @return 本次是否实际改写并保存了 config.yml
     */
    public static boolean migrate(FileConfiguration config, File configFile, Logger logger) {
        ConfigurationSection challenges = config.getConfigurationSection("challenges");
        if (challenges == null) {
            return false;
        }

        // 收集需要升级的项（纯数字，非配置节）
        record Pending(String key, double multiplier) {
        }
        List<Pending> pending = new ArrayList<>();
        for (String key : challenges.getKeys(false)) {
            if (challenges.isConfigurationSection(key)) {
                continue; // 已是新格式
            }
            double value = challenges.getDouble(key, -1);
            if (value > 0) {
                pending.add(new Pending(key, value));
            }
        }
        if (pending.isEmpty()) {
            return false;
        }

        if (!backup(configFile, logger)) {
            logger.warning("备份 config.yml 失败，跳过挑战配置迁移（旧格式仍可正常使用）。");
            return false;
        }

        for (Pending item : pending) {
            String canonical = ChallengeConfig.canonicalId(item.key());
            String name = ChallengeConfig.defaultDisplayName(canonical);
            ConfigurationSection child = challenges.createSection(item.key());
            child.set("name", name);
            child.set("multiplier", item.multiplier());
        }

        try {
            config.save(configFile);
            logger.info("已将 " + pending.size() + " 个挑战配置迁移为新格式（含中文显示名），原文件已备份。");
            return true;
        } catch (IOException e) {
            logger.warning("保存迁移后的 config.yml 失败：" + e.getMessage()
                    + "（旧格式仍可正常使用）。");
            return false;
        }
    }

    private static boolean backup(File configFile, Logger logger) {
        if (configFile == null || !configFile.isFile()) {
            return false;
        }
        String name = "config.yml.challenge-legacy-" + LocalDate.now() + ".bak";
        File backup = new File(configFile.getParentFile(), name);
        try {
            Files.copy(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.warning("备份 config.yml 失败：" + e.getMessage());
            return false;
        }
    }

    /** 便于测试：在内存配置上执行迁移逻辑，不涉及文件 IO。 */
    public static boolean migrateInMemory(YamlConfiguration config) {
        ConfigurationSection challenges = config.getConfigurationSection("challenges");
        if (challenges == null) {
            return false;
        }
        boolean changed = false;
        for (String key : new ArrayList<>(challenges.getKeys(false))) {
            if (challenges.isConfigurationSection(key)) {
                continue;
            }
            double value = challenges.getDouble(key, -1);
            if (value <= 0) {
                continue;
            }
            String canonical = ChallengeConfig.canonicalId(key);
            String name = ChallengeConfig.defaultDisplayName(canonical);
            challenges.set(key, null);
            ConfigurationSection child = challenges.createSection(key);
            child.set("name", name);
            child.set("multiplier", value);
            changed = true;
        }
        return changed;
    }
}
