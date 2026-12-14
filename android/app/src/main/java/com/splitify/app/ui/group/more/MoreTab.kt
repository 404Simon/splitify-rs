package com.splitify.app.ui.group.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.data.maps.MapMarkerRepository
import com.splitify.app.data.recurring.RecurringDebtRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AvatarStack
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.ListRow
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.components.RowDivider
import com.splitify.app.ui.format.formatDate
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

@Immutable
private data class MoreUiState(
    val people: List<PersonRef> = emptyList(),
    val membersLabel: String = "",
    val createdLabel: String? = null,
    val membersSubtitle: String = "",
    val recurringSubtitle: String = "",
    val placesSubtitle: String = "",
)

private class MoreViewModel(
    groupId: Long,
    groupRepository: GroupRepository,
    recurringDebtRepository: RecurringDebtRepository,
    mapMarkerRepository: MapMarkerRepository,
) : ViewModel() {

    val state: StateFlow<MoreUiState> = combine(
        groupRepository.observeGroup(groupId),
        groupRepository.observeMembers(groupId),
        recurringDebtRepository.observeDebts(groupId),
        mapMarkerRepository.observeMarkers(groupId),
    ) { group, members, recurring, markers ->
        val memberCount = members.size
        val active = recurring.count { it.isActive }
        MoreUiState(
            people = members.map { PersonRef(it.id, it.username) },
            membersLabel = if (memberCount == 1) "1 member" else "$memberCount members",
            createdLabel = formatDate(group?.createdAt)?.let { "Created $it" },
            membersSubtitle = if (memberCount == 1) "1 person" else "$memberCount people",
            recurringSubtitle = when {
                recurring.isEmpty() -> "None set up yet"
                else -> "$active active"
            },
            placesSubtitle = "${markers.size} saved",
        )
    }.stateInUi(viewModelScope, MoreUiState())
}

@Composable
fun MoreTab(groupId: Long, contentPadding: PaddingValues, onOpenMembers: () -> Unit, onOpenRecurring: () -> Unit, onOpenPlaces: () -> Unit, onOpenInvites: () -> Unit) {
    val viewModel = appViewModel(key = "more-$groupId") {
        MoreViewModel(groupId, it.groupRepository, it.recurringDebtRepository, it.mapMarkerRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PageGutter,
            end = PageGutter,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", contentType = "header") {
            GroupHeaderCard(
                people = state.people,
                membersLabel = state.membersLabel,
                createdLabel = state.createdLabel,
            )
        }
        item(key = "menu", contentType = "menu") {
            AppCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                val scheme = MaterialTheme.colorScheme
                val extra = MaterialTheme.splitify
                MoreRow(
                    title = "Members",
                    subtitle = state.membersSubtitle,
                    icon = Icons.Outlined.Groups,
                    tint = scheme.primary,
                    container = scheme.primaryContainer,
                    onClick = onOpenMembers,
                )
                RowDivider(startInset = 72.dp)
                MoreRow(
                    title = "Recurring",
                    subtitle = state.recurringSubtitle,
                    icon = Icons.Outlined.EventRepeat,
                    tint = scheme.tertiary,
                    container = scheme.tertiaryContainer,
                    onClick = onOpenRecurring,
                )
                RowDivider(startInset = 72.dp)
                MoreRow(
                    title = "Places",
                    subtitle = state.placesSubtitle,
                    icon = Icons.Outlined.Place,
                    tint = extra.warning,
                    container = extra.warningContainer,
                    onClick = onOpenPlaces,
                )
                RowDivider(startInset = 72.dp)
                MoreRow(
                    title = "Invites",
                    subtitle = "Invite people with a link",
                    icon = Icons.Outlined.PersonAdd,
                    tint = extra.positive,
                    container = extra.positiveContainer,
                    onClick = onOpenInvites,
                )
            }
        }
    }
}

@Composable
private fun GroupHeaderCard(
    people: List<PersonRef>,
    membersLabel: String,
    createdLabel: String?,
) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (people.isNotEmpty()) {
                AvatarStack(people = people, size = 36.dp, max = 5)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = membersLabel,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (createdLabel != null) {
                    Text(
                        text = createdLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        onClick = onClick,
        leading = { IconTile(icon = icon, tint = tint, container = container) },
        trailing = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
