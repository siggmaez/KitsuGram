/*
 * KitsuGram: plugin manager (Android glue around plugins-api/). New file, see docs/PLUGINS.md.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.widget.Toast;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.kitsugram.plugins.HttpFetcher;
import app.kitsugram.plugins.PluginHost;
import app.kitsugram.plugins.PluginManifest;
import app.kitsugram.plugins.PluginPackage;
import app.kitsugram.plugins.PluginRepository;
import app.kitsugram.plugins.PluginRuntime;
import app.kitsugram.plugins.PluginStorage;

/** Owns installed plugins and their sandboxed runtimes. All JS runs on one background thread. */
public class PluginManager implements NotificationCenter.NotificationCenterDelegate, PluginHost {

    public static class MenuItem {
        public final String pluginId;
        public final int id;
        public final String title;

        MenuItem(String pluginId, int id, String title) {
            this.pluginId = pluginId;
            this.id = id;
            this.title = title;
        }
    }

    private static volatile PluginManager instance;

    public static PluginManager get() {
        return instance;
    }

    /** Called once from ApplicationLoader. Never throws: plugins must not be able to break app start. */
    public static void start(Context context) {
        if (instance != null) {
            return;
        }
        try {
            instance = new PluginManager(context.getApplicationContext());
            instance.init();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private final Context context;
    private final File dataDir;
    private final PluginRepository repository;
    private final HandlerThread thread = new HandlerThread("KitsuPlugins");
    private final Handler handler;
    private final ExecutorService network = Executors.newFixedThreadPool(2);
    private final Map<String, PluginRuntime> runtimes = new LinkedHashMap<>();
    private final Map<String, PluginStorage> storages = new LinkedHashMap<>();
    private final Map<String, String> errors = new LinkedHashMap<>();
    private final List<MenuItem> menuItems = new ArrayList<>();
    private String bootstrap;

    private PluginManager(Context context) {
        this.context = context;
        File base = new File(context.getFilesDir(), "kitsu");
        this.repository = new PluginRepository(new File(base, "plugins"));
        this.dataDir = new File(base, "plugin-data");
        new File(base, "plugins").mkdirs();
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    private void init() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            NotificationCenter.getInstance(a).addObserver(this, NotificationCenter.didReceiveNewMessages);
        }
        handler.post(this::startAllEnabled);
    }

    public PluginRepository repository() {
        return repository;
    }

    // ---- lifecycle (plugin thread) ----

    private String bootstrap() throws Exception {
        if (bootstrap == null) {
            try (InputStream in = context.getAssets().open("kitsu_runtime.js")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                bootstrap = out.toString("UTF-8");
            }
        }
        return bootstrap;
    }

    private void startAllEnabled() {
        for (PluginRepository.Installed p : repository.list()) {
            if (p.enabled) {
                startPlugin(p.manifest);
            }
        }
    }

    private void startPlugin(PluginManifest m) {
        stopPlugin(m.id);
        try {
            String main = repository.readFile(m.id, m.entry);
            PluginRuntime rt = new PluginRuntime(m, main, bootstrap(), this);
            synchronized (this) {
                runtimes.put(m.id, rt);
                errors.remove(m.id);
            }
        } catch (Throwable t) {
            synchronized (this) {
                errors.put(m.id, String.valueOf(t.getMessage()));
            }
            FileLog.e("plugin " + m.id + " failed to start: " + t);
        }
    }

    private void stopPlugin(String id) {
        PluginRuntime old;
        synchronized (this) {
            old = runtimes.remove(id);
            menuItems.removeIf(i -> i.pluginId.equals(id));
        }
        if (old != null) {
            old.close();
        }
    }

    // ---- API for the UI (any thread) ----

    public synchronized List<MenuItem> menuItemsOf(String pluginId) {
        List<MenuItem> r = new ArrayList<>();
        for (MenuItem i : menuItems) {
            if (i.pluginId.equals(pluginId)) {
                r.add(i);
            }
        }
        return r;
    }

    public synchronized boolean isRunning(String id) {
        return runtimes.containsKey(id);
    }

    public synchronized String errorOf(String id) {
        PluginRuntime rt = runtimes.get(id);
        if (rt != null && rt.isBroken()) {
            return rt.lastError();
        }
        return errors.get(id);
    }

    public void install(PluginPackage pkg, Runnable done) {
        handler.post(() -> {
            try {
                stopPlugin(pkg.manifest.id);
                repository.install(pkg);
                startPlugin(pkg.manifest);
            } catch (Throwable t) {
                synchronized (this) {
                    errors.put(pkg.manifest.id, String.valueOf(t.getMessage()));
                }
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public void setEnabled(String id, boolean enabled, Runnable done) {
        handler.post(() -> {
            try {
                repository.setEnabled(id, enabled);
                if (enabled) {
                    for (PluginRepository.Installed p : repository.list()) {
                        if (p.manifest.id.equals(id)) {
                            startPlugin(p.manifest);
                        }
                    }
                } else {
                    stopPlugin(id);
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public void remove(String id, Runnable done) {
        handler.post(() -> {
            stopPlugin(id);
            repository.remove(id);
            new File(dataDir, id + ".json").delete();
            synchronized (this) {
                storages.remove(id);
                errors.remove(id);
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public void runMenuItem(String pluginId, int itemId) {
        handler.post(() -> {
            PluginRuntime rt;
            synchronized (this) {
                rt = runtimes.get(pluginId);
            }
            if (rt != null) {
                rt.runMenuItem(itemId);
            }
        });
    }

    // ---- messages ----

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.didReceiveNewMessages) {
            return;
        }
        try {
            long dialogId = (Long) args[0];
            @SuppressWarnings("unchecked")
            ArrayList<MessageObject> messages = (ArrayList<MessageObject>) args[1];
            if (messages == null || messages.isEmpty() || runtimesEmpty()) {
                return;
            }
            List<String> jsons = new ArrayList<>();
            for (MessageObject mo : messages) {
                if (mo == null || mo.messageOwner == null) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("id", mo.getId());
                o.put("chatId", dialogId);
                o.put("senderId", mo.getFromChatId());
                o.put("text", mo.messageOwner.message == null ? "" : mo.messageOwner.message);
                o.put("outgoing", mo.isOutOwner());
                o.put("date", mo.messageOwner.date);
                jsons.add(o.toString());
            }
            handler.post(() -> {
                List<PluginRuntime> list;
                synchronized (this) {
                    list = new ArrayList<>(runtimes.values());
                }
                for (String json : jsons) {
                    for (PluginRuntime rt : list) {
                        if (!rt.isBroken()) {
                            rt.dispatchMessage(json);
                        }
                    }
                }
            });
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private synchronized boolean runtimesEmpty() {
        return runtimes.isEmpty();
    }

    // ---- PluginHost (called on the plugin thread) ----

    @Override
    public void log(String pluginId, String text) {
        FileLog.d("[plugin " + pluginId + "] " + text);
    }

    @Override
    public void sendMessage(String pluginId, long chatId, String text) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                SendMessagesHelper.getInstance(UserConfig.selectedAccount)
                        .sendMessage(SendMessagesHelper.SendMessageParams.of(text, chatId));
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    @Override
    public void toast(String pluginId, String text) {
        AndroidUtilities.runOnUIThread(() -> Toast.makeText(context, text, Toast.LENGTH_SHORT).show());
    }

    private synchronized PluginStorage storage(String pluginId) {
        PluginStorage s = storages.get(pluginId);
        if (s == null) {
            s = new PluginStorage(new File(dataDir, pluginId + ".json"), PluginStorage.DEFAULT_QUOTA_CHARS);
            storages.put(pluginId, s);
        }
        return s;
    }

    @Override
    public String storageGet(String pluginId, String key) {
        return storage(pluginId).get(key);
    }

    @Override
    public void storageSet(String pluginId, String key, String value) throws Exception {
        storage(pluginId).set(key, value);
    }

    @Override
    public synchronized void registerMenuItem(String pluginId, int itemId, String title) {
        menuItems.add(new MenuItem(pluginId, itemId, title));
    }

    @Override
    public void registerMessageAction(String pluginId, int itemId, String title) {
        // Message actions are accepted by the API but not shown in the Android UI yet (see docs/NIGHT-LOG.md).
    }

    @Override
    public void httpFetch(String pluginId, int requestId, String url, String method, String headersJson, String body) {
        network.execute(() -> {
            String result = null;
            String error = null;
            try {
                result = HttpFetcher.fetch(url, method, headersJson, body);
            } catch (Throwable t) {
                error = String.valueOf(t.getMessage());
            }
            final String r = result;
            final String e = error;
            handler.post(() -> {
                PluginRuntime rt;
                synchronized (this) {
                    rt = runtimes.get(pluginId);
                }
                if (rt != null) {
                    if (r != null) {
                        rt.deliverFetch(requestId, r);
                    } else {
                        rt.failFetch(requestId, e);
                    }
                }
            });
        });
    }
}
