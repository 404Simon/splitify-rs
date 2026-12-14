package com.splitify.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitify.app.data.sync.SyncStatus
import com.splitify.app.ui.common.LocalAppContainer
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.delay

@Immutable
private data class SyncPill(val kind: Kind, val label: String?) {
    enum class Kind { Synced, Syncing, Offline, Pending, Error }
}

/**
 * Compact sync state for top bars. It collects its own state, so sync ticks
 * recompose only this pill — never the screen around it.
 *
 * Tap to sync now.
 */
@Composable
fun SyncIndicator(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val status by container.syncManager.status.collectAsStateWithLifecycle()
    val pending by container.localStore.pendingCount.collectAsStateWithLifecycle()
    val online by container.connectivity.isOnline.collectAsStateWithLifecycle()

    // Short syncs (most of them) should not flicker the UI.
    var showSyncing by remember { mutableStateOf(false) }
    LaunchedEffect(status is SyncStatus.Syncing) {
        if (status is SyncStatus.Syncing) {
            delay(900)
            showSyncing = true
        } else {
            showSyncing = false
        }
    }

    val pill = when {
        !online -> SyncPill(SyncPill.Kind.Offline, if (pending > 0) "Offline · $pending" else "Offline")
        status is SyncStatus.Error -> SyncPill(SyncPill.Kind.Error, "Retry")
        showSyncing -> SyncPill(SyncPill.Kind.Syncing, null)
        pending > 0 -> SyncPill(SyncPill.Kind.Pending, "$pending pending")
        else -> SyncPill(SyncPill.Kind.Synced, null)
    }

    AnimatedContent(
        targetState = pill,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier,
        label = "sync",
    ) { target ->
        val (icon, tint, bg) = target.visuals()
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .clickable { container.syncManager.requestSync() }
                .padding(horizontal = if (target.label != null) 10.dp else 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (target.kind == SyncPill.Kind.Syncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = tint,
                )
            } else {
                Icon(icon, contentDescription = target.description(), tint = tint, modifier = Modifier.size(18.dp))
            }
            if (target.label != null) {
                Spacer(Modifier.width(6.dp))
                Text(target.label, style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
    }
}

private fun SyncPill.description(): String = when (kind) {
    SyncPill.Kind.Synced -> "All changes synced"
    SyncPill.Kind.Syncing -> "Syncing"
    SyncPill.Kind.Offline -> "Offline, showing saved data"
    SyncPill.Kind.Pending -> "Changes waiting to sync"
    SyncPill.Kind.Error -> "Sync failed, tap to retry"
}

@Composable
private fun SyncPill.visuals(): Triple<ImageVector, Color, Color> = when (kind) {
    SyncPill.Kind.Synced -> Triple(Icons.Outlined.CloudDone, MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent)
    SyncPill.Kind.Syncing -> Triple(Icons.Outlined.CloudSync, MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent)
    SyncPill.Kind.Offline -> Triple(Icons.Outlined.CloudOff, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
    SyncPill.Kind.Pending -> Triple(Icons.Outlined.CloudSync, MaterialTheme.splitify.warning, MaterialTheme.splitify.warningContainer)
    SyncPill.Kind.Error -> Triple(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer)
}
