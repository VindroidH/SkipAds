package com.vindroid.skipads.core;

public final class Step {
    public enum Verb { CLICK, BACK }

    public static final int DEFAULT_TIMEOUT_MS = 800;

    public final Verb verb;
    public final Matcher target; // null si BACK
    public final int timeoutMs;

    public Step(Verb verb, Matcher target, int timeoutMs) {
        this.verb = verb;
        this.target = target;
        this.timeoutMs = timeoutMs;
    }
}
