package com.vindroid.skipads.core;

/** Formatea una linea del volcado del arbol de accesibilidad. */
public final class TreeLine {
    private TreeLine() {
    }

    public static String format(int depth, String cls, String id, String text, String desc,
            int l, int t, int r, int b, boolean clickable) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth * 2; i++) sb.append(' ');
        sb.append(clean(cls)).append('|').append(clean(id)).append('|')
                .append(clean(text)).append('|').append(clean(desc)).append('|')
                .append('[').append(l).append(',').append(t).append(',')
                .append(r).append(',').append(b).append("]|").append(clickable);
        return sb.toString();
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace('\n', ' ').replace('\r', ' ').replace('|', ' ');
    }
}
