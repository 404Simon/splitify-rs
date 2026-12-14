package com.splitify.app.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.ConfirmDialog
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.Pill
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.theme.splitify
import kotlin.math.absoluteValue

private enum class GroupsSheet { None, Create, Join }

@Composable
fun GroupsScreen(onOpenGroup: (Long) -> Unit, selectedGroupId: Long? = null) {
    val viewModel = appViewModel { c ->
        GroupsViewModel(c.groupRepository, c.inviteRepository, c.authRepository, c.session)
    }
    var sheet by rememberSaveable { mutableStateOf(GroupsSheet.None) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    val openGroup by rememberUpdatedState(onOpenGroup)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            sheet = GroupsSheet.None
            if (event is GroupsEvent.Joined) openGroup(event.groupId)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openCreate = remember { { viewModel.clearCreateError(); sheet = GroupsSheet.Create } }
    val openJoin = remember { { viewModel.clearJoinError(); sheet = GroupsSheet.Join } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!state.isLoading && state.groups.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = openCreate,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("New group") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = padding.calculateTopPadding() + 12.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header", contentType = "header") {
                    GroupsHeader(
                        viewModel = viewModel,
                        onJoin = openJoin,
                        onSignOut = { confirmSignOut = true },
                    )
                }
                when {
                    state.isLoading -> item(key = "loading", contentType = "loading") {
                        LoadingState(Modifier.height(320.dp))
                    }
                    state.groups.isEmpty() -> item(key = "empty", contentType = "empty") {
                        EmptyState(
                            icon = Icons.Outlined.Groups,
                            title = "No groups yet",
                            message = "Create a group for a trip, a flat or a dinner club, or join one with an invite.",
                            action = {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PrimaryButton(text = "Create a group", onClick = openCreate, icon = Icons.Rounded.Add)
                                    TextButton(onClick = openJoin) {
                                        Text("Join with invite")
                                    }
                                }
                            },
                        )
                    }
                    else -> items(state.groups, key = { it.id }, contentType = { "group" }) { group ->
                        GroupRow(
                            group = group,
                            onOpenGroup = onOpenGroup,
                            selected = group.id == selectedGroupId,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
            // Keeps scrolled content from running under the status bar icons.
            Box(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }

    when (sheet) {
        GroupsSheet.Create -> CreateGroupSheet(viewModel, onDismiss = { sheet = GroupsSheet.None })
        GroupsSheet.Join -> JoinGroupSheet(viewModel, onDismiss = { sheet = GroupsSheet.None })
        GroupsSheet.None -> Unit
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = "Sign out?",
            message = "Changes that haven't synced yet will be lost.",
            confirmLabel = "Sign out",
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun GroupsHeader(
    viewModel: GroupsViewModel,
    onJoin: () -> Unit,
    onSignOut: () -> Unit,
) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = account?.let { "Hi, ${it.username}" } ?: "Welcome",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            SyncIndicator()
            Spacer(Modifier.width(4.dp))
            AccountMenu(account = account, onJoin = onJoin, onSignOut = onSignOut)
        }
        Text(
            text = "Your groups",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun AccountMenu(account: AccountUi?, onJoin: () -> Unit, onSignOut: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Avatar(name = account?.username ?: "?", seed = account?.id ?: 0L, size = 36.dp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (account != null) {
                Text(
                    text = account.username,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            DropdownMenuItem(
                text = { Text("Join with invite") },
                leadingIcon = { Icon(Icons.Rounded.GroupAdd, contentDescription = null) },
                onClick = {
                    expanded = false
                    onJoin()
                },
            )
            DropdownMenuItem(
                text = { Text("Sign out") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null) },
                onClick = {
                    expanded = false
                    onSignOut()
                },
            )
        }
    }
}

@Composable
private fun GroupRow(
    group: GroupRowUi,
    onOpenGroup: (Long) -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    AppCard(
        modifier = modifier.fillMaxWidth(),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.splitify.card,
        onClick = { onOpenGroup(group.id) },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Monogram(initial = group.initial, seed = group.id)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (group.isAdmin) {
                        Spacer(Modifier.width(8.dp))
                        Pill(
                            text = "Admin",
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = group.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Rounded-square tile with the group's initial, tinted from the avatar palette. */
@Composable
private fun Monogram(initial: String, seed: Long) {
    val palette = MaterialTheme.splitify.avatarPalette
    val color = palette[seed.hashCode().absoluteValue % palette.size]
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = initial, color = color, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

@Composable
private fun CreateGroupSheet(viewModel: GroupsViewModel, onDismiss: () -> Unit) {
    val ops by viewModel.ops.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    val submit = { viewModel.createGroup(name) }
    FormSheet(
        title = "New group",
        onDismiss = onDismiss,
        primaryLabel = "Create group",
        onPrimary = submit,
        primaryEnabled = name.isNotBlank(),
        loading = ops.creating,
        error = ops.createError,
    ) {
        Text(
            text = "Give it a name. You can invite people right after.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppTextField(
            value = name,
            onValueChange = { name = it },
            label = "Group name",
            placeholder = "Flat 3B, Lisbon trip…",
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
            onImeAction = { if (name.isNotBlank()) submit() },
            enabled = !ops.creating,
        )
    }
}

@Composable
private fun JoinGroupSheet(viewModel: GroupsViewModel, onDismiss: () -> Unit) {
    val ops by viewModel.ops.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val submit = { viewModel.joinGroup(input) }
    FormSheet(
        title = "Join a group",
        onDismiss = onDismiss,
        primaryLabel = "Join",
        onPrimary = submit,
        primaryEnabled = input.isNotBlank(),
        loading = ops.joining,
        error = ops.joinError,
    ) {
        Text(
            text = "Paste the invite link or code someone shared with you.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppTextField(
            value = input,
            onValueChange = { input = it },
            label = "Invite link or code",
            leadingIcon = Icons.Rounded.Link,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
            onImeAction = { if (input.isNotBlank()) submit() },
            enabled = !ops.joining,
        )
    }
}
