/*
 * KitsuGram: built-in app styles (Material 3 Expressive, Liquid Glass, Fluent). New file.
 * A style is a colour theme (generated .attheme with a wallpaper gradient) plus structural settings:
 * bubble shape and chat list density.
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

    public static final int M3E = 0, GLASS = 1, FLUENT = 2, DEFAULT = 3, COUNT = 4;

    public static String title(int style) {
        switch (style) {
            case M3E: return "Material 3 Expressive";
            case GLASS: return "Liquid Glass";
            case FLUENT: return "Fluent";
            default: return "Telegram (default)";
        }
    }

    private static String fileName(int style) {
        return "KitsuGram " + title(style);
    }

    private static String c(String name, long argb) {
        return name + "=" + (int) argb + "\n";
    }

    private static String build(int style) {
        long bg, surface, bar, text, subText, primary, onPrimary, inBubble, outBubble, inText, outText, wp1, wp2, divider, pill;
        switch (style) {
            case M3E:
                bg = 0xFFF3EDF7; surface = 0xFFFEF7FF; bar = 0xFFF3EDF7; text = 0xFF1D1B20; subText = 0xFF49454F;
                primary = 0xFF6750A4; onPrimary = 0xFFFFFFFF; inBubble = 0xFFFFFFFF; outBubble = 0xFFE8DEF8;
                inText = 0xFF1D1B20; outText = 0xFF1D192B; wp1 = 0xFFFEF7FF; wp2 = 0xFFEADDFF; divider = 0xFFE7E0EC;
                pill = 0x990B0A0F;
                break;
            case GLASS:
                bg = 0xFFE3EDFA; surface = 0xF2F7FAFF; bar = 0xCCF7FAFF; text = 0xFF0F172A; subText = 0xFF475569;
                primary = 0xFF3B82F6; onPrimary = 0xFFFFFFFF; inBubble = 0xB3FFFFFF; outBubble = 0xB3BFDBFE;
                inText = 0xFF0F172A; outText = 0xFF0B2545; wp1 = 0xFFCFE0F7; wp2 = 0xFFE9D8FA; divider = 0x22FFFFFF;
                pill = 0x66FFFFFF;
                break;
            default:
                bg = 0xFFF3F3F3; surface = 0xFFFFFFFF; bar = 0xFFF9F9F9; text = 0xFF242424; subText = 0xFF616161;
                primary = 0xFF0F6CBD; onPrimary = 0xFFFFFFFF; inBubble = 0xFFFFFFFF; outBubble = 0xFFCFE4FA;
                inText = 0xFF242424; outText = 0xFF0C3B5E; wp1 = 0xFFF0F0F0; wp2 = 0xFFE8EEF5; divider = 0xFFE0E0E0;
                pill = 0x99FFFFFF;
                break;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(c("windowBackgroundWhite", surface));
        sb.append(c("windowBackgroundGray", bg));
        sb.append(c("windowBackgroundWhiteBlackText", text));
        sb.append(c("windowBackgroundWhiteGrayText", subText));
        sb.append(c("windowBackgroundWhiteGrayText2", subText));
        sb.append(c("windowBackgroundWhiteGrayText4", subText));
        sb.append(c("windowBackgroundWhiteBlueHeader", primary));
        sb.append(c("windowBackgroundWhiteBlueText", primary));
        sb.append(c("windowBackgroundWhiteBlueText4", primary));
        sb.append(c("windowBackgroundWhiteLinkText", primary));
        sb.append(c("windowBackgroundWhiteValueText", primary));
        sb.append(c("windowBackgroundWhiteInputFieldActivated", primary));
        sb.append(c("switchTrackChecked", primary));
        sb.append(c("switchTrackBlueChecked", primary));
        sb.append(c("actionBarDefault", bar));
        sb.append(c("actionBarDefaultTitle", text));
        sb.append(c("actionBarDefaultIcon", text));
        sb.append(c("actionBarDefaultSubtitle", subText));
        sb.append(c("actionBarDefaultSelector", 0x1F000000));
        sb.append(c("listSelector", 0x14000000));
        sb.append(c("chats_actionBackground", primary));
        sb.append(c("chats_actionPressedBackground", primary));
        sb.append(c("chats_actionIcon", onPrimary));
        sb.append(c("chats_unreadCounter", primary));
        sb.append(c("chats_name", text));
        sb.append(c("chats_nameMessage", primary));
        sb.append(c("chats_message", subText));
        sb.append(c("chats_date", subText));
        sb.append(c("chats_pinnedOverlay", style == GLASS ? 0x14FFFFFF : 0x0A000000));
        sb.append(c("chats_menuBackground", surface));
        sb.append(c("chats_menuName", text));
        sb.append(c("dialogBackground", surface));
        sb.append(c("dialogTextBlack", text));
        sb.append(c("dialogTextBlue", primary));
        sb.append(c("divider", divider));
        sb.append(c("chat_wallpaper", wp1));
        sb.append(c("chat_wallpaper_gradient_to1", wp2));
        sb.append(c("chat_serviceBackground", pill));
        sb.append(c("chat_serviceText", style == GLASS ? 0xFF0F172A : 0xFFFFFFFF));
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
        sb.append(c("chat_inReplyLine", primary));
        sb.append(c("chat_outReplyLine", primary));
        sb.append(c("chat_inReplyNameText", primary));
        sb.append(c("chat_outReplyNameText", primary));
        sb.append(c("chat_messagePanelBackground", surface));
        sb.append(c("chat_messagePanelText", text));
        sb.append(c("chat_messagePanelSend", primary));
        sb.append(c("chat_topPanelBackground", surface));
        sb.append(c("chat_emojiPanelBackground", surface));
        return sb.toString();
    }

    private static int radius(int style) {
        switch (style) {
            case M3E: return 28;   // large, soft shapes
            case GLASS: return 24;
            case FLUENT: return 6; // small, rectangular shapes
            default: return 17;
        }
    }

    private static boolean threeLines(int style) {
        return style == GLASS; // glass: airy 3-line rows; others: compact 2-line rows
    }

    public static boolean apply(int style) {
        try {
            SharedConfig.bubbleRadius = radius(style);
            SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
            editor.putInt("bubbleRadius", SharedConfig.bubbleRadius);
            editor.apply();
            SharedConfig.setUseThreeLinesLayout(threeLines(style));
            if (style == DEFAULT) {
                Theme.ThemeInfo info = Theme.getTheme("Blue");
                if (info != null) {
                    Theme.applyTheme(info);
                }
                return true;
            }
            File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "kitsu-styles");
            dir.mkdirs();
            File file = new File(dir, fileName(style) + ".attheme");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(build(style).getBytes(StandardCharsets.UTF_8));
            }
            return Theme.applyThemeFile(file, fileName(style), null, false) != null;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }
}
