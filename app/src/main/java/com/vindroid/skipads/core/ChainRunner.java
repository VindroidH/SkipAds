package com.vindroid.skipads.core;

public final class ChainRunner<N> {
    public interface Listener {
        void onStepDone(Chain c, int index, long elapsedMs);

        void onFinished(Chain c, long totalMs);

        void onAborted(Chain c, int index, String reason, long totalMs);
    }

    private final Screen<N> screen;
    private final Clock clock;
    private final Listener listener;
    private boolean dryRun;
    private Chain chain;
    private int index;
    private long chainStart;
    private long stepStart;
    private N trigger;

    /** Niveles maximos de ancestros que se suben desde el disparador. */
    public static final int MAX_SCOPE_LEVELS = 6;

    public ChainRunner(Screen<N> s, Clock clock, Listener l) {
        this.screen = s;
        this.clock = clock;
        this.listener = l;
    }

    public void setDryRun(boolean on) {
        this.dryRun = on;
    }

    public boolean isRunning() {
        return chain != null;
    }

    public boolean start(Chain c) {
        return start(c, null);
    }

    /** trigger: nodo que disparo la cadena; acota la busqueda de cada paso a su publicacion. */
    public boolean start(Chain c, N trigger) {
        if (chain != null) return false;
        chain = c;
        this.trigger = trigger;
        index = 0;
        chainStart = clock.now();
        stepStart = chainStart;
        onEvent();
        return true;
    }

    public void onEvent() {
        while (chain != null) {
            Chain c = chain;
            Step s = c.steps.get(index);
            boolean last = index == c.steps.size() - 1;
            boolean ok;
            if (s.verb == Step.Verb.BACK) {
                ok = (dryRun && last) ? true : screen.back();
            } else {
                N node = findTarget(s.target);
                if (node == null) return;
                ok = (dryRun && last) ? true : screen.click(node);
            }
            if (!ok) return;
            long now = clock.now();
            int done = index;
            long elapsed = now - stepStart;
            if (last) {
                chain = null;
                trigger = null;
                if (!dryRun) listener.onStepDone(c, done, elapsed);
                listener.onFinished(c, now - chainStart);
                return;
            }
            index++;
            stepStart = now;
            listener.onStepDone(c, done, elapsed);
        }
    }

    /** Busca en el ancestro mas cercano del disparador que contenga el objetivo; si no, en toda la pantalla. */
    private N findTarget(Matcher m) {
        if (trigger != null) {
            N cur = trigger;
            boolean owned = false;
            for (int level = 1; level <= MAX_SCOPE_LEVELS; level++) {
                N up = screen.parent(cur);
                if (owned) screen.release(cur);
                if (up == null) return screen.find(m);
                cur = up;
                owned = true;
                N hit = screen.findWithin(cur, m);
                if (hit != null) {
                    if (hit != cur) screen.release(cur);
                    return hit;
                }
            }
            if (owned) screen.release(cur);
        }
        return screen.find(m);
    }

    public void tick() {
        if (chain == null) return;
        if (clock.now() > stepStart + chain.steps.get(index).timeoutMs) abort("timeout");
    }

    public void abort(String reason) {
        if (chain == null) return;
        Chain c = chain;
        int i = index;
        chain = null;
        trigger = null;
        listener.onAborted(c, i, reason, clock.now() - chainStart);
    }

    public long nextDeadline() {
        if (chain == null) return -1;
        return stepStart + chain.steps.get(index).timeoutMs;
    }
}
