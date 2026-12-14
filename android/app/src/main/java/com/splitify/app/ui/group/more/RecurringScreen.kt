package com.splitify.app.ui.group.more

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.ListRow
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.MoneyField
import com.splitify.app.ui.components.MoneyText
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PeopleSelector
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.components.Pill
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.RowDivider
import com.splitify.app.ui.components.SecondaryButton
import com.splitify.app.ui.components.SectionHeader
import com.splitify.app.ui.components.SegmentedChoice
import com.splitify.app.ui.components.SyncIndicator
import com.splitify.app.ui.format.formatDate
import com.splitify.app.ui.format.formatMoney
import com.splitify.app.ui.format.splitEvenly
import com.splitify.app.ui.theme.splitify
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun RecurringScreen(groupId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "recurring-$groupId") { c ->
        RecurringViewModel(
            groupId = groupId,
            repository = c.recurringDebtRepository,
            groupRepository = c.groupRepository,
            currentUserId = c.session.user.map { it?.id },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    // Transient UI state: which sheet/dialog is open.
    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                RecurringEvent.Saved -> {
                    formOpen = false
                    editingId = null
                }
                is RecurringEvent.Message -> launch { snackbar.showSnackbar(event.text) }
            }
        }
    }

    val openCreate = remember(vm) {
        {
            vm.clearFormError()
            editingId = null
            formOpen = true
        }
    }
    val openDetail = remember { { id: Long -> detailId = id } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Recurring",
                subtitle = state.subtitle,
                onBack = onBack,
                actions = { SyncIndicator() },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!state.loading) {
                ExtendedFloatingActionButton(
                    onClick = openCreate,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("New recurring") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                )
            }
        },
    ) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.active.isEmpty() && state.inactive.isEmpty() -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Outlined.EventRepeat,
                    title = "No recurring expenses",
                    message = "Rent, subscriptions, utilities: set them up once and Splitify adds them " +
                        "to the group automatically, daily, weekly, monthly or yearly.",
                    action = {
                        PrimaryButton(text = "New recurring expense", onClick = openCreate, icon = Icons.Rounded.Add)
                    },
                )
            }
            else -> RecurringList(
                active = state.active,
                inactive = state.inactive,
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                onOpen = openDetail,
            )
        }
    }

    val detail = detailId?.let(state::find)
    if (detailId != null && detail == null && !state.loading) {
        LaunchedEffect(Unit) { detailId = null }
    }
    if (detail != null) {
        RecurringDetailSheet(
            row = detail,
            ops = vm.ops,
            onDismiss = { detailId = null },
            onToggle = vm::toggle,
            onGenerate = vm::generate,
            onEdit = {
                vm.clearFormError()
                editingId = detail.id
                detailId = null
                formOpen = true
            },
            onDelete = { deleteId = detail.id },
        )
    }

    if (formOpen) {
        val editing = editingId?.let(state::find)
        RecurringFormSheet(
            // Keep the id even if the row is briefly missing (e.g. temp id remapped
            // by sync): falling back to "create" would save a duplicate.
            editingId = editingId,
            seed = editing?.seed,
            members = state.members,
            ops = vm.ops,
            onSave = vm::save,
            onDismiss = {
                formOpen = false
                editingId = null
            },
        )
    }

    deleteId?.let { id ->
        val name = state.find(id)?.name.orEmpty()
        ConfirmDialog(
            title = "Delete recurring expense?",
            message = "\"$name\" will stop repeating. Expenses it already created stay in the group. This cannot be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.delete(id)
                deleteId = null
                detailId = null
            },
            onDismiss = { deleteId = null },
        )
    }
}

