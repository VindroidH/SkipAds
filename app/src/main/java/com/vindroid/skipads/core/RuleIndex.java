package com.vindroid.skipads.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RuleIndex {
    private final Map<String, List<Chain>> byPkg;

    private RuleIndex(Map<String, List<Chain>> m) {
        this.byPkg = m;
    }

    public static RuleIndex of(List<Chain> chains) {
        Map<String, List<Chain>> m = new LinkedHashMap<String, List<Chain>>();
        if (chains != null) {
            for (Chain c : chains) {
                List<Chain> l = m.get(c.packageName);
                if (l == null) {
                    l = new ArrayList<Chain>();
                    m.put(c.packageName, l);
                }
                l.add(c);
            }
        }
        for (Map.Entry<String, List<Chain>> e : m.entrySet()) {
            e.setValue(Collections.unmodifiableList(e.getValue()));
        }
        return new RuleIndex(m);
    }

    public List<Chain> forPackage(String pkg) {
        List<Chain> l = pkg == null ? null : byPkg.get(pkg);
        return l == null ? Collections.<Chain>emptyList() : l;
    }

    public Set<String> packages() {
        return Collections.unmodifiableSet(byPkg.keySet());
    }
}
