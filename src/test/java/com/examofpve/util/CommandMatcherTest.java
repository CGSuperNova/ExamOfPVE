package com.examofpve.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandMatcherTest {

    @Test
    void matchesByExactLabel() {
        List<String> whitelist = List.of("/msg", "/tell");
        assertTrue(CommandMatcher.matches("/msg", whitelist));
        assertTrue(CommandMatcher.matches("/msg hello", whitelist));
        assertTrue(CommandMatcher.matches("/MSG", whitelist));
        assertTrue(CommandMatcher.matches("/tell hi", whitelist));
    }

    @Test
    void doesNotMatchOtherLabelsByPrefix() {
        List<String> whitelist = List.of("/msg");
        assertFalse(CommandMatcher.matches("/msgfoo", whitelist));
        assertFalse(CommandMatcher.matches("/message", whitelist));
    }

    @Test
    void entriesWithArgumentsMatchByFullPrefix() {
        List<String> whitelist = List.of("/msg hello");
        assertTrue(CommandMatcher.matches("/msg hello", whitelist));
        assertTrue(CommandMatcher.matches("/msg hello world", whitelist));
        assertFalse(CommandMatcher.matches("/msg hi", whitelist));
        assertFalse(CommandMatcher.matches("/msg", whitelist));
    }

    @Test
    void nullOrEmptyWhitelistNeverMatches() {
        assertFalse(CommandMatcher.matches("/msg", null));
        assertFalse(CommandMatcher.matches("/msg", List.of()));
        assertFalse(CommandMatcher.matches("/msg", List.of("", "  ")));
        assertFalse(CommandMatcher.matches(null, List.of("/msg")));
        assertFalse(CommandMatcher.matches("   ", List.of("/msg")));
    }

    @Test
    void blankEntriesAreIgnored() {
        assertTrue(CommandMatcher.matches("/spawn", java.util.Arrays.asList("", "/spawn")));
    }
}
