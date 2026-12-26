package com.vindroid.skipads.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Calibrador de latencias por clave: p90 sobre una ventana de muestras recientes. */
public final class LatencyCalibrator {
    private final int windowSize;
    private final Map<String, List<Long>> samples = new LinkedHashMap<String, List<Long>>();

    public LatencyCalibrator(int windowSize) {
        this.windowSize = Math.max(1, windowSize);
    }

    public synchronized void record(String key, long ms) {
        String k = cleanKey(key);
        List<Long> list = samples.get(k);
        if (list == null) {
            list = new ArrayList<Long>();
            samples.put(k, list);
        }
        list.add(ms);
        while (list.size() > windowSize) list.remove(0);
    }

    public synchronized int p90(String key, int fallbackMs) {
        List<Long> list = samples.get(cleanKey(key));
        if (list == null || list.size() < 3) return fallbackMs;
        long[] a = new long[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        Arrays.sort(a);
        int idx = (int) Math.ceil(0.9 * a.length) - 1;
        return (int) a[idx];
    }

    public synchronized String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<Long>> e : samples.entrySet()) {
            sb.append(e.getKey()).append('\t');
            List<Long> v = e.getValue();
            for (int i = 0; i < v.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(v.get(i));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public static LatencyCalibrator deserialize(String data, int windowSize) {
        LatencyCalibrator c = new LatencyCalibrator(windowSize);
        if (data == null) return c;
        for (String line : data.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String key = line.substring(0, tab);
            String rest = line.substring(tab + 1).trim();
            if (rest.isEmpty()) continue;
            List<Long> parsed = new ArrayList<Long>();
            boolean ok = true;
            for (String p : rest.split(",")) {
                try {
                    parsed.add(Long.parseLong(p.trim()));
                } catch (NumberFormatException ex) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;
            for (Long v : parsed) c.record(key, v);
        }
        return c;
    }

    private static String cleanKey(String key) {
        if (key == null) return "";
        return key.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
