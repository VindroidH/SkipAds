package com.vindroid.skipads.core;

/** Pone las escalas de animacion en 0 durante una cadena y las restaura despues. Java puro. */
public final class AnimationScaleGuard {
    public interface Shell {
        String run(String command);

        /** false si el shell no puede ejecutar nada ahora (Shizuku caido). */
        boolean available();
    }

    public interface Persist {
        String get();

        /** null o "" borra. */
        void put(String value);
    }

    private static final String[] NAMES = {
        "animator_duration_scale", "transition_animation_scale", "window_animation_scale"
    };

    private final Shell mShell;
    private final Persist mPersist;

    public AnimationScaleGuard(Shell shell, Persist persist) {
        mShell = shell;
        mPersist = persist;
    }

    public void engage() {
        if (isPending() || !mShell.available()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < NAMES.length; i++) {
            String v = mShell.run("settings get global " + NAMES[i]);
            if (v == null) {
                return;
            }
            v = v.trim();
            if (v.isEmpty()) {
                return; // lectura en blanco = fallo del shell; no tocar nada
            }
            if (i > 0) {
                sb.append('|');
            }
            sb.append(v);
        }
        mPersist.put(sb.toString());
        for (String n : NAMES) {
            mShell.run("settings put global " + n + " 0");
        }
    }

    public void release() {
        restore();
    }

    public void recoverIfPending() {
        restore();
    }

    private boolean isPending() {
        String s = mPersist.get();
        return s != null && !s.isEmpty();
    }

    private void restore() {
        String s = mPersist.get();
        if (s == null || s.isEmpty() || !mShell.available()) {
            return; // se conserva la marca pendiente
        }
        String[] parts = s.split("\\|", -1);
        for (int i = 0; i < NAMES.length; i++) {
            String v = i < parts.length ? parts[i].trim() : "";
            if (v.isEmpty() || v.equals("null")) {
                v = "1.0";
            }
            mShell.run("settings put global " + NAMES[i] + " " + v);
        }
        mPersist.put(null);
    }
}
