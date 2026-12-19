package app.kitsugram.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kitsugram.core.auth.AuthApi
import app.kitsugram.core.auth.TelegramException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface AuthError {
    data object PhoneInvalid : AuthError
    data object CodeInvalid : AuthError
    data object PasswordInvalid : AuthError
    data class Flood(val seconds: Int) : AuthError
    data class Other(val message: String) : AuthError
}

object PhoneNumbers {
    /** Returns `+<digits>` or null if the input cannot be a phone number. */
    fun normalize(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length in 7..15) "+$digits" else null
    }
}

private val floodRegex = Regex("""(?:FLOOD_WAIT_|retry after )(\d+)""", RegexOption.IGNORE_CASE)

fun Throwable.toAuthError(): AuthError {
    val text = message.orEmpty()
    return when {
        text.contains("PHONE_NUMBER_INVALID") -> AuthError.PhoneInvalid
        text.contains("PHONE_CODE_INVALID") ||
            text.contains("PHONE_CODE_EMPTY") ||
            text.contains("PHONE_CODE_EXPIRED") -> AuthError.CodeInvalid
        text.contains("PASSWORD_HASH_INVALID") -> AuthError.PasswordInvalid
        floodRegex.containsMatchIn(text) ->
            AuthError.Flood(floodRegex.find(text)!!.groupValues[1].toIntOrNull() ?: 0)
        this is TelegramException -> AuthError.Other(text)
        else -> AuthError.Other(text.ifEmpty { javaClassName() })
    }
}

private fun Throwable.javaClassName(): String = this::class.simpleName ?: "Error"

/** Holds transient UI state of the sign-in flow and forwards input to [AuthApi]. */
class AuthController(private val api: AuthApi, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<AuthError?>(null)
        private set
    var changingNumber by mutableStateOf(false)
        private set

    fun startChangingNumber() {
        error = null
        changingNumber = true
    }

    fun clearError() {
        error = null
    }

    fun submitPhone(raw: String) {
        val phone = PhoneNumbers.normalize(raw)
        if (phone == null) {
            error = AuthError.PhoneInvalid
            return
        }
        launchOp {
            api.submitPhone(phone).also { if (it.isSuccess) changingNumber = false }
        }
    }

    fun submitCode(code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        launchOp { api.submitCode(trimmed) }
    }

    fun submitPassword(password: String) {
        if (password.isEmpty()) return
        launchOp { api.submitPassword(password) }
    }

    fun logOut() {
        launchOp { api.logOut() }
    }

    private fun launchOp(block: suspend () -> Result<Unit>) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            busy = false
            result.onFailure { error = it.toAuthError() }
        }
    }
}
