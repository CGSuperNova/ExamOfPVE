package com.examofpve.util;

/**
 * 脏标记（2.3.3）：数据变更后只打标记，由定时批量落盘统一写回磁盘。
 *
 * <p>纯逻辑、无 Bukkit 依赖，便于单元测试。写盘失败时由调用方重新 {@link #mark()}
 * 保留标记，下一个周期自动重试。</p>
 */
public final class DirtyFlag {

    private boolean dirty;

    /** 标记存在未落盘的变更。 */
    public void mark() {
        this.dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    /**
     * 消费标记：若当前为脏则返回 true 并清除标记，否则返回 false。
     * 调用方应在消费后立刻尝试写盘，失败时重新 {@link #mark()}。
     */
    public boolean consume() {
        if (!dirty) {
            return false;
        }
        dirty = false;
        return true;
    }

    /** 直接清除标记（写盘成功后无需再调，consume 已清除）。 */
    public void clear() {
        this.dirty = false;
    }
}
