package com.examofpve.util;

import java.util.List;
import java.util.Locale;

/**
 * 考核命令白名单匹配工具（2.0 抽取自 PlayerListener，供全局/考核级白名单共用）。
 *
 * <p>匹配规则：</p>
 * <ul>
 *   <li>按"命令标签"精确匹配：配置 "/msg" 只放行 /msg 本身及其参数，不会放行 /msgfoo；</li>
 *   <li>白名单项带参数（如 "/msg hello"）时按完整前缀匹配。</li>
 * </ul>
 */
public final class CommandMatcher {

    private CommandMatcher() {
    }

    /**
     * 消息文本（以 / 开头，已 trim）是否命中白名单。
     *
     * @param text    玩家输入的完整命令文本，如 "/msg hello"
     * @param allowed 白名单列表；null 视为空（不命中）
     */
    public static boolean matches(String text, List<String> allowed) {
        if (allowed == null || allowed.isEmpty() || text == null || text.isBlank()) {
            return false;
        }
        String t = text.trim().toLowerCase(Locale.ROOT);
        String label = t.split("\\s+", 2)[0];
        for (String entry : allowed) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String e = entry.trim().toLowerCase(Locale.ROOT);
            if (e.equals(label)) {
                return true;
            }
            if (e.indexOf(' ') >= 0 && (t.equals(e) || t.startsWith(e + " "))) {
                return true;
            }
        }
        return false;
    }
}
