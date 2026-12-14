package com.splitify.app.ui.group.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PrimaryButton

@Composable
fun ListsTab(groupId: Long, contentPadding: PaddingValues, onOpenList: (Long) -> Unit) {
    val vm = appViewModel(key = "lists-$groupId") { ListsViewModel(groupId, it.shoppingListRepository, it.session) }
    val state by vm.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        when {
            state.loading -> LoadingState()
            state.lists.isEmpty() -> EmptyState(
                icon = Icons.Outlined.ShoppingCart,
                title = "No shopping lists",
                message = "Make a list and everyone in the group can tick things off while shopping.",
                modifier = Modifier.padding(
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding(),
                ),
                action = {
                    PrimaryButton(
                        text = "Create a list",
                        onClick = { creating = true },
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.width(220.dp),
                    )
                },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.lists, key = { "list-${it.id}" }, contentType = { "list" }) { list ->
                    ListCard(list = list, onOpen = onOpenList, modifier = Modifier.animateItem())
                }
            }
        }

        if (state.lists.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New list") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = contentPadding.calculateBottomPadding() + 20.dp),
            )
        }
    }

    if (creating) {
        CreateListSheet(
            onDismiss = { creating = false },
            onCreate = { name, onError ->
                vm.createList(name) { id, error ->
                    if (error != null) {
                        onError(error)
                    } else {
                        creating = false
                        if (id != null) onOpenList(id)
                    }
                }
            },
        )
    }
}

@Composable
private fun ListCard(list: ListCardUi, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth(), onClick = { onOpen(list.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = list.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            if (list.complete) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "All done",
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = list.progressLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { list.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name = list.creatorName, seed = list.creatorId, size = 22.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = list.creatorLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreateListSheet(
    onDismiss: () -> Unit,
    onCreate: (String, (String) -> Unit) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // Guards against a double tap creating two lists before the sheet closes.
    var saving by remember { mutableStateOf(false) }
    val submit = {
        if (!saving) {
            saving = true
            onCreate(name) {
                error = it
                saving = false
            }
        }
    }
    FormSheet(
        title = "New list",
        onDismiss = onDismiss,
        primaryLabel = "Create list",
        onPrimary = submit,
        primaryEnabled = name.isNotBlank(),
        loading = saving,
        error = error,
    ) {
        AppTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            label = "List name",
            placeholder = "Weekly groceries",
            imeAction = ImeAction.Done,
            onImeAction = { if (name.isNotBlank()) submit() },
        )
    }
}
