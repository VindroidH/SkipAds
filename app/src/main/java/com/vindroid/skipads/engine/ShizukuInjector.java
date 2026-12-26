package com.vindroid.skipads.engine;

import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;

public final class ShizukuInjector implements Injector {
    private static final String TAG = "SkipAds.ShInject";

    private Process mProcess;
    private OutputStream mOut;

    public ShizukuInjector() {
    }

    @Override
    public boolean tap(int x, int y) {
        byte[] cmd = ("input tap " + x + " " + y + "\n").getBytes();
        if (write(cmd)) {
            return true;
        }
        close();
        return write(cmd);
    }

    private boolean write(byte[] cmd) {
        try {
            if (mProcess == null || mOut == null) {
                mProcess = ShizukuShell.newProcess(new String[]{"sh"});
                mOut = mProcess.getOutputStream();
            }
            mOut.write(cmd);
            mOut.flush();
            return true;
        } catch (IOException e) {
            Log.w(TAG, "write failed", e);
            return false;
        } catch (Throwable t) {
            Log.w(TAG, "open failed", t);
            return false;
        }
    }

    private void close() {
        try {
            if (mProcess != null) {
                mProcess.destroy();
            }
        } catch (Throwable ignored) {
        }
        mProcess = null;
        mOut = null;
    }
}
