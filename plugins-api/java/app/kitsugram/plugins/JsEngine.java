package app.kitsugram.plugins;

import java.nio.charset.StandardCharsets;

/**
 * Sandboxed QuickJS instance (native code in plugins-api/native). Not thread safe by itself:
 * use one engine from one thread at a time (methods are synchronized as a safety net).
 */
public final class JsEngine implements AutoCloseable {

    /** Receives calls from JS. Return a JSON string, or null for undefined. Throwing becomes a JS Error. */
    public interface Host {
        String call(String op, String argsJson) throws Exception;
    }

    static {
        String path = System.getProperty("kitsujs.path");
        if (path != null) {
            System.load(path);
        } else {
            System.loadLibrary("kitsujs");
        }
    }

    private final Host host;
    private long handle;

    public JsEngine(long memoryLimitBytes, int stackBytes, Host host) throws JsException {
        this.host = host;
        handle = nativeCreate(memoryLimitBytes, stackBytes);
        if (handle == 0) {
            throw new JsException("cannot create JS engine");
        }
    }

    public synchronized String eval(String code, String name, int timeoutMs) throws JsException {
        ensureOpen();
        byte[] r = nativeEval(handle, utf8(code), utf8(name), timeoutMs);
        return result(r);
    }

    public synchronized String call(String function, String jsonArg, int timeoutMs) throws JsException {
        ensureOpen();
        byte[] r = nativeCall(handle, utf8(function), utf8(jsonArg), timeoutMs);
        return result(r);
    }

    @Override
    public synchronized void close() {
        if (handle != 0) {
            nativeDestroy(handle);
            handle = 0;
        }
    }

    private void ensureOpen() throws JsException {
        if (handle == 0) {
            throw new JsException("engine is closed");
        }
    }

    private String result(byte[] r) throws JsException {
        if (r == null) {
            throw new JsException(new String(nativeLastError(handle), StandardCharsets.UTF_8));
        }
        return new String(r, StandardCharsets.UTF_8);
    }

    private static byte[] utf8(String s) {
        return (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
    }

    /** Called from native code. */
    @SuppressWarnings("unused")
    private byte[] hostCall(byte[] op, byte[] args) {
        try {
            String r = host.call(new String(op, StandardCharsets.UTF_8), new String(args, StandardCharsets.UTF_8));
            return r == null ? null : ("R:" + r).getBytes(StandardCharsets.UTF_8);
        } catch (Throwable t) {
            String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            return ("E:" + m).getBytes(StandardCharsets.UTF_8);
        }
    }

    private native long nativeCreate(long memoryLimit, int stack);

    private native void nativeDestroy(long handle);

    private native byte[] nativeEval(long handle, byte[] code, byte[] name, int timeoutMs);

    private native byte[] nativeCall(long handle, byte[] fn, byte[] arg, int timeoutMs);

    private native byte[] nativeLastError(long handle);
}
