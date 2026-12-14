package com.splitify.app.ui.group.more

import android.content.ClipData
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.invites.InviteRepository
import com.splitify.app.data.network.userMessage
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.AppTopBar
import com.splitify.app.ui.components.ConfirmDialog
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.Pill
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.SecondaryButton
import com.splitify.app.ui.components.SegmentedChoice
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.format.formatDate
import com.splitify.app.ui.theme.splitify
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Durations offered when creating an invite (the server accepts 1–30 days). */
private val InviteDurations = listOf(1L, 7L, 14L, 30L)
private const val DefaultDurationIndex = 1
private const val MaxInviteNameLength = 128

@Immutable
private data class InviteUi(
    val uuid: String,
    val title: String,
    val isReusable: Boolean,
    val expiresLabel: String,
    val isExpired: Boolean,
    val link: String?,
)

@Immutable
private data class InvitesUiState(
    val loading: Boolean = true,
    val invites: List<InviteUi> = emptyList(),
    val isCreator: Boolean = false,
    val countLabel: String? = null,
)

@Immutable
private data class CreateOp(val busy: Boolean = false, val error: String? = null)

/** Result of a successful creation; [link] is null when no server address is configured. */
@Immutable
private data class CreatedInvite(val link: String?)

private class InvitesViewModel(
    private val groupId: Long,
    private val repository: InviteRepository,
    session: SessionManager,
) : ViewModel() {

    val state: StateFlow<InvitesUiState> = combine(
        repository.observeInvites(groupId),
        repository.observeCreatorId(groupId),
        session.user,
    ) { invites, creatorId, user ->
        val today = LocalDate.now()
        InvitesUiState(
            loading = false,
            invites = invites
                .sortedBy { it.expirationDate }
                .map { invite ->
                    val expiry = runCatching { LocalDate.parse(invite.expirationDate.take(10)) }.getOrNull()
                    val expired = expiry != null && expiry.isBefore(today)
                    val date = formatDate(invite.expirationDate) ?: invite.expirationDate
                    InviteUi(
                        uuid = invite.uuid,
                        title = invite.name?.takeIf { it.isNotBlank() } ?: "Untitled invite",
                        isReusable = invite.isReusable,
                        expiresLabel = if (expired) "Expired $date" else "Expires $date",
                        isExpired = expired,
                        link = repository.inviteLink(invite.uuid),
                    )
                },
            // Unknown creator/user (cache not ready) is treated as allowed; the server enforces it anyway.
            isCreator = creatorId == null || user == null || creatorId == user.id,
            countLabel = when (invites.size) {
                0 -> null
                1 -> "1 active link"
                else -> "${invites.size} active links"
            },
        )
    }.stateInUi(viewModelScope, InvitesUiState())

    private val _createOp = MutableStateFlow(CreateOp())
    val createOp: StateFlow<CreateOp> = _createOp.asStateFlow()

    private val _created = MutableStateFlow<CreatedInvite?>(null)
    val created: StateFlow<CreatedInvite?> = _created.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun resetCreate() {
        if (!_createOp.value.busy) _createOp.value = CreateOp()
    }

    fun create(name: String, reusable: Boolean, durationDays: Long) {
        if (_createOp.value.busy) return
        val trimmed = name.trim()
        if (trimmed.length > MaxInviteNameLength) {
            _createOp.value = CreateOp(error = "Names are limited to $MaxInviteNameLength characters.")
            return
        }
        if (durationDays !in 1L..30L) {
            _createOp.value = CreateOp(error = "Duration must be between 1 and 30 days.")
            return
        }
        _createOp.value = CreateOp(busy = true)
        viewModelScope.launch {
            repository.createInvite(groupId, trimmed.ifEmpty { null }, reusable, durationDays)
                .onSuccess { uuid ->
                    _created.value = CreatedInvite(repository.inviteLink(uuid))
                    _createOp.value = CreateOp()
                }
                .onFailure { error ->
                    _createOp.update { CreateOp(error = error.userMessage()) }
                }
        }
    }

    fun dismissCreated() {
        _created.value = null
    }

    fun delete(uuid: String) {
        viewModelScope.launch {
            repository.deleteInvite(groupId, uuid)
                .onSuccess { _messages.send("Invite revoked") }
                .onFailure { _messages.send(it.userMessage()) }
        }
    }
}

