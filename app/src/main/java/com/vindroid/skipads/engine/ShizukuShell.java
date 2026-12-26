package com.vindroid.skipads.engine;

import android.content.pm.PackageManager;
import android.util.Log;

import com.vindroid.skipads.core.AnimationScaleGuard;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

public final class ShizukuShell implements AnimationScaleGuard.Shell {
    private static final String TAG = "SkipAds.ShShell";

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
            Process p = newProcess(new String[]{"sh", "-c", command});
            InputStream in = p.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[256];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            p.waitFor();
            return out.toString("UTF-8").trim();
        } catch (Throwable t) {
            Log.w(TAG, "run failed: " + command, t);
            return "";
        }
    }
}
