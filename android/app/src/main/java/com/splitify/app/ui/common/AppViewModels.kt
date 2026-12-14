package com.splitify.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.splitify.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** The app's dependency container, provided once at the root. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}

/**
 * Creates (or retrieves) a ViewModel scoped to the current navigation entry,
 * built from the [AppContainer]. Use [key] when one entry hosts several
 * instances of the same class (e.g. per group id).
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key) { create(container) }
}

/**
 * The one way UI state leaves a ViewModel:
 *
 * - all mapping (sorting, BigDecimal maths, string formatting) runs on
 *   [Dispatchers.Default], never on the main thread;
 * - identical consecutive values are dropped, so Compose is only notified when
 *   something visible actually changed;
 * - upstream work stops 5 s after the screen leaves (config changes survive).
 */
fun <T> Flow<T>.stateInUi(scope: CoroutineScope, initial: T): StateFlow<T> =
    distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), initial)
