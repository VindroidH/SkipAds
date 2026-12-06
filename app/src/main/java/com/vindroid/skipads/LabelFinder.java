package com.vindroid.skipads;

import android.view.accessibility.AccessibilityNodeInfo;

class LabelFinder {
    static boolean isVisible(AccessibilityNodeInfo root, String keyword) {
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(keyword)) {
            if (node.isVisibleToUser()
                    && (matches(node.getText(), keyword)
                    || matches(node.getContentDescription(), keyword))) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(CharSequence value, String keyword) {
        return value != null && value.toString().trim().equalsIgnoreCase(keyword);
    }
}
