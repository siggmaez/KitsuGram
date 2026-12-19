package app.kitsugram.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONException;
import org.json.JSONObject;

/** Per-plugin key/value store with a size quota, persisted as one JSON file. */
public final class PluginStorage {

    public static final int DEFAULT_QUOTA_CHARS = 1024 * 1024;

    private final File file;
    private final int quota;
    private final Map<String, String> data = new LinkedHashMap<>();
    private int size;

    public PluginStorage(File file, int quotaChars) {
        this.file = file;
        this.quota = quotaChars;
        load();
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                String v = o.optString(k, null);
                if (v != null) {
                    data.put(k, v);
                    size += k.length() + v.length();
                }
            }
        } catch (IOException | JSONException ignored) {
            data.clear();
            size = 0;
        }
    }

    public synchronized String get(String key) {
        return data.get(key);
    }

    public synchronized void set(String key, String value) throws IOException {
        String old = data.get(key);
        int newSize = size - (old == null ? 0 : key.length() + old.length()) + key.length() + value.length();
        if (newSize > quota) {
            throw new IOException("quota exceeded");
        }
        data.put(key, value);
        size = newSize;
        save();
    }

    private void save() throws IOException {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : data.entrySet()) {
                o.put(e.getKey(), e.getValue());
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        Files.write(file.toPath(), o.toString().getBytes(StandardCharsets.UTF_8));
    }
}
