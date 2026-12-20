/*
 * KitsuGram: built-in app styles (Material 3 Expressive, Liquid Glass, Fluent). New file.
 * A style is a generated .attheme file plus a bubble corner radius.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public final class KitsuStyles {
    private KitsuStyles() {}

    public static final int M3E = 0, GLASS = 1, FLUENT = 2;

    public static String name(int style) {
        switch (style) {
            case M3E: return "KitsuGram Material 3 Expressive";
            case GLASS: return "KitsuGram Liquid Glass";
            default: return "KitsuGram Fluent";
        }
    }

    private static String c(String name, long argb) {
        return name + "=" + (int) argb + "\n";
    }

    private static String build(int style) {
        long bg, surface, text, subText, primary, onPrimary, inBubble, outBubble, inText, outText, wallpaper, divider;
        switch (style) {
            case M3E:
                bg = 0xFFFEF7FF; surface = 0xFFFEF7FF; text = 0xFF1D1B20; subText = 0xFF49454F;
                primary = 0xFF6750A4; onPrimary = 0xFFFFFFFF; inBubble = 0xFFECE6F0; outBubble = 0xFFE8DEF8;
                inText = 0xFF1D1B20; outText = 0xFF1D192B; wallpaper = 0xFFF7F2FA; divider = 0xFFCAC4D0;
                break;
            case GLASS:
                bg = 0xFFEAF1FB; surface = 0xCCFFFFFF; text = 0xFF0F172A; subText = 0xFF475569;
                primary = 0xFF3B82F6; onPrimary = 0xFFFFFFFF; inBubble = 0xB3FFFFFF; outBubble = 0xB3BFDBFE;
                inText = 0xFF0F172A; outText = 0xFF0B2545; wallpaper = 0xFFDCE8F8; divider = 0x33FFFFFF;
                break;
            default:
                bg = 0xFFF5F5F5; surface = 0xFFFFFFFF; text = 0xFF242424; subText = 0xFF616161;
                primary = 0xFF0F6CBD; onPrimary = 0xFFFFFFFF; inBubble = 0xFFFFFFFF; outBubble = 0xFFCFE4FA;
                inText = 0xFF242424; outText = 0xFF0C3B5E; wallpaper = 0xFFF0F0F0; divider = 0xFFE0E0E0;
                break;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(c("windowBackgroundWhite", surface == 0xCCFFFFFF ? 0xFFF7FAFE : surface));
        sb.append(c("windowBackgroundGray", bg));
        sb.append(c("windowBackgroundWhiteBlackText", text));
        sb.append(c("windowBackgroundWhiteGrayText", subText));
        sb.append(c("windowBackgroundWhiteGrayText2", subText));
        sb.append(c("windowBackgroundWhiteBlueHeader", primary));
        sb.append(c("windowBackgroundWhiteBlueText", primary));
        sb.append(c("windowBackgroundWhiteBlueText4", primary));
        sb.append(c("windowBackgroundWhiteLinkText", primary));
        sb.append(c("actionBarDefault", style == GLASS ? 0xE6F7FAFE : surface));
        sb.append(c("actionBarDefaultTitle", text));
        sb.append(c("actionBarDefaultIcon", text));
        sb.append(c("actionBarDefaultSubtitle", subText));
        sb.append(c("chats_actionBackground", primary));
        sb.append(c("chats_actionPressedBackground", primary));
        sb.append(c("chats_actionIcon", onPrimary));
        sb.append(c("chats_unreadCounter", primary));
        sb.append(c("chats_name", text));
        sb.append(c("chats_nameMessage", primary));
        sb.append(c("chats_message", subText));
        sb.append(c("chats_date", subText));
        sb.append(c("divider", divider));
        sb.append(c("chat_wallpaper", wallpaper));
        sb.append(c("chat_inBubble", inBubble));
        sb.append(c("chat_inBubbleSelected", inBubble));
        sb.append(c("chat_outBubble", outBubble));
        sb.append(c("chat_outBubbleSelected", outBubble));
        sb.append(c("chat_messageTextIn", inText));
        sb.append(c("chat_messageTextOut", outText));
        sb.append(c("chat_messageLinkIn", primary));
        sb.append(c("chat_messageLinkOut", primary));
        sb.append(c("chat_inTimeText", subText));
        sb.append(c("chat_outTimeText", subText));
        sb.append(c("chat_messagePanelBackground", surface == 0xCCFFFFFF ? 0xF2FFFFFF : surface));
        sb.append(c("chat_messagePanelText", text));
        sb.append(c("chat_messagePanelSend", primary));
        sb.append(c("chat_topPanelBackground", surface == 0xCCFFFFFF ? 0xF2FFFFFF : surface));
        return sb.toString();
    }

    private static int radius(int style) {
        switch (style) {
            case M3E: return 24;
            case GLASS: return 22;
            default: return 8;
        }
    }

    public static boolean apply(int style) {
        try {
            File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "kitsu-styles");
            dir.mkdirs();
            File file = new File(dir, name(style) + ".attheme");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(build(style).getBytes(StandardCharsets.UTF_8));
            }
            SharedConfig.bubbleRadius = radius(style);
            SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
            editor.putInt("bubbleRadius", SharedConfig.bubbleRadius);
            editor.apply();
            return Theme.applyThemeFile(file, name(style), null, false) != null;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }
}
