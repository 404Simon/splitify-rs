package com.splitify.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * In-window sheets and dialogs.
 *
 * Material's ModalBottomSheet / AlertDialog each create a separate OS window.
 * Profiling showed that costs 15–25 ms of window-manager IPC per open/close
 * (addWindow, removeInputChannel, relayout, an extra first draw) — the main
 * source of "laggy" taps. These overlays render inside the activity window
 * instead, via one [OverlayHost] placed above the NavHost.
 */

@Stable
class OverlayEntry internal constructor(val id: Long) {
    internal var kind by mutableStateOf(Kind.Sheet)
    internal var content: @Composable ColumnScope.() -> Unit by mutableStateOf({})
    internal var onDismissRequest: () -> Unit by mutableStateOf({})
    internal var dismissible by mutableStateOf(true)
    internal val visible = MutableTransitionState(false).apply { targetState = true }

    enum class Kind { Sheet, Dialog }
}

@Stable
class OverlayHostState {
    internal val entries = mutableStateListOf<OverlayEntry>()
    private var nextId = 0L
    internal fun newEntry() = OverlayEntry(nextId++)
}

val LocalOverlayHost = staticCompositionLocalOf<OverlayHostState> {
    error("OverlayHost not installed")
}

@Composable
private fun Overlay(
    kind: OverlayEntry.Kind,
    onDismissRequest: () -> Unit,
    dismissible: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalOverlayHost.current
    val entry = remember { host.newEntry() }
    SideEffect {
        entry.kind = kind
        entry.content = content
        entry.onDismissRequest = onDismissRequest
        entry.dismissible = dismissible
    }
    DisposableEffect(entry) {
        entry.kind = kind
        entry.content = content
        entry.onDismissRequest = onDismissRequest
        entry.dismissible = dismissible
        host.entries.add(entry)
        // Keep it around for the exit animation; the host removes it after.
        onDispose { entry.visible.targetState = false }
    }
}

/**
 * Bottom sheet rendered in the activity window. Show it by composing it,
 * hide it by not composing it. [onDismissRequest] fires on scrim tap, back
 * or swipe-down (only while [dismissible]).
 */
@Composable
fun AppSheet(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = Overlay(OverlayEntry.Kind.Sheet, onDismissRequest, dismissible, content)

/** Centered dialog card rendered in the activity window. */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = Overlay(OverlayEntry.Kind.Dialog, onDismissRequest, true, content)

/**
 * Install once, as the last child of a full-size Box above the app content.
 */
@Composable
fun OverlayHost(state: OverlayHostState) {
    val saveable = rememberSaveableStateHolder()
    state.entries.forEach { entry ->
        androidx.compose.runtime.key(entry.id) {
            // Remove once the exit animation has finished.
            LaunchedEffect(entry.visible.isIdle, entry.visible.currentState) {
                if (entry.visible.isIdle && !entry.visible.currentState && !entry.visible.targetState) {
                    state.entries.remove(entry)
                    saveable.removeState(entry.id)
                }
            }
            saveable.SaveableStateProvider(entry.id) {
                OverlayFrame(entry)
            }
        }
    }
}

@Composable
private fun OverlayFrame(entry: OverlayEntry) {
    val closing = !entry.visible.targetState
    BackHandler(enabled = !closing) { if (entry.dismissible) entry.onDismissRequest() }
    Box(Modifier.fillMaxSize()) {
        // Scrim
        AnimatedVisibility(
            visibleState = entry.visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !closing,
                    ) { if (entry.dismissible) entry.onDismissRequest() },
            )
        }
        when (entry.kind) {
            OverlayEntry.Kind.Sheet -> SheetSurface(entry)
            OverlayEntry.Kind.Dialog -> DialogSurface(entry)
        }
    }
}

@Composable
private fun BoxScope.SheetSurface(entry: OverlayEntry) {
    val dragOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visibleState = entry.visible,
        enter = slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(200)) { it },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .statusBarsPadding()
            .padding(top = 24.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .graphicsLayer { translationY = dragOffset.value }
                // Swallow taps so they don't reach the scrim.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
                // Drag handle: swipe down to dismiss.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
                            },
                            onDragStopped = { velocity ->
                                if (entry.dismissible && (dragOffset.value > 160f || velocity > 1800f)) {
                                    entry.onDismissRequest()
                                } else {
                                    dragOffset.animateTo(0f)
                                }
                            },
                        )
                        .padding(top = 10.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    )
                }
                entry.content(this)
            }
        }
    }
}

@Composable
private fun BoxScope.DialogSurface(entry: OverlayEntry) {
    AnimatedVisibility(
        visibleState = entry.visible,
        enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.92f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = 32.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(Modifier.padding(start = 24.dp, end = 12.dp, top = 22.dp, bottom = 10.dp)) {
                entry.content(this)
            }
        }
    }
}

/** Title + message + actions layout for [AppDialog]. */
@Composable
fun ColumnScope.DialogBody(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean,
) {
    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(end = 12.dp))
    Spacer(Modifier.height(10.dp))
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 12.dp),
    )
    Spacer(Modifier.height(14.dp))
    Row(Modifier.align(Alignment.End)) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        TextButton(onClick = onConfirm) {
            Text(
                confirmLabel,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }
}