@Composable
fun InvitesScreen(groupId: Long, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "invites-$groupId") {
        InvitesViewModel(groupId, it.inviteRepository, it.session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showCreate by rememberSaveable { mutableStateOf(false) }
    var deleteUuid by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    val copyLink: (String) -> Unit = remember(clipboard, scope) {
        { link ->
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Splitify invite", link)))
                snackbar.showSnackbar("Invite link copied")
            }
        }
    }
    val shareLink: (String) -> Unit = remember(context) { { link -> shareInvite(context, link) } }
    val openCreate = remember(viewModel) {
        {
            viewModel.resetCreate()
            showCreate = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Invites",
                subtitle = state.countLabel,
                onBack = onBack,
                actions = { SyncIndicator() },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!state.loading && state.isCreator) {
                ExtendedFloatingActionButton(
                    onClick = openCreate,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("New invite") },
                )
            }
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.invites.isEmpty() && !state.isCreator -> Box(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Outlined.Lock,
                    title = "Creator only",
                    message = "Only the group creator can create and revoke invite links.",
                )
            }
            state.invites.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Outlined.PersonAdd,
                    title = "No invite links yet",
                    message = "Create a link and share it with anyone you want in this group.",
                    action = {
                        PrimaryButton(text = "Create invite", onClick = openCreate, icon = Icons.Rounded.Add)
                    },
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.invites, key = { it.uuid }, contentType = { "invite" }) { invite ->
                    InviteCard(
                        invite = invite,
                        canRevoke = state.isCreator,
                        onCopy = copyLink,
                        onShare = shareLink,
                        onRevoke = { deleteUuid = invite.uuid },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (showCreate) {
        CreateInviteSheet(
            viewModel = viewModel,
            onDismiss = { showCreate = false },
        )
    }

    val created by viewModel.created.collectAsStateWithLifecycle()
    created?.let { result ->
        CreatedInviteSheet(
            link = result.link,
            onCopy = copyLink,
            onShare = shareLink,
            onDismiss = viewModel::dismissCreated,
        )
    }

    deleteUuid?.let { uuid ->
        val title = state.invites.firstOrNull { it.uuid == uuid }?.title ?: "this invite"
        ConfirmDialog(
            title = "Revoke invite?",
            message = "\"$title\" will stop working immediately.",
            confirmLabel = "Revoke",
            onConfirm = {
                deleteUuid = null
                viewModel.delete(uuid)
            },
            onDismiss = { deleteUuid = null },
        )
    }
}

@Composable
private fun InviteCard(
    invite: InviteUi,
    canRevoke: Boolean,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onRevoke: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                icon = Icons.Outlined.Link,
                tint = MaterialTheme.splitify.positive,
                container = MaterialTheme.splitify.positiveContainer,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = invite.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (invite.isReusable) {
                        Pill(
                            text = "Reusable",
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    } else {
                        Pill(text = "Single use")
                    }
                    Text(
                        text = invite.expiresLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (invite.isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (canRevoke) {
                InviteMenu(onRevoke = onRevoke)
            }
        }

        Spacer(Modifier.height(14.dp))
        val link = invite.link
        if (link == null) {
            Text(
                text = "No server address is configured, so this link cannot be built.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            LinkBox(link)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Copy link",
                    onClick = { onCopy(link) },
                    icon = Icons.Outlined.ContentCopy,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "Share",
                    onClick = { onShare(link) },
                    icon = Icons.Outlined.Share,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun InviteMenu(onRevoke: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Invite options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Revoke", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    expanded = false
                    onRevoke()
                },
            )
        }
    }
}

@Composable
private fun LinkBox(link: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = link,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CreateInviteSheet(viewModel: InvitesViewModel, onDismiss: () -> Unit) {
    val op by viewModel.createOp.collectAsStateWithLifecycle()
    val created by viewModel.created.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var reusable by rememberSaveable { mutableStateOf(false) }
    var durationIndex by rememberSaveable { mutableIntStateOf(DefaultDurationIndex) }

    // Close the form as soon as the invite exists; the result sheet takes over.
    LaunchedEffect(created) {
        if (created != null) onDismiss()
    }

    val submit = {
        viewModel.create(name, reusable, InviteDurations[durationIndex])
    }

    FormSheet(
        title = "New invite",
        onDismiss = { if (!op.busy) onDismiss() },
        primaryLabel = "Create link",
        onPrimary = submit,
        primaryEnabled = name.length <= MaxInviteNameLength,
        loading = op.busy,
        error = op.error,
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it },
            label = "Name (optional)",
            placeholder = "e.g. Flatmates",
            enabled = !op.busy,
            isError = name.length > MaxInviteNameLength,
            supportingText = if (name.length > MaxInviteNameLength) "Up to $MaxInviteNameLength characters" else null,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reusable", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "The link can be used more than once.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = reusable, onCheckedChange = { reusable = it }, enabled = !op.busy)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Valid for",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SegmentedChoice(
                options = InviteDurations.map { if (it == 1L) "1 day" else "$it days" },
                selectedIndex = durationIndex,
                onSelect = { durationIndex = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CreatedInviteSheet(
    link: String?,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    FormSheet(
        title = "Invite ready",
        onDismiss = onDismiss,
        primaryLabel = "Done",
        onPrimary = onDismiss,
    ) {
        if (link == null) {
            Text(
                text = "The invite was created, but no server address is configured to build its link.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = "Share this link with the people you want in the group.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinkBox(link)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Copy link",
                    onClick = { onCopy(link) },
                    icon = Icons.Outlined.ContentCopy,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "Share",
                    onClick = { onShare(link) },
                    icon = Icons.Outlined.Share,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun shareInvite(context: Context, link: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Join my group on Splitify")
        putExtra(Intent.EXTRA_TEXT, link)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Share invite"))
    } catch (_: ActivityNotFoundException) {
        // No share targets: nothing sensible to do beyond the copy action.
    }
}
