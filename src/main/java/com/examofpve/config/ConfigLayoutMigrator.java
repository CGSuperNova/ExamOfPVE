package com.examofpve.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * 旧版集中式配置迁移器。
 *
 * <p>旧版把考核放在 config.yml 的 {@code exams} 节，把怪物池放在
 * {@code mob-pools} 节。本类在启动/重载时检测这些节，将每个考核与怪物池
 * 分别写入 {@code Exams/<id>.yml} 与 {@code mob_pools/<id>.yml}，并备份
 * 原 config.yml。全部迁移成功后，旧节才会从 config.yml 中移除。</p>
 */
public final class ConfigLayoutMigrator {

    public static final String EXAMS_DIR = "Exams";
    public static final String MOB_POOLS_DIR = "mob_pools";
    public static final String LEGACY_EXAMS = "exams";
    public static final String LEGACY_MOB_POOLS = "mob-pools";

    private static final DateTimeFormatter BACKUP_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private ConfigLayoutMigrator() {
    }

    /**
     * 检测并迁移旧配置。
     *
     * @return 是否检测到旧配置并执行了迁移
     */
    public static boolean migrate(FileConfiguration config, File configFile,
                                  File dataFolder, Logger logger) {
        ConfigurationSection oldExams = config.getConfigurationSection(LEGACY_EXAMS);
        ConfigurationSection oldPools = config.getConfigurationSection(LEGACY_MOB_POOLS);
        if (oldExams == null && oldPools == null) {
            return false;
        }

        backup(configFile, dataFolder, logger);
        logger.info("检测到旧版集中式配置，正在拆分到 Exams/ 与 mob_pools/ ...");

        boolean examsOk = oldExams == null || migrateExams(oldExams, dataFolder, logger);
        boolean poolsOk = oldPools == null || migratePools(oldPools, dataFolder, logger);

        boolean changed = false;
        if (oldExams != null && examsOk) {
            config.set(LEGACY_EXAMS, null);
            changed = true;
        }
        if (oldPools != null && poolsOk) {
            config.set(LEGACY_MOB_POOLS, null);
            changed = true;
        }

        if (changed) {
            try {
                config.save(configFile);
                if (examsOk && poolsOk) {
                    logger.info("旧版 exams / mob-pools 已迁移并从 config.yml 移除。");
                } else {
                    logger.warning("部分旧配置迁移失败，已保留失败的部分在 config.yml 中。");
                }
            } catch (IOException e) {
                logger.warning("保存迁移后的 config.yml 失败：" + e.getMessage());
            }
        }
        return true;
    }

    private static void backup(File configFile, File dataFolder, Logger logger) {
        if (configFile == null || !configFile.isFile()) {
            return;
        }
        String name = "config.yml.legacy-" + LocalDateTime.now().format(BACKUP_TIME) + ".bak";
        File backup = new File(dataFolder, name);
        try {
            Files.copy(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            logger.info("已备份旧版 config.yml 到 " + backup.getName());
        } catch (IOException e) {
            logger.warning("备份旧版 config.yml 失败：" + e.getMessage());
        }
    }

    private static boolean migrateExams(ConfigurationSection oldExams, File dataFolder, Logger logger) {
        File dir = new File(dataFolder, EXAMS_DIR);
        if (!ensureDirectory(dir, logger)) {
            return false;
        }
        int migrated = 0;
        boolean allOk = true;
        for (String id : oldExams.getKeys(false)) {
            if (!isSafeId(id)) {
                logger.warning("旧考核 ID 包含不安全字符，未迁移：" + id);
                allOk = false;
                continue;
            }
            ConfigurationSection section = oldExams.getConfigurationSection(id);
            if (section == null) {
                logger.warning("旧考核 " + id + " 不是有效配置节，未迁移。");
                allOk = false;
                continue;
            }
            File target = new File(dir, id + ".yml");
            if (target.exists()) {
                logger.info("考核文件已存在，保留现有文件并跳过旧配置：" + target.getName());
                continue;
            }
            YamlConfiguration out = new YamlConfiguration();
            out.options().setHeader(List.of("考核 " + id + "（由旧版 config.yml 自动迁移）"));
            copySection(section, out);
            try {
                out.save(target);
                migrated++;
            } catch (IOException e) {
                logger.warning("写入考核文件失败 " + target.getName() + "：" + e.getMessage());
                allOk = false;
            }
        }
        logger.info("已迁移 " + migrated + " 个考核到 " + EXAMS_DIR + "/。");
        return allOk;
    }

    private static boolean migratePools(ConfigurationSection oldPools, File dataFolder, Logger logger) {
        File dir = new File(dataFolder, MOB_POOLS_DIR);
        if (!ensureDirectory(dir, logger)) {
            return false;
        }
        int migrated = 0;
        boolean allOk = true;
        for (String id : oldPools.getKeys(false)) {
            if (!isSafeId(id)) {
                logger.warning("旧怪物池 ID 包含不安全字符，未迁移：" + id);
                allOk = false;
                continue;
            }
            List<?> entries = oldPools.getList(id);
            if (entries == null || entries.isEmpty()) {
                logger.warning("旧怪物池 " + id + " 不是有效列表，未迁移。");
                allOk = false;
                continue;
            }
            File target = new File(dir, id + ".yml");
            if (target.exists()) {
                logger.info("怪物池文件已存在，保留现有文件并跳过旧配置：" + target.getName());
                continue;
            }
            YamlConfiguration out = new YamlConfiguration();
            out.options().setHeader(List.of("怪物池 " + id + "（由旧版 config.yml 自动迁移）"));
            out.set("mobs", entries);
            try {
                out.save(target);
                migrated++;
            } catch (IOException e) {
                logger.warning("写入怪物池文件失败 " + target.getName() + "：" + e.getMessage());
                allOk = false;
            }
        }
        logger.info("已迁移 " + migrated + " 个怪物池到 " + MOB_POOLS_DIR + "/。");
        return allOk;
    }

    private static boolean ensureDirectory(File dir, Logger logger) {
        if (dir.isDirectory()) {
            return true;
        }
        if (dir.mkdirs()) {
            return true;
        }
        logger.warning("无法创建配置文件夹：" + dir.getAbsolutePath());
        return false;
    }

    private static boolean isSafeId(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]+");
    }

    /**
     * 递归复制配置节，避免把 MemorySection 直接塞进新配置导致嵌套数据丢失。
     */
    private static void copySection(ConfigurationSection source, ConfigurationSection target) {
        for (String key : source.getKeys(false)) {
            Object value = source.get(key);
            if (value instanceof ConfigurationSection child) {
                copySection(child, target.createSection(key));
            } else {
                target.set(key, value);
            }
        }
    }
}
