package app.kitsugram.plugins;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class PluginPackageTest {

    static final String MANIFEST = "{\"id\":\"app.test.p\",\"name\":\"P\",\"version\":\"1.0.0\",\"author\":\"a\",\"permissions\":[\"ui\"]}";

    static byte[] zip(Map<String, String> files) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            for (Map.Entry<String, String> e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    static Map<String, String> files(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    static PluginPackage read(byte[] zip) throws Exception {
        return PluginPackage.fromZip(new ByteArrayInputStream(zip));
    }

    @Test
    void readsRootAndFolderLayouts() throws Exception {
        PluginPackage a = read(zip(files("manifest.json", MANIFEST, "main.js", "var x = 1;")));
        assertEquals("app.test.p", a.manifest.id);
        assertEquals("var x = 1;", a.mainScript());
        PluginPackage b = read(zip(files("p/manifest.json", MANIFEST, "p/main.js", "var y = 2;")));
        assertEquals("var y = 2;", b.mainScript());
    }

    @Test
    void rejectsBadPackages() throws Exception {
        assertThrows(ManifestException.class, () -> read(zip(files("main.js", "x"))));
        assertThrows(ManifestException.class, () -> read(zip(files("manifest.json", MANIFEST))));
        assertThrows(ManifestException.class, () -> read(zip(files("manifest.json", MANIFEST, "main.js", "x", "../evil.js", "x"))));
        assertThrows(ManifestException.class, () -> read(zip(files("manifest.json", MANIFEST, "main.js", "x", "/abs.js", "x"))));
        assertThrows(ManifestException.class, () -> read(zip(files("a/manifest.json", MANIFEST, "a/main.js", "x", "b/other.js", "x"))));
        String big = "x".repeat(PluginPackage.MAX_FILE_BYTES + 1);
        assertThrows(ManifestException.class, () -> read(zip(files("manifest.json", MANIFEST, "main.js", big))));
    }

    @Test
    void repositoryInstallsListsTogglesAndRemoves() throws Exception {
        File root = Files.createTempDirectory("kitsu-plugins").toFile();
        PluginRepository repo = new PluginRepository(root);
        PluginPackage pkg = read(zip(files("manifest.json", MANIFEST, "main.js", "var z = 3;", "lib/util.js", "u")));
        repo.install(pkg);
        assertTrue(repo.isInstalled("app.test.p"));
        assertEquals(1, repo.list().size());
        assertTrue(repo.list().get(0).enabled);
        assertEquals("var z = 3;", repo.readFile("app.test.p", "main.js"));
        assertThrows(java.io.IOException.class, () -> repo.readFile("app.test.p", "../../etc/passwd"));
        repo.setEnabled("app.test.p", false);
        assertFalse(repo.list().get(0).enabled);
        repo.setEnabled("app.test.p", true);
        assertTrue(repo.list().get(0).enabled);
        repo.install(pkg); // replace
        assertEquals(1, repo.list().size());
        repo.remove("app.test.p");
        assertEquals(0, repo.list().size());
    }

    @Test
    void storageHasQuotaAndPersists() throws Exception {
        File f = new File(Files.createTempDirectory("kitsu-storage").toFile(), "s.json");
        PluginStorage s = new PluginStorage(f, 20);
        assertNull(s.get("a"));
        s.set("a", "hello \uD83D\uDE00");
        assertEquals("hello \uD83D\uDE00", s.get("a"));
        assertThrows(java.io.IOException.class, () -> s.set("b", "x".repeat(30)));
        assertEquals("hello \uD83D\uDE00", new PluginStorage(f, 20).get("a"));
        s.set("a", "short"); // overwriting frees space
        s.set("b", "ok");
    }
}
