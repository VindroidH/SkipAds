package com.vindroid.skipads.engine;

import android.content.Context;
import android.util.Log;

import com.vindroid.skipads.core.RuleTextParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class RuleFile {
    private static final String TAG = "SkipAds.RuleFile";
    private static final String NAME = "chains.txt";

    private RuleFile() {
    }

    /** @return true si se escribio completo. */
    public static boolean save(Context c, String text) {
        File f = new File(c.getFilesDir(), NAME);
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            Log.w(TAG, "save failed: " + e);
            return false;
        }
    }

    public static final String ASSET = "reglas-cadena.txt";

    /** Lee las reglas incluidas en el APK; null si falla. */
    public static String readAsset(Context c) {
        try (InputStream in = c.getAssets().open(ASSET)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
            }
            return new String(buf.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.w(TAG, "asset failed: " + e);
            return null;
        }
    }

    /** Sobrescribe chains.txt con las reglas incluidas. */
    public static boolean useBundled(Context c) {
        String text = readAsset(c);
        return text != null && save(c, text);
    }

    /** Si chains.txt no existe, lo crea desde el asset. @return true si lo sembro. */
    public static boolean seedIfMissing(Context c) {
        return !new File(c.getFilesDir(), NAME).exists() && useBundled(c);
    }

    public static RuleTextParser.Result load(Context c) {
        File f = new File(c.getFilesDir(), NAME);
        if (!f.exists()) {
            return RuleTextParser.parse("");
        }
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
            }
            return RuleTextParser.parse(new String(buf.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "load failed: " + e);
            return RuleTextParser.parse("");
        }
    }
}
