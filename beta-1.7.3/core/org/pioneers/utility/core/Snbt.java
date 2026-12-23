package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lays SNBT out, reads it loosely, and works out what could be typed at a place in it. */
public final class Snbt {
    private Snbt() {
    }

    private static boolean quote(char c) {
        return c == '"' || c == '\'';
    }

    /** the index after the string that starts at i, or the end when it is not closed */
    private static int skipString(String s, int i) {
        char q = s.charAt(i);
        for (int j = i + 1; j < s.length(); j++) {
            if (s.charAt(j) == '\\') j++;
            else if (s.charAt(j) == q) return j + 1;
        }
        return s.length();
    }

    /** on one line, with no spaces outside strings */
    public static String compact(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            if (quote(c)) {
                int end = skipString(s, i);
                out.append(s, i, end);
                i = end;
                continue;
            }
            if (!Character.isWhitespace(c)) out.append(c);
            i++;
        }
        return out.toString();
    }

    /** indented, one entry to a line; short lists and compounds stay on theirs */
    public static String format(String s) {
        String flat = compact(s);
        StringBuilder out = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < flat.length(); ) {
            char c = flat.charAt(i);
            if (quote(c)) {
                int end = skipString(flat, i);
                out.append(flat, i, end);
                i = end;
                continue;
            }
            if (c == '{' || c == '[') {
                int close = matching(flat, i);
                String inner = close < 0 ? null : flat.substring(i, close + 1);
                if (inner != null && inner.length() <= 34) {
                    out.append(spaced(inner));
                    i = close + 1;
                    continue;
                }
                out.append(c);
                // a typed array's prefix, as in [I;1,2]
                if (c == '[' && i + 2 < flat.length() && flat.charAt(i + 2) == ';') {
                    out.append(flat, i + 1, i + 3);
                    i += 2;
                }
                newline(out, ++depth);
            } else if (c == '}' || c == ']') {
                newline(out, Math.max(0, --depth));
                out.append(c);
            } else if (c == ',') {
                out.append(c);
                newline(out, depth);
            } else if (c == ':') {
                out.append(c);
                // an id such as minecraft:stone written without quotes keeps its colon tight
                char before = i > 0 ? flat.charAt(i - 1) : 0, after = i + 1 < flat.length() ? flat.charAt(i + 1) : 0;
                boolean id = before != '"' && before != '\'' && Character.isLetter(after) && keyStart(flat, i) < 0;
                if (!id) out.append(' ');
            } else {
                out.append(c);
            }
            i++;
        }
        return out.toString();
    }

    /** -1 when the text before the colon at i starts an entry, so the colon separates a key */
    private static int keyStart(String s, int i) {
        for (int j = i - 1; j >= 0; j--) {
            char c = s.charAt(j);
            if (c == '{' || c == ',') return -1;
            if (c == ':' || c == '[') return j;
        }
        return -1;
    }

    private static String spaced(String flat) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < flat.length(); ) {
            char c = flat.charAt(i);
            if (quote(c)) {
                int end = skipString(flat, i);
                out.append(flat, i, end);
                i = end;
                continue;
            }
            out.append(c);
            if (c == ',' || c == ':' && i > 0 && quote(flat.charAt(i - 1))) out.append(' ');
            i++;
        }
        return out.toString();
    }

    private static void newline(StringBuilder out, int depth) {
        out.append('\n').append("  ".repeat(depth));
    }

    private static int matching(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote(c)) {
                i = skipString(s, i) - 1;
                continue;
            }
            if (c == '{' || c == '[') depth++;
            else if ((c == '}' || c == ']') && --depth == 0) return i;
        }
        return -1;
    }

    /** what samples of a component hold, by path: the keys of compounds and the plain values seen */
    public static final class Shape {
        final Map<String, Set<String>> keys = new LinkedHashMap<>();
        final Map<String, Set<String>> values = new LinkedHashMap<>();
    }

    public static Shape shape(Collection<String> samples) {
        Shape shape = new Shape();
        for (String sample : samples) walk(compact(sample), new int[] {0}, "", shape);
        return shape;
    }

    /** reads one value at at[0]; list entries share the path "[]" */
    private static void walk(String s, int[] at, String path, Shape shape) {
        if (at[0] >= s.length() || path.length() > 300) return;
        char c = s.charAt(at[0]);
        if (c == '{') {
            at[0]++;
            while (at[0] < s.length() && s.charAt(at[0]) != '}') {
                int before = at[0];
                String key = token(s, at);
                if (at[0] < s.length() && s.charAt(at[0]) == ':') at[0]++;
                key = bare(key);
                shape.keys.computeIfAbsent(path, k -> new LinkedHashSet<>()).add(key);
                walk(s, at, path + "/" + key, shape);
                if (at[0] < s.length() && s.charAt(at[0]) == ',') at[0]++;
                if (at[0] == before) at[0]++;
            }
            at[0]++;
        } else if (c == '[') {
            at[0]++;
            if (at[0] + 1 < s.length() && s.charAt(at[0] + 1) == ';') at[0] += 2;
            while (at[0] < s.length() && s.charAt(at[0]) != ']') {
                int before = at[0];
                walk(s, at, path + "/[]", shape);
                if (at[0] < s.length() && s.charAt(at[0]) == ',') at[0]++;
                if (at[0] == before) at[0]++;
            }
            at[0]++;
        } else {
            String value = value(s, at);
            if (!value.isEmpty()) shape.values.computeIfAbsent(path, k -> new LinkedHashSet<>()).add(value);
        }
    }

    /** a key: a string, or plain characters up to the colon */
    private static String token(String s, int[] at) {
        int start = at[0];
        if (start < s.length() && quote(s.charAt(start))) {
            at[0] = skipString(s, start);
        } else {
            while (at[0] < s.length() && ":,{}[]".indexOf(s.charAt(at[0])) < 0) at[0]++;
        }
        return s.substring(start, at[0]);
    }

    /** a plain value: a string, or everything up to the next comma or closing bracket (ids keep their colon) */
    private static String value(String s, int[] at) {
        int start = at[0];
        if (start < s.length() && quote(s.charAt(start))) {
            at[0] = skipString(s, start);
        } else {
            while (at[0] < s.length() && ",{}[]".indexOf(s.charAt(at[0])) < 0) at[0]++;
        }
        return s.substring(start, at[0]);
    }

    static String bare(String token) {
        return token.length() > 1 && quote(token.charAt(0)) && token.charAt(token.length() - 1) == token.charAt(0)
                ? token.substring(1, token.length() - 1) : token;
    }

    /** where the cursor is: inside which keys, whether a key is wanted, and the part of a word already typed */
    public record Spot(String path, boolean key, int from, String typed) {
    }

    public static Spot spot(String s, int cursor) {
        List<String> path = new ArrayList<>(); // one entry per open bracket, the key that led into it
        List<Character> open = new ArrayList<>();
        String key = "";
        boolean wantKey = false;
        int word = -1;
        for (int i = 0; i < cursor; i++) {
            char c = s.charAt(i);
            if (quote(c)) {
                int end = skipString(s, i);
                if (end > cursor || end == s.length() && (s.length() == i + 1 || s.charAt(end - 1) != c)) {
                    word = i;
                    break;
                }
                if (wantKey) key = s.substring(i + 1, end - 1);
                word = -1;
                i = end - 1;
                continue;
            }
            if (c == '{' || c == '[') {
                path.add(open.isEmpty() ? "" : open.get(open.size() - 1) == '{' ? "/" + key : "/[]");
                open.add(c);
                wantKey = c == '{';
                word = -1;
            } else if (c == '}' || c == ']') {
                if (!open.isEmpty()) {
                    open.remove(open.size() - 1);
                    path.remove(path.size() - 1);
                }
                word = -1;
                wantKey = false;
            } else if (c == ',') {
                wantKey = !open.isEmpty() && open.get(open.size() - 1) == '{';
                word = -1;
            } else if (c == ':' && wantKey) {
                if (word >= 0) key = bare(s.substring(word, i).trim());
                wantKey = false;
                word = -1;
            } else if (Character.isWhitespace(c)) {
                if (!wantKey) word = -1;
            } else if (word < 0) {
                word = i;
            }
        }
        StringBuilder at = new StringBuilder(String.join("", path));
        if (!open.isEmpty()) {
            if (open.get(open.size() - 1) == '[') at.append("/[]");
            else if (!wantKey) at.append('/').append(key);
        }
        int from = word < 0 ? cursor : word;
        return new Spot(at.toString(), wantKey, from, s.substring(from, cursor));
    }
}
