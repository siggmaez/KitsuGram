/*
 * KitsuGram: "About" dialog. New file, kept separate from upstream code (see docs/UPSTREAM.md).
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.content.Context;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

public class KitsuAbout {

    public static final String SOURCE_URL = "https://github.com/siggmaez/KitsuGram";
    public static final String LICENSE_URL = "https://www.gnu.org/licenses/old-licenses/gpl-2.0.html";

    private static boolean isRussian() {
        LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
        return info != null && info.shortName != null && info.shortName.startsWith("ru");
    }

    public static String title() {
        return isRussian() ? "О приложении" : "About KitsuGram";
    }

    public static void show(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        boolean ru = isRussian();
        String message = ru
                ? "KitsuGram — неофициальный клиент, основанный на открытом исходном коде Telegram для Android. "
                + "Он не связан с Telegram и не поддерживается им.\n\n"
                + "Исходный код: " + SOURCE_URL + "\n"
                + "Лицензия: GNU GPL v2 (или новее)."
                : "KitsuGram is an unofficial client based on the open source code of Telegram for Android. "
                + "It is not affiliated with or endorsed by Telegram.\n\n"
                + "Source code: " + SOURCE_URL + "\n"
                + "License: GNU GPL v2 or later.";
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title());
        builder.setMessage(message);
        builder.setPositiveButton(ru ? "Исходный код" : "Source code", (dialog, which) -> Browser.openUrl(context, SOURCE_URL));
        builder.setNegativeButton(ru ? "Лицензия" : "License", (dialog, which) -> Browser.openUrl(context, LICENSE_URL));
        fragment.showDialog(builder.create());
    }
}
