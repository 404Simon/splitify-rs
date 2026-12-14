package com.splitify.app.ui.groups

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.AuthRepository
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.dto.GroupSummaryDto
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.data.invites.InviteRepository
import com.splitify.app.data.network.userMessage
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.format.initialOf
import com.splitify.app.ui.format.relativeDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class GroupRowUi(
    val id: Long,
    val name: String,
    val initial: String,
    val meta: String,
    val isAdmin: Boolean,
)

@Immutable
data class GroupsUiState(
    val isLoading: Boolean = true,
    val groups: List<GroupRowUi> = emptyList(),
)

@Immutable
data class AccountUi(val id: Long, val username: String)

/** Saving/error state for the two sheets; kept apart from the list flow. */
@Immutable
data class GroupsOpState(
    val creating: Boolean = false,
    val createError: String? = null,
    val joining: Boolean = false,
    val joinError: String? = null,
)

sealed interface GroupsEvent {
    data object Created : GroupsEvent

    data class Joined(val groupId: Long) : GroupsEvent
}

class GroupsViewModel(
    private val groupRepository: GroupRepository,
    private val inviteRepository: InviteRepository,
    private val authRepository: AuthRepository,
    session: SessionManager,
) : ViewModel() {

    val uiState: StateFlow<GroupsUiState> =
        combine(groupRepository.observeGroups(), groupRepository.isLoaded) { groups, loaded ->
            GroupsUiState(
                // The groups cache is decoded before the (much larger) group snapshots,
                // so show the list as soon as it is there instead of waiting for all.
                isLoading = !loaded && groups.isEmpty(),
                groups = groups
                    .sortedWith(
                        compareByDescending<GroupSummaryDto> { it.updatedAt }
                            .thenBy { it.name.lowercase() },
                    )
                    .map { it.toRow() },
            )
        }.stateInUi(viewModelScope, GroupsUiState())

    val account: StateFlow<AccountUi?> =
        session.user
            .map { user -> user?.let { AccountUi(it.id, it.username) } }
            .stateInUi(viewModelScope, session.user.value?.let { AccountUi(it.id, it.username) })

    private val _ops = MutableStateFlow(GroupsOpState())
    val ops: StateFlow<GroupsOpState> = _ops.asStateFlow()

    private val _events = Channel<GroupsEvent>(Channel.BUFFERED)
    val events: Flow<GroupsEvent> = _events.receiveAsFlow()

    init {
        groupRepository.refresh()
    }

    fun clearCreateError() = _ops.update { it.copy(createError = null) }

    fun clearJoinError() = _ops.update { it.copy(joinError = null) }

    fun createGroup(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _ops.update { it.copy(createError = "Enter a group name.") }
            return
        }
        if (_ops.value.creating) return
        _ops.update { it.copy(creating = true, createError = null) }
        viewModelScope.launch {
            groupRepository.createGroup(trimmed)
                .onSuccess {
                    _ops.update { it.copy(creating = false) }
                    _events.send(GroupsEvent.Created)
                }
                .onFailure { error ->
                    _ops.update { it.copy(creating = false, createError = error.userMessage()) }
                }
        }
    }

    fun joinGroup(input: String) {
        if (_ops.value.joining) return
        val uuid = inviteRepository.extractInviteUuid(input)
        if (uuid == null) {
            _ops.update { it.copy(joinError = "Enter a valid invite link or code.") }
            return
        }
        _ops.update { it.copy(joining = true, joinError = null) }
        viewModelScope.launch {
            inviteRepository.acceptInvite(uuid)
                .onSuccess { groupId ->
                    _ops.update { it.copy(joining = false) }
                    groupRepository.refresh()
                    _events.send(GroupsEvent.Joined(groupId))
                }
                .onFailure { error ->
                    _ops.update { it.copy(joining = false, joinError = error.userMessage()) }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.logout() }
    }
}

private fun GroupSummaryDto.toRow(): GroupRowUi {
    val members = if (memberCount == 1L) "1 member" else "$memberCount members"
    val activity = when (val updated = relativeDate(updatedAt)) {
        null -> null
        "Today" -> "active today"
        "Yesterday" -> "active yesterday"
        else -> "active $updated"
    }
    return GroupRowUi(
        id = id,
        name = name,
        initial = initialOf(name),
        meta = listOfNotNull(members, activity).joinToString(" · "),
        isAdmin = isAdmin,
    )
}
