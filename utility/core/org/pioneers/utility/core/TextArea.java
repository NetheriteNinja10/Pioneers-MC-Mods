package org.pioneers.utility.core;

/** A box of several lines to type in: cursor, selection, clipboard, undo and bracket pairing. */
final class TextArea {
    static final int LINE = 10;
    private static final int ENTER = 257, KEYPAD_ENTER = 335, BACKSPACE = 259, DELETE = 261, RIGHT = 262, LEFT = 263,
            DOWN = 264, UP = 265, HOME = 268, END = 269;

    private final Game game;
    private StringBuilder text = new StringBuilder();
    private int cursor, anchor;
    private int top, shift;
    private final java.util.ArrayDeque<String> undo = new java.util.ArrayDeque<>();
    private float x, y, w, h;
    private Canvas measure;

    TextArea(Game game) {
        this.game = game;
    }

    String text() {
        return text.toString();
    }

    int cursor() {
        return cursor;
    }

    void set(String value) {
        text = new StringBuilder(value);
        cursor = anchor = 0;
        top = shift = 0;
        undo.clear();
    }

    /** replaces the text, keeping the old one for undo */
    void change(String value) {
        remember();
        text = new StringBuilder(value);
        cursor = anchor = Math.min(cursor, text.length());
    }

    /** puts a completion in place of the typed part */
    void complete(int from, String word) {
        remember();
        // the closer that was put there for an opened quote goes with the typed part
        char opened = from < cursor ? text.charAt(from) : 0;
        int end = (opened == '"' || opened == '\'') && cursor < text.length() && text.charAt(cursor) == opened ? cursor + 1 : cursor;
        text.replace(from, end, word);
        cursor = anchor = from + word.length();
    }

    private void remember() {
        if (!text().equals(undo.peek())) undo.push(text());
        while (undo.size() > 100) undo.removeLast();
    }

    private int lineStart(int at) {
        return text.lastIndexOf("\n", at - 1) + 1;
    }

    private int lineEnd(int at) {
        int end = text.indexOf("\n", at);
        return end < 0 ? text.length() : end;
    }

    private int lineOf(int at) {
        int n = 0;
        for (int i = 0; i < at; i++) if (text.charAt(i) == '\n') n++;
        return n;
    }

    private int startOfLine(int line) {
        int at = 0;
        for (int i = 0; i < line; i++) {
            int next = text.indexOf("\n", at);
            if (next < 0) return at;
            at = next + 1;
        }
        return at;
    }

    private int rows() {
        return Math.max(1, (int) ((h - 6) / LINE));
    }

    private boolean selected() {
        return cursor != anchor;
    }

    private void erase() {
        int from = Math.min(cursor, anchor), to = Math.max(cursor, anchor);
        text.delete(from, to);
        cursor = anchor = from;
    }

    private void insert(String s) {
        if (selected()) erase();
        if (text.length() + s.length() > 100_000) return;
        text.insert(cursor, s);
        cursor = anchor = cursor + s.length();
    }

    /** puts text in at the cursor */
    void paste(String s) {
        remember();
        insert(s);
    }

    void typed(char ch) {
        if (ch < 32 || ch == 127) return;
        remember();
        char next = cursor < text.length() ? text.charAt(cursor) : 0;
        // typing over a closer that was put there for us
        if (!selected() && ch == next && "}]\"'".indexOf(ch) >= 0) {
            cursor = anchor = cursor + 1;
            return;
        }
        String pair = ch == '{' ? "}" : ch == '[' ? "]" : ch == '"' || ch == '\'' && !Character.isLetterOrDigit(before()) ? String.valueOf(ch) : "";
        insert(ch + pair);
        cursor = anchor = cursor - pair.length();
    }

    private char before() {
        return cursor > 0 ? text.charAt(cursor - 1) : 0;
    }

