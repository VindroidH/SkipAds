package com.vindroid.skipads.core;

import java.util.Collections;
import java.util.List;

public final class Chain {
    public final String packageName;
    public final Matcher trigger;
    public final List<Step> steps;
    public final int lineNo;

    public Chain(String packageName, Matcher trigger, List<Step> steps, int lineNo) {
        this.packageName = packageName;
        this.trigger = trigger;
        this.steps = Collections.unmodifiableList(steps);
        this.lineNo = lineNo;
    }
}
