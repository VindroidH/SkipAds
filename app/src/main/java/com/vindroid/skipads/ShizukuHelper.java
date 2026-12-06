package com.vindroid.skipads;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

class ShizukuHelper {
    private static final String TAG = "SkipAds.Shizuku";

    static String enable(Context context) {
        try {
            if (!Shizuku.pingBinder()) {
                return "Shizuku no está iniciado";
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1);
                return "Conceda el permiso y pulse de nuevo";
            }
            String pkg = context.getPackageName();
            String service = pkg + "/" + SkipAdsService.class.getName();
            String script = "S='" + service + "'; "
                    + "c=$(settings get secure enabled_accessibility_services); "
                    + "case \":$c:\" in *\":$S:\"*) ;; "
                    + "*) if [ -z \"$c\" ] || [ \"$c\" = null ]; then n=$S; else n=$c:$S; fi; "
                    + "settings put secure enabled_accessibility_services \"$n\" || exit 1;; esac; "
                    + "settings put secure accessibility_enabled 1 || exit 1; "
                    + "cmd deviceidle whitelist +" + pkg;
            Method method = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            method.setAccessible(true);
            Process process = (Process) method.invoke(
                    null, new String[]{"sh", "-c", script}, null, null);
            int code = process.waitFor();
            return code == 0 ? "Servicio activado" : "Error de Shizuku: " + code;
        } catch (Exception e) {
            Log.e(TAG, "enable", e);
            return "Error: " + e.getMessage();
        }
    }
}
