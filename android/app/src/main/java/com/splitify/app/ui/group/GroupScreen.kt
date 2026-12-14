package com.splitify.app.ui.group

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRail
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppTopBar
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.group.activity.ActivityTab
import com.splitify.app.ui.group.lists.ListsTab
import com.splitify.app.ui.group.more.MoreTab
import com.splitify.app.ui.group.overview.OverviewTab
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.flow.combine

@Immutable
data class GroupHeaderUi(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val name: String = "",
    val subtitle: String = "",
)

class GroupShellViewModel(groupId: Long, groups: GroupRepository) : ViewModel() {
    val header = combine(groups.observeGroup(groupId), groups.observeMembers(groupId), groups.isLoaded) { group, members, loaded ->
        when {
            group != null -> GroupHeaderUi(
                loading = false,
                name = group.name,
                subtitle = if (members.size == 1) "1 member" else "${members.size} members",
            )
            !loaded -> GroupHeaderUi(loading = true)
            else -> GroupHeaderUi(loading = false, missing = true)
        }
    }.stateInUi(viewModelScope, GroupHeaderUi())

    init {
        groups.refresh()
    }
}

private enum class GroupTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    Overview("Overview", Icons.Outlined.Home, Icons.Filled.Home),
    Activity("Activity", Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong),
    Lists("Lists", Icons.Outlined.ShoppingBag, Icons.Filled.ShoppingBag),
    More("More", Icons.Outlined.MoreHoriz, Icons.Filled.MoreHoriz),
}

/**
 * Group shell: top bar + bottom navigation. Each tab keeps its own saveable
 * state (scroll position etc.) and its ViewModel lives as long as this screen,
 * so switching tabs is instant and never re-reads data.
 */
@Composable
fun GroupScreen(
    groupId: Long,
    onBack: (() -> Unit)?,
    onOpenList: (Long) -> Unit,
    onOpenMembers: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenInvites: () -> Unit,
) {
    val vm = appViewModel(key = "group-shell-$groupId") { GroupShellViewModel(groupId, it.groupRepository) }
    val header by vm.header.collectAsStateWithLifecycle()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = GroupTab.entries[tabIndex]
    val stateHolder = rememberSaveableStateHolder()

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // Wide panes (unfolded foldable, tablet) get a side rail instead of a bottom bar.
    val useRail = maxWidth >= 600.dp
    val showNav = !header.loading && !header.missing
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = header.name.ifEmpty { " " },
                subtitle = header.subtitle.ifEmpty { null },
                onBack = onBack,
                actions = { SyncIndicator() },
            )
        },
        bottomBar = {
            if (showNav && !useRail) {
                NavigationBar(
                    containerColor = MaterialTheme.splitify.card,
                    tonalElevation = androidx.compose.ui.unit.Dp.Hairline,
                ) {
                    GroupTab.entries.forEach { item ->
                        val selected = item == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { tabIndex = item.ordinal },
                            icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                            label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        when {
            header.loading -> LoadingState(Modifier.padding(padding))
            header.missing -> Box(Modifier.padding(padding).fillMaxSize()) {
                EmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = "Group not available",
                    message = "This group isn't available offline yet, or you are no longer a member.",
                )
            }
            else -> Row(Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier.padding(top = padding.calculateTopPadding()),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        GroupTab.entries.forEach { item ->
                            val selected = item == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { tabIndex = item.ordinal },
                                icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                                label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                        }
                    }
                }
                // Tabs draw edge-to-edge under the bars and pad their own lists.
                val contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding(),
                )
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                stateHolder.SaveableStateProvider(tab.name) {
                    when (tab) {
                        GroupTab.Overview -> OverviewTab(
                            groupId = groupId,
                            contentPadding = contentPadding,
                            onSeeActivity = { tabIndex = GroupTab.Activity.ordinal },
                        )
                        GroupTab.Activity -> ActivityTab(groupId = groupId, contentPadding = contentPadding)
                        GroupTab.Lists -> ListsTab(groupId = groupId, contentPadding = contentPadding, onOpenList = onOpenList)
                        GroupTab.More -> MoreTab(
                            groupId = groupId,
                            contentPadding = contentPadding,
                            onOpenMembers = onOpenMembers,
                            onOpenRecurring = onOpenRecurring,
                            onOpenPlaces = onOpenPlaces,
                            onOpenInvites = onOpenInvites,
                        )
                    }
                }
                }
                }
            }
        }
    }
    }
}
