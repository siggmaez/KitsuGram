package app.kitsugram.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.kitsugram.core.auth.AuthApi
import app.kitsugram.core.auth.AuthState
import app.kitsugram.ui.auth.AuthController
import app.kitsugram.ui.auth.CodeScreen
import app.kitsugram.ui.auth.LoadingScreen
import app.kitsugram.ui.auth.PasswordScreen
import app.kitsugram.ui.auth.PhoneScreen
import app.kitsugram.ui.auth.ReadyScreen
import app.kitsugram.ui.auth.UnsupportedScreen
import app.kitsugram.ui.i18n.LocalStrings
import app.kitsugram.ui.i18n.Strings
import app.kitsugram.ui.theme.KitsuTheme

/** Root composable shared by Android and Windows. */
@Composable
fun KitsuGramRoot(auth: AuthApi, strings: Strings) {
    val scope = rememberCoroutineScope()
    val controller = remember(auth) { AuthController(auth, scope) }
    val state by auth.authState.collectAsState()

    CompositionLocalProvider(LocalStrings provides strings) {
        KitsuTheme {
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    when (val s = state) {
                        AuthState.Initializing, AuthState.Closed -> LoadingScreen(strings.loading)
                        AuthState.LoggingOut -> LoadingScreen(strings.loggingOut)
                        AuthState.WaitPhone -> PhoneScreen(controller)
                        is AuthState.WaitCode ->
                            if (controller.changingNumber) PhoneScreen(controller) else CodeScreen(s, controller)
                        is AuthState.WaitPassword -> PasswordScreen(s, controller)
                        is AuthState.Unsupported -> UnsupportedScreen(s, controller)
                        AuthState.Ready -> ReadyScreen(controller)
                    }
                }
            }
        }
    }
}
