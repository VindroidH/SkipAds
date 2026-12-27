package com.vindroid.skipads.engine;

import android.accessibilityservice.AccessibilityService;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.vindroid.skipads.core.TreeLine;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Fase 0: graba eventos y arboles de accesibilidad a un archivo de texto. */
public final class DiagRecorder {
    private static final String TAG = "SkipAds.DiagRecorder";
    private static final Pattern MARKER = Pattern.compile(
            "Anuncio|Omitir|Saltar|Sponsored|Promocionado|Publicidad|Patrocinado|Sugerencia"
                    + "|Reportar|Ocultar|interesa|relevante|Bloquear|Por qu\u00e9", Pattern.CASE_INSENSITIVE);
    /** Apps grabadas en una sesion de diagnostico. */
    public static final String[] PACKAGES = {
        "com.facebook.katana", "com.instagram.android",
        "com.google.android.youtube", "com.google.android.googlequicksearchbox"};
    private static final long MIN_DUMP_GAP_MS = 400;
    private static final int MAX_DUMPS_PER_PACKAGE = 60;
    private static final int MAX_NODES = 4000;
    private static final int FLUSH_EVERY = 25;

    private final AccessibilityService mService;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mStop = this::stop;
    private BufferedWriter mWriter;
    private File mFile;
    private boolean mRecording;
    private long mLastTry;
    private int mDumps;
    private final java.util.HashMap<String, Integer> mPkgDumps = new java.util.HashMap<String, Integer>();
    private int mLines;
    private int mEvents;
    private volatile Runnable mOnStopped;
    private volatile java.util.function.Consumer<String> mOnResult;

    public DiagRecorder(AccessibilityService s) {
        mService = s;
    }

