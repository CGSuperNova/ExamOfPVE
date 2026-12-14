package com.examofpve.util;

/**
 * 2.4.1 第三方插件兼容的纯判定逻辑。
 *
 * <p>抽成无 Bukkit 依赖的静态方法，便于用单测覆盖所有分支；
 * 真正的实体类型判断由监听器完成后把布尔值传入。</p>
 */
public final class WorldCompatPolicy {

    private WorldCompatPolicy() {
    }

    /**
     * 考核世界里是否应移除某个生物。
     *
     * @param isMob    是否普通生物（{@code org.bukkit.entity.Mob}）；盔甲架等装饰实体不算
     * @param isPlayer 是否玩家（永不移除）
     * @param isTracked 是否已被本场考核追踪（考核怪的“白名单”）
     * @param enabled  兼容总开关是否开启
     */
    public static boolean shouldRemoveForeignMob(boolean isMob, boolean isPlayer,
                                                 boolean isTracked, boolean enabled) {
        return enabled && isMob && !isPlayer && !isTracked;
    }

    /**
     * 是否应取消“外部生物”造成的伤害。
     *
     * <p>典型场景：CrazyEnchantments 的召唤物替玩家攻击考核怪，若放行会
     * 推进击杀进度并触发怪物币掉落。只拦截“非玩家、非考核追踪生物”的攻击者。</p>
     */
    public static boolean shouldCancelForeignDamage(boolean damagerIsPlayer, boolean damagerIsMob,
                                                    boolean damagerTracked, boolean enabled) {
        return enabled && !damagerIsPlayer && damagerIsMob && !damagerTracked;
    }

    /**
     * 是否应取消“实体改方块”。
     *
     * <p>蠹虫虫蚀必须无条件拦截（否则地图不可逆损坏）；其余未追踪的外部生物
     * 也不允许改动考核地图。考核自己追踪的生物仍走原有“记录后恢复”流程。</p>
     */
    public static boolean shouldCancelBlockChange(boolean entityIsSilverfish, boolean entityIsMob,
                                                  boolean entityTracked, boolean blockSilverfish,
                                                  boolean removeForeign) {
        if (entityIsSilverfish && blockSilverfish) {
            return true;
        }
        return removeForeign && entityIsMob && !entityTracked;
    }
}
