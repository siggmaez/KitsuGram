/*
 * KitsuGram: feature switches (ghost mode, kept deleted messages). New file.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class KitsuPrefs {
    private KitsuPrefs() {}

    public static final String GHOST_ONLINE = "ghost_online";
    public static final String GHOST_TYPING = "ghost_typing";
    public static final String GHOST_READ = "ghost_read";
    public static final String GHOST_STORIES = "ghost_stories";
    public static final String GHOST_VIEWS = "ghost_views";
    public static final String KEEP_DELETED = "keep_deleted";
    public static final String DELETED_ALPHA = "deleted_alpha"; // percent 10..100

    private static SharedPreferences prefs;
    private static final Set<String> deleted = new HashSet<>();
    private static boolean deletedLoaded;

    private static synchronized SharedPreferences p() {
        if (prefs == null) {
            prefs = ApplicationLoader.applicationContext.getSharedPreferences("kitsu_prefs", Context.MODE_PRIVATE);
        }
        return prefs;
    }

    public static boolean get(String key) {
        return p().getBoolean(key, KEEP_DELETED.equals(key)); // keeping deleted messages is on by default
    }

    public static int currentStyle() {
        return p().getInt("style", -1);
    }

    public static void setCurrentStyle(int style) {
        p().edit().putInt("style", style).apply();
    }

    public static void set(String key, boolean value) {
        p().edit().putBoolean(key, value).apply();
    }

    public static boolean ghostOnline() { return get(GHOST_ONLINE); }
    public static boolean ghostTyping() { return get(GHOST_TYPING); }
    public static boolean ghostRead() { return get(GHOST_READ); }
    public static boolean ghostStories() { return get(GHOST_STORIES); }
    public static boolean ghostViews() { return get(GHOST_VIEWS); }
    public static boolean keepDeleted() { return get(KEEP_DELETED); }

    public static boolean ghostAll() {
        return ghostOnline() && ghostTyping() && ghostRead() && ghostStories() && ghostViews();
    }

    public static void setGhostAll(boolean on) {
        p().edit().putBoolean(GHOST_ONLINE, on).putBoolean(GHOST_TYPING, on).putBoolean(GHOST_READ, on)
                .putBoolean(GHOST_STORIES, on).putBoolean(GHOST_VIEWS, on).apply();
    }

    public static int deletedAlphaPercent() {
        return Math.max(10, Math.min(100, p().getInt(DELETED_ALPHA, 60)));
    }

    public static void setDeletedAlphaPercent(int percent) {
        p().edit().putInt(DELETED_ALPHA, percent).apply();
    }

    // ---- deleted messages -------------------------------------------------

    private static String key(int account, long channelDialogId, int id) {
        return account + ":" + channelDialogId + ":" + id;
    }

    private static synchronized void loadDeleted() {
        if (!deletedLoaded) {
            deletedLoaded = true;
            deleted.addAll(p().getStringSet("deleted", new HashSet<>()));
        }
    }

    /**
     * Called for a "messages were deleted" update. When keeping is enabled the ids are remembered
     * and removed from the list that is handed to the database, so the messages stay.
     * channelDialogId is -channelId for channels/supergroups, 0 for private chats and basic groups.
     */
    public static synchronized void keepDeletedFilter(int account, long channelDialogId, List<Integer> ids) {
        if (!keepDeleted() || ids == null || ids.isEmpty()) {
            return;
        }
        loadDeleted();
        for (int id : ids) {
            deleted.add(key(account, channelDialogId, id));
        }
        p().edit().putStringSet("deleted", new HashSet<>(deleted)).apply();
        ids.clear();
    }

    public static boolean isDeleted(MessageObject m) {
        if (m == null || m.messageOwner == null) {
            return false;
        }
        loadDeleted();
        long channelId = m.messageOwner.peer_id != null ? m.messageOwner.peer_id.channel_id : 0;
        synchronized (KitsuPrefs.class) {
            return deleted.contains(key(m.currentAccount, channelId != 0 ? -channelId : 0, m.getId()));
        }
    }

    public static synchronized void clearDeleted() {
        deleted.clear();
        p().edit().remove("deleted").apply();
    }

    public static int deletedAlpha255() {
        return deletedAlphaPercent() * 255 / 100;
    }

    /** Puts a trash mark in front of the send time of kept deleted messages. */
    public static CharSequence decorateTime(MessageObject m, CharSequence time) {
        if (time == null || !isDeleted(m)) {
            return time;
        }
        return "\uD83D\uDDD1 " + time;
    }

}
