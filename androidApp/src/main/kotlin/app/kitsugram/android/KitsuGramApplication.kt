package app.kitsugram.android

import android.app.Application
import android.os.Build
import app.kitsugram.core.tdlib.TdlibClient
import app.kitsugram.core.tdlib.TdlibConfig
import app.kitsugram.shared.AppInfo
import java.util.Locale

class KitsuGramApplication : Application() {

    lateinit var telegram: TdlibClient
        private set

    override fun onCreate() {
        super.onCreate()
        val root = filesDir.resolve("tdlib")
        telegram = TdlibClient(
            TdlibConfig(
                databaseDir = root.resolve("db").absolutePath,
                filesDir = root.resolve("files").absolutePath,
                deviceModel = Build.MODEL ?: "Android",
                systemVersion = "Android ${Build.VERSION.RELEASE}",
                appVersion = AppInfo.VERSION,
                languageCode = Locale.getDefault().language.ifEmpty { "en" },
            )
        )
        telegram.start()
    }
}
