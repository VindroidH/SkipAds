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
        if (chain != null) return false;
        chain = c;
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
                N node = screen.find(s.target);
                if (node == null) return;
                ok = (dryRun && last) ? true : screen.click(node);
            }
            if (!ok) return;
            long now = clock.now();
            int done = index;
            long elapsed = now - stepStart;
            if (last) {
                chain = null;
                if (!dryRun) listener.onStepDone(c, done, elapsed);
                listener.onFinished(c, now - chainStart);
                return;
            }
            index++;
            stepStart = now;
            listener.onStepDone(c, done, elapsed);
        }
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
        listener.onAborted(c, i, reason, clock.now() - chainStart);
    }

    public long nextDeadline() {
        if (chain == null) return -1;
        return stepStart + chain.steps.get(index).timeoutMs;
    }
}
