package com.vindroid.skipads.engine;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;

public final class GestureInjector implements Injector {
    private final AccessibilityService mService;

    public GestureInjector(AccessibilityService s) {
        mService = s;
    }

    @Override
    public boolean tap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 20));
        return mService.dispatchGesture(builder.build(), null, null);
    }
}
