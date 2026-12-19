package app.kitsugram.plugins;

public enum Permission {
    MESSAGES_READ("messages.read"),
    MESSAGES_SEND("messages.send"),
    UI("ui"),
    STORAGE("storage"),
    NETWORK("network");

    public final String id;

    Permission(String id) {
        this.id = id;
    }

    public static Permission fromId(String id) {
        for (Permission p : values()) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }
}
