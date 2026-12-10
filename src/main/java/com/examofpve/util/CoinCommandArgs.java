package com.examofpve.util;

/** 怪物币管理命令的参数解析（2.3.3），纯逻辑便于单测。 */
public final class CoinCommandArgs {

    public static final String SILENT_FLAG = "--silent";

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
}
