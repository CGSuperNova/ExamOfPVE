package com.examofpve.util;

/** 怪物币管理命令的参数解析（2.3.3），纯逻辑便于单测。 */
public final class CoinCommandArgs {

    public static final String SILENT_FLAG = "--silent";
    /** 2.4.0：管理员显式覆盖无敌模拟禁币（仅用于补偿）。 */
    public static final String FORCE_FLAG = "--force";

    private CoinCommandArgs() {
    }

    /**
     * 判断 /exam coin give|take|set 是否带静默参数。
     *
     * <p>命令参数形如 {@code ["coin", "give", "<玩家>", "<数量>", "--silent"]}，
     * 静默标志只从下标 4 起扫描，避免把玩家名或数量误判为标志。</p>
     */
    public static boolean isSilent(String[] args) {
        if (args == null || args.length <= 4) {
            return false;
        }
        for (int i = 4; i < args.length; i++) {
            if (SILENT_FLAG.equalsIgnoreCase(args[i])) {
                return true;
            }
        }
        return false;
    }

    /** 判断 /exam coin give 是否带 --force（从下标 4 起扫描，避免误判玩家名/数量）。 */
    public static boolean isForce(String[] args) {
        if (args == null || args.length <= 4) {
            return false;
        }
        for (int i = 4; i < args.length; i++) {
            if (FORCE_FLAG.equalsIgnoreCase(args[i])) {
                return true;
            }
        }
        return false;
    }
}
