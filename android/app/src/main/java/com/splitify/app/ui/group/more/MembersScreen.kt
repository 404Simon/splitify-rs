package com.splitify.app.ui.group.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTopBar
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.Pill
import com.splitify.app.ui.components.RowDivider
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

@Immutable
private data class MemberUi(
    val id: Long,
    val name: String,
    val role: String,
    val isCreator: Boolean,
    val isYou: Boolean,
)

@Immutable
private data class MembersUiState(
    val loading: Boolean = true,
    val members: List<MemberUi> = emptyList(),
    val countLabel: String? = null,
)

private class MembersViewModel(
    groupId: Long,
    groupRepository: GroupRepository,
    session: SessionManager,
) : ViewModel() {

    val state: StateFlow<MembersUiState> = combine(
        groupRepository.observeMembers(groupId),
        session.user,
    ) { members, user ->
        val me = user?.id
        MembersUiState(
            loading = false,
            members = members.map { member ->
                MemberUi(
                    id = member.id,
                    name = member.username,
                    role = if (member.isCreator) "Group creator" else "Member",
                    isCreator = member.isCreator,
                    isYou = member.id == me,
                )
            },
            countLabel = if (members.size == 1) "1 person" else "${members.size} people",
        )
    }.stateInUi(viewModelScope, MembersUiState())
}

@Composable
fun MembersScreen(groupId: Long, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "members-$groupId") {
        MembersViewModel(groupId, it.groupRepository, it.session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Members",
                subtitle = state.countLabel,
                onBack = onBack,
                actions = { SyncIndicator() },
            )
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.members.isEmpty() -> EmptyState(
                icon = Icons.Outlined.Groups,
                title = "No members yet",
                message = "Invite someone with a link to get started.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 32.dp,
                ),
            ) {
                // Member lists are small; one card keeps the settings-like look.
                item(key = "members", contentType = "members") {
                    AppCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        state.members.forEachIndexed { index, member ->
                            if (index > 0) RowDivider(startInset = 74.dp)
                            MemberRow(member)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: MemberUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name = member.name, seed = member.id, size = 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (member.isYou) {
                    Pill(
                        text = "You",
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Text(
                text = member.role,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (member.isCreator) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Group creator",
                tint = MaterialTheme.splitify.warning,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
