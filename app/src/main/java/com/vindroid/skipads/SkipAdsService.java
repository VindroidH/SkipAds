package com.vindroid.skipads;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Locale;

public class SkipAdsService extends AccessibilityService {
    private static final String TAG = "SkipAds.SkipAdsService";
    private static final long RETRY_MS = 300;
    private static final long WINDOW_MS = 6000;
    private static final long COOLDOWN_MS = 1500;
    private static final String[] DEFAULT_KEYWORDS = {
            Rule.DEFAULT_KEYWORD, "saltar anuncio", "omitir anuncio", "skip ad"};

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRetry = this::attempt;
    private RuleBroadcastReceiver mRuleReceiver;
    private String mPackage = "";
    private String mClass = "";
    private long mDeadline;
    private long mLastAction;
    private boolean mDone;
    private final Runnable mCoverTick = this::updateCovers;
    private CoverLayer mCovers;
    private String mCoverPackage = "";
    private boolean mMuted;
    private long mLastSwipe;
    private int mSwipeSeen;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || TextUtils.isEmpty(event.getPackageName())) {
            return;
        }
        String packageName = event.getPackageName().toString();
        if (RuleSettings.getInstance(this).getRule(packageName) == null) {
            return;
        }
        mCoverPackage = packageName;
        mHandler.removeCallbacks(mCoverTick);
        mHandler.post(mCoverTick);
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            return;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getClassName() != null) {
            mPackage = packageName;
            mClass = event.getClassName().toString().toLowerCase(Locale.ROOT);
            mDeadline = SystemClock.uptimeMillis() + WINDOW_MS;
            mDone = false;
        } else if (!packageName.equals(mPackage)) {
            return;
        }
        mHandler.removeCallbacks(mRetry);
        mHandler.postDelayed(mRetry, 100);
    }

    private void attempt() {
        long now = SystemClock.uptimeMillis();
        if (mDone || now > mDeadline) {
            return;
        }
        Rule rule = RuleSettings.getInstance(this).getRule(mPackage);
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (rule == null) {
            return;
        }
        if (now - mLastAction >= COOLDOWN_MS && root != null
                && mPackage.contentEquals(String.valueOf(root.getPackageName()))
                && skipAds(root, rule)) {
            mLastAction = now;
            mDone = true;
            Log.i(TAG, "skipped: " + mPackage + "/" + mClass);
            return;
        }
        mHandler.postDelayed(mRetry, RETRY_MS);
    }

    private void updateCovers() {
        Rule rule = RuleSettings.getInstance(this).getRule(mCoverPackage);
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (rule == null || root == null
                || !mCoverPackage.contentEquals(String.valueOf(root.getPackageName()))) {
            mCovers.clear();
            setMuted(false);
            return;
        }
        java.util.List<Rect> rects = new java.util.ArrayList<>();
        boolean active = false;
        boolean mute = false;
        boolean swipe = false;
        boolean scroll = false;
        if (Rule.TYPE_CUSTOM.equals(rule.getType())) {
            for (CustomRule custom : rule.getCustomRules().values()) {
                if (Rule.ACTION_COVER.equals(custom.getAction())
                    || Rule.ACTION_MUTE.equals(custom.getAction())
                    || Rule.ACTION_SWIPE.equals(custom.getAction())
                    || Rule.ACTION_SCROLL.equals(custom.getAction())) {
                    active = true;
                    rects.addAll(mCovers.find(root, custom.getKeyword()));
                } else if (Rule.ACTION_MUTE.equals(custom.getAction())) {
                    active = true;
                    mute |= !mCovers.find(root, custom.getKeyword()).isEmpty();
                } else if (Rule.ACTION_SWIPE.equals(custom.getAction())) {
                    active = true;
                    swipe |= isFullScreenAd(root, custom.getKeyword());
                } else if (Rule.ACTION_SCROLL.equals(custom.getAction())) {
                    active = true;
                    scroll |= !isFullScreenAd(root, custom.getKeyword())
                            && !mCovers.find(root, custom.getKeyword()).isEmpty();
                }
            }
        }
        mCovers.show(rects);
        setMuted(mute);
        mSwipeSeen = swipe || scroll ? mSwipeSeen + 1 : 0;
        long now = SystemClock.uptimeMillis();
        if (mSwipeSeen >= 2 && now - mLastSwipe >= (swipe ? 2500 : 1200)) {
            mLastSwipe = now;
            mSwipeSeen = 0;
            swipeUp(root, swipe ? 0.2f : 0.35f);
        }
        if (active) {
            mHandler.postDelayed(mCoverTick, 250);
        }
    }

    private boolean isFullScreenAd(AccessibilityNodeInfo root, String keyword) {
        Rect screen = new Rect();
        root.getBoundsInScreen(screen);
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(keyword)) {
            CharSequence desc = node.getContentDescription();
            CharSequence text = node.getText();
            if (!node.isVisibleToUser()
                    || !(keyword.equalsIgnoreCase(String.valueOf(desc))
                    || keyword.equalsIgnoreCase(String.valueOf(text)))) {
                continue;
            }
            Rect label = new Rect();
            node.getBoundsInScreen(label);
            if (label.top > screen.height() * 0.85f && label.right > screen.width() * 0.95f) {
                return true;
            }
        }
        return false;
    }

    private void swipeUp(AccessibilityNodeInfo root, float end) {
        Rect screen = new Rect();
        root.getBoundsInScreen(screen);
        Path path = new Path();
        path.moveTo(screen.centerX(), screen.height() * 0.7f);
        path.lineTo(screen.centerX(), screen.height() * end);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 250));
        boolean sent = dispatchGesture(builder.build(), null, null);
        Log.i(TAG, "swipe: " + sent);
    }

    private void setMuted(boolean mute) {
        AudioManager audio = getSystemService(AudioManager.class);
        if (mute && !mMuted && !audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
            mMuted = true;
        } else if (!mute && mMuted) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            mMuted = false;
        }
    }

    private boolean skipAds(AccessibilityNodeInfo root, Rule rule) {
        if (Rule.TYPE_DEFAULT.equals(rule.getType())) {
            return tryDefaults(root, Rule.ACTION_CLICK);
        }
        if (!Rule.TYPE_CUSTOM.equals(rule.getType())) {
            return false;
        }
        for (CustomRule custom : rule.getCustomRules().values()) {
            if (Rule.ACTION_COVER.equals(custom.getAction())) {
                continue;
            }
            String cls = custom.getClassName();
            if (!TextUtils.isEmpty(cls) && !mClass.equalsIgnoreCase(cls)) {
                continue;
            }
            boolean ok = Rule.DEFAULT_KEYWORD.equals(custom.getKeyword())
                    ? tryDefaults(root, custom.getAction())
                    : performAction(root, custom.getKeyword(), custom.getAction());
            if (ok) {
                return true;
            }
        }
        return false;
    }

    private boolean tryDefaults(AccessibilityNodeInfo root, String action) {
        for (String keyword : DEFAULT_KEYWORDS) {
            if (performAction(root, keyword, action)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(CharSequence value, String keyword) {
        return value != null && value.toString().toLowerCase(Locale.ROOT)
                .contains(keyword.toLowerCase(Locale.ROOT));
    }

    private boolean performAction(AccessibilityNodeInfo root, String keyword, String action) {
        if (TextUtils.isEmpty(keyword)) {
            return false;
        }
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(keyword);
        for (AccessibilityNodeInfo node : nodes) {
            if (!node.isVisibleToUser()
                    || !(contains(node.getText(), keyword)
                    || contains(node.getContentDescription(), keyword))) {
                continue;
            }
            if (Rule.ACTION_BACK.equals(action)) {
                return performGlobalAction(GLOBAL_ACTION_BACK);
            }
            if (!Rule.ACTION_CLICK.equals(action)) {
                return false;
            }
            return click(node);
        }
        return false;
    }

    private boolean click(AccessibilityNodeInfo node) {
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        Rect rect = new Rect();
        node.getBoundsInScreen(rect);
        if (rect.isEmpty() || rect.centerX() < 0 || rect.centerY() < 0) {
            return false;
        }
        Path path = new Path();
        path.moveTo(rect.centerX(), rect.centerY());
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 100));
        return dispatchGesture(builder.build(), null, null);
    }

    @Override
    public void onInterrupt() {
        mHandler.removeCallbacks(mRetry);
        mHandler.removeCallbacks(mCoverTick);
        mCovers.clear();
        setMuted(false);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        mCovers = new CoverLayer(this);
        mRuleReceiver = new RuleBroadcastReceiver();
        IntentFilter filter = new IntentFilter(Constants.ACTION_RULE_UPDATE);
        ContextCompat.registerReceiver(
                this, mRuleReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        updateServiceInfo();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mHandler.removeCallbacks(mRetry);
        mHandler.removeCallbacks(mCoverTick);
        if (mCovers != null) {
            mCovers.clear();
        }
        setMuted(false);
        if (mRuleReceiver != null) {
            unregisterReceiver(mRuleReceiver);
        }
    }

    private void updateServiceInfo() {
        String[] packageNames = RuleSettings.getInstance(this).getManagedApps();
        AccessibilityServiceInfo info = getServiceInfo();
        info.packageNames = packageNames.length > 0 ? packageNames : new String[]{getPackageName()};
        info.flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
                | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        setServiceInfo(info);
    }

    private class RuleBroadcastReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Constants.ACTION_RULE_UPDATE.equals(intent.getAction())) {
                updateServiceInfo();
            }
        }
    }
}
