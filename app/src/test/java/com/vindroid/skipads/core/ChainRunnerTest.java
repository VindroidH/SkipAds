package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class ChainRunnerTest {
    static final class FakeClock implements Clock {
        long t = 1000;
        public long now() { return t; }
    }

    /** Nodos son Strings; un nodo solo existe si su texto esta en "visible". */
    static final class FakeScreen implements Screen<String> {
        final Set<String> visible = new HashSet<String>();
        final List<String> clicks = new ArrayList<String>();
        boolean clickResult = true;
        int backs = 0;

        public String find(Matcher m) {
            for (String s : visible) {
                if (m.matches(s, null, null)) return s;
            }
            return null;
        }
        public boolean click(String node) {
            clicks.add(node);
            if (!clickResult) return false;
            if (node.equals("Mas opciones")) visible.add("Bloquear");
            if (node.equals("Bloquear")) visible.add("No es relevante");
            return true;
        }
        public boolean back() { backs++; return true; }
    }

    static final class Rec implements ChainRunner.Listener {
        int done = 0, finished = 0, aborted = 0, abortIndex = -1;
        String reason;
        public void onStepDone(Chain c, int index, long elapsedMs) { done++; }
        public void onFinished(Chain c, long totalMs) { finished++; }
        public void onAborted(Chain c, int index, String r, long totalMs) {
            aborted++; abortIndex = index; reason = r;
        }
    }

    private static Step click(String text) {
        return new Step(Step.Verb.CLICK,
            new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, text), Step.DEFAULT_TIMEOUT_MS);
    }

    private static Chain chain() {
        List<Step> steps = new ArrayList<Step>();
        steps.add(click("Mas opciones"));
        steps.add(click("Bloquear"));
        steps.add(click("No es relevante"));
        return new Chain("p", new Matcher(Matcher.Field.TEXT, Matcher.Op.EQUALS, "Patrocinado"),
            steps, 1);
    }

    @Test
    public void runsAllStepsInOrderAndFinishes() {
        FakeScreen sc = new FakeScreen();
        sc.visible.add("Mas opciones");
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, new FakeClock(), r);
        assertTrue(run.start(chain()));
        assertEquals(3, r.done);
        assertEquals(1, r.finished);
        assertEquals(0, r.aborted);
        assertFalse(run.isRunning());
        assertEquals("Mas opciones", sc.clicks.get(0));
        assertEquals("No es relevante", sc.clicks.get(2));
    }

    @Test
    public void waitsWhenNodeMissingThenAdvancesOnNextEvent() {
        FakeScreen sc = new FakeScreen();
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, new FakeClock(), r);
        run.start(chain());
        assertTrue(run.isRunning());
        assertEquals(0, r.done);
        sc.visible.add("Mas opciones");
        run.onEvent();
        assertEquals(3, r.done);
        assertEquals(1, r.finished);
    }

    @Test
    public void abortsOnTimeout() {
        FakeScreen sc = new FakeScreen();
        FakeClock clk = new FakeClock();
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, clk, r);
        run.start(chain());
        assertEquals(clk.t + 800, run.nextDeadline());
        clk.t += 800;
        run.tick();
        assertTrue(run.isRunning());
        clk.t += 1;
        run.tick();
        assertEquals(1, r.aborted);
        assertEquals(0, r.abortIndex);
        assertEquals("timeout", r.reason);
        assertFalse(run.isRunning());
        assertEquals(-1, run.nextDeadline());
    }

    @Test
    public void secondStartWhileRunningIsIgnored() {
        FakeScreen sc = new FakeScreen();
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, new FakeClock(), r);
        assertTrue(run.start(chain()));
        assertFalse(run.start(chain()));
        sc.visible.add("Mas opciones");
        run.onEvent();
        assertEquals(3, r.done);
        assertEquals(1, r.finished);
    }

    @Test
    public void dryRunSkipsLastClick() {
        FakeScreen sc = new FakeScreen();
        sc.visible.add("Mas opciones");
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, new FakeClock(), r);
        run.setDryRun(true);
        run.start(chain());
        assertEquals(2, r.done);
        assertEquals(1, r.finished);
        assertEquals(2, sc.clicks.size());
        assertFalse(sc.clicks.contains("No es relevante"));
        assertFalse(run.isRunning());
    }

    @Test
    public void failedClickKeepsWaiting() {
        FakeScreen sc = new FakeScreen();
        FakeClock clk = new FakeClock();
        sc.visible.add("Mas opciones");
        sc.clickResult = false;
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, clk, r);
        run.start(chain());
        assertTrue(run.isRunning());
        assertEquals(0, r.done);
        clk.t += 500;
        sc.clickResult = true;
        run.onEvent();
        assertEquals(3, r.done);
        // timeout cuenta desde el inicio del paso: otro fallo pasado el limite aborta
        FakeScreen sc2 = new FakeScreen();
        FakeClock clk2 = new FakeClock();
        sc2.visible.add("Mas opciones");
        sc2.clickResult = false;
        Rec r2 = new Rec();
        ChainRunner<String> run2 = new ChainRunner<String>(sc2, clk2, r2);
        run2.start(chain());
        clk2.t += 801;
        run2.tick();
        assertEquals("timeout", r2.reason);
    }

    @Test
    public void abortStopsRunnerAndNotifies() {
        FakeScreen sc = new FakeScreen();
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(sc, new FakeClock(), r);
        Chain c = chain();
        assertTrue(run.start(c));
        assertTrue(run.isRunning());
        run.abort("interrupted");
        assertEquals(1, r.aborted);
        assertEquals("interrupted", r.reason);
        assertEquals(0, r.abortIndex);
        assertFalse(run.isRunning());
        assertEquals(-1, run.nextDeadline());
        assertTrue(run.start(c));
    }

    @Test
    public void abortWhenIdleDoesNothing() {
        Rec r = new Rec();
        ChainRunner<String> run = new ChainRunner<String>(new FakeScreen(), new FakeClock(), r);
        run.abort("interrupted");
        assertEquals(0, r.aborted);
        assertFalse(run.isRunning());
    }
}