    /** true when the key was used */
    boolean key(int code) {
        boolean shifted = (game.modifiers() & 1) != 0, control = (game.modifiers() & 2) != 0;
        if (control) {
            switch (code) {
                case 'A' -> {
                    anchor = 0;
                    cursor = text.length();
                }
                case 'C', 'X' -> {
                    if (selected()) {
                        game.clipboard(text.substring(Math.min(cursor, anchor), Math.max(cursor, anchor)));
                        if (code == 'X') {
                            remember();
                            erase();
                        }
                    }
                }
                case 'V' -> {
                    remember();
                    insert(game.clipboard().replace("\r", ""));
                }
                case 'Z' -> {
                    if (!undo.isEmpty()) {
                        text = new StringBuilder(undo.pop());
                        cursor = anchor = Math.min(cursor, text.length());
                    }
                }
                default -> {
                    return false;
                }
            }
            return true;
        }
        switch (code) {
            case ENTER, KEYPAD_ENTER -> {
                remember();
                String line = text.substring(lineStart(cursor), cursor);
                int indent = 0;
                while (indent < line.length() && line.charAt(indent) == ' ') indent++;
                boolean opened = before() == '{' || before() == '[';
                boolean closes = cursor < text.length() && (text.charAt(cursor) == '}' || text.charAt(cursor) == ']');
                insert("\n" + " ".repeat(indent + (opened ? 2 : 0)));
                if (opened && closes) {
                    int at = cursor;
                    insert("\n" + " ".repeat(indent));
                    cursor = anchor = at;
                }
            }
            case BACKSPACE -> {
                remember();
                if (selected()) erase();
                else if (cursor > 0) text.deleteCharAt(--cursor);
                anchor = cursor;
            }
            case DELETE -> {
                remember();
                if (selected()) erase();
                else if (cursor < text.length()) text.deleteCharAt(cursor);
            }
            case LEFT -> move(Math.max(0, cursor - 1), shifted);
            case RIGHT -> move(Math.min(text.length(), cursor + 1), shifted);
            case UP, DOWN -> {
                int line = lineOf(cursor), column = cursor - lineStart(cursor);
                int to = startOfLine(Math.max(0, Math.min(lineOf(text.length()), line + (code == UP ? -1 : 1))));
                move(Math.min(lineEnd(to), to + column), shifted);
            }
            case HOME -> move(lineStart(cursor), shifted);
            case END -> move(lineEnd(cursor), shifted);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void move(int to, boolean selecting) {
        cursor = to;
        if (!selecting) anchor = cursor;
    }

    void click(double mx, double my, boolean selecting) {
        int line = top + (int) ((my - y - 3) / LINE);
        int start = startOfLine(Math.max(0, Math.min(lineOf(text.length()), line))), end = lineEnd(start);
        int at = start;
        while (at < end && measure != null && x + 4 - shift + measure.textWidth(text.substring(start, at + 1)) <= mx + 3) at++;
        move(at, selecting);
    }

    void scroll(double amount) {
        top = Math.max(0, Math.min(Math.max(0, lineOf(text.length()) - rows() + 1), top - (int) Math.signum(amount) * 2));
    }

    private int seen = -1;

    void draw(Canvas c, float x, float y, float w, float h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        measure = c;
        c.fill(x, y, x + w, y + h, 0xFF0C0D12);
        // follow the cursor when it moved, not while scrolling
        int line = lineOf(cursor);
        int column = c.textWidth(text.substring(lineStart(cursor), cursor));
        if (seen != cursor) {
            seen = cursor;
            if (line < top) top = line;
            if (line >= top + rows()) top = line - rows() + 1;
            shift = column > w - 16 ? column - (int) w + 16 : 0;
        }
        int from = Math.min(cursor, anchor), to = Math.max(cursor, anchor);
        String[] lines = text().split("\n", -1);
        int at = startOfLine(top);
        for (int i = top; i < lines.length && i < top + rows(); i++) {
            String s = lines[i];
            float ly = y + 3 + (i - top) * LINE;
            // the part of the line that fits, after the sideways shift
            int first = 0;
            while (first < s.length() && c.textWidth(s.substring(0, first)) < shift) first++;
            int last = first;
            float lead = c.textWidth(s.substring(0, first)) - shift;
            while (last < s.length() && lead + c.textWidth(s.substring(first, last + 1)) < w - 8) last++;
            if (from < to && to > at && from <= at + s.length()) {
                int a = Math.max(first, Math.min(last, from - at)), b = Math.max(first, Math.min(last, to - at));
                c.fill(x + 4 + lead + c.textWidth(s.substring(first, a)), ly - 1,
                        x + 4 + lead + c.textWidth(s.substring(first, b)), ly + 9, 0xFF2E4A78);
            }
            colour(c, s, first, last, x + 4 + lead, ly);
            at += s.length() + 1;
        }
        if (System.currentTimeMillis() % 1000 < 600 && line >= top && line < top + rows()) {
            float cx = x + 4 + column - shift, cy = y + 3 + (line - top) * LINE;
            c.fill(cx, cy - 1, cx + 1, cy + 9, 0xFFFFFFFF);
        }
    }

    /** where the cursor is on screen, for the suggestion list */
    float[] caret(Canvas c) {
        int line = lineOf(cursor);
        return new float[] {x + 4 + c.textWidth(text.substring(lineStart(cursor), cursor)) - shift,
                y + 3 + (line - top) * LINE};
    }

    /** strings green, keys blue, numbers orange, brackets grey */
    private static void colour(Canvas c, String s, int first, int last, float x, float y) {
        int i = 0;
        float at = x;
        while (i < last) {
            char ch = s.charAt(i);
            int end = i + 1, colour = 0xFFE6E6EE;
            if (ch == '"' || ch == '\'') {
                while (end < s.length() && s.charAt(end) != ch) end += s.charAt(end) == '\\' ? 2 : 1;
                end = Math.min(s.length(), end + 1);
                colour = end < s.length() && s.charAt(end) == ':' ? 0xFF7FC4FF : 0xFF8FD98F;
            } else if ("{}[],:".indexOf(ch) >= 0) {
                colour = 0xFF8C8FA3;
            } else if (ch != ' ') {
                while (end < s.length() && "{}[],: \"'".indexOf(s.charAt(end)) < 0) end++;
                boolean key = end < s.length() && s.charAt(end) == ':';
                colour = Character.isDigit(ch) || ch == '-' ? 0xFFFFB86C : key ? 0xFF7FC4FF : 0xFFE6E6EE;
            }
            int a = Math.max(i, first), b = Math.min(end, last);
            if (a < b) {
                String part = s.substring(a, b);
                c.text(part, at, y, colour);
                at += c.textWidth(part);
            }
            i = end;
        }
    }
}
