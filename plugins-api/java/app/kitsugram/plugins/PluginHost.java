package app.kitsugram.plugins;

/** What the app provides to plugins. Permissions are already checked by the runtime. Called on the plugin thread. */
public interface PluginHost {
    void log(String pluginId, String text);

    void sendMessage(String pluginId, long chatId, String text) throws Exception;

    void toast(String pluginId, String text);

    /** @return the stored value or null */
    String storageGet(String pluginId, String key);

    /** @throws Exception when the quota is exceeded */
    void storageSet(String pluginId, String key, String value) throws Exception;

    void registerMenuItem(String pluginId, int itemId, String title);

    void registerMessageAction(String pluginId, int itemId, String title);

    /**
     * Starts an asynchronous HTTPS request. The result must later be passed to
     * {@link PluginRuntime#deliverFetch(int, String)} or {@link PluginRuntime#failFetch(int, String)}.
     */
    void httpFetch(String pluginId, int requestId, String url, String method, String headersJson, String body)
            throws Exception;
}
