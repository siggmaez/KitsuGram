package app.kitsugram.plugins;

/** A JavaScript error, timeout or engine failure. */
public class JsException extends Exception {
    public JsException(String message) {
        super(message);
    }
}