    /** @return true si esta grabando (incluye ya en curso). */
    public synchronized boolean start(int seconds) {
        if (mRecording) {
            return true;
        }
        try {
            File dir = mService.getExternalFilesDir(null);
            if (dir == null) {
                dir = mService.getFilesDir();
            }
            String name = "diag-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                    .format(new Date()) + ".txt";
            File file = new File(dir, name);
            mWriter = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(file), StandardCharsets.UTF_8));
            mFile = file;
            mDumps = 0;
            mPkgDumps.clear();
            mLines = 0;
            mEvents = 0;
            mLastTry = 0;
            mRecording = true;
            mHandler.postDelayed(mStop, Math.max(1, seconds) * 1000L);
            Log.i(TAG, "recording to " + file);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "start failed: " + e);
            closeQuietly();
            mFile = null;
            return false;
        }
    }

    public synchronized boolean isRecording() {
        return mRecording;
    }

    public synchronized File outputFile() {
        return mFile;
    }

    public void setOnStopped(Runnable r) {
        mOnStopped = r;
    }

    /** Recibe (en hilo principal) el mensaje final con la ubicacion del archivo. */
    public void setOnResult(java.util.function.Consumer<String> c) {
        mOnResult = c;
    }

    public void stop() {
        final File file;
        final int events;
        final int lines;
        synchronized (this) {
            if (!mRecording) {
                return;
            }
            mHandler.removeCallbacks(mStop);
            mRecording = false;
            closeQuietly();
            Log.i(TAG, "stopped, dumps=" + mDumps);
            file = mFile;
            events = mEvents;
            lines = mDumps;
        }
        if (file != null) {
            new Thread(() -> finish(file, events, lines), "diag-copy").start();
        }
        Runnable r = mOnStopped;
        if (r != null) {
            try {
                r.run();
            } catch (Throwable t) {
                Log.w(TAG, "onStopped failed: " + t);
            }
        }
    }

    private void finish(File file, int events, int dumps) {
        String msg;
        try {
            if (file.length() == 0 || (events == 0 && dumps == 0)) {
                msg = "Diagnostico vacio. 0 eventos: servicio sin permiso sobre "
                        + "Facebook/Instagram/YouTube/Discover o no los abriste";
            } else {
                String where = copyToDownloads(file);
                if (where != null) {
                    msg = "Diagnostico listo: " + where;
                } else {
                    msg = "Diagnostico listo: " + file.getAbsolutePath();
                }
                if (events == 0) {
                    msg += ". 0 eventos de las apps grabadas";
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "finish failed: " + t);
            msg = "Diagnostico listo: " + file.getAbsolutePath();
        }
        final String out = msg;
        mHandler.post(() -> {
            java.util.function.Consumer<String> c = mOnResult;
            if (c != null) {
                try {
                    c.accept(out);
                } catch (Throwable t) {
                    Log.w(TAG, "onResult failed: " + t);
                }
            }
        });
    }

    /** @return "Descargas/SkipAds/nombre" o null si no se pudo copiar. */
    private String copyToDownloads(File file) {
        if (Build.VERSION.SDK_INT < 29) {
            Log.i(TAG, "API<29: sin copia a Descargas");
            return null;
        }
        Uri uri = null;
        ContentResolver cr = mService.getContentResolver();
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
            v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SkipAds");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) {
                return null;
            }
            try (InputStream in = new FileInputStream(file);
                 OutputStream out = cr.openOutputStream(uri)) {
                if (out == null) {
                    throw new IOException("no output stream");
                }
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            return "Descargas/SkipAds/" + file.getName();
        } catch (Throwable t) {
            Log.w(TAG, "copy to Downloads failed: " + t);
            if (uri != null) {
                try {
                    cr.delete(uri, null, null);
                } catch (Throwable ignored) {
                    // nada
                }
            }
            return null;
        }
    }

    private void closeQuietly() {
        mRecording = false;
        BufferedWriter w = mWriter;
        mWriter = null;
        if (w != null) {
            try {
                w.close();
            } catch (IOException e) {
                Log.w(TAG, "close failed: " + e);
            }
        }
    }

    public synchronized void onEvent(AccessibilityEvent e) {
        if (!mRecording || e == null) {
            return;
        }
        try {
            long now = SystemClock.uptimeMillis();
            mEvents++;
            CharSequence pkg = e.getPackageName();
            CharSequence cls = e.getClassName();
            writeLine("E " + now + " " + AccessibilityEvent.eventTypeToString(e.getEventType())
                    + " " + pkg + " " + cls);
            String pk = pkg == null ? "" : pkg.toString();
            Integer done = mPkgDumps.get(pk);
            if (now - mLastTry < MIN_DUMP_GAP_MS || (done != null && done >= MAX_DUMPS_PER_PACKAGE)) {
                return;
            }
            String cn = cls == null ? "" : cls.toString();
            boolean window = e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    || cn.contains("Dialog") || cn.contains("BottomSheet");
            mLastTry = now;
            AccessibilityNodeInfo root = mService.getRootInActiveWindow();
            if (root == null) {
                return;
            }
            List<String> lines = new ArrayList<String>();
            boolean[] marker = new boolean[1];
            walk(root, 0, lines, marker);
            if (!window && !marker[0]) {
                return;
            }
            mDumps++;
            mPkgDumps.put(pk, done == null ? 1 : done + 1);
            writeLine("T " + now + " " + pk);
            for (String line : lines) {
                writeLine(line);
            }
        } catch (Exception ex) {
            Log.w(TAG, "onEvent failed: " + ex);
        }
    }

    private void walk(AccessibilityNodeInfo node, int depth, List<String> out, boolean[] marker) {
        if (node == null || out.size() >= MAX_NODES) {
            return;
        }
        CharSequence text = node.getText();
        CharSequence desc = node.getContentDescription();
        if (!marker[0] && (hasMarker(text) || hasMarker(desc))) {
            marker[0] = true;
        }
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        out.add(TreeLine.format(depth,
                node.getClassName() == null ? null : node.getClassName().toString(),
                node.getViewIdResourceName(),
                text == null ? null : text.toString(),
                desc == null ? null : desc.toString(),
                r.left, r.top, r.right, r.bottom, node.isClickable()));
        int n = node.getChildCount();
        for (int i = 0; i < n && out.size() < MAX_NODES; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                walk(child, depth + 1, out, marker);
            }
        }
    }

    private static boolean hasMarker(CharSequence s) {
        return s != null && s.length() > 0 && MARKER.matcher(s).find();
    }

    private void writeLine(String line) {
        BufferedWriter w = mWriter;
        if (w == null) {
            return;
        }
        try {
            w.write(line);
            w.newLine();
            if (++mLines % FLUSH_EVERY == 0) {
                w.flush();
            }
        } catch (IOException ex) {
            Log.w(TAG, "write failed: " + ex);
            mHandler.post(mStop);
        }
    }
}
