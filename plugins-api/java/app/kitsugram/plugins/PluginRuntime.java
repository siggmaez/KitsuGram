package app.kitsugram.plugins;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * One plugin = one sandbox (own JsEngine). Every call is limited by time; JS errors never propagate to the app:
 * they are counted and reported through {@link PluginHost#log}.
 */
public final class PluginRuntime implements AutoCloseable {

    public static final long DEFAULT_MEMORY_LIMIT = 16L * 1024 * 1024;
    public static final int DEFAULT_STACK = 512 * 1024;
    public static final int DEFAULT_TIMEOUT_MS = 2000;
    /** The plugin is considered broken after this many failed calls in a row. */
    public static final int MAX_CONSECUTIVE_ERRORS = 5;

    private final PluginManifest manifest;
    private final PluginHost host;
    private final int timeoutMs;
    private final JsEngine engine;
    private int consecutiveErrors;
    private String lastError;

    public PluginRuntime(PluginManifest manifest, String mainJs, String bootstrapJs, PluginHost host)
            throws JsException {
        this(manifest, mainJs, bootstrapJs, host, DEFAULT_MEMORY_LIMIT, DEFAULT_TIMEOUT_MS);
    }

    public PluginRuntime(PluginManifest manifest, String mainJs, String bootstrapJs, PluginHost host,
                         long memoryLimit, int timeoutMs) throws JsException {
        this.manifest = manifest;
        this.host = host;
        this.timeoutMs = timeoutMs;
        this.engine = new JsEngine(memoryLimit, DEFAULT_STACK, this::onHostCall);
        try {
            engine.eval(bootstrapJs, "kitsu_runtime.js", timeoutMs);
            engine.call("__kitsu_init", manifest.toRuntimeJson(), timeoutMs);
            engine.eval(mainJs, manifest.entry, timeoutMs);
        } catch (JsException e) {
            engine.close();
            throw e;
        }
    }

    public PluginManifest manifest() {
        return manifest;
    }

    public synchronized boolean isBroken() {
        return consecutiveErrors >= MAX_CONSECUTIVE_ERRORS;
    }

    public synchronized String lastError() {
        return lastError;
    }

    // ---- events from the app ----

    public boolean dispatchMessage(String messageJson) {
        if (!manifest.has(Permission.MESSAGES_READ)) {
            return true;
        }
        return dispatch("{\"kind\":\"message\",\"data\":" + messageJson + "}");
    }

    public boolean runMenuItem(int itemId) {
        return dispatch("{\"kind\":\"menu\",\"id\":" + itemId + "}");
    }

    public boolean runMessageAction(int itemId, String messageJson) {
        return dispatch("{\"kind\":\"action\",\"id\":" + itemId + ",\"data\":" + messageJson + "}");
    }

    public boolean deliverFetch(int requestId, String resultJson) {
        return dispatch("{\"kind\":\"fetch\",\"id\":" + requestId + ",\"data\":" + resultJson + "}");
    }

    public boolean failFetch(int requestId, String error) {
        JSONObject o = new JSONObject();
        try {
            o.put("kind", "fetch").put("id", requestId).put("error", error);
        } catch (JSONException e) {
            return false;
        }
        return dispatch(o.toString());
    }

    private synchronized boolean dispatch(String json) {
        if (isBroken()) {
            return false;
        }
        try {
            engine.call("__kitsu_dispatch", json, timeoutMs);
            consecutiveErrors = 0;
            return true;
        } catch (JsException e) {
            consecutiveErrors++;
            lastError = e.getMessage();
            host.log(manifest.id, "error: " + e.getMessage());
            return false;
        }
    }

    // ---- calls from JS (permissions are enforced here as well as in the JS runtime) ----

    private String onHostCall(String op, String argsJson) throws Exception {
        JSONObject a = argsJson.isEmpty() ? new JSONObject() : new JSONObject(argsJson);
        String id = manifest.id;
        switch (op) {
            case "log":
                host.log(id, cut(a.getString("text"), 2000));
                return null;
            case "sendMessage":
                require(Permission.MESSAGES_SEND);
                host.sendMessage(id, a.getLong("chatId"), cut(a.getString("text"), 4096));
                return null;
            case "toast":
                require(Permission.UI);
                host.toast(id, cut(a.getString("text"), 500));
                return null;
            case "addMenuItem":
                require(Permission.UI);
                host.registerMenuItem(id, a.getInt("id"), cut(a.getString("title"), 100));
                return null;
            case "addMessageAction":
                require(Permission.UI);
                host.registerMessageAction(id, a.getInt("id"), cut(a.getString("title"), 100));
                return null;
            case "storage.get": {
                require(Permission.STORAGE);
                String v = host.storageGet(id, a.getString("key"));
                return v == null ? "null" : JSONObject.quote(v);
            }
            case "storage.set":
                require(Permission.STORAGE);
                host.storageSet(id, a.getString("key"), a.getString("value"));
                return null;
            case "http.fetch": {
                require(Permission.NETWORK);
                String url = a.getString("url");
                if (!url.regionMatches(true, 0, "https://", 0, 8)) {
                    throw new SecurityException("only https:// URLs are allowed");
                }
                String method = a.getString("method").toUpperCase();
                if (!method.equals("GET") && !method.equals("POST") && !method.equals("PUT") && !method.equals("DELETE")) {
                    throw new IllegalArgumentException("unsupported method");
                }
                JSONObject headers = a.optJSONObject("headers");
                String body = a.isNull("body") ? null : a.getString("body");
                host.httpFetch(id, a.getInt("id"), url, method, headers == null ? "{}" : headers.toString(), body);
                return null;
            }
            default:
                throw new IllegalArgumentException("unknown host call: " + op);
        }
    }

    private void require(Permission p) {
        if (!manifest.has(p)) {
            throw new SecurityException("permission denied: " + p.id);
        }
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    @Override
    public synchronized void close() {
        engine.close();
    }
}
