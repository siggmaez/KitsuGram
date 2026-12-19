package app.kitsugram.ui.auth

import app.kitsugram.core.auth.AuthApi
import app.kitsugram.core.auth.AuthState
import app.kitsugram.core.auth.TelegramException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private class FakeAuthApi : AuthApi {
    override val authState: StateFlow<AuthState> = MutableStateFlow(AuthState.WaitPhone)
    var phoneResult: Result<Unit> = Result.success(Unit)
    var codeResult: Result<Unit> = Result.success(Unit)
    var lastPhone: String? = null

    override suspend fun submitPhone(phone: String): Result<Unit> {
        lastPhone = phone
        return phoneResult
    }

    override suspend fun submitCode(code: String): Result<Unit> = codeResult
    override suspend fun submitPassword(password: String): Result<Unit> = Result.success(Unit)
    override suspend fun logOut(): Result<Unit> = Result.success(Unit)
}

class AuthControllerTest {

    @Test
    fun invalidPhoneIsRejectedLocally() = runTest {
        val api = FakeAuthApi()
        val controller = AuthController(api, this)
        controller.submitPhone("12")
        assertEquals(AuthError.PhoneInvalid, controller.error)
        assertNull(api.lastPhone)
    }

    @Test
    fun phoneIsNormalizedBeforeSending() = runTest {
        val api = FakeAuthApi()
        val controller = AuthController(api, this)
        controller.submitPhone("+7 (999) 000-11-22")
        advanceUntilIdle()
        assertEquals("+79990001122", api.lastPhone)
        assertNull(controller.error)
        assertFalse(controller.busy)
    }

    @Test
    fun wrongCodeIsMapped() = runTest {
        val api = FakeAuthApi().apply {
            codeResult = Result.failure(TelegramException(400, "PHONE_CODE_INVALID"))
        }
        val controller = AuthController(api, this)
        controller.submitCode("12345")
        assertTrue(controller.busy)
        advanceUntilIdle()
        assertEquals(AuthError.CodeInvalid, controller.error)
        assertFalse(controller.busy)
    }

    @Test
    fun floodWaitIsMapped() {
        assertEquals(AuthError.Flood(30), TelegramException(429, "FLOOD_WAIT_30").toAuthError())
        assertEquals(AuthError.Flood(5), TelegramException(429, "Too Many Requests: retry after 5").toAuthError())
    }

    @Test
    fun passwordErrorIsMapped() {
        assertEquals(AuthError.PasswordInvalid, TelegramException(400, "PASSWORD_HASH_INVALID").toAuthError())
    }

    @Test
    fun changingNumberReturnsToPhoneEntryUntilSubmitted() = runTest {
        val api = FakeAuthApi()
        val controller = AuthController(api, this)
        controller.startChangingNumber()
        assertTrue(controller.changingNumber)
        controller.submitPhone("+79990001122")
        advanceUntilIdle()
        assertFalse(controller.changingNumber)
    }
}
