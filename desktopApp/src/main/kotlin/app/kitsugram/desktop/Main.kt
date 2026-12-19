package app.kitsugram.desktop

import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.kitsugram.core.tdlib.TdlibClient
import app.kitsugram.core.tdlib.TdlibConfig
import app.kitsugram.shared.AppInfo
import app.kitsugram.ui.KitsuGramRoot
import app.kitsugram.ui.i18n.Strings
import java.io.File
import java.util.Locale

/** Account data lives only locally: %APPDATA%\KitsuGram on Windows. */
private fun dataDir(): File {
    val base = System.getenv("APPDATA") ?: System.getProperty("user.home")
    return File(base, "KitsuGram").also { it.mkdirs() }
}

/** tdjni.dll is shipped in the app resources directory (see desktopApp/build.gradle.kts). */
private fun loadTdlibNative() {
    val resources = System.getProperty("compose.application.resources.dir")
    val dll = resources?.let { File(it, "tdjni.dll") }
    if (dll != null && dll.exists()) {
        System.load(dll.absolutePath)
    } else {
        // Falls back to java.library.path (developer setups).
        System.loadLibrary("tdjni")
    }
}

fun main() {
    val root = dataDir().resolve("tdlib")
    val telegram = TdlibClient(
        TdlibConfig(
            databaseDir = root.resolve("db").absolutePath,
            filesDir = root.resolve("files").absolutePath,
            deviceModel = "Desktop",
            systemVersion = "${System.getProperty("os.name")} ${System.getProperty("os.version")}",
            appVersion = AppInfo.VERSION,
            languageCode = Locale.getDefault().language.ifEmpty { "en" },
            loadNative = ::loadTdlibNative,
        )
    )
    telegram.start()
    val strings = Strings.forLanguage(Locale.getDefault().language)
    val icon = useResource("icon.png") { BitmapPainter(loadImageBitmap(it)) }

    application {
        val windowState = rememberWindowState(size = DpSize(1100.dp, 720.dp))
        Window(
            onCloseRequest = {
                telegram.shutdown()
                exitApplication()
            },
            state = windowState,
            title = AppInfo.NAME,
            icon = icon,
        ) {
            KitsuGramRoot(auth = telegram, strings = strings)
        }
    }
}
