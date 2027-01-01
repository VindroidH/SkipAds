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
import android.widget.Toast;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.ContextCompat;

import com.vindroid.skipads.engine.ChainController;
import com.vindroid.skipads.engine.DiagRecorder;
import com.vindroid.skipads.engine.GestureInjector;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
    private final Runnable mLabelTick = this::checkLabels;
    private String mLabelPackage = "";
    private boolean mMuted;
    private FadeOverlay mFade;
    private ChainController mChains;
    private FadeOverlay mChainFade;
    private DiagRecorder mDiag;
    private volatile Set<String> mManaged = new HashSet<String>();
    private long mLastPeek;
    private boolean mLatched;
    private boolean mGone;
    private long mLatchedAt;
    private long mLockUntil;
    private int mJumps;
    private TimingModel mTiming;
    private long mLastEventAt;
    private boolean mMeasuring;
    private boolean mAdaptive;
    private int mRetryMs = 1600;
    private long mLastSwipe;
    private int mSwipeSeen;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || TextUtils.isEmpty(event.getPackageName())) {
            return;
        }
        String packageName = event.getPackageName().toString();
        try {
            if (mChains != null) {
                mChains.onEvent(packageName);
            }
        } catch (Throwable t) {
            Log.w(TAG, "chains event failed", t);
        }
        try {
            if (mDiag != null && mDiag.isRecording() && isDiagPackage(packageName)) {
                mDiag.onEvent(event);
            }
        } catch (Throwable t) {
            Log.w(TAG, "diag event failed", t);
        }
        if (RuleSettings.getInstance(this).getRule(packageName) == null) {
            return;
        }
        mLastEventAt = SystemClock.uptimeMillis();
        mLabelPackage = packageName;
        mHandler.removeCallbacks(mLabelTick);
        mHandler.post(mLabelTick);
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

    private void checkLabels() {
        Rule rule = RuleSettings.getInstance(this).getRule(mLabelPackage);
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (rule == null || root == null
                || !mLabelPackage.contentEquals(String.valueOf(root.getPackageName()))) {
            setMuted(false);
            mFade.hide();
            mLatched = false;
            return;
        }
        boolean active = false;
        boolean mute = false;
        boolean swipe = false;
        boolean scroll = false;
        boolean fade = false;
        CustomRule fadeRule = null;
        CustomRule trigger = null;
        for (CustomRule custom : rule.getCustomRules().values()) {
            String action = custom.getAction();
            if (!isLabelAction(action)) {
                continue;
            }
            active = true;
            String keyword = custom.getKeyword();
            AccessibilityNodeInfo hit = LabelFinder.find(root, custom, "exact");
            if (hit == null) {
                long t = SystemClock.uptimeMillis();
                if (t - mLastPeek > 300) {
                    String hidden = LabelFinder.hidden(root, keyword);
                    if (hidden != null) {
                        mLastPeek = t;
                        Log.i(TAG, "peek: label not visible yet, bounds " + hidden);
                    }
                }
                continue;
            }
            if (Rule.ACTION_MUTE.equals(action)) {
                mute = true;
                continue;
            }
            if (Rule.ACTION_FADE.equals(action)) {
                fade = true;
                fadeRule = custom;
                continue;
            }
            boolean fullScreen = isFullScreenAd(hit, root);
            if (!Rule.ACTION_SCROLL.equals(action) && fullScreen) {
                swipe = true;
                trigger = custom;
            }
            if (!Rule.ACTION_SWIPE.equals(action) && !fullScreen) {
                scroll = true;
                trigger = custom;
            }
        }
        setMuted(mute);
        boolean seen = swipe || scroll;
        long now = SystemClock.uptimeMillis();
        if (mLatched) {
            if (!seen && !mGone) {
                mGone = true;
                if (mAdaptive) {
                    mTiming.addGone(now - mLatchedAt);
                }
            }
            if (mMeasuring) {
                if (now - mLatchedAt > 3000) {
                    mMeasuring = false;
                } else if (now - mLastEventAt >= 120 && now - mLatchedAt > 120) {
                    mMeasuring = false;
                    if (mAdaptive) {
                        mTiming.addSettle(mLastEventAt - mLatchedAt);
                    }
                }
            }
            if (now >= mLockUntil && (mGone || now - mLatchedAt >= mRetryMs)) {
                if (!mGone && mAdaptive) {
                    mTiming.failure();
                }
                mLatched = false;
            }
        }
        mSwipeSeen = !mLatched && seen ? mSwipeSeen + 1 : 0;
        if (mSwipeSeen >= 1 && now - mLastSwipe >= 250) {
            mLastSwipe = now;
            mSwipeSeen = 0;
            mLatched = true;
            mGone = false;
            mLatchedAt = now;
            mAdaptive = trigger == null || trigger.param("adaptive", 1) != 0;
            int baseLock = trigger != null ? trigger.param("lock", 700) : 700;
            int baseRetry = trigger != null ? trigger.param("retry", 1600) : 1600;
            mLockUntil = now + (mAdaptive ? mTiming.lock(baseLock) : baseLock);
            mRetryMs = mAdaptive ? mTiming.retry(baseRetry) : baseRetry;
            mMeasuring = true;
            Log.i(TAG, "jump #" + (++mJumps));
            if (fade) {
                int hold = fadeRule.param("hold", 160);
                mFade.show(fadeRule.param("alpha", 150),
                        mAdaptive ? mTiming.hold(hold) : hold, fadeRule.param("out", 120));
            }
            swipeUp(root, swipe ? 0.2f : 0.35f);
        }
        mFade.tick(swipe || scroll);
        if (active) {
            mHandler.postDelayed(mLabelTick, 20);
        }
    }

    private static boolean isLabelAction(String action) {
        return Rule.ACTION_COVER.equals(action) || Rule.ACTION_FADE.equals(action) || Rule.ACTION_MUTE.equals(action)
                || Rule.ACTION_SWIPE.equals(action) || Rule.ACTION_SCROLL.equals(action);
    }

    private boolean isFullScreenAd(AccessibilityNodeInfo hit, AccessibilityNodeInfo root) {
        Rect screen = new Rect();
        root.getBoundsInScreen(screen);
        Rect label = new Rect();
        hit.getBoundsInScreen(label);
        return label.top > screen.height() * 0.85f;
    }

    private void swipeUp(AccessibilityNodeInfo root, float end) {
        Rect screen = new Rect();
        root.getBoundsInScreen(screen);
        Path path = new Path();
        path.moveTo(screen.centerX(), screen.height() * 0.7f);
        path.lineTo(screen.centerX(), screen.height() * end);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, mTiming.gestureMs()));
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
            if (isLabelAction(custom.getAction())) {
                continue;
            }
            String cls = custom.getClassName();
            if (!TextUtils.isEmpty(cls) && !mClass.equalsIgnoreCase(cls)) {
                continue;
            }
            boolean ok;
            if (custom.isAdvanced()) {
                ok = performRule(root, custom);
            } else {
                ok = Rule.DEFAULT_KEYWORD.equals(custom.getKeyword())
                        ? tryDefaults(root, custom.getAction())
                        : performAction(root, custom.getKeyword(), custom.getAction());
            }
            if (ok) {
                return true;
            }
        }
        return false;
    }

    private boolean performRule(AccessibilityNodeInfo root, CustomRule custom) {
        AccessibilityNodeInfo node = LabelFinder.find(root, custom, "contains");
        if (node == null) {
            return false;
        }
        if (Rule.ACTION_BACK.equals(custom.getAction())) {
            return performGlobalAction(GLOBAL_ACTION_BACK);
        }
        return Rule.ACTION_CLICK.equals(custom.getAction()) && click(node);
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
        mHandler.removeCallbacks(mLabelTick);
        if (mChains != null) {
            mChains.onInterrupt();
        }
        setMuted(false);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (mFade == null) {
            mFade = new FadeOverlay(this);
        }
        // Legado primero: nada de lo nuevo puede dejarlo sin inicializar.
        if (mTiming == null) {
            mTiming = new TimingModel(this);
        }
        if (mChains != null) {
            try {
                mChains.destroy();
            } catch (Throwable t) {
                Log.w(TAG, "old chains destroy failed", t);
            }
            mChains = null;
        }
        try {
            if (mChainFade != null) {
                mChainFade.hide();
            }
            mChainFade = new FadeOverlay(this);
            com.vindroid.skipads.engine.RuleFile.seedIfMissing(this);
            mChains = new ChainController(this, mChainFade, new GestureInjector(this));
            mChains.recover();
        } catch (Throwable t) {
            Log.w(TAG, "chains init failed", t);
            mChains = null;
        }
        if (mDiag == null) {
            try {
                mDiag = new DiagRecorder(this);
                mDiag.setOnStopped(this::updateServiceInfo);
                mDiag.setOnResult(m -> Toast.makeText(SkipAdsService.this, m,
                        Toast.LENGTH_LONG).show());
            } catch (Throwable t) {
                Log.w(TAG, "diag init failed", t);
                mDiag = null;
            }
        }
        if (mRuleReceiver != null) {
            try {
                unregisterReceiver(mRuleReceiver);
            } catch (RuntimeException ignored) {
            }
        }
        mRuleReceiver = new RuleBroadcastReceiver();
        IntentFilter filter = new IntentFilter(Constants.ACTION_RULE_UPDATE);
        filter.addAction(Constants.ACTION_TIMING_RESET);
        filter.addAction(Constants.ACTION_DIAG_START);
        ContextCompat.registerReceiver(
                this, mRuleReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        updateServiceInfo();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mFade != null) {
            mFade.hide();
        }
        if (mChainFade != null) {
            mChainFade.hide();
        }
        try {
            if (mChains != null) {
                mChains.destroy();
            }
            if (mDiag != null) {
                mDiag.stop();
            }
        } catch (Throwable t) {
            Log.w(TAG, "destroy cleanup failed", t);
        }
        mHandler.removeCallbacks(mRetry);
        mHandler.removeCallbacks(mLabelTick);
        setMuted(false);
        if (mRuleReceiver != null) {
            try {
                unregisterReceiver(mRuleReceiver);
            } catch (RuntimeException ignored) {
            }
            mRuleReceiver = null;
        }
    }

    private static boolean isDiagPackage(String p) {
        for (String d : DiagRecorder.PACKAGES) {
            if (d.equals(p)) {
                return true;
            }
        }
        return false;
    }

    private void updateServiceInfo() {
        Set<String> names = new HashSet<String>();
        for (String managed : RuleSettings.getInstance(this).getManagedApps()) {
            names.add(managed);
        }
        if (mChains != null) {
            names.addAll(mChains.packages());
        }
        if (mDiag != null && mDiag.isRecording()) {
            for (String p : DiagRecorder.PACKAGES) {
                names.add(p);
            }
        }
        mManaged = new HashSet<String>(names);
        String[] packageNames = names.toArray(new String[0]);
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
                try {
                    if (mChains != null) {
                        mChains.reload();
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "chains reload failed", t);
                }
                updateServiceInfo();
            } else if (Constants.ACTION_TIMING_RESET.equals(intent.getAction())) {
                mTiming.reset();
            } else if (Constants.ACTION_DIAG_START.equals(intent.getAction())) {
                if (mDiag != null && mDiag.start(180)) {
                    updateServiceInfo();
                    Toast.makeText(SkipAdsService.this,
                            "Grabando 180 s: abre Facebook, Instagram, YouTube y Discover",
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(SkipAdsService.this,
                            "No se pudo iniciar el diagnostico (no se pudo crear el archivo)",
                            Toast.LENGTH_LONG).show();
                }
            }
        }
    }
}
