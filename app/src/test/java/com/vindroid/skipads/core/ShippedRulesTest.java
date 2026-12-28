package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class ShippedRulesTest {
    private static File rules() {
        File f = new File("../AppRules/reglas-cadena.txt");
        return f.exists() ? f : new File("AppRules/reglas-cadena.txt");
    }

    @Test
    public void shippedRulesParseWithoutErrors() throws Exception {
        String text = new String(Files.readAllBytes(rules().toPath()), StandardCharsets.UTF_8);
        RuleTextParser.Result r = RuleTextParser.parse(text);
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertEquals(2, r.chains.size());
    }
}
