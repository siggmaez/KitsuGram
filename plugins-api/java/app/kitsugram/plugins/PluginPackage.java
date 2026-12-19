package app.kitsugram.plugins;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** An installable plugin: manifest + files, read from a .zip with strict limits (zip-slip safe). */
public final class PluginPackage {

    public static final int MAX_FILES = 200;
    public static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    public static final int MAX_TOTAL_BYTES = 5 * 1024 * 1024;

    public final PluginManifest manifest;
    /** relative path (forward slashes) -> content */
    public final Map<String, byte[]> files;

    private PluginPackage(PluginManifest manifest, Map<String, byte[]> files) {
        this.manifest = manifest;
        this.files = Collections.unmodifiableMap(files);
    }

    public String mainScript() {
        return new String(files.get(manifest.entry), StandardCharsets.UTF_8);
    }

    public static PluginPackage fromZip(InputStream in) throws IOException, ManifestException {
        Map<String, byte[]> raw = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream zin = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) {
                    continue;
                }
                checkPath(name);
                if (raw.size() >= MAX_FILES) {
                    throw new ManifestException("too many files in the plugin");
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = zin.read(buf)) > 0) {
                    total += n;
                    if (out.size() + n > MAX_FILE_BYTES || total > MAX_TOTAL_BYTES) {
                        throw new ManifestException("the plugin is too large");
                    }
                    out.write(buf, 0, n);
                }
                raw.put(name, out.toByteArray());
            }
        }
        return fromFiles(raw);
    }

    /** Accepts files either at the root or inside a single top-level folder. */
    public static PluginPackage fromFiles(Map<String, byte[]> raw) throws ManifestException {
        Map<String, byte[]> files = raw;
        if (!raw.containsKey("manifest.json")) {
            String prefix = null;
            for (String name : raw.keySet()) {
                int slash = name.indexOf('/');
                if (slash < 0) {
                    throw new ManifestException("manifest.json not found");
                }
                String p = name.substring(0, slash + 1);
                if (prefix == null) {
                    prefix = p;
                } else if (!prefix.equals(p)) {
                    throw new ManifestException("manifest.json not found");
                }
            }
            if (prefix == null || !raw.containsKey(prefix + "manifest.json")) {
                throw new ManifestException("manifest.json not found");
            }
            files = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> en : raw.entrySet()) {
                files.put(en.getKey().substring(prefix.length()), en.getValue());
            }
        }
        PluginManifest m = PluginManifest.parse(new String(files.get("manifest.json"), StandardCharsets.UTF_8));
        if (!files.containsKey(m.entry)) {
            throw new ManifestException("entry file not found: " + m.entry);
        }
        return new PluginPackage(m, new LinkedHashMap<>(files));
    }

    private static void checkPath(String name) throws ManifestException {
        if (name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains("\0")) {
            throw new ManifestException("unsafe path in the plugin: " + name);
        }
        for (String part : name.split("/")) {
            if (part.equals("..") || part.equals(".") || part.isEmpty()) {
                throw new ManifestException("unsafe path in the plugin: " + name);
            }
        }
    }
}
