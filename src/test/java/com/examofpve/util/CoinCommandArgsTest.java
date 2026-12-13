package com.examofpve.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoinCommandArgsTest {

    @Test
    void noSilentFlag() {
        assertFalse(CoinCommandArgs.isSilent(new String[]{"coin", "give", "Player", "5"}));
        assertFalse(CoinCommandArgs.isSilent(new String[]{"coin", "take", "Player", "5"}));
    }

    @Test
    void silentAtTail() {
        assertTrue(CoinCommandArgs.isSilent(
                new String[]{"coin", "give", "Player", "5", "--silent"}));
    }

    @Test
    void silentIsCaseInsensitive() {
        assertTrue(CoinCommandArgs.isSilent(
                new String[]{"coin", "give", "Player", "5", "--SILENT"}));
        assertTrue(CoinCommandArgs.isSilent(
                new String[]{"coin", "set", "Player", "5", "--Silent"}));
    }

    @Test
    void flagOnlyScannedFromIndexFour() {
        // 玩家名恰好叫 --silent 不应被误判（下标 2）
        assertFalse(CoinCommandArgs.isSilent(
                new String[]{"coin", "give", "--silent", "5"}));
        // 数量位置（下标 3）也不扫描
        assertFalse(CoinCommandArgs.isSilent(
                new String[]{"coin", "give", "Player", "--silent"}));
    }

    @Test
    void nullAndShortArrays() {
        assertFalse(CoinCommandArgs.isSilent(null));
        assertFalse(CoinCommandArgs.isSilent(new String[]{}));
        assertFalse(CoinCommandArgs.isSilent(new String[]{"coin", "give", "Player"}));
    }

    // ---- 2.4.0 --force ----

    @Test
    void forceAtTail() {
        assertTrue(CoinCommandArgs.isForce(
                new String[]{"coin", "give", "Player", "5", "--force"}));
        assertTrue(CoinCommandArgs.isForce(
                new String[]{"coin", "give", "Player", "5", "--silent", "--force"}));
    }

    @Test
    void forceIsCaseInsensitiveAndIndexSafe() {
        assertTrue(CoinCommandArgs.isForce(
                new String[]{"coin", "give", "Player", "5", "--FORCE"}));
        // 玩家名/数量位置不扫描
        assertFalse(CoinCommandArgs.isForce(
                new String[]{"coin", "give", "--force", "5"}));
        assertFalse(CoinCommandArgs.isForce(
                new String[]{"coin", "give", "Player", "--force"}));
    }

    @Test
    void forceNullAndShort() {
        assertFalse(CoinCommandArgs.isForce(null));
        assertFalse(CoinCommandArgs.isForce(new String[]{"coin", "give", "Player", "5"}));
    }
}
