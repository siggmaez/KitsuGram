/*
 * KitsuGram: update from a .tgapatch file (delta of the installed APK). New file, see docs/PATCHES.md.
 * Licensed under GNU GPL v. 2 or later, like Telegram for Android.
 */
package org.telegram.ui.kitsu;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import app.kitsugram.update.PatchApplier;

public final class KitsuUpdater {
    private KitsuUpdater() {}

    /** KitsuGram release key (ECDSA P-256). Patches not signed with it are rejected. */
    private static final String PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAwYvtCwAXtTUAmrLOBM6fgr/d5zbh2T6Wa6VQg2dD3yxtEiQFvk/gdofEcgdwvZ3643dQoPg487pr76B3JsqfQ==";

    public interface Result {
        void done(String message);
    }

    public static void applyAsync(Context context, Uri uri, boolean russian, Result result) {
        new Thread(() -> {
            String message;
            try {
                message = apply(context, uri, russian);
            } catch (Throwable e) {
                FileLog.e(e);
                message = (russian ? "Не удалось применить патч: " : "Cannot apply the patch: ") + e.getMessage();
            }
            final String text = message;
            AndroidUtilities.runOnUIThread(() -> result.done(text));
        }, "KitsuPatch").start();
    }

    private static String apply(Context context, Uri uri, boolean ru) throws Exception {
        PublicKey key = KeyFactory.getInstance("EC").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY_B64)));
        File installed = new File(context.getApplicationInfo().sourceDir);
        File out = new File(ApplicationLoader.applicationContext.getCacheDir(), "kitsu-update/KitsuGram-update.apk");
        PatchApplier.Info info;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new java.io.IOException("cannot open the file");
            }
            info = PatchApplier.apply(in, installed, out, PatchApplier.PLATFORM_ANDROID, key);
        }
        install(context, out);
        return (ru ? "Патч применён: " : "Patch applied: ") + info.from + " → " + info.to
                + (ru ? ". Подтвердите установку." : ". Confirm the installation.");
    }

    private static void install(Context context, File apk) throws Exception {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (OutputStream out = session.openWrite("kitsu-update", 0, apk.length());
                 InputStream in = new FileInputStream(apk)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                session.fsync(out);
            }
            Intent intent = new Intent(context, KitsuInstallReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pending = PendingIntent.getBroadcast(context, id, intent, flags);
            session.commit(pending.getIntentSender());
        }
    }
}
