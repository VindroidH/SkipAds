package com.vindroid.skipads.core;

import java.util.ArrayList;
import java.util.List;

public final class RuleTextParser {
    public static final class Result {
        public final List<Chain> chains = new ArrayList<Chain>();
        public final List<String> errors = new ArrayList<String>();
    }

    private static final String[] FIELD_NAMES = {"text", "desc", "id", "any"};
    private static final Matcher.Field[] FIELDS = {
        Matcher.Field.TEXT, Matcher.Field.DESC, Matcher.Field.ID, Matcher.Field.ANY
    };

    private static final class ParseException extends Exception {
        ParseException(String m) { super(m); }
    }

    private RuleTextParser() {}

    public static Result parse(String text) {
        Result r = new Result();
        if (text == null) return r;
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        text = text.replace("\r", "");
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("!")) continue;
            try {
                r.chains.add(parseLine(line, i + 1));
            } catch (ParseException e) {
                r.errors.add("línea " + (i + 1) + ": " + e.getMessage());
            }
        }
        return r;
    }

    private static Chain parseLine(String line, int lineNo) throws ParseException {
        int p = line.indexOf("##");
        if (p < 0) throw new ParseException("falta '##'");
        String pkg = line.substring(0, p).trim();
        if (!pkg.matches("[A-Za-z0-9_.]+")) throw new ParseException("paquete inválido");
        String rest = line.substring(p + 2);
        int a = rest.indexOf("=>");
        if (a < 0) throw new ParseException("falta '=>'");
        Matcher trigger = parseMatcher(rest.substring(0, a));
        String stepsText = rest.substring(a + 2).trim();
        if (stepsText.isEmpty()) throw new ParseException("cadena sin pasos");
        List<Step> steps = new ArrayList<Step>();
        for (String s : stepsText.split("->", -1)) steps.add(parseStep(s.trim()));
        return new Chain(pkg, trigger, steps, lineNo);
    }

    private static Step parseStep(String s) throws ParseException {
        if (s.equals("back")) return new Step(Step.Verb.BACK, null, Step.DEFAULT_TIMEOUT_MS);
        if (s.startsWith("click ")) {
            return new Step(Step.Verb.CLICK, parseMatcher(s.substring(6)), Step.DEFAULT_TIMEOUT_MS);
        }
        if (s.isEmpty()) throw new ParseException("paso vacío");
        int sp = s.indexOf(' ');
        throw new ParseException("verbo desconocido '" + (sp < 0 ? s : s.substring(0, sp)) + "'");
    }

    private static Matcher parseMatcher(String m) throws ParseException {
        m = m.trim();
        for (int i = 0; i < FIELD_NAMES.length; i++) {
            String n = FIELD_NAMES[i];
            if (m.length() > n.length() && m.startsWith(n)) {
                Matcher.Op op;
                switch (m.charAt(n.length())) {
                    case '=': op = Matcher.Op.EQUALS; break;
                    case '~': op = Matcher.Op.CONTAINS; break;
                    case '^': op = Matcher.Op.STARTS; break;
                    case '$': op = Matcher.Op.ENDS; break;
                    default: continue;
                }
                String v = m.substring(n.length() + 1).trim();
                if (v.isEmpty()) throw new ParseException("valor vacío");
                return new Matcher(FIELDS[i], op, v);
            }
        }
        throw new ParseException("matcher inválido '" + m + "'");
    }
}
