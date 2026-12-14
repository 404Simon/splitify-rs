package com.splitify.app.ui.group.lists

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RemoveShoppingCart
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.components.AppSheet
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.AppTopBar
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.ConfirmDialog
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.ListRow
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.Pill
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.SectionHeader
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

private val ItemShape = RoundedCornerShape(16.dp)

@Composable
fun ShoppingListScreen(groupId: Long, listId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "shopping-list-$groupId-$listId") {
        ShoppingListViewModel(groupId, listId, it.shoppingListRepository, it.session)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showActivity by rememberSaveable { mutableStateOf(false) }
    var editingItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var doneExpanded by rememberSaveable { mutableStateOf(true) }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.message.filterNotNull().collectLatest { message ->
            vm.consumeMessage(message.id)
            val result = snackbar.showSnackbar(
                message = message.text,
                actionLabel = if (message.undo != null) "Undo" else null,
                withDismissAction = message.undo == null,
            )
            if (result == SnackbarResult.ActionPerformed && message.undo != null) {
                vm.undoDelete(message.undo)
            }
        }
    }

    val ready = !state.loading && !state.missing

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = state.name.ifEmpty { "Shopping list" },
                subtitle = state.subtitle.takeIf { ready },
                onBack = onBack,
                actions = {
                    SyncIndicator()
                    if (ready) {
                        ListMenu(
                            canDelete = state.canDelete,
                            onRename = { renaming = true },
                            onActivity = { showActivity = true },
                            onDelete = { confirmDelete = true },
                        )
                    }
                },
            )
        },
        bottomBar = { if (ready) QuickAddBar(onAdd = vm::quickAdd) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.missing -> EmptyState(
                icon = Icons.Outlined.RemoveShoppingCart,
                title = "List not found",
                message = "This list may have been deleted by someone in the group.",
                modifier = Modifier.padding(padding),
                action = {
                    PrimaryButton(text = "Back to lists", onClick = onBack, modifier = Modifier.width(220.dp))
                },
            )
            else -> ItemList(
                state = state,
                padding = padding,
                doneExpanded = doneExpanded,
                onToggleDone = { doneExpanded = !doneExpanded },
                onToggle = vm::toggle,
                onEdit = { editingItemId = it },
                onDelete = vm::deleteItem,
            )
        }
    }

    editingItemId?.let { id ->
        val item = remember(state, id) {
            state.openSections.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.id == id } }
                ?: state.done.firstOrNull { it.id == id }
        }
        if (item == null) {
            LaunchedEffect(id) { editingItemId = null }
        } else {
            EditItemSheet(
                item = item,
                categories = state.categories,
                onDismiss = { editingItemId = null },
                onSave = { name, quantity, category, onError ->
                    vm.updateItem(item.id, name, quantity, category) { error ->
                        if (error == null) editingItemId = null else onError(error)
                    }
                },
                onDelete = {
                    editingItemId = null
                    vm.deleteItem(item)
                },
            )
        }
    }

    if (renaming) {
        RenameSheet(
            current = state.name,
            onDismiss = { renaming = false },
            onSave = { name, onError ->
                vm.rename(name) { error -> if (error == null) renaming = false else onError(error) }
            },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete list?",
            message = "\"${state.name}\" and all its items will be removed for everyone in the group.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                vm.deleteList(onDeleted = onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (showActivity) {
        ActivitySheet(vm = vm, onDismiss = { showActivity = false })
    }
}

// ---------------------------------------------------------------------------
// Items
// ---------------------------------------------------------------------------

@Composable
private fun ItemList(
    state: ListDetailUi,
    padding: PaddingValues,
    doneExpanded: Boolean,
    onToggleDone: () -> Unit,
    onToggle: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (ItemUi) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PageGutter,
            end = PageGutter,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.totalItems == 0) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = Icons.Outlined.ShoppingCart,
                    title = "Nothing on the list yet",
                    message = "Type below to add the first item. Press enter to keep adding.",
                )
            }
            return@LazyColumn
        }

        state.openSections.forEach { section ->
            if (section.title != null) {
                item(key = section.key, contentType = "header") {
                    SectionHeader(
                        text = section.title,
                        modifier = Modifier
                            .animateItem()
                            .padding(start = 4.dp, top = 6.dp),
                    )
                }
            }
            itemRows(section.items, onToggle, onEdit, onDelete)
        }

        if (state.openSections.isEmpty()) {
            item(key = "all-done", contentType = "all-done") {
                AllDoneCard(Modifier.animateItem())
            }
        }

        if (state.done.isNotEmpty()) {
            item(key = "header-done", contentType = "done-header") {
                DoneHeader(
                    count = state.done.size,
                    expanded = doneExpanded,
                    onClick = onToggleDone,
                    modifier = Modifier.animateItem(),
                )
            }
            if (doneExpanded) itemRows(state.done, onToggle, onEdit, onDelete)
        }
    }
}

private fun LazyListScope.itemRows(
    items: List<ItemUi>,
    onToggle: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (ItemUi) -> Unit,
) {
    items(items, key = { it.key }, contentType = { "item" }) { item ->
        SwipeableItemRow(
            item = item,
            onToggle = onToggle,
            onEdit = onEdit,
            onDelete = onDelete,
            modifier = Modifier.animateItem(),
        )
    }
}

