package com.vindroid.skipads.engine;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.vindroid.skipads.FadeOverlay;
import com.vindroid.skipads.core.AnimationScaleGuard;
import com.vindroid.skipads.core.Chain;
import com.vindroid.skipads.core.ChainRunner;
import com.vindroid.skipads.core.LatencyCalibrator;
import com.vindroid.skipads.core.RuleIndex;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/** Todo el trabajo debe ocurrir en el hilo principal. */
public final class ChainController {
    private static final String TAG = "SkipAds.Chain";
    private static final long COOLDOWN_MS = 1500;
    private static final long TICK_MS = 50;

    private final AccessibilityService mService;
    private final FadeOverlay mOverlay;
    private final AndroidScreen mScreen;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ChainRunner<android.view.accessibility.AccessibilityNodeInfo> mRunner;
    private final LatencyCalibrator mCalibrator;
    private final AnimationScaleGuard mGuard;
    // Todas las llamadas al guardian deben quedar en este hilo (orden y fuera del hilo principal).
    private final ExecutorService mGuardExec = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "SkipAds.Guard");
            t.setDaemon(true);
            return t;
        }
    });
    private final ShizukuShell mShell = new ShizukuShell();
    private final ShizukuInjector mShizukuInjector = new ShizukuInjector();
    private final Injector mFallbackInjector;
    private final TimedInjector mInjector = new TimedInjector();
    private RuleIndex mIndex;
    private long mCooldownUntil;

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            mRunner.tick();
            if (mRunner.isRunning()) {
                mHandler.postDelayed(this, TICK_MS);
            }
        }
    };

    public ChainController(AccessibilityService s, FadeOverlay overlay, Injector injector) {
        mService = s;
        mOverlay = overlay;
        mFallbackInjector = injector;
        mInjector.choose();
        mScreen = new AndroidScreen(s, mInjector);
        final android.content.SharedPreferences guardPrefs =
                s.getSharedPreferences("animguard", Context.MODE_PRIVATE);
        mGuard = new AnimationScaleGuard(mShell, new AnimationScaleGuard.Persist() {
            @Override
            public String get() {
                return guardPrefs.getString("pending", null);
            }

            @Override
            public void put(String value) {
                if (value == null || value.isEmpty()) {
                    guardPrefs.edit().remove("pending").commit();
                } else {
                    guardPrefs.edit().putString("pending", value).commit();
                }
            }
        });
        mCalibrator = LatencyCalibrator.deserialize(
                s.getSharedPreferences("calib", Context.MODE_PRIVATE).getString("data", ""), 50);
        mRunner = new ChainRunner<android.view.accessibility.AccessibilityNodeInfo>(
                mScreen,
                new com.vindroid.skipads.core.Clock() {
                    @Override
                    public long now() {
                        return SystemClock.uptimeMillis();
                    }
                },
                new ChainRunner.Listener() {
                    @Override
                    public void onStepDone(Chain c, int index, long elapsedMs) {
                        mCalibrator.record(c.packageName + "#" + index, elapsedMs);
                        Log.i(TAG, "step " + c.packageName + "#" + index + " " + elapsedMs
                                + "ms p90=" + mCalibrator.p90(c.packageName + "#" + index, -1));
                    }

                    @Override
                    public void onFinished(Chain c, long totalMs) {
                        Log.i(TAG, "finished " + c.packageName + " line " + c.lineNo
                                + " total=" + totalMs + "ms");
                        end();
                    }

                    @Override
                    public void onAborted(Chain c, int index, String reason, long totalMs) {
                        Log.i(TAG, "aborted " + c.packageName + " line " + c.lineNo
                                + " step=" + index + " reason=" + reason + " total=" + totalMs + "ms");
                        end();
                    }
                });
        reload();
    }

    public void reload() {
        mIndex = RuleIndex.of(RuleFile.load(mService).chains);
    }

    public Set<String> packages() {
        return mIndex.packages();
    }

    public void onEvent(String pkg) {
        if (pkg == null) {
            return;
        }
        if (mRunner.isRunning()) {
            mRunner.onEvent();
            return;
        }
        if (SystemClock.uptimeMillis() < mCooldownUntil) {
            return;
        }
        java.util.List<Chain> chains = mIndex.forPackage(pkg);
        if (chains == null || chains.isEmpty()) {
            return;
        }
        mScreen.setExpectedPackage(pkg);
        for (Chain chain : chains) {
            if (mScreen.find(chain.trigger) == null) {
                continue;
            }
            mRunner.setDryRun(mService.getSharedPreferences("chain", Context.MODE_PRIVATE)
                    .getBoolean("dry", false));
            mOverlay.showNow(235, 3000, 120);
            mInjector.choose();
            submitGuard(0);
            if (mRunner.start(chain) && mRunner.isRunning()) {
                mHandler.removeCallbacks(mTick);
                mHandler.postDelayed(mTick, TICK_MS);
            }
            return;
        }
    }

    public void onInterrupt() {
        mRunner.abort("interrupted");
        mHandler.removeCallbacks(mTick);
        mOverlay.hide();
        releaseGuard();
    }

    /** Restaura animaciones pendientes tras la muerte del proceso. */
    public void recover() {
        submitGuard(2);
    }

    private void releaseGuard() {
        submitGuard(1);
    }

    /** 0 = engage, 1 = release, 2 = recover. Nunca bloquea ni lanza. */
    private void submitGuard(final int op) {
        try {
            mGuardExec.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (op == 0) {
                            mGuard.engage();
                        } else if (op == 1) {
                            mGuard.release();
                        } else {
                            mGuard.recoverIfPending();
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "guard op " + op, t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "guard submit", t);
        }
    }

    /** Elige inyector al iniciar cada cadena y registra la latencia de cada tap. */
    private final class TimedInjector implements Injector {
        private Injector mActive;
        private String mKey = "inject#gesture";

        void choose() {
            if (mShell.available()) {
                mActive = mShizukuInjector;
                mKey = "inject#shizuku";
            } else {
                mActive = mFallbackInjector;
                mKey = "inject#gesture";
            }
        }

        @Override
        public boolean tap(int x, int y) {
            long t0 = SystemClock.uptimeMillis();
            boolean ok = mActive.tap(x, y);
            mCalibrator.record(mKey, SystemClock.uptimeMillis() - t0);
            return ok;
        }
    }

    private void end() {
        mHandler.removeCallbacks(mTick);
        mOverlay.hide();
        releaseGuard();
        mCooldownUntil = SystemClock.uptimeMillis() + COOLDOWN_MS;
        mService.getSharedPreferences("calib", Context.MODE_PRIVATE).edit()
                .putString("data", mCalibrator.serialize()).apply();
    }
}
