package com.examofpve.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirtyFlagTest {

    @Test
    void startsClean() {
        DirtyFlag flag = new DirtyFlag();
        assertFalse(flag.isDirty());
        assertFalse(flag.consume(), "干净状态消费应返回 false");
    }

    @Test
    void markThenConsumeOnce() {
        DirtyFlag flag = new DirtyFlag();
        flag.mark();
        assertTrue(flag.isDirty());
        assertTrue(flag.consume(), "首次消费应返回 true");
        assertFalse(flag.isDirty(), "消费后应清除标记");
        assertFalse(flag.consume(), "重复消费应返回 false");
    }

    @Test
    void writeFailureCanReMarkForRetry() {
        DirtyFlag flag = new DirtyFlag();
        flag.mark();
        assertTrue(flag.consume()); // 模拟 flush 取出标记后写盘失败
        flag.mark();               // 写失败重新打标记，下个周期重试
        assertTrue(flag.isDirty());
        assertTrue(flag.consume());
    }

    @Test
    void multipleMarksCollapseToSingleFlush() {
        DirtyFlag flag = new DirtyFlag();
        flag.mark();
        flag.mark();
        flag.mark();
        assertTrue(flag.consume(), "多次变更只触发一次写盘");
        assertFalse(flag.consume());
    }

    @Test
    void clearResetsDirtyState() {
        DirtyFlag flag = new DirtyFlag();
        flag.mark();
        flag.clear();
        assertFalse(flag.isDirty());
        assertFalse(flag.consume());
    }
}
