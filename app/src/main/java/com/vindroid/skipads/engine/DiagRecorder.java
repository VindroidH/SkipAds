package com.vindroid.skipads.engine;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.vindroid.skipads.core.TreeLine;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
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
            "Publicidad|Patrocinado|Sponsored|Sugerencia", Pattern.CASE_INSENSITIVE);
    private static final long MIN_DUMP_GAP_MS = 400;
    private static final int MAX_DUMPS = 200;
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
    private int mLines;
    private volatile Runnable mOnStopped;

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
            mLines = 0;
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

    public void stop() {
        synchronized (this) {
            mHandler.removeCallbacks(mStop);
            mRecording = false;
            closeQuietly();
            Log.i(TAG, "stopped, dumps=" + mDumps);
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
            CharSequence pkg = e.getPackageName();
            CharSequence cls = e.getClassName();
            writeLine("E " + now + " " + AccessibilityEvent.eventTypeToString(e.getEventType())
                    + " " + pkg + " " + cls);
            if (now - mLastTry < MIN_DUMP_GAP_MS || mDumps >= MAX_DUMPS) {
                return;
            }
            boolean window = e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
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
            writeLine("T " + now);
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
