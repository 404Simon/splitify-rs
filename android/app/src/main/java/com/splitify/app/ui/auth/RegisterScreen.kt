package com.splitify.app.ui.auth

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.FormError
import com.splitify.app.ui.components.PrimaryButton

@Composable
fun RegisterScreen(viewModel: AuthViewModel, onNavigateToLogin: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.clearError() }

    val busy = state.isSubmitting
    val canSubmit = username.isNotBlank() &&
        password.isNotBlank() &&
        confirm.isNotBlank() &&
        state.serverUrl.isNotBlank()
    val submit = {
        if (canSubmit && !busy) {
            focusManager.clearFocus()
            viewModel.register(username, email, password, confirm)
        }
    }
    val next = { focusManager.moveFocus(FocusDirection.Down); Unit }

    AuthLayout(
        title = "Create your account",
        subtitle = "Shared expenses, balances and plans in one place.",
        footerPrompt = "Already have an account?",
        footerAction = "Sign in",
        onFooterAction = onNavigateToLogin,
        footerEnabled = !busy,
    ) {
        AppTextField(
            value = state.serverUrl,
            onValueChange = viewModel::setServerUrl,
            label = "Server",
            placeholder = "https://splitify.example.com",
            leadingIcon = Icons.Outlined.Dns,
            keyboardType = KeyboardType.Uri,
            onImeAction = next,
            enabled = !busy,
        )
        AppTextField(
            value = username,
            onValueChange = { username = it },
            label = "Username",
            leadingIcon = Icons.Outlined.Person,
            capitalization = KeyboardCapitalization.None,
            supportingText = "3–50 characters: letters, numbers, _ or -",
            onImeAction = next,
            enabled = !busy,
        )
        AppTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email (optional)",
            leadingIcon = Icons.Outlined.Email,
            keyboardType = KeyboardType.Email,
            onImeAction = next,
            enabled = !busy,
        )
        AppTextField(
            value = password,
            onValueChange = { password = it },
            label = "Password",
            leadingIcon = Icons.Outlined.Lock,
            isPassword = true,
            supportingText = "At least 8 characters",
            onImeAction = next,
            enabled = !busy,
        )
        AppTextField(
            value = confirm,
            onValueChange = { confirm = it },
            label = "Confirm password",
            leadingIcon = Icons.Outlined.Lock,
            isPassword = true,
            isError = confirm.isNotEmpty() && password.isNotEmpty() && !password.startsWith(confirm),
            imeAction = ImeAction.Done,
            onImeAction = submit,
            enabled = !busy,
        )
        FormError(state.error)
        PrimaryButton(
            text = "Create account",
            onClick = submit,
            enabled = canSubmit,
            loading = busy,
        )
    }
}
