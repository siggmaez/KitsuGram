package app.kitsugram.core.tdlib

import app.kitsugram.core.auth.AuthState
import app.kitsugram.core.auth.CodeType
import app.kitsugram.core.auth.UnsupportedReason
import org.drinkless.tdlib.TdApi

/** Maps a TDLib authorization state to the TDLib-independent [AuthState]. */
fun TdApi.AuthorizationState.toAuthState(): AuthState = when (this) {
    is TdApi.AuthorizationStateWaitTdlibParameters -> AuthState.Initializing
    is TdApi.AuthorizationStateWaitPhoneNumber -> AuthState.WaitPhone
    is TdApi.AuthorizationStateWaitCode -> AuthState.WaitCode(
        phoneNumber = codeInfo.phoneNumber.orEmpty(),
        codeType = codeInfo.type.toCodeType(),
        codeLength = codeInfo.type.codeLength(),
    )
    is TdApi.AuthorizationStateWaitPassword -> AuthState.WaitPassword(passwordHint.orEmpty())
    is TdApi.AuthorizationStateWaitRegistration -> AuthState.Unsupported(UnsupportedReason.REGISTRATION)
    is TdApi.AuthorizationStateWaitEmailAddress,
    is TdApi.AuthorizationStateWaitEmailCode -> AuthState.Unsupported(UnsupportedReason.EMAIL)
    is TdApi.AuthorizationStateReady -> AuthState.Ready
    is TdApi.AuthorizationStateLoggingOut,
    is TdApi.AuthorizationStateClosing -> AuthState.LoggingOut
    is TdApi.AuthorizationStateClosed -> AuthState.Closed
    else -> AuthState.Unsupported(UnsupportedReason.OTHER)
}

internal fun TdApi.AuthenticationCodeType?.toCodeType(): CodeType = when (this) {
    is TdApi.AuthenticationCodeTypeTelegramMessage -> CodeType.TELEGRAM_APP
    is TdApi.AuthenticationCodeTypeSms -> CodeType.SMS
    is TdApi.AuthenticationCodeTypeCall -> CodeType.CALL
    else -> CodeType.OTHER
}

internal fun TdApi.AuthenticationCodeType?.codeLength(): Int? = when (this) {
    is TdApi.AuthenticationCodeTypeTelegramMessage -> length
    is TdApi.AuthenticationCodeTypeSms -> length
    is TdApi.AuthenticationCodeTypeCall -> length
    is TdApi.AuthenticationCodeTypeMissedCall -> length
    else -> null
}
