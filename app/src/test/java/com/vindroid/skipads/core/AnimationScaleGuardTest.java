package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AnimationScaleGuardTest {
    static class FakeShell implements AnimationScaleGuard.Shell {
        final List<String> cmds = new ArrayList<String>();
        final String[] values;

        FakeShell(String... values) {
            this.values = values;
        }

        @Override
        public String run(String command) {
            cmds.add(command);
            if (command.equals("settings get global animator_duration_scale")) return values[0];
            if (command.equals("settings get global transition_animation_scale")) return values[1];
            if (command.equals("settings get global window_animation_scale")) return values[2];
            return "";
        }
    }

    static class FakePersist implements AnimationScaleGuard.Persist {
        String v;

        @Override
        public String get() {
            return v;
        }

        @Override
        public void put(String value) {
            v = (value == null || value.isEmpty()) ? null : value;
        }
    }

    @Test
    public void engageStoresOriginalsAndSetsZero() {
        FakeShell sh = new FakeShell("1.0", "0.5", "null");
        FakePersist p = new FakePersist();
        new AnimationScaleGuard(sh, p).engage();
        assertEquals("1.0|0.5|null", p.v);
        assertEquals(6, sh.cmds.size());
        assertEquals("settings put global animator_duration_scale 0", sh.cmds.get(3));
        assertEquals("settings put global transition_animation_scale 0", sh.cmds.get(4));
        assertEquals("settings put global window_animation_scale 0", sh.cmds.get(5));
    }

    @Test
    public void releaseRestoresAndClears() {
        FakeShell sh = new FakeShell("1.0", "0.5", "null");
        FakePersist p = new FakePersist();
        AnimationScaleGuard g = new AnimationScaleGuard(sh, p);
        g.engage();
        sh.cmds.clear();
        g.release();
        assertEquals(3, sh.cmds.size());
        assertEquals("settings put global animator_duration_scale 1.0", sh.cmds.get(0));
        assertEquals("settings put global transition_animation_scale 0.5", sh.cmds.get(1));
        assertEquals("settings put global window_animation_scale 1.0", sh.cmds.get(2));
        assertNull(p.v);
    }

    @Test
    public void engageTwiceKeepsFirstOriginals() {
        FakeShell sh = new FakeShell("1.0", "0.5", "null");
        FakePersist p = new FakePersist();
        AnimationScaleGuard g = new AnimationScaleGuard(sh, p);
        g.engage();
        sh.values[0] = "0";
        sh.values[1] = "0";
        sh.values[2] = "0";
        g.engage();
        assertEquals("1.0|0.5|null", p.v);
    }

    @Test
    public void recoverIfPendingRestoresAfterCrash() {
        FakePersist p = new FakePersist();
        new AnimationScaleGuard(new FakeShell("1.5", "1.0", "2.0"), p).engage();
        FakeShell sh2 = new FakeShell("0", "0", "0");
        new AnimationScaleGuard(sh2, p).recoverIfPending();
        assertEquals(3, sh2.cmds.size());
        assertEquals("settings put global animator_duration_scale 1.5", sh2.cmds.get(0));
        assertEquals("settings put global window_animation_scale 2.0", sh2.cmds.get(2));
        assertNull(p.v);
    }

    @Test
    public void recoverWithoutPendingDoesNothing() {
        FakeShell sh = new FakeShell("1.0", "1.0", "1.0");
        FakePersist p = new FakePersist();
        AnimationScaleGuard g = new AnimationScaleGuard(sh, p);
        g.recoverIfPending();
        g.release();
        assertEquals(0, sh.cmds.size());
    }
}