@Composable
private fun SwipeableItemRow(
    item: ItemUi,
    onToggle: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (ItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    // Deletion is local-first, so a dismissed row normally leaves the list at
    // once. If it is still here (delete failed), slide it back instead of
    // leaving an empty gap.
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            delay(1_000)
            dismissState.reset()
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { value -> if (value == SwipeToDismissBoxValue.EndToStart) onDelete(item) },
        backgroundContent = {
            val active = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(ItemShape)
                    .background(if (active) MaterialTheme.colorScheme.errorContainer else Color.Transparent)
                    .padding(end = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (active) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        },
    ) {
        ItemRow(item = item, onToggle = onToggle, onEdit = onEdit)
    }
}

@Composable
private fun ItemRow(item: ItemUi, onToggle: (Long) -> Unit, onEdit: (Long) -> Unit) {
    Surface(
        onClick = { onEdit(item.id) },
        shape = ItemShape,
        color = MaterialTheme.splitify.card,
        border = BorderStroke(1.dp, MaterialTheme.splitify.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 60.dp)
                .padding(start = 6.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundCheck(checked = item.done, onCheckedChange = { onToggle(item.id) })
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.doneBy != null) {
                    Text(
                        text = item.doneBy,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (item.quantity != null) {
                Spacer(Modifier.width(8.dp))
                Pill(
                    text = item.quantity,
                    // Long quantities must not squeeze the item name to nothing.
                    modifier = Modifier.widthIn(max = 120.dp),
                    container = if (item.done) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
                    content = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** Circle outline that fills emerald with a check mark. 48dp touch target. */
@Composable
private fun RoundCheck(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(if (checked) primary else Color.Transparent, label = "check-fill")
    val ring by animateColorAsState(if (checked) primary else MaterialTheme.colorScheme.outline, label = "check-ring")
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(fill)
                .border(2.dp, ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun DoneHeader(count: Int, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "done-chevron")
    SectionHeader(
        text = "Done ($count)",
        modifier = modifier
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 4.dp),
        action = {
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Hide done items" else "Show done items",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation),
            )
        },
    )
}

@Composable
private fun AllDoneCard(modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "All done",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "Everything on this list is checked off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Quick add
// ---------------------------------------------------------------------------

@Composable
private fun QuickAddBar(onAdd: (String, String) -> Boolean) {
    var name by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var showQuantity by rememberSaveable { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }

    val submit: () -> Unit = {
        if (onAdd(name, quantity)) {
            name = ""
            quantity = ""
            showQuantity = false
        }
        nameFocus.requestFocus()
    }

    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showQuantity) {
                TextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    placeholder = { Text("Qty") },
                    singleLine = true,
                    shape = CircleShape,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { nameFocus.requestFocus() }),
                    modifier = Modifier.width(84.dp),
                )
                Spacer(Modifier.width(8.dp))
            } else {
                IconButton(onClick = { showQuantity = true }) {
                    Icon(
                        Icons.Rounded.Tag,
                        contentDescription = "Add quantity",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Add item") },
                singleLine = true,
                shape = CircleShape,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(nameFocus),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = submit,
                enabled = name.isNotBlank(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Add item")
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Menus and sheets
// ---------------------------------------------------------------------------

@Composable
private fun ListMenu(
    canDelete: Boolean,
    onRename: () -> Unit,
    onActivity: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("Activity") },
                leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                onClick = {
                    open = false
                    onActivity()
                },
            )
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text("Delete list", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        open = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditItemSheet(
    item: ItemUi,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, quantity: String, category: String, onError: (String) -> Unit) -> Unit,
    onDelete: () -> Unit,
) {
    var name by rememberSaveable(item.id) { mutableStateOf(item.name) }
    var quantity by rememberSaveable(item.id) { mutableStateOf(item.quantity.orEmpty()) }
    var category by rememberSaveable(item.id) { mutableStateOf(item.category.orEmpty()) }
    var error by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    val save = { onSave(name, quantity, category) { error = it } }

    FormSheet(
        title = "Edit item",
        onDismiss = onDismiss,
        primaryLabel = "Save",
        onPrimary = save,
        primaryEnabled = name.isNotBlank(),
        error = error,
    ) {
        AppTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            label = "Item",
        )
        AppTextField(
            value = quantity,
            onValueChange = { quantity = it },
            label = "Quantity",
            placeholder = "e.g. 2, 500 g",
        )
        AppTextField(
            value = category,
            onValueChange = { category = it },
            label = "Category",
            placeholder = "e.g. Dairy",
            imeAction = ImeAction.Done,
            onImeAction = { if (name.isNotBlank()) save() },
        )
        if (categories.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { option ->
                    val selected = option.equals(category.trim(), ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { category = if (selected) "" else option },
                        label = { Text(option) },
                    )
                }
            }
        }
        TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.Start)) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Delete item", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun RenameSheet(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String, (String) -> Unit) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(current) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val save = { onSave(name) { error = it } }
    FormSheet(
        title = "Rename list",
        onDismiss = onDismiss,
        primaryLabel = "Save",
        onPrimary = save,
        primaryEnabled = name.isNotBlank() && name.trim() != current,
        error = error,
    ) {
        AppTextField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            label = "List name",
            imeAction = ImeAction.Done,
            onImeAction = { if (name.isNotBlank()) save() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivitySheet(vm: ShoppingListViewModel, onDismiss: () -> Unit) {
    val activity by vm.activity.collectAsStateWithLifecycle()
    AppSheet(onDismissRequest = onDismiss) {
        Text(
            "Activity",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp),
        )
        if (activity.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.History,
                title = "No activity yet",
                message = "Adding, checking and removing items shows up here.",
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp)) {
                items(activity, key = { it.key }, contentType = { "activity" }) { entry ->
                    ListRow(
                        title = entry.text,
                        subtitle = entry.time,
                        titleMaxLines = 2,
                        leading = { Avatar(name = entry.username, seed = entry.userId, size = 36.dp) },
                    )
                }
            }
        }
    }
}
