package com.vindroid.skipads.engine;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import com.vindroid.skipads.core.Matcher;
import com.vindroid.skipads.core.Screen;

import java.util.ArrayDeque;

public final class AndroidScreen implements Screen<AccessibilityNodeInfo> {
    public static final int FULL_NODES = 4000;
    private static final int MAX_ANCESTORS = 6;

    private final AccessibilityService mService;
    private final Injector mFallback;
    private String mPackage;
    private int mMaxNodes = FULL_NODES;
    private int mLastSeen;

    public AndroidScreen(AccessibilityService s, Injector fallback) {
        mService = s;
        mFallback = fallback;
    }

    /** Si no es null, find solo busca en una ventana de ese paquete. */
    public void setExpectedPackage(String pkg) {
        mPackage = pkg;
    }

    public void setMaxNodes(int n) {
        mMaxNodes = n;
    }

    /** Nodos recorridos por la ultima busqueda (para diagnostico). */
    public int lastSeen() {
        return mLastSeen;
    }

    @Override
    public AccessibilityNodeInfo find(Matcher m) {
        mLastSeen = 0;
        AccessibilityNodeInfo root = mService.getRootInActiveWindow();
        if (root == null) {
            return null;
        }
        if (mPackage != null && !mPackage.contentEquals(String.valueOf(root.getPackageName()))) {
            return null;
        }
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        queue.add(root);
        int seen = 0;
        while (!queue.isEmpty() && seen < mMaxNodes) {
            AccessibilityNodeInfo node = queue.poll();
            seen++;
            mLastSeen = seen;
            if (!node.isVisibleToUser()) {
                continue;
            }
            CharSequence text = node.getText();
            CharSequence desc = node.getContentDescription();
            if (m.matches(text == null ? null : text.toString(),
                    desc == null ? null : desc.toString(),
                    node.getViewIdResourceName())) {
                return node;
            }
            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    queue.add(child);
                }
            }
        }
        return null;
    }

    @Override
    public AccessibilityNodeInfo parent(AccessibilityNodeInfo node) {
        return node.getParent();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void release(AccessibilityNodeInfo node) {
        if (node != null) {
            node.recycle();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public AccessibilityNodeInfo findWithin(AccessibilityNodeInfo root, Matcher m) {
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        queue.add(root);
        int seen = 0;
        AccessibilityNodeInfo found = null;
        while (!queue.isEmpty() && seen < mMaxNodes) {
            AccessibilityNodeInfo node = queue.poll();
            seen++;
            if (!node.isVisibleToUser()) {
                if (node != root) node.recycle();
                continue;
            }
            CharSequence text = node.getText();
            CharSequence desc = node.getContentDescription();
            if (m.matches(text == null ? null : text.toString(),
                    desc == null ? null : desc.toString(),
                    node.getViewIdResourceName())) {
                found = node;
                break;
            }
            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    queue.add(child);
                }
            }
            if (node != root) node.recycle();
        }
        for (AccessibilityNodeInfo rest : queue) {
            if (rest != root) rest.recycle();
        }
        return found;
    }

    @Override
    public boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cur = node;
        for (int depth = 0; cur != null && depth <= MAX_ANCESTORS; depth++) {
            if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
            cur = cur.getParent();
        }
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.isEmpty() || r.centerX() < 0 || r.centerY() < 0) {
            return false;
        }
        return mFallback.tap(r.centerX(), r.centerY());
    }

    @Override
    public boolean back() {
        return mService.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    }
}
