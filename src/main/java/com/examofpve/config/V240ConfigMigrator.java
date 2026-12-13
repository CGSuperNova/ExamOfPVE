package com.examofpve.config;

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
 * 2.4.0：把新增的可选配置键补写进旧版 config.yml（带备份、幂等）。
 *
 * <p>即便迁移失败也不影响运行：{@link V240Settings#parse(FileConfiguration)}
 * 对缺失键使用内置默认值。messages.yml 新消息由 ConfigManager 的
 * {@code setDefaults} 机制自动继承，无需迁移文件。</p>
 */
public final class V240ConfigMigrator {

    private V240ConfigMigrator() {
    }

    /** 新增键 → 默认值，按固定顺序写入，便于阅读。 */
    private static final List<String[]> DEFAULTS = List.of(
            new String[]{"settings.world-preparation.set-difficulty-hard", "true"},
            new String[]{"settings.world-preparation.restore-difficulty-on-end", "false"},
            new String[]{"settings.world-preparation.clear-mobs-on-start", "true"},
            new String[]{"settings.world-preparation.heal-player-on-start", "true"},
            new String[]{"settings.world-preparation.suppress-block-drops", "true"},
            new String[]{"settings.cooldown.formal-seconds", "300"},
            new String[]{"settings.coin-query-public", "true"},
            new String[]{"settings.reset.enabled", "true"},
            new String[]{"settings.reset.idle-prompt-seconds", "30"},
            new String[]{"settings.reset.cooldown-seconds", "30"},
            new String[]{"settings.reset.clearance-radius", "1"},
            new String[]{"simulation.cooldown-seconds", "300"}
    );

    /**
     * 在内存配置上补齐缺失的 2.4.0 键。
     *
     * @return 是否实际改动了配置
     */
    public static boolean migrateInMemory(FileConfiguration config) {
        if (config == null) {
            return false;
        }
        boolean changed = false;
        for (String[] entry : DEFAULTS) {
            if (config.isSet(entry[0])) {
                continue;
            }
            config.set(entry[0], parseDefault(entry[1]));
            changed = true;
        }
        return changed;
    }

    private static Object parseDefault(String raw) {
        if ("true".equals(raw)) {
            return true;
        }
        if ("false".equals(raw)) {
            return false;
        }
        return Integer.parseInt(raw);
    }

    /**
     * 迁移真实 config.yml：先备份原文件，再写回补齐后的配置。
     *
     * @return 是否实际写入了文件
     */
    public static boolean migrate(FileConfiguration config, File configFile, Logger logger) {
        if (!migrateInMemory(config)) {
            return false;
        }
        if (!backup(configFile, logger)) {
            logger.warning("备份 config.yml 失败，跳过 2.4.0 配置迁移（缺省值仍会在运行时生效）。");
            return false;
        }
        try {
            config.save(configFile);
            logger.info("已为旧配置补齐 " + DEFAULTS.size() + " 个 2.4.0 设置项（原文件已备份）。");
            return true;
        } catch (IOException e) {
            logger.warning("保存 2.4.0 迁移后的 config.yml 失败：" + e.getMessage()
                    + "（缺省值仍会在运行时生效）。");
            return false;
        }
    }

    private static boolean backup(File configFile, Logger logger) {
        if (configFile == null || !configFile.isFile()) {
            return false;
        }
        File backup = new File(configFile.getParentFile(),
                "config.yml.v240-legacy-" + LocalDate.now() + ".bak");
        try {
            Files.copy(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.warning("备份 config.yml 失败：" + e.getMessage());
            return false;
        }
    }

    /** 便于测试：从字符串加载内存配置后再迁移。 */
    public static YamlConfiguration fromString(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
        return config;
    }

    /** 便于测试：读取一份缺少全部 2.4.0 键的旧配置。 */
    public static List<String> defaultPaths() {
        List<String> paths = new ArrayList<>();
        for (String[] entry : DEFAULTS) {
            paths.add(entry[0]);
        }
        return paths;
    }
}
