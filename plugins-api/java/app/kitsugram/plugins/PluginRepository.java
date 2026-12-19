package app.kitsugram.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Plugins installed on disk: {root}/{id}/(manifest.json, main.js, ...). A file ".disabled" marks a disabled plugin. */
public final class PluginRepository {

    public static final class Installed {
        public final PluginManifest manifest;
        public final File dir;
        public final boolean enabled;

        Installed(PluginManifest manifest, File dir, boolean enabled) {
            this.manifest = manifest;
            this.dir = dir;
            this.enabled = enabled;
        }
    }

    private final File root;

    public PluginRepository(File root) {
        this.root = root;
    }

    public synchronized List<Installed> list() {
        List<Installed> result = new ArrayList<>();
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs == null) {
            return result;
        }
        for (File d : dirs) {
            if (d.getName().startsWith(".")) {
                continue;
            }
            try {
                String json = new String(Files.readAllBytes(new File(d, "manifest.json").toPath()), StandardCharsets.UTF_8);
                PluginManifest m = PluginManifest.parse(json);
                if (m.id.equals(d.getName())) {
                    result.add(new Installed(m, d, !new File(d, ".disabled").exists()));
                }
            } catch (IOException | ManifestException ignored) {
                // broken plugin folders are ignored
            }
        }
        result.sort(Comparator.comparing(i -> i.manifest.name.toLowerCase()));
        return result;
    }

    public synchronized boolean isInstalled(String id) {
        return new File(root, id).isDirectory();
    }

    /** Installs (or replaces) a plugin. The new plugin is enabled. */
    public synchronized Installed install(PluginPackage pkg) throws IOException {
        File target = new File(root, pkg.manifest.id);
        File tmp = new File(root, ".tmp-" + pkg.manifest.id);
        deleteRecursively(tmp);
        if (!tmp.mkdirs()) {
            throw new IOException("cannot create " + tmp);
        }
        for (Map.Entry<String, byte[]> e : pkg.files.entrySet()) {
            File f = new File(tmp, e.getKey());
            if (!f.getCanonicalPath().startsWith(tmp.getCanonicalPath() + File.separator)) {
                throw new IOException("unsafe path " + e.getKey());
            }
            File parent = f.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("cannot create " + parent);
            }
            Files.write(f.toPath(), e.getValue());
        }
        deleteRecursively(target);
        if (!tmp.renameTo(target)) {
            throw new IOException("cannot move plugin into place");
        }
        return new Installed(pkg.manifest, target, true);
    }

    public synchronized void setEnabled(String id, boolean enabled) throws IOException {
        File marker = new File(new File(root, id), ".disabled");
        if (enabled) {
            if (marker.exists() && !marker.delete()) {
                throw new IOException("cannot enable " + id);
            }
        } else if (!marker.exists() && !marker.createNewFile()) {
            throw new IOException("cannot disable " + id);
        }
    }

    public synchronized void remove(String id) {
        deleteRecursively(new File(root, id));
    }

    public synchronized String readFile(String id, String relativePath) throws IOException {
        File dir = new File(root, id);
        File f = new File(dir, relativePath);
        if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) {
            throw new IOException("unsafe path");
        }
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    private static void deleteRecursively(File f) {
        if (!f.exists()) {
            return;
        }
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteRecursively(c);
            }
        }
        f.delete();
    }
}
