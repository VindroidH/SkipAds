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

/**
 * Orquesta cadenas. Eventos, ticks y overlay corren en el hilo principal; engage/release/recover
 * del guardian de animaciones corren en un unico hilo daemon propio. Ningun error de la cadena
 * debe propagarse al servicio: ante una excepcion se aborta la cadena (oculta overlay, libera guardian).
 */
public final class ChainController {
    private static final String TAG = "SkipAds.Chain";
    private static final long COOLDOWN_MS = 1500;
    private static final long ABORT_COOLDOWN_MS = 9000;
    private static final long SCAN_GAP_MS = 150;
    private static final int IDLE_NODES = 1500;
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
    private final UinputInjector mUinputInjector;
    private final Injector mFallbackInjector;
    private final TimedInjector mInjector = new TimedInjector();
    private RuleIndex mIndex;
    private int mScans;
    private int mHits;
    private long mLastFlush;
    private String mLast = "";
    private final java.util.Map<String, Long> mMissLog = new java.util.HashMap<String, Long>();
    private long mCooldownUntil;
    private long mLastScan;
    private String mPendingPkg;
    private final Runnable mTrailing = new Runnable() {
        @Override
        public void run() {
            String pkg = mPendingPkg;
            mPendingPkg = null;
            if (pkg != null) {
                onEvent(pkg);
            }
        }
    };

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            try {
                mRunner.tick();
                if (mRunner.isRunning()) {
                    mHandler.postDelayed(this, TICK_MS);
                }
            } catch (Throwable t) {
                fail("tick", t);
            }
        }
    };

    public ChainController(AccessibilityService s, FadeOverlay overlay, Injector injector) {
        mService = s;
        mOverlay = overlay;
        mFallbackInjector = injector;
        mUinputInjector = new UinputInjector(s, mShell);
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
                        note("cadena terminada " + totalMs + " ms", true);
                        end(COOLDOWN_MS);
                    }

                    @Override
                    public void onAborted(Chain c, int index, String reason, long totalMs) {
                        Log.i(TAG, "aborted " + c.packageName + " line " + c.lineNo
                                + " step=" + index + " reason=" + reason + " total=" + totalMs + "ms");
                        note("abortada paso " + index + ": " + reason, true);
                        end(ABORT_COOLDOWN_MS);
                    }
                });
        reload();
    }

    /** Guarda ultimo evento y contadores; sin force, a lo mas cada 2 s. */
    private void note(String what, boolean force) {
        long now = SystemClock.uptimeMillis();
        if (what != null) {
            mLast = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()) + " " + what;
        }
        if (!force && now - mLastFlush < 2000) {
            return;
        }
        mLastFlush = now;
        try {
            android.content.SharedPreferences.Editor e = mService
                    .getSharedPreferences("chain", Context.MODE_PRIVATE).edit()
                    .putInt("scans", mScans).putInt("hits", mHits);
            if (!mLast.isEmpty()) {
                e.putString("last", mLast);
            }
            e.apply();
        } catch (Throwable t) {
            Log.w(TAG, "note failed", t);
        }
    }

    public void reload() {
        mIndex = RuleIndex.of(RuleFile.load(mService).chains);
    }

    public Set<String> packages() {
        return mIndex.packages();
    }

    public void onEvent(String pkg) {
        try {
            handleEvent(pkg);
        } catch (Throwable t) {
            fail("event", t);
        }
    }

    private void handleEvent(String pkg) {
        if (pkg == null) {
            return;
        }
        if (mRunner.isRunning()) {
            mRunner.onEvent();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now < mCooldownUntil) {
            return;
        }
        java.util.List<Chain> chains = mIndex.forPackage(pkg);
        if (chains == null || chains.isEmpty()) {
            return;
        }
        if (now - mLastScan < SCAN_GAP_MS) {
            // Un solo escaneo final para no perder el ultimo evento.
            if (mPendingPkg == null) {
                mHandler.postDelayed(mTrailing, SCAN_GAP_MS - (now - mLastScan));
            }
            mPendingPkg = pkg;
            return;
        }
        mLastScan = now;
        mScans++;
        mScreen.setExpectedPackage(pkg);
        mScreen.setMaxNodes(IDLE_NODES);
        Chain hit = null;
        android.view.accessibility.AccessibilityNodeInfo hitNode = null;
        try {
            for (Chain chain : chains) {
                android.view.accessibility.AccessibilityNodeInfo tn = mScreen.find(chain.trigger);
                if (tn != null) {
                    hit = chain;
                    hitNode = tn;
                    break;
                }
            }
        } finally {
            mScreen.setMaxNodes(AndroidScreen.FULL_NODES);
        }
        if (hit == null) {
            Long lastLog = mMissLog.get(pkg);
            if (lastLog == null || now - lastLog >= 10000) {
                mMissLog.put(pkg, now);
                Log.i(TAG, "scan " + pkg + " nodes=" + mScreen.lastSeen() + " sin disparador");
            }
            note(null, false);
            return;
        }
        mHits++;
        Log.i(TAG, "trigger " + hit.packageName + " line " + hit.lineNo);
        note("disparador visto " + pkg, true);
        mRunner.setDryRun(mService.getSharedPreferences("chain", Context.MODE_PRIVATE)
                .getBoolean("dry", false));
        mOverlay.showNow(235, 3000, 120);
        mInjector.choose();
        submitGuard(0);
        if (mRunner.start(hit, hitNode) && mRunner.isRunning()) {
            mHandler.removeCallbacks(mTick);
            mHandler.postDelayed(mTick, TICK_MS);
        } else if (!mRunner.isRunning()) {
            end(COOLDOWN_MS);
        }
    }

    /** Error en codigo de cadena: aborta y deja todo liberado sin propagar. */
    private void fail(String where, Throwable t) {
        Log.w(TAG, "chain error in " + where, t);
        note("error: " + t.getClass().getSimpleName(), true);
        try {
            mRunner.abort("error");
        } catch (Throwable ignored) {
        }
        try {
            end(ABORT_COOLDOWN_MS);
        } catch (Throwable t2) {
            Log.w(TAG, "end after error failed", t2);
        }
    }

    public void onInterrupt() {
        try {
            mRunner.abort("interrupted");
        } catch (Throwable t) {
            Log.w(TAG, "abort failed", t);
        }
        mHandler.removeCallbacks(mTick);
        mHandler.removeCallbacks(mTrailing);
        mPendingPkg = null;
        mOverlay.hide();
        releaseGuard();
    }

    /** Fin de vida: interrumpe, libera el guardian y cierra el hilo tras las tareas ya encoladas. */
    public void destroy() {
        onInterrupt();
        mUinputInjector.stop();
        mGuardExec.shutdown();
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
                mUinputInjector.startAsync();
            }
            if (mUinputInjector.available()) {
                mActive = mUinputInjector;
                mKey = "inject#uinput";
            } else if (mShell.available()) {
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
            if (!ok && mActive == mUinputInjector) {
                // Demonio caido a mitad de cadena: este toque va por Shizuku o gesto.
                mActive = mShell.available() ? (Injector) mShizukuInjector : mFallbackInjector;
                mKey = mActive == mShizukuInjector ? "inject#shizuku" : "inject#gesture";
                ok = mActive.tap(x, y);
            }
            mCalibrator.record(mKey, SystemClock.uptimeMillis() - t0);
            return ok;
        }
    }

    private void end(long cooldownMs) {
        mHandler.removeCallbacks(mTick);
        mOverlay.hide();
        releaseGuard();
        mCooldownUntil = SystemClock.uptimeMillis() + cooldownMs;
        mService.getSharedPreferences("calib", Context.MODE_PRIVATE).edit()
                .putString("data", mCalibrator.serialize()).apply();
    }
}
