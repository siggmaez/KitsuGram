package app.kitsugram.core.tdlib

class TdlibConfig(
    val databaseDir: String,
    val filesDir: String,
    val deviceModel: String,
    val systemVersion: String,
    val appVersion: String,
    val languageCode: String,
    /** Called once before the first TDLib call (desktop loads tdjni.dll here). */
    val loadNative: () -> Unit = {},
)
