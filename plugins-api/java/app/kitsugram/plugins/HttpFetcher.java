package app.kitsugram.plugins;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.json.JSONException;
import org.json.JSONObject;

/** Blocking HTTPS client for kg.http.fetch: https only, no private networks, size/time limits, re-validated redirects. */
public final class HttpFetcher {

    public static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    public static final int TIMEOUT_MS = 10_000;
    private static final int MAX_REDIRECTS = 5;

    private HttpFetcher() {
    }

    /** @throws SecurityException if the URL must not be requested */
    public static URL checkUrl(String url) throws IOException {
        URL u = new URL(url);
        if (!"https".equalsIgnoreCase(u.getProtocol())) {
            throw new SecurityException("only https:// URLs are allowed");
        }
        String host = u.getHost();
        if (host == null || host.isEmpty() || host.equalsIgnoreCase("localhost") || host.endsWith(".localhost")) {
            throw new SecurityException("this host is not allowed");
        }
        for (InetAddress a : InetAddress.getAllByName(host)) {
            if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                    || a.isMulticastAddress() || isUniqueLocalV6(a)) {
                throw new SecurityException("private network addresses are not allowed");
            }
        }
        return u;
    }

    private static boolean isUniqueLocalV6(InetAddress a) {
        byte[] b = a.getAddress();
        return b.length == 16 && (b[0] & 0xFE) == 0xFC;
    }

    /** @return JSON {"status":int,"headers":{...},"body":string} */
    public static String fetch(String url, String method, String headersJson, String body) throws IOException {
        URL current = checkUrl(url);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection c = (HttpURLConnection) current.openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(TIMEOUT_MS);
                c.setReadTimeout(TIMEOUT_MS);
                c.setRequestMethod(method);
                c.setRequestProperty("User-Agent", "KitsuGram-Plugin/1");
                applyHeaders(c, headersJson);
                if (body != null && !method.equals("GET") && hop == 0) {
                    c.setDoOutput(true);
                    c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
                }
                int status = c.getResponseCode();
                if (status >= 300 && status < 400 && c.getHeaderField("Location") != null) {
                    current = checkUrl(new URL(current, c.getHeaderField("Location")).toString());
                    continue;
                }
                InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
                String text = in == null ? "" : readLimited(in);
                JSONObject res = new JSONObject();
                JSONObject headers = new JSONObject();
                for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) {
                    if (e.getKey() != null && !e.getValue().isEmpty()) {
                        headers.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().get(0));
                    }
                }
                res.put("status", status).put("headers", headers).put("body", text);
                return res.toString();
            } catch (JSONException e) {
                throw new IOException(e);
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }

    private static void applyHeaders(HttpURLConnection c, String headersJson) throws JSONException {
        if (headersJson == null || headersJson.isEmpty()) {
            return;
        }
        JSONObject h = new JSONObject(headersJson);
        for (Iterator<String> it = h.keys(); it.hasNext(); ) {
            String k = it.next();
            String lk = k.toLowerCase(Locale.ROOT);
            if (lk.equals("host") || lk.equals("content-length") || lk.equals("connection")
                    || lk.equals("transfer-encoding") || lk.equals("upgrade")) {
                continue;
            }
            c.setRequestProperty(k, String.valueOf(h.get(k)));
        }
    }

    private static String readLimited(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                if (out.size() + n > MAX_RESPONSE_BYTES) {
                    throw new IOException("response too large");
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
