package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ScopedMatchTest {
    static final class N {
        final String text;
        final N parent;
        final List<N> kids = new ArrayList<N>();
        N(String text, N parent) {
            this.text = text;
            this.parent = parent;
            if (parent != null) parent.kids.add(this);
        }
    }

    static final class TreeScreen implements Screen<N> {
        final List<N> all = new ArrayList<N>();
        final List<N> clicks = new ArrayList<N>();
        N add(String t, N p) { N n = new N(t, p); all.add(n); return n; }
        public N find(Matcher m) {
            for (N n : all) if (m.matches(n.text, null, null)) return n;
            return null;
        }
        public N parent(N n) { return n.parent; }
        public N findWithin(N root, Matcher m) {
            if (m.matches(root.text, null, null)) return root;
            for (N k : root.kids) {
                N r = findWithin(k, m);
                if (r != null) return r;
            }
            return null;
        }
        public boolean click(N n) { clicks.add(n); return true; }
        public boolean back() { return true; }
    }

    static final class Clk implements Clock {
        public long now() { return 1; }
    }

    static final class Lis implements ChainRunner.Listener {
        int finished;
        public void onStepDone(Chain c, int i, long e) {}
        public void onFinished(Chain c, long t) { finished++; }
        public void onAborted(Chain c, int i, String r, long t) {}
    }

    private static Chain chain(String target) {
        List<Step> steps = new ArrayList<Step>();
        steps.add(new Step(Step.Verb.CLICK,
            new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, target), Step.DEFAULT_TIMEOUT_MS));
        return new Chain("p", new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, "Publicidad"),
            steps, 1);
    }

    @Test
    public void clicksButtonOfTriggerPost() {
        TreeScreen sc = new TreeScreen();
        N feed = sc.add("feed", null);
        N p1 = sc.add("post1", feed);
        N h1 = sc.add("hdr1", p1);
        sc.add("dots", h1);
        N p2 = sc.add("post2", feed);
        N h2 = sc.add("hdr2", p2);
        N trig = sc.add("Publicidad", h2);
        N dots2 = sc.add("dots", h2);
        Lis l = new Lis();
        new ChainRunner<N>(sc, new Clk(), l).start(chain("dots"), trig);
        assertEquals(1, sc.clicks.size());
        assertTrue(sc.clicks.get(0) == dots2);
        assertEquals(1, l.finished);
    }

    @Test
    public void fallsBackToGlobalWhenNoAncestorHasMatch() {
        TreeScreen sc = new TreeScreen();
        N post = sc.add("post", null);
        N trig = sc.add("Publicidad", post);
        N sheet = sc.add("sheet", null);
        N item = sc.add("Ocultar", sheet);
        new ChainRunner<N>(sc, new Clk(), new Lis()).start(chain("Ocultar"), trig);
        assertTrue(sc.clicks.get(0) == item);
    }

    @Test
    public void depthCapIsSix() {
        // El boton esta en un ancestro a 7 niveles: no se alcanza por ambito, se usa el global.
        TreeScreen sc = new TreeScreen();
        N top = sc.add("top", null);
        N decoy = sc.add("dots", sc.add("other", null));
        N cur = top;
        N farDots = sc.add("dots", top);
        for (int i = 0; i < 6; i++) cur = sc.add("l" + i, cur);
        N trig = sc.add("Publicidad", cur);
        // trig tiene 7 ancestros hasta top; decoy es el primero global (all lo lista antes que farDots).
        new ChainRunner<N>(sc, new Clk(), new Lis()).start(chain("dots"), trig);
        assertTrue(sc.clicks.get(0) == decoy);
        assertTrue(farDots != decoy);
    }

    @Test
    public void ancestorAtLevelSixIsReached() {
        TreeScreen sc = new TreeScreen();
        N decoy = sc.add("dots", sc.add("other", null));
        N top = sc.add("top", null);
        N near = sc.add("dots", top);
        N cur = top;
        for (int i = 0; i < 5; i++) cur = sc.add("l" + i, cur);
        N trig = sc.add("Publicidad", cur);
        // top es el ancestro nivel 6 de trig.
        new ChainRunner<N>(sc, new Clk(), new Lis()).start(chain("dots"), trig);
        assertTrue(sc.clicks.get(0) == near);
        assertTrue(near != decoy);
    }
}
