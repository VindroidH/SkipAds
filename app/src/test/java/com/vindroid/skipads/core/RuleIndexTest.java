package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class RuleIndexTest {
    private static Chain chain(String pkg, int line) {
        List<Step> steps = new ArrayList<Step>();
        steps.add(new Step(Step.Verb.BACK, null, Step.DEFAULT_TIMEOUT_MS));
        return new Chain(pkg, new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, "x"), steps, line);
    }

    @Test
    public void groupsByPackage() {
        List<Chain> all = new ArrayList<Chain>();
        all.add(chain("a.app", 1));
        all.add(chain("b.app", 2));
        all.add(chain("a.app", 3));
        RuleIndex idx = RuleIndex.of(all);
        assertEquals(2, idx.forPackage("a.app").size());
        assertEquals(1, idx.forPackage("b.app").size());
        assertEquals(3, idx.forPackage("a.app").get(1).lineNo);
        assertEquals(2, idx.packages().size());
        assertTrue(idx.packages().contains("b.app"));
    }

    @Test
    public void unknownPackageGivesEmptyList() {
        RuleIndex idx = RuleIndex.of(new ArrayList<Chain>());
        assertTrue(idx.forPackage("nope").isEmpty());
        assertTrue(idx.forPackage(null).isEmpty());
    }
}
