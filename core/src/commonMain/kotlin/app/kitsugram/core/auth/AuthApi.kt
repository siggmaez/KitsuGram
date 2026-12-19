package app.kitsugram.core.auth

import kotlinx.coroutines.flow.StateFlow

/** Error returned by Telegram (TDLib `error` object). */
class TelegramException(val code: Int, override val message: String) : Exception(message)

interface AuthApi {
    val authState: StateFlow<AuthState>

    suspend fun submitPhone(phone: String): Result<Unit>
    suspend fun submitCode(code: String): Result<Unit>
    suspend fun submitPassword(password: String): Result<Unit>
    suspend fun logOut(): Result<Unit>
}