@Composable
private fun RecurringList(
    active: List<RecurringRow>,
    inactive: List<RecurringRow>,
    contentPadding: PaddingValues,
    onOpen: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (active.isNotEmpty()) {
            item(key = "h-active", contentType = "header") { SectionHeader("Active") }
            items(active, key = { it.id }, contentType = { "row" }) { row ->
                RecurringCard(row, onOpen, Modifier.animateItem())
            }
        }
        if (inactive.isNotEmpty()) {
            item(key = "h-inactive", contentType = "header") {
                SectionHeader("Paused / ended", Modifier.padding(top = if (active.isEmpty()) 0.dp else 8.dp))
            }
            items(inactive, key = { it.id }, contentType = { "row" }) { row ->
                RecurringCard(row, onOpen, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun RecurringCard(row: RecurringRow, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    AppCard(
        modifier = modifier.fillMaxWidth(),
        onClick = { onOpen(row.id) },
        contentPadding = PaddingValues(0.dp),
    ) {
        ListRow(
            title = row.name,
            subtitle = row.subtitle,
            leading = { StatusTile(row.status) },
            trailing = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MoneyText(row.amount)
                    StatusPill(row.status)
                }
            },
        )
    }
}

@Composable
private fun StatusTile(status: RecurringStatus, size: Int = 40) {
    val active = status == RecurringStatus.Active
    IconTile(
        icon = Icons.Outlined.EventRepeat,
        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        container = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        size = size.dp,
        iconSize = (size / 2).dp,
    )
}

@Composable
private fun StatusPill(status: RecurringStatus) {
    when (status) {
        RecurringStatus.Active -> Pill(
            "Active",
            container = MaterialTheme.splitify.positiveContainer,
            content = MaterialTheme.splitify.positive,
        )
        RecurringStatus.Paused -> Pill(
            "Paused",
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RecurringStatus.Ended -> Pill(
            "Ended",
            container = MaterialTheme.splitify.warningContainer,
            content = MaterialTheme.splitify.warning,
        )
    }
}

// ---------------------------------------------------------------------------
// Detail sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringDetailSheet(
    row: RecurringRow,
    ops: StateFlow<RecurringOpState>,
    onDismiss: () -> Unit,
    onToggle: (Long) -> Unit,
    onGenerate: (Long) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    AppSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PageGutter)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusTile(row.status, size = 48)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        row.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Added by ${row.creatorName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(row.status)
            }

            Column {
                MoneyText(row.amount, style = MaterialTheme.typography.headlineLarge)
                Text(
                    "${row.perUnit} · ${row.splitLabel.lowercase()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AppCard(contentPadding = PaddingValues(0.dp)) {
                DetailLine("Repeats", row.frequencyLabel)
                RowDivider()
                DetailLine("Starts", row.startLabel)
                RowDivider()
                DetailLine("Ends", row.endLabel ?: "No end date")
                row.nextLabel?.let {
                    RowDivider()
                    DetailLine("Next expense", it)
                }
            }

            SectionHeader("Members")
            AppCard(contentPadding = PaddingValues(0.dp)) {
                if (row.shares.isEmpty()) {
                    MutedLine("No shares available yet.")
                } else {
                    row.shares.forEachIndexed { index, share ->
                        if (index > 0) RowDivider(startInset = 64.dp)
                        ListRow(
                            title = share.name,
                            leading = { Avatar(name = share.name, seed = share.userId, size = 36.dp) },
                            trailing = { MoneyText(share.share, style = MaterialTheme.typography.bodyLarge) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            SectionHeader("Recently generated")
            AppCard(contentPadding = PaddingValues(0.dp)) {
                if (row.instances.isEmpty()) {
                    MutedLine("No expenses generated yet.")
                } else {
                    row.instances.forEachIndexed { index, instance ->
                        if (index > 0) RowDivider()
                        ListRow(
                            title = instance.name,
                            subtitle = instance.date,
                            trailing = { MoneyText(instance.amount, style = MaterialTheme.typography.bodyLarge) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            if (row.canManage) {
                val opState by ops.collectAsStateWithLifecycle()
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(
                        text = if (row.isActive) "Pause" else "Resume",
                        onClick = { onToggle(row.id) },
                        icon = if (row.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        enabled = row.id !in opState.toggling,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Generate now",
                        onClick = { onGenerate(row.id) },
                        icon = Icons.Rounded.Bolt,
                        enabled = row.id !in opState.generating,
                        modifier = Modifier.weight(1f),
                    )
                }
                PrimaryButton(text = "Edit", onClick = onEdit, icon = Icons.Rounded.Edit)
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Text(
                    "Only ${row.creatorName} can change this schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MutedLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

// ---------------------------------------------------------------------------
// Create / edit form
// ---------------------------------------------------------------------------

private enum class PickerTarget { Start, End }

@Composable
private fun RecurringFormSheet(
    editingId: Long?,
    seed: RecurringFormSeed?,
    members: List<PersonRef>,
    ops: StateFlow<RecurringOpState>,
    onSave: (Long?, String, String, String, String?, String?, Boolean, List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    val opState by ops.collectAsStateWithLifecycle()
    val isEditing = editingId != null

    var name by rememberSaveable { mutableStateOf(seed?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(seed?.amount.orEmpty()) }
    var frequencyIndex by rememberSaveable {
        mutableStateOf(
            RecurringFrequencies.indexOfFirst { it.first == seed?.frequency }.takeIf { it >= 0 } ?: 2,
        )
    }
    var startIso by rememberSaveable { mutableStateOf(seed?.startDate ?: LocalDate.now().toString()) }
    var endIso by rememberSaveable { mutableStateOf(seed?.endDate) }
    var isActive by rememberSaveable { mutableStateOf(seed?.isActive ?: true) }
    var selected by rememberSaveable {
        mutableStateOf(ArrayList(seed?.memberIds?.takeIf { it.isNotEmpty() } ?: members.map { it.id }))
    }
    var picker by rememberSaveable { mutableStateOf<PickerTarget?>(null) }

    val eachShare = remember(amount, selected.size) {
        splitEvenly(amount, selected.size)?.let(::formatMoney)
    }

    FormSheet(
        title = if (isEditing) "Edit recurring expense" else "New recurring expense",
        onDismiss = onDismiss,
        primaryLabel = if (isEditing) "Save" else "Create",
        onPrimary = {
            onSave(
                editingId,
                name,
                amount,
                RecurringFrequencies[frequencyIndex].first,
                // Always sent so validation can check the end date; ignored by updates.
                startIso,
                endIso,
                isActive,
                selected.toList(),
            )
        },
        primaryEnabled = name.isNotBlank() && amount.isNotBlank() && selected.isNotEmpty(),
        loading = opState.saving,
        error = opState.formError,
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it },
            label = "What is it for?",
            placeholder = "Rent, Netflix, …",
        )
        MoneyField(value = amount, onValueChange = { amount = it })

        FieldLabel("Repeats")
        SegmentedChoice(
            options = RecurringFrequencies.map { it.second },
            selectedIndex = frequencyIndex,
            onSelect = { frequencyIndex = it },
            modifier = Modifier.fillMaxWidth(),
        )

        DateField(
            label = "Starts",
            value = formatDate(startIso) ?: startIso,
            enabled = !isEditing,
            supporting = if (isEditing) "The start date cannot be changed." else null,
            onClick = { picker = PickerTarget.Start },
        )
        DateField(
            label = "Ends",
            value = endIso?.let { formatDate(it) ?: it } ?: "No end date",
            enabled = true,
            onClick = { picker = PickerTarget.End },
            onClear = if (endIso != null) ({ endIso = null }) else null,
        )

        if (isEditing) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.splitify.card,
                border = BorderStroke(1.dp, MaterialTheme.splitify.cardBorder),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Active", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Paused schedules don't create expenses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldLabel("Split between", Modifier.weight(1f))
            if (eachShare != null) {
                Text(
                    "$eachShare each",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        PeopleSelector(
            people = members,
            selected = remember(selected) { selected.toSet() },
            onToggle = { id ->
                selected = ArrayList(if (id in selected) selected - id else selected + id)
            },
        )
    }

    when (picker) {
        PickerTarget.Start -> RecurringDatePicker(
            initialIso = startIso,
            afterIso = null,
            onPicked = { iso ->
                startIso = iso
                if (endIso != null && endIso!! <= iso) endIso = null
                picker = null
            },
            onClear = null,
            onDismiss = { picker = null },
        )
        PickerTarget.End -> RecurringDatePicker(
            initialIso = endIso,
            afterIso = startIso,
            onPicked = { iso ->
                endIso = iso
                picker = null
            },
            onClear = {
                endIso = null
                picker = null
            },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun DateField(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    supporting: String? = null,
    onClear: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.splitify.card,
            border = BorderStroke(1.dp, MaterialTheme.splitify.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if (onClear != null) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove end date")
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
        if (supporting != null) {
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

/** Material3 DatePicker works in UTC-midnight millis; convert at the edges only. */
private fun isoToUtcMillis(iso: String?): Long? =
    iso?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }

private fun utcMillisToIso(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringDatePicker(
    initialIso: String?,
    afterIso: String?,
    onPicked: (String) -> Unit,
    onClear: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val afterMillis = remember(afterIso) { isoToUtcMillis(afterIso) }
    val selectable = remember(afterMillis) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                afterMillis == null || utcTimeMillis > afterMillis
        }
    }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = isoToUtcMillis(initialIso),
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let { onPicked(utcMillisToIso(it)) } },
                enabled = pickerState.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = {
            Row {
                if (onClear != null) TextButton(onClick = onClear) { Text("No end date") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
