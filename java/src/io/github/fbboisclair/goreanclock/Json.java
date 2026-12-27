package io.github.fbboisclair.goreanclock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads JSON into maps, lists, strings, doubles, booleans and null. Java has no reader of its own. */
final class Json {
    private static final int MAX_DEPTH = 50;
    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
    }

    /** Throws IllegalArgumentException if the text is not JSON. */
    static Object parse(String text) {
        Json j = new Json(text);
        Object v = j.value(0);
        j.space();
        if (j.i != text.length()) throw j.bad();
        return v;
    }

    private IllegalArgumentException bad() {
        return new IllegalArgumentException("invalid JSON at " + i);
    }

    private void space() {
        while (i < s.length() && " \t\r\n".indexOf(s.charAt(i)) >= 0) i++;
    }

    private boolean take(String t) {
        space();
        if (!s.startsWith(t, i)) return false;
        i += t.length();
        return true;
    }

    private void need(String t) {
        if (!take(t)) throw bad();
    }

    private Object value(int depth) {
        if (depth > MAX_DEPTH) throw bad();
        if (take("{")) {
            Map<String, Object> m = new LinkedHashMap<>();
            if (take("}")) return m;
            do {
                need("\"");
                String key = string();
                need(":");
                m.put(key, value(depth + 1));
            } while (take(","));
            need("}");
            return m;
        }
        if (take("[")) {
            List<Object> l = new ArrayList<>();
            if (take("]")) return l;
            do l.add(value(depth + 1)); while (take(","));
            need("]");
            return l;
        }
        if (take("\"")) return string();
        if (take("true")) return true;
        if (take("false")) return false;
        if (take("null")) return null;
        int start = i;
        while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
        try {
            return Double.valueOf(s.substring(start, i));
        } catch (NumberFormatException e) {
            throw bad();
        }
    }

    /** The rest of a string whose opening quote was read. */
    private String string() {
        StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') {
                b.append(c);
                continue;
            }
            if (i == s.length()) break;
            c = s.charAt(i++);
            int at = "bfnrt".indexOf(c);
            if (c == 'u') {
                if (i + 4 > s.length()) break;
                b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                i += 4;
            } else {
                b.append(at >= 0 ? "\b\f\n\r\t".charAt(at) : c);
            }
        }
        throw bad();
    }
}
