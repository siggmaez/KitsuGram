package app.kitsugram.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PluginRuntimeTest {

    static final class FakeHost implements PluginHost {
        final List<String> events = new ArrayList<>();
        final Map<String, String> storage = new HashMap<>();
        final Map<Integer, String> menu = new HashMap<>();
        final Map<Integer, String> actions = new HashMap<>();
        int lastFetchId;
        String lastFetchUrl;

        public void log(String id, String text) { events.add("log:" + text); }
        public void sendMessage(String id, long chatId, String text) { events.add("send:" + chatId + ":" + text); }
        public void toast(String id, String text) { events.add("toast:" + text); }
        public String storageGet(String id, String key) { return storage.get(key); }
        public void storageSet(String id, String key, String value) throws Exception {
            if (value.length() > 100) throw new Exception("quota exceeded");
            storage.put(key, value);
        }
        public void registerMenuItem(String id, int itemId, String title) { menu.put(itemId, title); }
        public void registerMessageAction(String id, int itemId, String title) { actions.put(itemId, title); }
        public void httpFetch(String id, int requestId, String url, String method, String headers, String body) {
            lastFetchId = requestId;
            lastFetchUrl = url;
            events.add("fetch:" + method + ":" + url);
        }
    }

    static String bootstrap() throws Exception {
        return new String(Files.readAllBytes(Paths.get(System.getProperty("kitsu.repo", "."), "plugins-api/runtime/kitsu_runtime.js")),
                StandardCharsets.UTF_8);
    }

    static PluginManifest manifest(String... perms) throws Exception {
        StringBuilder p = new StringBuilder();
        for (String s : perms) p.append(p.length() == 0 ? "" : ",").append('"').append(s).append('"');
        return PluginManifest.parse("{\"id\":\"test.plugin\",\"name\":\"T\",\"version\":\"1.0.0\",\"author\":\"a\",\"permissions\":["
                + p + "]}");
    }

    static PluginRuntime load(FakeHost host, String js, String... perms) throws Exception {
        return new PluginRuntime(manifest(perms), js, bootstrap(), host, 16 << 20, 1000);
    }

    static final String MSG = "{\"id\":1,\"chatId\":-100123,\"senderId\":5,\"text\":\"hi \uD83D\uDE00\",\"outgoing\":true,\"date\":1}";

    @Test
    void sandboxHasNoDangerousGlobals() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "kg.toast; var t = [typeof __host, typeof require, typeof process, typeof std, typeof os].join(',');", "ui")) {
            // __host must be gone: reading it from plugin code gives undefined
            assertTrue(r.dispatchMessage(MSG));
        }
        try (PluginRuntime r = load(h,
                "if (typeof __host !== 'undefined' || typeof require !== 'undefined') throw new Error('leak');", "ui")) {
            assertFalse(r.isBroken());
        }
    }

    @Test
    void apiWithoutPermissionIsDenied() throws Exception {
        FakeHost h = new FakeHost();
        // no permissions at all: every API throws, host is never reached
        try (PluginRuntime r = load(h, "kg.addMenuItem({title:'x', onClick:function(){}});")) {
            fail("load must fail");
        } catch (JsException e) {
            assertTrue(e.getMessage().contains("permission denied: ui"), e.getMessage());
        }
        for (String js : new String[]{
                "kg.sendMessage(1, 'x');", "kg.toast('x');", "kg.storage.set('a','b');", "kg.storage.get('a');",
                "kg.on('message', function(){});", "kg.http.fetch('https://example.com');"}) {
            assertThrows(JsException.class, () -> load(h, js), js);
        }
        assertTrue(h.events.isEmpty(), h.events.toString());
        assertTrue(h.menu.isEmpty());
    }

    @Test
    void permissionsOpenTheirApis() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "kg.toast('hello'); kg.sendMessage(-100123, 'yo \uD83D\uDE00'); kg.storage.set('k','v');"
                        + " kg.addMenuItem({title:'Menu', onClick:function(){ kg.toast('clicked ' + kg.storage.get('k')); }});",
                "ui", "messages.send", "storage")) {
            assertEquals("toast:hello", h.events.get(0));
            assertEquals("send:-100123:yo \uD83D\uDE00", h.events.get(1));
            assertEquals("v", h.storage.get("k"));
            assertEquals("Menu", h.menu.values().iterator().next());
            int id = h.menu.keySet().iterator().next();
            assertTrue(r.runMenuItem(id));
            assertEquals("toast:clicked v", h.events.get(2));
        }
    }

    @Test
    void messageEventsReachListenersWithUnicode() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "kg.on('message', function (m) { if (m.outgoing) kg.toast(m.text + '|' + m.chatId); });",
                "messages.read", "ui")) {
            assertTrue(r.dispatchMessage(MSG));
            assertEquals("toast:hi \uD83D\uDE00|-100123", h.events.get(0));
        }
    }

    @Test
    void listenerErrorDoesNotStopOthersOrCrash() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "kg.on('message', function () { throw new Error('bad listener'); });"
                        + "kg.on('message', function () { kg.toast('second'); });",
                "messages.read", "ui")) {
            assertTrue(r.dispatchMessage(MSG));
            assertTrue(h.events.stream().anyMatch(e -> e.startsWith("log:") && e.contains("bad listener")), h.events.toString());
            assertTrue(h.events.contains("toast:second"));
            assertFalse(r.isBroken());
        }
    }

    @Test
    void infiniteLoopInHandlerIsStoppedAndPluginIsEventuallyDisabled() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = new PluginRuntime(manifest("ui"),
                "kg.addMenuItem({title:'loop', onClick:function(){ while(true){} }});", bootstrap(), h, 16 << 20, 200)) {
            int id = h.menu.keySet().iterator().next();
            for (int i = 0; i < PluginRuntime.MAX_CONSECUTIVE_ERRORS; i++) {
                assertFalse(r.runMenuItem(id));
            }
            assertTrue(r.isBroken());
            assertTrue(r.lastError().contains("timeout"));
            assertFalse(r.runMenuItem(id)); // broken plugins are not called any more
        }
    }

    @Test
    void networkIsHttpsOnlyAndAsync() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "var res = []; "
                        + "kg.http.fetch('http://example.com').catch(function (e) { res.push('rejected:' + e.message); });"
                        + "kg.http.fetch('https://example.com/api').then(function (r) { kg.toast('status ' + r.status + ' ' + r.json().ok); });",
                "network", "ui")) {
            assertEquals("fetch:GET:https://example.com/api", h.events.get(0));
            assertTrue(r.deliverFetch(h.lastFetchId, "{\"status\":200,\"headers\":{},\"body\":\"{\\\"ok\\\":true}\"}"));
            assertEquals("toast:status 200 true", h.events.get(1));
        }
    }

    @Test
    void fetchFailureRejects() throws Exception {
        FakeHost h = new FakeHost();
        try (PluginRuntime r = load(h,
                "kg.http.fetch('https://example.com').catch(function (e) { kg.toast('err ' + e.message); });",
                "network", "ui")) {
            assertTrue(r.failFetch(h.lastFetchId, "timeout"));
            assertEquals("toast:err timeout", h.events.get(1));
        }
    }

    @Test
    void storageQuotaErrorIsCatchableByPlugin() throws Exception {
        FakeHost h = new FakeHost();
        String big = "x".repeat(200);
        try (PluginRuntime r = load(h,
                "try { kg.storage.set('a', '" + big + "'); } catch (e) { kg.toast('caught ' + e.message); }",
                "storage", "ui")) {
            assertEquals("toast:caught quota exceeded", h.events.get(0));
        }
    }

    @Test
    void examplePluginHelloWorks() throws Exception {
        Path dir = Paths.get(System.getProperty("kitsu.repo", "."), "plugins-api/examples/hello");
        PluginManifest m = PluginManifest.parse(new String(Files.readAllBytes(dir.resolve("manifest.json")), StandardCharsets.UTF_8));
        String js = new String(Files.readAllBytes(dir.resolve(m.entry)), StandardCharsets.UTF_8);
        FakeHost h = new FakeHost();
        try (PluginRuntime r = new PluginRuntime(m, js, bootstrap(), h)) {
            int id = h.menu.keySet().iterator().next();
            assertTrue(r.runMenuItem(id));
            assertTrue(h.events.get(0).startsWith("toast:Hello from a plugin! Clicks: 1"));
            assertTrue(r.dispatchMessage("{\"id\":1,\"chatId\":7,\"senderId\":1,\"text\":\"/hello\",\"outgoing\":true,\"date\":1}"));
            assertTrue(h.events.contains("send:7:Hello from KitsuGram plugin!"));
        }
    }
}
