package com.vindroid.skipads.core;

import java.util.Locale;

public final class Matcher {
    public enum Field { TEXT, DESC, ID, ANY }

    public enum Op { EQUALS, CONTAINS, STARTS, ENDS }

    public final Field field;
    public final Op op;
    public final String value;

    public Matcher(Field f, Op o, String v) {
        this.field = f;
        this.op = o;
        this.value = v == null ? "" : v.trim();
    }

    public boolean matches(String text, String desc, String id) {
        switch (field) {
            case TEXT: return test(text);
            case DESC: return test(desc);
            case ID: return test(id);
            default: return test(text) || test(desc) || test(id);
        }
    }

    private boolean test(String s) {
        if (s == null) return false;
        String a = s.trim().toLowerCase(Locale.ROOT);
        String b = value.toLowerCase(Locale.ROOT);
        switch (op) {
            case EQUALS: return a.equals(b);
            case CONTAINS: return a.contains(b);
            case STARTS: return a.startsWith(b);
            default: return a.endsWith(b);
        }
    }
}
