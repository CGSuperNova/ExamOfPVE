package com.examofpve.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SaveIntervalsTest {

    @Test
    void clampsWithinBounds() {
        assertEquals(SaveIntervals.MIN_SECONDS, SaveIntervals.clampSeconds(0));
        assertEquals(SaveIntervals.MIN_SECONDS, SaveIntervals.clampSeconds(-100));
        assertEquals(SaveIntervals.MIN_SECONDS, SaveIntervals.clampSeconds(1));
        assertEquals(SaveIntervals.MAX_SECONDS, SaveIntervals.clampSeconds(9999));
        assertEquals(SaveIntervals.MAX_SECONDS, SaveIntervals.clampSeconds(601));
    }

    @Test
    void keepsValidValues() {
        assertEquals(30, SaveIntervals.clampSeconds(30));
        assertEquals(5, SaveIntervals.clampSeconds(5));
        assertEquals(600, SaveIntervals.clampSeconds(600));
        assertEquals(120, SaveIntervals.clampSeconds(120));
    }

    @Test
    void convertsSecondsToTicks() {
        assertEquals(600L, SaveIntervals.toTicks(30));
        assertEquals(100L, SaveIntervals.toTicks(5));
        assertEquals(12000L, SaveIntervals.toTicks(600));
    }
}
