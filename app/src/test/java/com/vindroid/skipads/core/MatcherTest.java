package com.vindroid.skipads.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class MatcherTest {
    @Test
    public void equalsIgnoresCaseAndTrims() {
        Matcher m = new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, "bloquear");
        assertTrue(m.matches("  Bloquear ", null, null));
    }

    @Test
    public void containsAcrossFields() {
        Matcher m = new Matcher(Matcher.Field.ANY, Matcher.Op.CONTAINS, "patroc");
        assertTrue(m.matches(null, "Patrocinado", null));
    }

    @Test
    public void nullsNeverThrow() {
        Matcher m = new Matcher(Matcher.Field.ANY, Matcher.Op.CONTAINS, "x");
        assertFalse(m.matches(null, null, null));
    }

    @Test
    public void idFieldOnlyChecksId() {
        Matcher m = new Matcher(Matcher.Field.ID, Matcher.Op.EQUALS, "abc");
        assertFalse(m.matches("abc", "abc", null));
        assertTrue(m.matches(null, null, "abc"));
    }
}
