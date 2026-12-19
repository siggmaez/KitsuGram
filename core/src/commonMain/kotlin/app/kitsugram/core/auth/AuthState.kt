package app.kitsugram.core.auth

enum class CodeType { TELEGRAM_APP, SMS, CALL, OTHER }

enum class UnsupportedReason { REGISTRATION, EMAIL, OTHER }

/** Authorization state of the account, independent of TDLib classes. */
sealed interface AuthState {
    data object Initializing : AuthState
    data object WaitPhone : AuthState
    data class WaitCode(
        val phoneNumber: String,
        val codeType: CodeType,
        val codeLength: Int?,
    ) : AuthState

    data class WaitPassword(val hint: String) : AuthState
    data class Unsupported(val reason: UnsupportedReason) : AuthState
    data object Ready : AuthState
    data object LoggingOut : AuthState
    data object Closed : AuthState
}
