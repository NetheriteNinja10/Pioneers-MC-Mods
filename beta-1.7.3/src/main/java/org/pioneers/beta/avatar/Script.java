package org.pioneers.beta.avatar;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.BaseLib;
import org.luaj.vm2.lib.Bit32Lib;
import org.luaj.vm2.lib.CoroutineLib;
import org.luaj.vm2.lib.DebugLib;
import org.luaj.vm2.lib.PackageLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.jse.JseMathLib;

/**
 * An avatar's Lua. Avatars are passed around between strangers, so a script gets no files, no processes and no Java:
 * those libraries are never loaded, `require` only reads what was taken from the avatar's folder at loading, compiled
 * chunks are refused, and every call has a limit on how long it may run.
 */
final class Script {
    /** an Error, so that a script's pcall cannot swallow it */
    private static final class Overrun extends Error {
        Overrun() {
            super("the script ran for too long", null, false, false);
        }
    }

    private static final class Budget extends DebugLib {
        int left;

        @Override
        public void onInstruction(int pc, Varargs v, int top) {
            if (--left < 0) throw new Overrun();
        }

        @Override
        public void onCall(LuaFunction f) {
        }

        @Override
        public void onCall(org.luaj.vm2.LuaClosure c, Varargs varargs, LuaValue[] stack) {
        }

        @Override
        public void onReturn() {
        }

        @Override
        public String traceback(int level) {
            return "";
        }
    }

    private static final int LOADING = 5_000_000, EACH_CALL = 500_000;

    private final Globals globals = new Globals();
    private final Budget budget = new Budget();
    private final Map<String, String> sources;
    private final Map<String, LuaValue> loaded = new HashMap<>();
    private final Consumer<String> problems;
    private LuaValue fire, key;
    private boolean broken;

    Script(Map<String, String> sources, LuaTable host, Consumer<String> print, Consumer<String> problems) {
        this.sources = sources;
        this.problems = problems;
        globals.load(new BaseLib());
        globals.load(new PackageLib());
        globals.load(new Bit32Lib());
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new CoroutineLib());
        globals.load(new JseMathLib());
        LuaC.install(globals);
        globals.debuglib = budget;
        for (String gone : new String[]{"dofile", "loadfile", "package", "require", "collectgarbage", "module"}) {
            globals.set(gone, LuaValue.NIL);
        }
        LuaValue string = globals.get("string");
        LuaValue rep = string.get("rep");
        string.set("rep", function(args -> {
            long length = (long) args.checkjstring(1).length() * Math.max(0, args.checkint(2));
            if (length > 1_000_000) throw new LuaError("string.rep: too long");
            return rep.invoke(args);
        }));
        globals.set("require", function(args -> require(args.checkjstring(1))));
        globals.set("print", function(args -> {
            StringBuilder line = new StringBuilder();
            for (int i = 1; i <= args.narg(); i++) line.append(i > 1 ? "  " : "").append(args.arg(i).tojstring());
            print.accept(line.toString());
            return LuaValue.NONE;
        }));
        run(LOADING, () -> {
            globals.load(prelude(), "@prelude").call(host);
            fire = globals.get("__fire");
            key = globals.get("__key");
            globals.set("__fire", LuaValue.NIL);
            globals.set("__key", LuaValue.NIL);
        });
    }

    static LuaValue function(java.util.function.Function<Varargs, Varargs> body) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return body.apply(args);
            }
        };
    }

    private static String prelude() {
        try (InputStream in = Script.class.getResourceAsStream("/assets/pioneers_beta/avatar/prelude.lua")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** runs the scripts named, or all of them in order of name */
    void start(List<String> auto) {
        List<String> names = new ArrayList<>(auto);
        if (names.isEmpty()) {
            names.addAll(sources.keySet());
            names.sort(null);
        }
        for (String name : names) {
            run(LOADING, () -> require(name));
        }
    }

    private Varargs require(String name) {
        String path = name.replace('.', '/');
        if (name.endsWith(".lua")) path = name.substring(0, name.length() - 4).replace('.', '/');
        LuaValue done = loaded.get(path);
        if (done != null) return done;
        String source = sources.get(path);
        if (source == null) throw new LuaError("no script called " + name);
        loaded.put(path, LuaValue.TRUE);
        int slash = path.lastIndexOf('/');
        LuaValue result = globals.load(source, "@" + path).call(LuaValue.valueOf(slash < 0 ? "" : path.substring(0, slash)),
                LuaValue.valueOf(path.substring(slash + 1)));
        if (!result.isnil()) loaded.put(path, result);
        return loaded.get(path);
    }

    void fire(String event, LuaValue a, LuaValue b) {
        if (fire != null) run(EACH_CALL, () -> fire.call(LuaValue.valueOf(event), a, b));
    }

    void key(String name, boolean down) {
        if (key != null) run(EACH_CALL, () -> key.call(LuaValue.valueOf(name), LuaValue.valueOf(down)));
    }

    boolean broken() {
        return broken;
    }

    /** the first mistake stops the scripts, so that it is said once and not twenty times a second */
    private void run(int limit, Runnable body) {
        if (broken) return;
        budget.left = limit;
        try {
            body.run();
        } catch (Overrun | LuaError e) {
            broken = true;
            problems.accept(String.valueOf(e.getMessage()).trim());
        } catch (Throwable e) { // StackOverflowError and OutOfMemoryError are a script's doing too
            broken = true;
            problems.accept(e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
        }
    }
}
