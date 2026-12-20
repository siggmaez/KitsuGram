/*
 * KitsuGram: "KitsuGram" mod settings screen, split into sections. New file.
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

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

public class KitsuFeaturesActivity extends BaseFragment {

    private static final int T_HEADER = 0, T_CHECK = 1, T_VALUE = 2, T_SHADOW = 3, T_INFO = 4, T_ACTION = 5;

    private static class Row {
        int type;
        String title;
        String subtitle;
        String key;          // prefs key for T_CHECK
        Runnable onClick;    // for T_VALUE / T_ACTION
        boolean last;        // no divider
    }

    private RecyclerListView listView;
    private ListAdapter adapter;
    private final List<Row> rows = new ArrayList<>();

    public static String title() {
        return t("Функции KitsuGram", "KitsuGram features");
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
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;
        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        buildRows();
        listView.setAdapter(adapter = new ListAdapter(context));
        listView.setOnItemClickListener((view, position) -> onRowClicked(view, position));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    // ---- rows ---------------------------------------------------------------

    private Row add(int type, String title, String subtitle, String key, Runnable onClick, boolean last) {
        Row r = new Row();
        r.type = type;
        r.title = title;
        r.subtitle = subtitle;
        r.key = key;
        r.onClick = onClick;
        r.last = last;
        rows.add(r);
        return r;
    }

    private void buildRows() {
        rows.clear();

        add(T_HEADER, t("Режим призрака", "Ghost mode"), null, null, null, false);
        add(T_CHECK, t("Включить всё", "Enable all"),
                t("Скрыть всё из списка ниже", "Hide everything listed below"), "ghost_all", null, false);
        add(T_CHECK, t("Скрывать «в сети»", "Hide online status"),
                t("Собеседники видят «был(а) давно»", "Others see an old last-seen"), KitsuPrefs.GHOST_ONLINE, null, false);
        add(T_CHECK, t("Скрывать «печатает»", "Hide typing"), null, KitsuPrefs.GHOST_TYPING, null, false);
        add(T_CHECK, t("Не отмечать прочитанным", "No read receipts"),
                t("Включая прослушивание голосовых и кружков", "Includes voice and round video"), KitsuPrefs.GHOST_READ, null, false);
        add(T_CHECK, t("Не засчитывать просмотр историй", "Do not count story views"), null, KitsuPrefs.GHOST_STORIES, null, false);
        add(T_CHECK, t("Не засчитывать просмотры постов", "Do not count post views"),
                t("И в пересланных тоже", "Also in forwarded posts"), KitsuPrefs.GHOST_VIEWS, null, true);
        add(T_SHADOW, null, null, null, null, false);

        add(T_HEADER, t("Удалённые сообщения", "Deleted messages"), null, null, null, false);
        add(T_CHECK, t("Сохранять удалённые", "Keep deleted messages"),
                t("Остаются в чате, рядом со временем — корзина", "Stay in the chat with a trash mark by the time"),
                KitsuPrefs.KEEP_DELETED, null, false);
        add(T_VALUE, t("Прозрачность удалённых", "Deleted messages opacity"), KitsuPrefs.deletedAlphaPercent() + "%", null, this::pickAlpha, false);
        add(T_ACTION, t("Сбросить метки удалённых", "Clear deleted marks"), null, null, () -> {
            KitsuPrefs.clearDeleted();
            toast(t("Метки сброшены", "Marks cleared"));
        }, true);
        add(T_SHADOW, null, null, null, null, false);

        add(T_HEADER, t("Оформление", "Appearance"), null, null, null, false);
        for (int s = 0; s < KitsuStyles.COUNT; s++) {
            final int style = s;
            add(T_VALUE, KitsuStyles.title(style),
                    KitsuPrefs.currentStyle() == style ? t("Активен", "Active") : t("Применить", "Apply"),
                    null, () -> applyStyle(style), s == KitsuStyles.COUNT - 1);
        }
        add(T_INFO, t("Стиль меняет не только цвета: форму пузырей, плотность списка чатов, фон чата и панели. Liquid Glass использует полупрозрачные поверхности; настоящего размытия фона пока нет.",
                "A style changes more than colours: bubble shape, chat list density, chat background and panels. Liquid Glass uses translucent surfaces; real background blur is not available yet."),
                null, null, null, false);

        add(T_HEADER, t("Обновление", "Update"), null, null, null, false);
        add(T_ACTION, t("Обновить из патча (.tgapatch)…", "Update from a patch (.tgapatch)…"), null, null, this::pickPatch, true);
        add(T_INFO, t("Патч — небольшой файл с разницей между версиями. Он проверяется подписью выпуска и применяется к установленному приложению; затем Android попросит подтвердить установку.",
                "A patch is a small file with the difference between versions. It is checked against the release signature and applied to the installed app; Android then asks you to confirm the installation."),
                null, null, null, false);

        add(T_HEADER, t("Расширения", "Extensions"), null, null, null, false);
        add(T_ACTION, PluginsActivity.title(), null, null, () -> presentFragment(new PluginsActivity()), false);
        add(T_ACTION, KitsuAbout.title(), null, null, () -> KitsuAbout.show(this), true);
        add(T_SHADOW, null, null, null, null, false);
    }

    private static final int REQUEST_PATCH = 4712;

    private void pickPatch() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_PATCH);
        } catch (Throwable e) {
            toast(String.valueOf(e.getMessage()));
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PATCH || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        toast(t("Применяю патч…", "Applying the patch…"));
        KitsuUpdater.applyAsync(context, uri, isRussian(), this::toast);
    }

    private void toast(String s) {
        if (getParentActivity() != null) {
            Toast.makeText(getParentActivity(), s, Toast.LENGTH_SHORT).show();
        }
    }

    private void pickAlpha() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] values = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
        CharSequence[] labels = new CharSequence[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = values[i] + "%";
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Прозрачность удалённых сообщений", "Deleted messages opacity"));
        b.setItems(labels, (d, which) -> {
            KitsuPrefs.setDeletedAlphaPercent(values[which]);
            buildRows();
            adapter.notifyDataSetChanged();
        });
        showDialog(b.create());
    }

    private void applyStyle(int style) {
        if (!KitsuStyles.apply(style)) {
            toast(t("Не удалось применить стиль", "Could not apply the style"));
            return;
        }
        KitsuPrefs.setCurrentStyle(style);
        buildRows();
        adapter.notifyDataSetChanged();
    }

    private boolean isChecked(String key) {
        if ("ghost_all".equals(key)) {
            return KitsuPrefs.ghostAll();
        }
        return KitsuPrefs.get(key);
    }

    private void onRowClicked(View view, int position) {
        Row r = rows.get(position);
        if (r.type == T_CHECK) {
            boolean now = !isChecked(r.key);
            if ("ghost_all".equals(r.key)) {
                KitsuPrefs.setGhostAll(now);
                adapter.notifyDataSetChanged();
            } else {
                KitsuPrefs.set(r.key, now);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(now);
                }
                adapter.notifyDataSetChanged();
            }
        } else if (r.onClick != null) {
            r.onClick.run();
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int t = holder.getItemViewType();
            return t == T_CHECK || t == T_VALUE || t == T_ACTION;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case T_HEADER:
                    view = new HeaderCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_CHECK:
                    view = new TextCheckCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_VALUE:
                    view = new TextSettingsCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_SHADOW:
                    view = new ShadowSectionCell(context);
                    break;
                case T_INFO:
                    view = new TextInfoPrivacyCell(context);
                    break;
                default:
                    view = new TextCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Row r = rows.get(position);
            switch (r.type) {
                case T_HEADER:
                    ((HeaderCell) holder.itemView).setText(r.title);
                    break;
                case T_CHECK: {
                    TextCheckCell c = (TextCheckCell) holder.itemView;
                    boolean on = isChecked(r.key);
                    if (r.subtitle != null) {
                        c.setTextAndValueAndCheck(r.title, r.subtitle, on, true, !r.last);
                    } else {
                        c.setTextAndCheck(r.title, on, !r.last);
                    }
                    break;
                }
                case T_VALUE:
                    ((TextSettingsCell) holder.itemView).setTextAndValue(r.title, r.subtitle, false, !r.last);
                    break;
                case T_INFO:
                    ((TextInfoPrivacyCell) holder.itemView).setText(r.title);
                    break;
                case T_ACTION:
                    ((TextCell) holder.itemView).setText(r.title, !r.last);
                    break;
                default:
                    break;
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
