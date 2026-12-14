package com.splitify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.splitify.app.di.AppContainer
import com.splitify.app.ui.auth.AuthViewModel
import com.splitify.app.ui.auth.SessionState
import com.splitify.app.ui.common.LocalAppContainer
import com.splitify.app.ui.components.LocalOverlayHost
import com.splitify.app.ui.components.OverlayHost
import com.splitify.app.ui.components.OverlayHostState
import com.splitify.app.ui.navigation.AppNavHost
import com.splitify.app.ui.navigation.GroupsRoute
import com.splitify.app.ui.navigation.LoginRoute
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Root of the UI. Deliberately observes only the coarse session state
 * (checking / signed out / signed in) so nothing else — sync ticks, form
 * input on the auth screens — ever recomposes the navigation host.
 */
@Composable
fun AppRoot(container: AppContainer) {
    val overlayHost = remember { OverlayHostState() }
    CompositionLocalProvider(LocalAppContainer provides container, LocalOverlayHost provides overlayHost) {
        val authViewModel: AuthViewModel = viewModel(
            factory = AuthViewModel.factory(
                authRepository = container.authRepository,
                sessionManager = container.session,
                serverConfig = container.serverConfig,
            ),
        )
        val sessionKindFlow = remember(authViewModel) {
            authViewModel.uiState
                .map { state ->
                    when (state.session) {
                        SessionState.Checking -> SessionKind.Checking
                        SessionState.Unauthenticated -> SessionKind.SignedOut
                        is SessionState.Authenticated -> SessionKind.SignedIn
                    }
                }
                .distinctUntilChanged()
        }
        val sessionKind by sessionKindFlow.collectAsStateWithLifecycle(SessionKind.Checking)

        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (sessionKind == SessionKind.Checking) return@Box

            val navController = rememberNavController()
            val start: Any = remember { if (sessionKind == SessionKind.SignedIn) GroupsRoute else LoginRoute }

            LaunchedEffect(sessionKind) {
                val target: Any = if (sessionKind == SessionKind.SignedIn) GroupsRoute else LoginRoute
                val onAuthSide = navController.currentBackStackEntry?.destination?.route
                    ?.let { it.contains("LoginRoute") || it.contains("RegisterRoute") } ?: false
                val wantAuthSide = sessionKind == SessionKind.SignedOut
                if (onAuthSide != wantAuthSide) {
                    navController.navigate(target) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            AppNavHost(
                navController = navController,
                authViewModel = authViewModel,
                startDestination = start,
            )
            // Sheets and dialogs draw here, inside the activity window.
            OverlayHost(overlayHost)
        }
    }
}

private enum class SessionKind { Checking, SignedOut, SignedIn }
