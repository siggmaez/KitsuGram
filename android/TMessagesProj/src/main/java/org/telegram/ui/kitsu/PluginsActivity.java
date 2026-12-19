/*
 * KitsuGram: "Plugins" screen. New file, see docs/PLUGINS.md.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import app.kitsugram.plugins.Permission;
import app.kitsugram.plugins.PluginPackage;
import app.kitsugram.plugins.PluginRepository;

public class PluginsActivity extends BaseFragment {

    private static final int REQUEST_PICK = 4711;
    private static final int TYPE_ACTION = 0;
    private static final int TYPE_PLUGIN = 1;
    private static final int TYPE_INFO = 2;

    private RecyclerListView listView;
    private ListAdapter adapter;
    private List<PluginRepository.Installed> plugins = new ArrayList<>();

    public static String title() {
        return isRussian() ? "Плагины" : "Plugins";
    }

    private static boolean isRussian() {
        LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
        return info != null && info.shortName != null && info.shortName.startsWith("ru");
    }

    private static String t(String ru, String en) {
        return isRussian() ? ru : en;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(title());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        FrameLayout frameLayout = new FrameLayout(context);
        fragmentView = frameLayout;
        listView = new RecyclerListView(context);
        listView.setSectionsDrawBackground(true);
        listView.setSections();
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter(context));
        listView.setOnItemClickListener((view, position) -> onRowClicked(position));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        reload();
        return fragmentView;
    }

    private void reload() {
        PluginManager pm = PluginManager.get();
        plugins = pm == null ? new ArrayList<>() : pm.repository().list();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    // rows: 0 = "install from file", 1..n = plugins, n+1 = info
    private void onRowClicked(int position) {
        if (position == 0) {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            try {
                startActivityForResult(intent, REQUEST_PICK);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return;
        }
        int index = position - 1;
        if (index >= 0 && index < plugins.size()) {
            showPluginDialog(plugins.get(index));
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PICK || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        new Thread(() -> {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                PluginPackage pkg = PluginPackage.fromZip(in);
                AndroidUtilities.runOnUIThread(() -> confirmInstall(pkg));
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> Toast.makeText(context,
                        t("Не удалось прочитать плагин: ", "Cannot read plugin: ") + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }, "KitsuPluginRead").start();
    }

    private static String permissionText(Permission p) {
        switch (p) {
            case MESSAGES_READ:
                return t("читать входящие и исходящие сообщения", "read incoming and outgoing messages");
            case MESSAGES_SEND:
                return t("отправлять сообщения от вашего имени", "send messages on your behalf");
            case UI:
                return t("показывать уведомления и пункты меню", "show toasts and menu items");
            case STORAGE:
                return t("хранить свои данные (до 1 МБ)", "store its own data (up to 1 MB)");
            case NETWORK:
                return t("обращаться в интернет (только HTTPS)", "access the internet (HTTPS only)");
            default:
                return p.id;
        }
    }

    private void confirmInstall(PluginPackage pkg) {
        if (getParentActivity() == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(pkg.manifest.name).append(" ").append(pkg.manifest.version);
        if (pkg.manifest.author != null && !pkg.manifest.author.isEmpty()) {
            sb.append("\n").append(t("Автор: ", "Author: ")).append(pkg.manifest.author);
        }
        sb.append("\n\n");
        if (pkg.manifest.permissions.isEmpty()) {
            sb.append(t("Плагину не нужны разрешения.", "This plugin needs no permissions."));
        } else {
            sb.append(t("Плагин сможет:", "This plugin will be able to:"));
            for (Permission p : pkg.manifest.permissions) {
                sb.append("\n• ").append(permissionText(p));
            }
        }
        sb.append("\n\n").append(t("Устанавливайте плагины только из источников, которым доверяете.",
                "Only install plugins from sources you trust."));
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Установить плагин?", "Install plugin?"));
        b.setMessage(sb.toString());
        b.setPositiveButton(t("Установить", "Install"), (d, w) -> {
            PluginManager pm = PluginManager.get();
            if (pm != null) {
                pm.install(pkg, this::reload);
            }
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void showPluginDialog(PluginRepository.Installed p) {
        PluginManager pm = PluginManager.get();
        if (getParentActivity() == null || pm == null) {
            return;
        }
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (PluginManager.MenuItem item : pm.menuItemsOf(p.manifest.id)) {
            labels.add("▶ " + item.title);
            actions.add(() -> pm.runMenuItem(item.pluginId, item.id));
        }
        labels.add(p.enabled ? t("Выключить", "Disable") : t("Включить", "Enable"));
        actions.add(() -> pm.setEnabled(p.manifest.id, !p.enabled, this::reload));
        labels.add(t("Удалить", "Delete"));
        actions.add(() -> confirmDelete(p));
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(p.manifest.name);
        b.setItems(labels.toArray(new CharSequence[0]), (d, which) -> actions.get(which).run());
        showDialog(b.create());
    }

    private void confirmDelete(PluginRepository.Installed p) {
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Удалить плагин?", "Delete plugin?"));
        b.setMessage(p.manifest.name + "\n" + t("Данные плагина тоже будут удалены.", "The plugin's data will be deleted too."));
        b.setPositiveButton(t("Удалить", "Delete"), (d, w) -> {
            PluginManager pm = PluginManager.get();
            if (pm != null) {
                pm.remove(p.manifest.id, this::reload);
            }
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private String statusOf(PluginRepository.Installed p) {
        PluginManager pm = PluginManager.get();
        String err = pm == null ? null : pm.errorOf(p.manifest.id);
        if (!p.enabled) {
            return t("выключен", "disabled");
        }
        if (err != null) {
            return t("ошибка", "error");
        }
        return p.manifest.version;
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return plugins.size() + 2;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() != TYPE_INFO;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == 0) {
                return TYPE_ACTION;
            }
            return position == getItemCount() - 1 ? TYPE_INFO : TYPE_PLUGIN;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = viewType == TYPE_INFO ? new TextInfoPrivacyCell(context) : new TextSettingsCell(context);
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int type = holder.getItemViewType();
            if (type == TYPE_ACTION) {
                ((TextSettingsCell) holder.itemView).setText(
                        t("Установить плагин из файла (.zip)…", "Install plugin from file (.zip)…"), true);
            } else if (type == TYPE_PLUGIN) {
                PluginRepository.Installed p = plugins.get(position - 1);
                ((TextSettingsCell) holder.itemView).setTextAndValue(p.manifest.name, statusOf(p), false, true);
            } else {
                ((TextInfoPrivacyCell) holder.itemView).setText(plugins.isEmpty()
                        ? t("Плагинов пока нет. Плагин — это .zip с manifest.json и main.js. Описание: docs/PLUGINS.md в репозитории.",
                        "No plugins yet. A plugin is a .zip with manifest.json and main.js. See docs/PLUGINS.md in the repository.")
                        : t("Нажмите на плагин, чтобы запустить его пункты меню, выключить или удалить.",
                        "Tap a plugin to run its menu items, disable or delete it."));
            }
        }
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }
}
