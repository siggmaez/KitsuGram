package app.kitsugram.plugins;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** manifest.json, validated like plugins-api/manifest.schema.json. */
public final class PluginManifest {

    private static final Pattern ID = Pattern.compile("^[a-z0-9]+(\\.[a-z0-9_-]+)+$");
    private static final Pattern VERSION = Pattern.compile("^\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.-]+)?$");
    private static final Pattern ENTRY = Pattern.compile("^[A-Za-z0-9_./-]+\\.js$");
    private static final Set<String> KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "id", "name", "version", "author", "description", "apiVersion", "permissions", "entry"));

    public final String id;
    public final String name;
    public final String version;
    public final String author;
    public final String description;
    public final int apiVersion;
    public final Set<Permission> permissions;
    public final String entry;

    private PluginManifest(String id, String name, String version, String author, String description,
                           int apiVersion, Set<Permission> permissions, String entry) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.apiVersion = apiVersion;
        this.permissions = Collections.unmodifiableSet(permissions);
        this.entry = entry;
    }

    public static PluginManifest parse(String json) throws ManifestException {
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (JSONException e) {
            throw new ManifestException("manifest.json is not valid JSON");
        }
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!KEYS.contains(k)) {
                throw new ManifestException("unknown field: " + k);
            }
        }
        String id = required(o, "id", 100);
        if (!ID.matcher(id).matches()) {
            throw new ManifestException("invalid id (use reverse-dns like app.kitsugram.hello)");
        }
        String name = required(o, "name", 64);
        String version = required(o, "version", 40);
        if (!VERSION.matcher(version).matches()) {
            throw new ManifestException("invalid version, expected x.y.z");
        }
        String author = required(o, "author", 64);
        String description = o.has("description") ? string(o, "description", 500) : "";
        int apiVersion = 1;
        if (o.has("apiVersion")) {
            apiVersion = o.optInt("apiVersion", -1);
            if (apiVersion < 1) {
                throw new ManifestException("invalid apiVersion");
            }
        }
        if (!o.has("permissions") || !(o.opt("permissions") instanceof JSONArray)) {
            throw new ManifestException("permissions must be an array");
        }
        JSONArray arr = o.optJSONArray("permissions");
        Set<Permission> perms = EnumSet.noneOf(Permission.class);
        for (int i = 0; i < arr.length(); i++) {
            Object v = arr.opt(i);
            Permission p = v instanceof String ? Permission.fromId((String) v) : null;
            if (p == null) {
                throw new ManifestException("unknown permission: " + v);
            }
            if (!perms.add(p)) {
                throw new ManifestException("duplicate permission: " + p.id);
            }
        }
        String entry = o.has("entry") ? string(o, "entry", 100) : "main.js";
        if (!ENTRY.matcher(entry).matches() || entry.contains("..") || entry.startsWith("/")) {
            throw new ManifestException("invalid entry");
        }
        return new PluginManifest(id, name, version, author, description, apiVersion, perms, entry);
    }

    private static String required(JSONObject o, String key, int max) throws ManifestException {
        if (!o.has(key)) {
            throw new ManifestException("missing field: " + key);
        }
        String s = string(o, key, max);
        if (s.trim().isEmpty()) {
            throw new ManifestException("empty field: " + key);
        }
        return s;
    }

    private static String string(JSONObject o, String key, int max) throws ManifestException {
        Object v = o.opt(key);
        if (!(v instanceof String)) {
            throw new ManifestException(key + " must be a string");
        }
        String s = (String) v;
        if (s.length() > max) {
            throw new ManifestException(key + " is too long");
        }
        return s;
    }

    public boolean has(Permission p) {
        return permissions.contains(p);
    }

    /** Minimal JSON handed to the sandbox (only what it needs). */
    public String toRuntimeJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            JSONArray a = new JSONArray();
            List<String> ids = new ArrayList<>();
            for (Permission p : permissions) {
                ids.add(p.id);
            }
            Collections.sort(ids);
            for (String s : ids) {
                a.put(s);
            }
            o.put("permissions", a);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return o.toString();
    }
}
