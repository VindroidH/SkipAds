package com.vindroid.skipads.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class RuleTextParserTest {
    private static final String IG = "com.instagram.android##desc~Patrocinado=>click desc~Más opciones->click text=Bloquear->click text=No es relevante";

    @Test
    public void parsesInstagramChain() {
        RuleTextParser.Result r = RuleTextParser.parse(IG);
        assertEquals(1, r.chains.size());
        assertEquals(0, r.errors.size());
        Chain c = r.chains.get(0);
        assertEquals("com.instagram.android", c.packageName);
        assertEquals(3, c.steps.size());
        assertEquals(Matcher.Field.DESC, c.trigger.field);
        assertEquals(Matcher.Op.CONTAINS, c.trigger.op);
        assertEquals("Patrocinado", c.trigger.value);
        assertEquals(Step.Verb.CLICK, c.steps.get(0).verb);
        assertEquals(800, c.steps.get(0).timeoutMs);
        assertEquals(1, c.lineNo);
    }

    @Test
    public void toleratesCrlfBomBlankAndComments() {
        String text = "\uFEFF! comentario\r\n\r\n" + IG + "\r\n   \r\n";
        RuleTextParser.Result r = RuleTextParser.parse(text);
        assertEquals(1, r.chains.size());
        assertEquals(0, r.errors.size());
        assertEquals("Patrocinado", r.chains.get(0).trigger.value);
        assertEquals("No es relevante", r.chains.get(0).steps.get(2).target.value);
    }

    @Test
    public void badLineDoesNotDropOthers() {
        String text = "com.a.b##text=X=>tap text=Y\n" + IG;
        RuleTextParser.Result r = RuleTextParser.parse(text);
        assertEquals(1, r.chains.size());
        assertEquals(1, r.errors.size());
        assertTrue(r.errors.get(0).startsWith("línea 1:"));
    }

    @Test
    public void rejectsChainWithoutSteps() {
        RuleTextParser.Result r = RuleTextParser.parse("com.a.b##text=X=>");
        assertEquals(0, r.chains.size());
        assertEquals(1, r.errors.size());
    }

    @Test
    public void rejectsInvalidPackage() {
        RuleTextParser.Result r = RuleTextParser.parse("com/a b##text=X=>back");
        assertEquals(0, r.chains.size());
        assertEquals(1, r.errors.size());
    }
}
