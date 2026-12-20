/*
 * KitsuGram: "KitsuGram features" screen (ghost mode, deleted messages). New file.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.content.Context;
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
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

public class KitsuFeaturesActivity extends BaseFragment {

    private static final int ROW_GHOST_ALL = 0, ROW_ONLINE = 1, ROW_TYPING = 2, ROW_READ = 3, ROW_STORIES = 4,
            ROW_VIEWS = 5, ROW_GHOST_INFO = 6, ROW_KEEP = 7, ROW_ALPHA = 8, ROW_CLEAR = 9, ROW_DEL_INFO = 10, ROW_STYLE_M3E = 11, ROW_STYLE_GLASS = 12, ROW_STYLE_FLUENT = 13, ROW_STYLE_INFO = 14, ROW_COUNT = 15;

    private RecyclerListView listView;
    private ListAdapter adapter;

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
        fragmentView = frameLayout;
        listView = new RecyclerListView(context);
        listView.setSectionsDrawBackground(true);
        listView.setSections();
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter(context));
        listView.setOnItemClickListener((view, position) -> onRowClicked(position));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    private static String keyOf(int row) {
        switch (row) {
            case ROW_ONLINE: return KitsuPrefs.GHOST_ONLINE;
            case ROW_TYPING: return KitsuPrefs.GHOST_TYPING;
            case ROW_READ: return KitsuPrefs.GHOST_READ;
            case ROW_STORIES: return KitsuPrefs.GHOST_STORIES;
            case ROW_VIEWS: return KitsuPrefs.GHOST_VIEWS;
            case ROW_KEEP: return KitsuPrefs.KEEP_DELETED;
            default: return null;
        }
    }

    private void onRowClicked(int row) {
        if (row >= ROW_STYLE_M3E && row <= ROW_STYLE_FLUENT) {
            boolean ok = KitsuStyles.apply(row - ROW_STYLE_M3E);
            if (getParentActivity() != null && !ok) {
                Toast.makeText(getParentActivity(), t("Не удалось применить стиль", "Could not apply the style"), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (row == ROW_GHOST_ALL) {
            KitsuPrefs.setGhostAll(!KitsuPrefs.ghostAll());
            adapter.notifyDataSetChanged();
            return;
        }
        String key = keyOf(row);
        if (key != null) {
            KitsuPrefs.set(key, !KitsuPrefs.get(key));
            adapter.notifyDataSetChanged();
            return;
        }
        if (row == ROW_ALPHA && getParentActivity() != null) {
            final int[] values = {10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
            CharSequence[] labels = new CharSequence[values.length];
            for (int i = 0; i < values.length; i++) {
                labels[i] = values[i] + "%";
            }
            AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle(t("Прозрачность удалённых сообщений", "Deleted messages opacity"));
            b.setItems(labels, (d, which) -> {
                KitsuPrefs.setDeletedAlphaPercent(values[which]);
                adapter.notifyDataSetChanged();
            });
            showDialog(b.create());
        } else if (row == ROW_CLEAR) {
            KitsuPrefs.clearDeleted();
            if (getParentActivity() != null) {
                Toast.makeText(getParentActivity(), t("Метки удалённых сообщений сброшены", "Deleted-message marks cleared"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private static String onOff(boolean on) {
        return on ? t("Вкл", "On") : t("Выкл", "Off");
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return ROW_COUNT;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == 0;
        }

        @Override
        public int getItemViewType(int position) {
            return position == ROW_GHOST_INFO || position == ROW_DEL_INFO || position == ROW_STYLE_INFO ? 1 : 0;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = viewType == 1 ? new TextInfoPrivacyCell(context) : new TextSettingsCell(context);
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == 1) {
                ((TextInfoPrivacyCell) holder.itemView).setText(position == ROW_STYLE_INFO
                        ? t("Стиль — это цветовая тема плюс скругление пузырей. «Liquid Glass» использует полупрозрачные пузыри; настоящего размытия фона в приложении пока нет.",
                        "A style is a colour theme plus bubble corner radius. Liquid Glass uses translucent bubbles; real background blur is not available yet.")
                        : position == ROW_GHOST_INFO
                        ? t("Режим призрака: собеседники не видят, что вы в сети, что вы печатаете и что прочитали сообщение. Просмотры историй и просмотры постов (в том числе пересланных) не засчитываются. Сообщения и так отображаются у вас как прочитанные.",
                        "Ghost mode: others cannot see that you are online, typing, or that you read their messages. Story views and post views (including forwarded posts) are not counted. Messages still look read on your side.")
                        : t("Удалённые собеседником сообщения остаются в чате, если они уже были загружены на устройство. Рядом со временем стоит значок корзины.",
                        "Messages deleted by others stay in the chat if they were already on this device. A trash mark is shown next to the time."));
                return;
            }
            TextSettingsCell cell = (TextSettingsCell) holder.itemView;
            switch (position) {
                case ROW_GHOST_ALL:
                    cell.setTextAndValue(t("Режим призрака", "Ghost mode"), onOff(KitsuPrefs.ghostAll()), false, true);
                    break;
                case ROW_ONLINE:
                    cell.setTextAndValue(t("Скрывать «в сети»", "Hide online status"), onOff(KitsuPrefs.ghostOnline()), false, true);
                    break;
                case ROW_TYPING:
                    cell.setTextAndValue(t("Скрывать «печатает»", "Hide typing"), onOff(KitsuPrefs.ghostTyping()), false, true);
                    break;
                case ROW_READ:
                    cell.setTextAndValue(t("Не отмечать прочитанным", "Do not send read receipts"), onOff(KitsuPrefs.ghostRead()), false, true);
                    break;
                case ROW_STORIES:
                    cell.setTextAndValue(t("Не засчитывать просмотр историй", "Do not count story views"), onOff(KitsuPrefs.ghostStories()), false, true);
                    break;
                case ROW_VIEWS:
                    cell.setTextAndValue(t("Не засчитывать просмотры постов", "Do not count post views"), onOff(KitsuPrefs.ghostViews()), false, false);
                    break;
                case ROW_KEEP:
                    cell.setTextAndValue(t("Сохранять удалённые сообщения", "Keep deleted messages"), onOff(KitsuPrefs.keepDeleted()), false, true);
                    break;
                case ROW_ALPHA:
                    cell.setTextAndValue(t("Прозрачность удалённых", "Deleted messages opacity"), KitsuPrefs.deletedAlphaPercent() + "%", false, true);
                    break;
                case ROW_STYLE_M3E:
                    cell.setTextAndValue("Material 3 Expressive", t("Применить", "Apply"), false, true);
                    break;
                case ROW_STYLE_GLASS:
                    cell.setTextAndValue("Liquid Glass", t("Применить", "Apply"), false, true);
                    break;
                case ROW_STYLE_FLUENT:
                    cell.setTextAndValue("Fluent", t("Применить", "Apply"), false, false);
                    break;
                case ROW_CLEAR:
                    cell.setText(t("Сбросить метки удалённых", "Clear deleted marks"), false);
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
