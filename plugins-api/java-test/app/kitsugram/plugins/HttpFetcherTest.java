package app.kitsugram.plugins;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HttpFetcherTest {
    @Test
    void rejectsNonHttpsAndPrivateTargets() {
        for (String url : new String[]{
                "http://example.com/", "ftp://example.com/", "https://localhost/", "https://127.0.0.1/",
                "https://10.0.0.1/", "https://192.168.1.1/", "https://169.254.169.254/latest/meta-data",
                "https://[::1]/", "https://0.0.0.0/"}) {
            assertThrows(Exception.class, () -> HttpFetcher.checkUrl(url), url);
        }
    }
}
