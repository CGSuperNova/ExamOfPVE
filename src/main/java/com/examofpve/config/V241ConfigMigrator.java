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
 * 2.4.1：把新增的第三方插件兼容键补写进旧版 config.yml（带备份、幂等）。
 *
 * <p>即使迁移失败也不影响运行：{@link V241Settings#parse(FileConfiguration)}
 * 对缺失键使用内置默认值。</p>
 */
public final class V241ConfigMigrator {

    private V241ConfigMigrator() {
    }

    private static final List<String[]> DEFAULTS = List.of(
            new String[]{"settings.compatibility.enabled", "true"},
            new String[]{"settings.compatibility.remove-foreign-mobs", "true"},
            new String[]{"settings.compatibility.deny-mob-griefing", "true"},
            new String[]{"settings.compatibility.block-silverfish-infest", "true"},
            new String[]{"settings.compatibility.block-foreign-damage", "true"}
    );

    /** 在内存配置上补齐缺失的 2.4.1 键。返回是否实际改动。 */
    public static boolean migrateInMemory(FileConfiguration config) {
        if (config == null) {
            return false;
        }
        boolean changed = false;
        for (String[] entry : DEFAULTS) {
            if (config.isSet(entry[0])) {
                continue;
            }
            config.set(entry[0], Boolean.parseBoolean(entry[1]));
            changed = true;
        }
        return changed;
    }

    /** 迁移真实 config.yml：先备份原文件，再写回补齐后的配置。 */
    public static boolean migrate(FileConfiguration config, File configFile, Logger logger) {
        if (!migrateInMemory(config)) {
            return false;
        }
        if (!backup(configFile, logger)) {
            logger.warning("备份 config.yml 失败，跳过 2.4.1 兼容配置迁移（缺省值仍会在运行时生效）。");
            return false;
        }
        try {
            config.save(configFile);
            logger.info("已为旧配置补齐 " + DEFAULTS.size() + " 个 2.4.1 兼容设置项（原文件已备份）。");
            return true;
        } catch (IOException e) {
            logger.warning("保存 2.4.1 迁移后的 config.yml 失败：" + e.getMessage()
                    + "（缺省值仍会在运行时生效）。");
            return false;
        }
    }

    private static boolean backup(File configFile, Logger logger) {
        if (configFile == null || !configFile.isFile()) {
            return false;
        }
        File backup = new File(configFile.getParentFile(),
                "config.yml.v241-legacy-" + LocalDate.now() + ".bak");
        try {
            Files.copy(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.warning("备份 config.yml 失败：" + e.getMessage());
            return false;
        }
    }

    /** 便于测试：读取一份缺少全部 2.4.1 键的旧配置。 */
    public static List<String> defaultPaths() {
        List<String> paths = new ArrayList<>();
        for (String[] entry : DEFAULTS) {
            paths.add(entry[0]);
        }
        return paths;
    }

    /** 便于测试：从字符串加载内存配置。 */
    public static YamlConfiguration fromString(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
        return config;
    }
}
