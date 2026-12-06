package com.vindroid.skipads;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

class CoverLayer {
    private final AccessibilityService mService;
    private final WindowManager mWindows;
    private final List<View> mViews = new ArrayList<>();
    private final List<Rect> mRects = new ArrayList<>();

    CoverLayer(AccessibilityService service) {
        mService = service;
        mWindows = service.getSystemService(WindowManager.class);
    }

    List<Rect> find(AccessibilityNodeInfo root, String keyword) {
        List<Rect> result = new ArrayList<>();
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(keyword)) {
            if (node.isVisibleToUser()
                    && (matches(node.getText(), keyword)
                    || matches(node.getContentDescription(), keyword))) {
                result.add(area(node));
            }
        }
        return result;
    }

    private static boolean matches(CharSequence value, String keyword) {
        return value != null && value.toString().trim().equalsIgnoreCase(keyword);
    }

    private Rect area(AccessibilityNodeInfo node) {
        DisplayMetrics screen = mService.getResources().getDisplayMetrics();
        Rect label = new Rect();
        node.getBoundsInScreen(label);
        if (label.top > screen.heightPixels * 0.85f && label.right > screen.widthPixels * 0.95f) {
            return new Rect(0, 0, screen.widthPixels, label.bottom);
        }
        AccessibilityNodeInfo parent = node.getParent();
        for (int i = 0; i < 8 && parent != null; i++) {
            Rect r = new Rect();
            parent.getBoundsInScreen(r);
            if (r.width() >= screen.widthPixels * 0.9f
                    && r.height() >= screen.heightPixels * 0.25f
                    && r.height() <= screen.heightPixels * 0.85f
                    && !parent.isScrollable()) {
                return r;
            }
            parent = parent.getParent();
        }
        int top = Math.max(0, label.top - (int) (40 * screen.density));
        int bottom = Math.min(screen.heightPixels, top + (int) (screen.heightPixels * 0.5f));
        return new Rect(0, top, screen.widthPixels, bottom);
    }

    void show(List<Rect> rects) {
        if (rects.equals(mRects)) {
            return;
        }
        clear();
        for (Rect rect : rects) {
            if (rect.width() <= 0 || rect.height() <= 0) {
                continue;
            }
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    rect.width(), rect.height(), rect.left, rect.top,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                params.setFitInsetsTypes(0);
            }
            View view = new View(mService);
            view.setBackgroundColor(Color.DKGRAY);
            mWindows.addView(view, params);
            mViews.add(view);
        }
        mRects.addAll(rects);
    }

    void clear() {
        for (View view : mViews) {
            mWindows.removeView(view);
        }
        mViews.clear();
        mRects.clear();
    }
}
