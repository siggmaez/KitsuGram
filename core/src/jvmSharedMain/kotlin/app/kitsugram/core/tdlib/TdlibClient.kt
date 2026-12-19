package app.kitsugram.core.tdlib

import app.kitsugram.core.auth.AuthApi
import app.kitsugram.core.auth.AuthState
import app.kitsugram.core.auth.TelegramException
import app.kitsugram.shared.TelegramConfig
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * Thin wrapper over the TDLib JNI client. Stage 1: authorization only.
 * Account data stays in the local TDLib database; nothing is sent anywhere except to Telegram.
 */
class TdlibClient(private val config: TdlibConfig) : AuthApi {

    private val lock = Any()
    private val _authState = MutableStateFlow<AuthState>(AuthState.Initializing)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private var client: Client? = null
    private var started = false
    @Volatile private var shuttingDown = false

    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
            config.loadNative()
            runCatching { Client.execute(TdApi.SetLogVerbosityLevel(1)) }
            client = createClient()
        }
    }

    /** Closes TDLib; call when the app process is going away. */
    fun shutdown() {
        shuttingDown = true
        synchronized(lock) { client?.send(TdApi.Close()) { } }
    }

    private fun createClient(): Client = Client.create(
        { update -> onUpdate(update) },
        { e -> logError("update", e) },
        { e -> logError("client", e) },
    )

    private fun onUpdate(update: TdApi.Object) {
        if (update is TdApi.UpdateAuthorizationState) onAuthorizationState(update.authorizationState)
    }

    private fun onAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = AuthState.Initializing
                fireAndForget(buildParameters())
            }
            is TdApi.AuthorizationStateClosed -> {
                _authState.value = AuthState.Closed
                if (!shuttingDown) {
                    // After logOut TDLib closes the instance; start a fresh one for the next login.
                    synchronized(lock) { client = createClient() }
                    _authState.value = AuthState.Initializing
                }
            }
            else -> _authState.value = state.toAuthState()
        }
    }

    private fun buildParameters(): TdApi.SetTdlibParameters {
        File(config.databaseDir).mkdirs()
        File(config.filesDir).mkdirs()
        return TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = config.databaseDir
            filesDirectory = config.filesDir
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            apiId = TelegramConfig.APP_ID
            apiHash = TelegramConfig.APP_API_HASH
            systemLanguageCode = config.languageCode
            deviceModel = config.deviceModel
            systemVersion = config.systemVersion
            applicationVersion = config.appVersion
        }
    }

    private fun fireAndForget(function: TdApi.Function<*>) {
        val c = synchronized(lock) { client } ?: return
        c.send(function) { result ->
            if (result is TdApi.Error) logError("send", TelegramException(result.code, result.message))
        }
    }

    /** Sends a request and suspends until TDLib answers; TDLib errors become [TelegramException]. */
    suspend fun <T : TdApi.Object> send(query: TdApi.Function<T>): T =
        suspendCancellableCoroutine { cont ->
            val c = synchronized(lock) { client }
            if (c == null) {
                cont.resumeWithException(IllegalStateException("TDLib is not started"))
                return@suspendCancellableCoroutine
            }
            c.send(
                query,
                { result ->
                    if (result is TdApi.Error) {
                        cont.resumeWithException(TelegramException(result.code, result.message.orEmpty()))
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        cont.resume(result as T)
                    }
                },
                { e -> cont.resumeWithException(e) },
            )
        }

    private suspend fun call(query: TdApi.Function<TdApi.Ok>): Result<Unit> = try {
        send(query)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

    override suspend fun submitPhone(phone: String): Result<Unit> =
        call(TdApi.SetAuthenticationPhoneNumber(phone, null))

    override suspend fun submitCode(code: String): Result<Unit> =
        call(TdApi.CheckAuthenticationCode(code))

    override suspend fun submitPassword(password: String): Result<Unit> =
        call(TdApi.CheckAuthenticationPassword(password))

    override suspend fun logOut(): Result<Unit> = call(TdApi.LogOut())

    private fun logError(where: String, e: Throwable) {
        System.err.println("TDLib $where error: ${e.javaClass.simpleName}: ${e.message}")
    }
}
