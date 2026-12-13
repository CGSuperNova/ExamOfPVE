package com.examofpve.util;

/**
 * 2.4.0：怪物币获取闸门（纯逻辑，便于单测）。
 *
 * <p>规则：无敌模拟考核不获得怪物币；管理员显式 --force 可覆盖（用于补偿）。</p>
 */
public final class CoinGainPolicy {

    private CoinGainPolicy() {
    }

    /**
     * 是否拦截本次怪物币发放。
     *
     * @param simulation 目标是否处于模拟考核
     * @param god        该模拟是否启用无敌
     * @param force      管理员是否显式指定 --force
     */
    public static boolean shouldBlock(boolean simulation, boolean god, boolean force) {
        return simulation && god && !force;
    }
}
