package app.kitsugram.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class JsEngineTest {

    private static JsEngine engine(JsEngine.Host host, long mem) throws Exception {
        return new JsEngine(mem, 512 * 1024, host);
    }

    @Test
    void evaluatesCode() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            assertEquals("42", e.eval("6 * 7", "t.js", 1000));
            assertEquals("", e.eval("undefined", "t.js", 1000));
        }
    }

    @Test
    void syntaxAndRuntimeErrorsBecomeExceptions() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            JsException ex = assertThrows(JsException.class, () -> e.eval("var = ;", "bad.js", 1000));
            assertFalse(ex.getMessage().isEmpty());
            assertThrows(JsException.class, () -> e.eval("throw new Error('boom')", "t.js", 1000));
            // engine is still usable
            assertEquals("3", e.eval("1 + 2", "t.js", 1000));
        }
    }

    @Test
    void infiniteLoopTimesOutAndEngineSurvives() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            long t0 = System.currentTimeMillis();
            JsException ex = assertThrows(JsException.class, () -> e.eval("while (true) {}", "loop.js", 300));
            long took = System.currentTimeMillis() - t0;
            assertTrue(ex.getMessage().contains("timeout"), ex.getMessage());
            assertTrue(took < 3000, "took " + took);
            assertEquals("2", e.eval("1 + 1", "t.js", 1000));
        }
    }

    @Test
    void memoryLimitIsEnforced() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 4 << 20)) {
            assertThrows(JsException.class, () -> e.eval(
                    "var a = []; while (true) { a.push(new Array(10000).fill(1)); }", "mem.js", 5000));
            assertEquals("5", e.eval("2 + 3", "t.js", 1000));
        }
    }

    @Test
    void deepRecursionDoesNotCrash() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            assertThrows(JsException.class, () -> e.eval("function f() { return f() + 1; } f();", "rec.js", 2000));
            assertEquals("1", e.eval("1", "t.js", 1000));
        }
    }

    @Test
    void hostCallsCarryUnicodeAndErrors() throws Exception {
        List<String> seen = new ArrayList<>();
        JsEngine.Host host = (op, args) -> {
            seen.add(op + "|" + args);
            if (op.equals("fail")) throw new IllegalStateException("nope");
            return op.equals("echo") ? args : null;
        };
        try (JsEngine e = engine(host, 16 << 20)) {
            assertEquals("привет 😀 \u2014", e.eval("__host('echo', 'привет 😀 \u2014')", "t.js", 1000));
            assertEquals("caught: nope", e.eval("try { __host('fail', '') } catch (x) { 'caught: ' + x.message }", "t.js", 1000));
            assertEquals("echo|привет 😀 \u2014", seen.get(0));
        }
    }

    @Test
    void noOsAccess() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            assertEquals("undefined|undefined|undefined|undefined|undefined",
                    e.eval("[typeof require, typeof process, typeof std, typeof os, typeof XMLHttpRequest].join('|')",
                            "t.js", 1000));
        }
    }

    @Test
    void promisesRunToCompletion() throws Exception {
        try (JsEngine e = engine((op, a) -> null, 16 << 20)) {
            e.eval("var out = ''; Promise.resolve(7).then(function (v) { out = 'v' + v; });", "p.js", 1000);
            assertEquals("v7", e.eval("out", "t.js", 1000));
        }
    }
}
