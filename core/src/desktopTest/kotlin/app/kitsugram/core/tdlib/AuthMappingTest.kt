package app.kitsugram.core.tdlib

import app.kitsugram.core.auth.AuthState
import app.kitsugram.core.auth.CodeType
import app.kitsugram.core.auth.UnsupportedReason
import kotlin.test.Test
import kotlin.test.assertEquals
import org.drinkless.tdlib.TdApi

class AuthMappingTest {

    @Test
    fun waitPhone() {
        assertEquals(AuthState.WaitPhone, TdApi.AuthorizationStateWaitPhoneNumber().toAuthState())
    }

    @Test
    fun waitCodeViaTelegramApp() {
        val info = TdApi.AuthenticationCodeInfo().apply {
            phoneNumber = "79990001122"
            type = TdApi.AuthenticationCodeTypeTelegramMessage().apply { length = 5 }
        }
        val state = TdApi.AuthorizationStateWaitCode().apply { codeInfo = info }.toAuthState()
        assertEquals(AuthState.WaitCode("79990001122", CodeType.TELEGRAM_APP, 5), state)
    }

    @Test
    fun waitCodeViaSms() {
        val info = TdApi.AuthenticationCodeInfo().apply {
            phoneNumber = "1"
            type = TdApi.AuthenticationCodeTypeSms().apply { length = 6 }
        }
        val state = TdApi.AuthorizationStateWaitCode().apply { codeInfo = info }.toAuthState()
        assertEquals(AuthState.WaitCode("1", CodeType.SMS, 6), state)
    }

    @Test
    fun waitPasswordKeepsHint() {
        val state = TdApi.AuthorizationStateWaitPassword().apply { passwordHint = "pet" }.toAuthState()
        assertEquals(AuthState.WaitPassword("pet"), state)
    }

    @Test
    fun readyAndClosing() {
        assertEquals(AuthState.Ready, TdApi.AuthorizationStateReady().toAuthState())
        assertEquals(AuthState.LoggingOut, TdApi.AuthorizationStateLoggingOut().toAuthState())
        assertEquals(AuthState.LoggingOut, TdApi.AuthorizationStateClosing().toAuthState())
        assertEquals(AuthState.Closed, TdApi.AuthorizationStateClosed().toAuthState())
    }

    @Test
    fun registrationAndEmailAreUnsupportedInStage1() {
        assertEquals(
            AuthState.Unsupported(UnsupportedReason.REGISTRATION),
            TdApi.AuthorizationStateWaitRegistration().toAuthState(),
        )
        assertEquals(
            AuthState.Unsupported(UnsupportedReason.EMAIL),
            TdApi.AuthorizationStateWaitEmailAddress().toAuthState(),
        )
    }
}
