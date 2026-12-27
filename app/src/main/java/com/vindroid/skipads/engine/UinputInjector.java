package com.vindroid.skipads.engine;

import android.content.Context;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Toque por uinput: demonio nativo (asset uinputd-arm64) lanzado con Shizuku.
 * tap() solo escribe una linea en un pipe; todo lo demas ocurre fuera del hilo principal.
 * Si algo falla, tap() devuelve false y available() false; el llamador usa su respaldo.
 */
public final class UinputInjector implements Injector {
    private static final String TAG = "SkipAds.Uinput";
    private static final String ASSET = "uinputd-arm64";
    private static final String REMOTE = "/data/local/tmp/skipads-uinputd";
    private static final long READY_TIMEOUT_MS = 2000;
    private static final int MAX_RESTARTS = 1;

    private final Context mContext;
    private final ShizukuShell mShell;
    private final ExecutorService mExec = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "SkipAds.UinputStart");
            t.setDaemon(true);
            return t;
        }
    });

    private final Object mLock = new Object();
    private Process mProcess;
    private OutputStream mOut;
    private volatile boolean mReady;
    private boolean mStarting;
    private boolean mStopped;
    private boolean mGaveUp;
    private int mRestarts;

    public UinputInjector(Context context, ShizukuShell shell) {
        mContext = context;
        mShell = shell;
    }

    /** True si el demonio esta listo para recibir toques. */
    public boolean available() {
        return mReady;
    }

    /** Arranca el demonio en segundo plano si hace falta. Idempotente y nunca lanza. */
    public void startAsync() {
        try {
            synchronized (mLock) {
                if (mReady || mStarting || mStopped || mGaveUp || !mShell.available()) {
                    return;
                }
                mStarting = true;
            }
            mExec.execute(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    try {
                        ok = start();
                    } catch (Throwable t) {
                        Log.w(TAG, "start failed", t);
                    }
                    synchronized (mLock) {
                        mStarting = false;
                        if (!ok) {
                            mGaveUp = true;
                        }
                    }
                    if (!ok) {
                        killProcess();
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "startAsync", t);
            synchronized (mLock) {
                mStarting = false;
            }
        }
    }

    private boolean start() throws Exception {
        if (!mShell.available()) {
            return false;
        }
        File dir = mContext.getExternalFilesDir(null);
        if (dir == null) {
            return false;
        }
        File local = new File(dir, "uinputd-arm64");
        InputStream in;
        try {
            in = mContext.getAssets().open(ASSET);
        } catch (java.io.IOException e) {
            Log.i(TAG, "asset missing");
            return false;
        }
        try {
            FileOutputStream fo = new FileOutputStream(local);
            try {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                }
            } finally {
                fo.close();
            }
        } finally {
            in.close();
        }
        // cp a nombre temporal + mv: evita "text file busy" si un demonio viejo sigue vivo.
        String out = mShell.run("cp '" + local.getAbsolutePath() + "' " + REMOTE + ".new"
                + " && chmod 755 " + REMOTE + ".new && mv -f " + REMOTE + ".new " + REMOTE
                + " && echo OK");
        if (!out.endsWith("OK")) {
            Log.w(TAG, "copy failed: " + out);
            return false;
        }
        int[] size = screenSize();
        final Process p = ShizukuShell.newProcess(
                new String[]{REMOTE, String.valueOf(size[0]), String.valueOf(size[1])});
        final CountDownLatch ready = new CountDownLatch(1);
        synchronized (mLock) {
            if (mStopped) {
                p.destroy();
                return false;
            }
            mProcess = p;
            mOut = p.getOutputStream();
        }
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                readLoop(p, ready);
            }
        }, "SkipAds.UinputRead");
        reader.setDaemon(true);
        reader.start();
        if (!ready.await(READY_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            Log.w(TAG, "no READY");
            return false;
        }
        return mReady;
    }

    private void readLoop(Process p, CountDownLatch ready) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.equals("READY")) {
                    synchronized (mLock) {
                        if (mProcess == p) {
                            mReady = true;
                        }
                    }
                    ready.countDown();
                } else if (line.startsWith("ERR")) {
                    Log.w(TAG, "daemon: " + line);
                    markDead(p);
                    return;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "read failed", t);
        }
        markDead(p);
    }

    /** El demonio murio o respondio ERR: queda no disponible y se reintenta una sola vez. */
    private void markDead(Process p) {
        boolean restart;
        synchronized (mLock) {
            if (mProcess != p) {
                return;
            }
            mReady = false;
            mProcess = null;
            mOut = null;
            restart = !mStopped && mRestarts < MAX_RESTARTS;
            if (restart) {
                mRestarts++;
            } else {
                mGaveUp = true;
            }
        }
        try {
            p.destroy();
        } catch (Throwable ignored) {
        }
        if (restart) {
            startAsync();
        }
    }

    private int[] screenSize() {
        DisplayMetrics m = new DisplayMetrics();
        WindowManager wm = (WindowManager) mContext.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(m);
        // Orientacion natural (vertical): el rango del dispositivo virtual es fijo.
        return new int[]{Math.min(m.widthPixels, m.heightPixels),
                Math.max(m.widthPixels, m.heightPixels)};
    }

    @Override
    public boolean tap(int x, int y) {
        if (!mReady || x < 0 || y < 0) {
            return false;
        }
        try {
            OutputStream o;
            synchronized (mLock) {
                o = mOut;
            }
            if (o == null) {
                return false;
            }
            o.write(("tap " + x + " " + y + "\n").getBytes());
            o.flush();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "tap write failed", t);
            Process p;
            synchronized (mLock) {
                p = mProcess;
            }
            if (p != null) {
                markDead(p);
            }
            return false;
        }
    }

    private void killProcess() {
        Process p;
        synchronized (mLock) {
            p = mProcess;
            mProcess = null;
            mOut = null;
            mReady = false;
        }
        if (p != null) {
            try {
                p.destroy();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Pide al demonio que destruya el dispositivo y salga; libera todo. */
    public void stop() {
        OutputStream o;
        synchronized (mLock) {
            mStopped = true;
            o = mOut;
        }
        try {
            if (o != null) {
                o.write("quit\n".getBytes());
                o.flush();
            }
        } catch (Throwable ignored) {
        }
        // EOF en stdin tambien cierra el demonio; destroy cubre el caso de que no responda.
        killProcess();
        mExec.shutdown();
    }
}
