package com.vindroid.skipads.engine;

import android.content.pm.PackageManager;
import android.util.Log;

import com.vindroid.skipads.core.AnimationScaleGuard;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

public final class ShizukuShell implements AnimationScaleGuard.Shell {
    private static final String TAG = "SkipAds.ShShell";
    private static final long TIMEOUT_S = 2;

    public ShizukuShell() {
    }

    public boolean available() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static Process newProcess(String[] cmd) throws Exception {
        Method method = Shizuku.class.getDeclaredMethod(
                "newProcess", String[].class, String[].class, String.class);
        method.setAccessible(true);
        return (Process) method.invoke(null, cmd, null, null);
    }

    @Override
    public String run(String command) {
        try {
            if (!available()) {
                return "";
            }
            final Process p = newProcess(new String[]{"sh", "-c", command + " 2>&1"});
            // Vigilante: si el comando cuelga, destroyForcibly cierra el pipe y desbloquea la lectura.
            Thread watchdog = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!p.waitFor(TIMEOUT_S, TimeUnit.SECONDS)) {
                            p.destroyForcibly();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, "SkipAds.ShWatch");
            watchdog.setDaemon(true);
            watchdog.start();
            InputStream in = p.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[256];
            int n;
            try {
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            } catch (java.io.IOException e) {
                Log.w(TAG, "read interrupted: " + command);
            }
            if (!p.waitFor(TIMEOUT_S, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return "";
            }
            return out.toString("UTF-8").trim();
        } catch (Throwable t) {
            Log.w(TAG, "run failed: " + command, t);
            return "";
        }
    }
}
