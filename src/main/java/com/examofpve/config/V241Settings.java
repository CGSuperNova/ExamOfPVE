package com.examofpve.config;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * 2.4.1 新增：第三方附魔插件（主要是 CrazyEnchantments）兼容设置。
 *
 * <p>CrazyEnchantments 会在考核世界中造成两类破坏：</p>
 * <ol>
 *   <li>召唤物（狼 / 铁傀儡 / 蜜蜂 / 僵尸 / 末影螨 / 蠹虫）无法被本插件识别与清除，
 *       残留在考核世界，且能替玩家击杀考核怪（连带刷怪物币）；</li>
 *   <li>蠹虫空闲时会钻进石头类方块，把它变成虫蚀方块（受 {@code mobGriefing} 控制），
 *       虫蚀方块被破坏又生成新的蠹虫，造成地图不可逆损坏。</li>
 * </ol>
 *
 * <p>全部键可选，缺失时用 {@link #DEFAULTS}；配合 {@link V241ConfigMigrator}
 * 在 reload 时把缺省键写回旧配置。</p>
 */
public record V241Settings(
        boolean compatEnabled,
        boolean removeForeignMobs,
        boolean denyMobGriefing,
        boolean blockSilverfishInfest,
        boolean blockForeignDamage) {

    /** 2.4.1 默认值（迁移器写回旧配置时也使用）。 */
    public static final V241Settings DEFAULTS = new V241Settings(true, true, true, true, true);

    public static V241Settings parse(FileConfiguration config) {
        if (config == null) {
            return DEFAULTS;
        }
        String base = "settings.compatibility.";
        return new V241Settings(
                config.getBoolean(base + "enabled", DEFAULTS.compatEnabled),
                config.getBoolean(base + "remove-foreign-mobs", DEFAULTS.removeForeignMobs),
                config.getBoolean(base + "deny-mob-griefing", DEFAULTS.denyMobGriefing),
                config.getBoolean(base + "block-silverfish-infest", DEFAULTS.blockSilverfishInfest),
                config.getBoolean(base + "block-foreign-damage", DEFAULTS.blockForeignDamage)
        );
    }
}
