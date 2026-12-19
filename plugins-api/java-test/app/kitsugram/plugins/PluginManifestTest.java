package app.kitsugram.plugins;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PluginManifestTest {

    private static final String OK = "{\"id\":\"app.kitsugram.hello\",\"name\":\"Hello\",\"version\":\"1.0.0\","
            + "\"author\":\"me\",\"permissions\":[\"ui\",\"storage\"],\"entry\":\"main.js\"}";

    @Test
    void parsesValidManifest() throws Exception {
        PluginManifest m = PluginManifest.parse(OK);
        assertEquals("app.kitsugram.hello", m.id);
        assertTrue(m.has(Permission.UI));
        assertTrue(m.has(Permission.STORAGE));
        assertFalse(m.has(Permission.NETWORK));
        assertEquals(1, m.apiVersion);
    }

    @Test
    void entryDefaultsToMainJs() throws Exception {
        PluginManifest m = PluginManifest.parse(
                "{\"id\":\"a.b\",\"name\":\"n\",\"version\":\"0.0.1\",\"author\":\"x\",\"permissions\":[]}");
        assertEquals("main.js", m.entry);
    }

    private static void rejects(String json) {
        assertThrows(ManifestException.class, () -> PluginManifest.parse(json), json);
    }

    @Test
    void rejectsInvalidManifests() {
        rejects("not json");
        rejects(OK.replace("\"id\":\"app.kitsugram.hello\",", ""));
        rejects(OK.replace("app.kitsugram.hello", "Hello"));
        rejects(OK.replace("1.0.0", "1.0"));
        rejects(OK.replace("\"ui\"", "\"root\""));
        rejects(OK.replace("\"ui\",\"storage\"", "\"ui\",\"ui\""));
        rejects(OK.replace("main.js", "../evil.js"));
        rejects(OK.replace("main.js", "/abs.js"));
        rejects(OK.replace("main.js", "main.txt"));
        rejects(OK.replace("}", ",\"extra\":1}"));
        rejects(OK.replace("[\"ui\",\"storage\"]", "\"ui\""));
    }
}
