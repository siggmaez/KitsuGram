package app.kitsugram.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kitsugram.core.auth.AuthState
import app.kitsugram.core.auth.CodeType
import app.kitsugram.core.auth.UnsupportedReason
import app.kitsugram.ui.i18n.LocalStrings
import app.kitsugram.ui.i18n.Strings

@Composable
private fun AuthColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
            Spacer(Modifier.height(8.dp))
            Text(
                LocalStrings.current.unofficialNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ErrorText(error: AuthError?, strings: Strings) {
    if (error == null) return
    val text = when (error) {
        AuthError.PhoneInvalid -> strings.errorPhoneInvalid
        AuthError.CodeInvalid -> strings.errorCodeInvalid
        AuthError.PasswordInvalid -> strings.errorPasswordInvalid
        is AuthError.Flood -> strings.errorFlood(error.seconds)
        is AuthError.Other -> strings.errorGeneric(error.message)
    }
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun LoadingScreen(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator()
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun PhoneScreen(controller: AuthController) {
    val s = LocalStrings.current
    var phone by rememberSaveable { mutableStateOf("") }
    AuthColumn {
        Text(s.phoneTitle, style = MaterialTheme.typography.headlineMedium)
        Text(s.phoneSubtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' || c == '(' || c == ')' }; controller.clearError() },
            label = { Text(s.phoneLabel) },
            singleLine = true,
            enabled = !controller.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { controller.submitPhone(phone) }),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(controller.error, s)
        Button(onClick = { controller.submitPhone(phone) }, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
            Text(s.next)
        }
    }
}

@Composable
fun CodeScreen(state: AuthState.WaitCode, controller: AuthController) {
    val s = LocalStrings.current
    var code by rememberSaveable { mutableStateOf("") }
    val info = when (state.codeType) {
        CodeType.TELEGRAM_APP -> s.codeSentTelegram(state.phoneNumber)
        CodeType.SMS -> s.codeSentSms(state.phoneNumber)
        CodeType.CALL -> s.codeSentCall(state.phoneNumber)
        CodeType.OTHER -> s.codeSentOther(state.phoneNumber)
    }
    AuthColumn {
        Text(s.codeTitle, style = MaterialTheme.typography.headlineMedium)
        Text(info, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        OutlinedTextField(
            value = code,
            onValueChange = {
                code = it.filter(Char::isDigit)
                controller.clearError()
                val length = state.codeLength
                if (length != null && code.length == length) controller.submitCode(code)
            },
            label = { Text(s.codeLabel) },
            singleLine = true,
            enabled = !controller.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { controller.submitCode(code) }),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(controller.error, s)
        Button(onClick = { controller.submitCode(code) }, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
            Text(s.next)
        }
        TextButton(onClick = { controller.startChangingNumber() }, enabled = !controller.busy) {
            Text(s.changeNumber)
        }
    }
}

@Composable
fun PasswordScreen(state: AuthState.WaitPassword, controller: AuthController) {
    val s = LocalStrings.current
    var password by remember { mutableStateOf("") }
    AuthColumn {
        Text(s.passwordTitle, style = MaterialTheme.typography.headlineMedium)
        Text(s.passwordSubtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; controller.clearError() },
            label = { Text(s.passwordLabel) },
            singleLine = true,
            enabled = !controller.busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { controller.submitPassword(password) }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.hint.isNotEmpty()) {
            Text(s.passwordHint(state.hint), style = MaterialTheme.typography.bodySmall)
        }
        ErrorText(controller.error, s)
        Button(onClick = { controller.submitPassword(password) }, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
            Text(s.next)
        }
    }
}

@Composable
fun UnsupportedScreen(state: AuthState.Unsupported, controller: AuthController) {
    val s = LocalStrings.current
    val text = when (state.reason) {
        UnsupportedReason.REGISTRATION -> s.unsupportedRegistration
        UnsupportedReason.EMAIL -> s.unsupportedEmail
        UnsupportedReason.OTHER -> s.unsupportedOther
    }
    AuthColumn {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = { controller.logOut() }, enabled = !controller.busy) { Text(s.logOut) }
    }
}

/** Placeholder until the chat list (stage 2). */
@Composable
fun ReadyScreen(controller: AuthController) {
    val s = LocalStrings.current
    AuthColumn {
        Text(s.readyTitle, style = MaterialTheme.typography.headlineMedium)
        Text(s.readyBody, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Button(onClick = { controller.logOut() }, enabled = !controller.busy) { Text(s.logOut) }
    }
}
