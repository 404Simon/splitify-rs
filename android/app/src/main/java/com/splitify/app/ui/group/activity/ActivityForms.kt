package com.splitify.app.ui.group.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.debts.DebtRepository
import com.splitify.app.data.groups.GroupRepository
import com.splitify.app.data.network.userMessage
import com.splitify.app.data.transactions.TransactionRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppSheet
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.AppTextField
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.ConfirmDialog
import com.splitify.app.ui.components.FormSheet
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.MoneyField
import com.splitify.app.ui.components.MoneyText
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PeopleSelector
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.components.RowDivider
import com.splitify.app.ui.components.SecondaryButton
import com.splitify.app.ui.components.SectionHeader
import com.splitify.app.ui.format.formatMoney
import com.splitify.app.ui.format.splitEvenly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val AmountPattern = Regex("""^\d+(\.\d{1,2})?$""")

// ---------------------------------------------------------------------------
// Shared mutations VM (expenses + payments), used by Overview and Activity.
// ---------------------------------------------------------------------------

@Immutable
data class FormPeople(
    val me: Long? = null,
    val everyone: List<PersonRef> = emptyList(),
    val others: List<PersonRef> = emptyList(),
)

@Immutable
data class FormOp(val saving: Boolean = false, val error: String? = null)

class ActivityFormsViewModel(
    private val groupId: Long,
    private val debts: DebtRepository,
    private val transactions: TransactionRepository,
    groups: GroupRepository,
    session: SessionManager,
) : ViewModel() {

    val people: StateFlow<FormPeople> = combine(
        groups.observeMembers(groupId),
        session.user.map { it?.id },
    ) { members, me ->
        val everyone = members.map { PersonRef(it.id, it.username) }
        FormPeople(me = me, everyone = everyone, others = everyone.filter { it.id != me })
    }.stateInUi(viewModelScope, FormPeople())

    private val _op = MutableStateFlow(FormOp())
    val op: StateFlow<FormOp> = _op.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    fun resetForm() {
        if (!_op.value.saving) _op.value = FormOp()
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun saveExpense(debtId: Long?, name: String, amount: String, memberIds: List<Long>, onDone: () -> Unit) {
        val trimmedName = name.trim()
        val trimmedAmount = amount.trim()
        val validation = when {
            trimmedName.isEmpty() -> "Enter a name."
            !AmountPattern.matches(trimmedAmount) -> "Enter a valid amount with up to 2 decimals."
            memberIds.isEmpty() -> "Select at least one member."
            else -> null
        }
        if (validation != null) {
            _op.value = FormOp(error = validation)
            return
        }
        if (_op.value.saving) return
        _op.value = FormOp(saving = true)
        viewModelScope.launch {
            val result = if (debtId != null) {
                debts.updateDebt(groupId, debtId, trimmedName, trimmedAmount, memberIds)
            } else {
                debts.createDebt(groupId, trimmedName, trimmedAmount, memberIds).map { }
            }
            finish(result, onDone)
        }
    }

    fun savePayment(transactionId: Long?, recipientId: Long?, amount: String, note: String, onDone: () -> Unit) {
        val trimmedAmount = amount.trim()
        val description = note.trim().ifEmpty { null }
        val validation = when {
            recipientId == null -> "Select a recipient."
            !AmountPattern.matches(trimmedAmount) -> "Enter a valid amount with up to 2 decimals."
            else -> null
        }
        if (validation != null || recipientId == null) {
            _op.value = FormOp(error = validation)
            return
        }
        if (_op.value.saving) return
        _op.value = FormOp(saving = true)
        viewModelScope.launch {
            val result = if (transactionId != null) {
                transactions.updateTransaction(groupId, transactionId, recipientId, trimmedAmount, description)
            } else {
                transactions.createTransaction(groupId, recipientId, trimmedAmount, description).map { }
            }
            finish(result, onDone)
        }
    }

    private fun finish(result: Result<Unit>, onDone: () -> Unit) {
        result
            .onSuccess {
                _op.value = FormOp()
                onDone()
            }
            .onFailure { _op.value = FormOp(error = it.userMessage()) }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch {
            debts.deleteDebt(groupId, id).onFailure { _actionError.value = it.userMessage() }
        }
    }

    fun deletePayment(id: Long) {
        viewModelScope.launch {
            transactions.deleteTransaction(groupId, id).onFailure { _actionError.value = it.userMessage() }
        }
    }
}

@Composable
internal fun activityFormsViewModel(groupId: Long): ActivityFormsViewModel =
    appViewModel(key = "activity-forms-$groupId") {
        ActivityFormsViewModel(groupId, it.debtRepository, it.transactionRepository, it.groupRepository, it.session)
    }

// ---------------------------------------------------------------------------
// Sheet state: which sheet/dialog is open. Saveable, lives in composition.
// ---------------------------------------------------------------------------

private const val NO_ID = Long.MIN_VALUE

private val ExpenseDraftSaver = Saver<ExpenseDraft?, ArrayList<Any>>(
    save = { draft ->
        draft?.let {
            arrayListOf(it.debtId ?: NO_ID, it.name, it.amount, it.memberIds?.toLongArray() ?: LongArray(0), it.memberIds != null)
        }
    },
    restore = { saved ->
        ExpenseDraft(
            debtId = (saved[0] as Long).takeIf { it != NO_ID },
            name = saved[1] as String,
            amount = saved[2] as String,
            memberIds = (saved[3] as LongArray).toList().takeIf { saved[4] as Boolean },
        )
    },
)

private val PaymentDraftSaver = Saver<PaymentDraft?, ArrayList<Any>>(
    save = { draft ->
        draft?.let { arrayListOf(it.transactionId ?: NO_ID, it.recipientId ?: NO_ID, it.amount, it.note) }
    },
    restore = { saved ->
        PaymentDraft(
            transactionId = (saved[0] as Long).takeIf { it != NO_ID },
            recipientId = (saved[1] as Long).takeIf { it != NO_ID },
            amount = saved[2] as String,
            note = saved[3] as String,
        )
    },
)

private val IdSetSaver = Saver<Set<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toSet() })

@Stable
internal class ActivitySheetsState(
    expense: MutableState<ExpenseDraft?>,
    payment: MutableState<PaymentDraft?>,
    detail: MutableState<String?>,
    delete: MutableState<String?>,
) {
    var expense by expense
    var payment by payment
    var detailKey by detail
    var deleteKey by delete

    fun openExpense(draft: ExpenseDraft = ExpenseDraft()) {
        expense = draft
    }

    fun openPayment(draft: PaymentDraft = PaymentDraft()) {
        payment = draft
    }

    fun openDetail(key: String) {
        detailKey = key
    }
}

@Composable
internal fun rememberActivitySheetsState(): ActivitySheetsState {
    val expense = rememberSaveable(stateSaver = ExpenseDraftSaver) { mutableStateOf<ExpenseDraft?>(null) }
    val payment = rememberSaveable(stateSaver = PaymentDraftSaver) { mutableStateOf<PaymentDraft?>(null) }
    val detail = rememberSaveable { mutableStateOf<String?>(null) }
    val delete = rememberSaveable { mutableStateOf<String?>(null) }
    return remember { ActivitySheetsState(expense, payment, detail, delete) }
}

/**
 * Renders whichever form, detail sheet or dialog [state] says is open.
 * [rows] is used to resolve the detail/delete target by key.
 */
@Composable
internal fun ActivitySheetsHost(groupId: Long, state: ActivitySheetsState, rows: List<ActivityRow>) {
    val vm = activityFormsViewModel(groupId)
    val people by vm.people.collectAsStateWithLifecycle()
    val op by vm.op.collectAsStateWithLifecycle()
    val actionError by vm.actionError.collectAsStateWithLifecycle()

    state.expense?.let { draft ->
        ExpenseSheet(
            draft = draft,
            people = people.everyone,
            op = op,
            onDismiss = {
                vm.resetForm()
                state.expense = null
            },
            onSave = { name, amount, ids ->
                vm.saveExpense(draft.debtId, name, amount, ids) { state.expense = null }
            },
        )
    }

    state.payment?.let { draft ->
        PaymentSheet(
            draft = draft,
            recipients = people.others,
            op = op,
            onDismiss = {
                vm.resetForm()
                state.payment = null
            },
            onSave = { recipient, amount, note ->
                vm.savePayment(draft.transactionId, recipient, amount, note) { state.payment = null }
            },
        )
    }

    state.detailKey?.let { key ->
        // A row that disappeared (deleted elsewhere) simply renders nothing.
        val row = rows.firstOrNull { it.key == key }
        if (row != null && row !is DayHeaderRow) {
            DetailSheet(
                row = row,
                onDismiss = { state.detailKey = null },
                onEdit = {
                    state.detailKey = null
                    vm.resetForm()
                    when (row) {
                        is ExpenseRow -> state.openExpense(row.draft)
                        is PaymentRow -> state.openPayment(row.draft)
                        is DayHeaderRow -> Unit
                    }
                },
                onDelete = {
                    state.detailKey = null
                    state.deleteKey = key
                },
            )
        }
    }

    state.deleteKey?.let { key ->
        when (val row = rows.firstOrNull { it.key == key }) {
            is ExpenseRow -> ConfirmDialog(
                title = "Delete expense?",
                message = "\"${row.title}\" will be removed for everyone in the group. This cannot be undone.",
                confirmLabel = "Delete",
                onConfirm = {
                    state.deleteKey = null
                    vm.deleteExpense(row.id)
                },
                onDismiss = { state.deleteKey = null },
            )
            is PaymentRow -> ConfirmDialog(
                title = "Delete payment?",
                message = "${row.payer.name} → ${row.recipient.name} (${row.amount.text}) will be removed. This cannot be undone.",
                confirmLabel = "Delete",
                onConfirm = {
                    state.deleteKey = null
                    vm.deletePayment(row.id)
                },
                onDismiss = { state.deleteKey = null },
            )
            else -> Unit
        }
    }

    actionError?.let { message ->
        AlertDialog(
            onDismissRequest = vm::clearActionError,
            title = { Text("Something went wrong") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = vm::clearActionError) { Text("OK") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
    }
}

// ---------------------------------------------------------------------------
// Forms
// ---------------------------------------------------------------------------

@Composable
internal fun ExpenseSheet(
    draft: ExpenseDraft,
    people: List<PersonRef>,
    op: FormOp,
    onDismiss: () -> Unit,
    onSave: (name: String, amount: String, memberIds: List<Long>) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(draft.name) }
    var amount by rememberSaveable { mutableStateOf(draft.amount) }
    var selected by rememberSaveable(stateSaver = IdSetSaver) {
        mutableStateOf(draft.memberIds?.toSet() ?: people.map { it.id }.toSet())
    }
    // New expenses default to everyone, even if members load after the sheet opened.
    var seeded by rememberSaveable { mutableStateOf(draft.memberIds != null || people.isNotEmpty()) }
    LaunchedEffect(people) {
        if (!seeded && people.isNotEmpty()) {
            selected = people.map { it.id }.toSet()
            seeded = true
        }
    }
    val each = remember(amount, selected.size) {
        splitEvenly(amount, selected.size)?.let(::formatMoney)
    }
    val submit = {
        onSave(name, amount, people.filter { it.id in selected }.map { it.id })
    }

    FormSheet(
        title = if (draft.debtId == null) "Add expense" else "Edit expense",
        onDismiss = onDismiss,
        primaryLabel = if (draft.debtId == null) "Add expense" else "Save changes",
        onPrimary = submit,
        primaryEnabled = name.isNotBlank() && amount.isNotBlank() && selected.isNotEmpty(),
        loading = op.saving,
        error = op.error,
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it },
            label = "What was it for?",
            placeholder = "Dinner, groceries, tickets…",
            leadingIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
            enabled = !op.saving,
        )
        MoneyField(value = amount, onValueChange = { amount = it }, imeAction = ImeAction.Done)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Split between",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val allSelected = people.isNotEmpty() && people.all { it.id in selected }
            TextButton(
                onClick = { selected = if (allSelected) emptySet() else people.map { it.id }.toSet() },
                enabled = !op.saving && people.isNotEmpty(),
            ) {
                Text(if (allSelected) "Clear" else "Select all")
            }
        }
        PeopleSelector(
            people = people,
            selected = selected,
            onToggle = { id -> if (!op.saving) selected = if (id in selected) selected - id else selected + id },
        )
        SplitPreview(each = each, count = selected.size)
    }
}

@Composable
private fun SplitPreview(each: String?, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when (count) {
                0 -> "Pick who shares this"
                1 -> "1 person pays"
                else -> "$count people pay"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.weight(1f),
        )
        if (each != null) {
            Text(
                text = "$each each",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
internal fun PaymentSheet(
    draft: PaymentDraft,
    recipients: List<PersonRef>,
    op: FormOp,
    onDismiss: () -> Unit,
    onSave: (recipientId: Long?, amount: String, note: String) -> Unit,
) {
    var recipient by rememberSaveable {
        mutableStateOf(draft.recipientId ?: recipients.singleOrNull()?.id)
    }
    var amount by rememberSaveable { mutableStateOf(draft.amount) }
    var note by rememberSaveable { mutableStateOf(draft.note) }

    FormSheet(
        title = if (draft.transactionId == null) "Record a payment" else "Edit payment",
        onDismiss = onDismiss,
        primaryLabel = if (draft.transactionId == null) "Record payment" else "Save changes",
        onPrimary = { onSave(recipient, amount, note) },
        primaryEnabled = recipient != null && amount.isNotBlank(),
        loading = op.saving,
        error = op.error,
    ) {
        Text(
            "Paid to",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (recipients.isEmpty()) {
            Text(
                "There are no other members to pay.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            PeopleSelector(
                people = recipients,
                selected = setOfNotNull(recipient),
                onToggle = { id -> if (!op.saving) recipient = id },
                singleSelect = true,
            )
        }
        MoneyField(value = amount, onValueChange = { amount = it })
        AppTextField(
            value = note,
            onValueChange = { note = it },
            label = "Note (optional)",
            placeholder = "e.g. Rent for March",
            imeAction = ImeAction.Done,
            enabled = !op.saving,
        )
    }
}

// ---------------------------------------------------------------------------
// Detail sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(row: ActivityRow, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PageGutter)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (row) {
                is ExpenseRow -> ExpenseDetail(row)
                is PaymentRow -> PaymentDetail(row)
                is DayHeaderRow -> Unit
            }
            val canManage = (row as? ExpenseRow)?.canManage ?: (row as? PaymentRow)?.canManage ?: false
            if (canManage) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Edit",
                        onClick = onEdit,
                        icon = Icons.Outlined.Edit,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete")
                    }
                }
            } else {
                Text(
                    text = if (row is ExpenseRow) {
                        "Only ${row.creatorLabel} can edit or delete this expense."
                    } else {
                        "Only the person who paid can edit or delete this payment."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DetailHeader(
    icon: @Composable () -> Unit,
    title: String,
    meta: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ExpenseDetail(row: ExpenseRow) {
    DetailHeader(
        icon = {
            IconTile(
                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                container = MaterialTheme.colorScheme.primaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = row.title,
        meta = listOf("Paid by ${row.creatorLabel}", row.dateLabel).filter { it.isNotEmpty() }.joinToString(" · "),
    )
    Column {
        MoneyText(row.total, style = MaterialTheme.typography.displaySmall)
        row.yourShare?.let { MoneyText(it, style = MaterialTheme.typography.titleSmall) }
    }
    if (row.shares.isNotEmpty()) {
        Column {
            SectionHeader("Split between ${row.shares.size}")
            AppCard(contentPadding = PaddingValues(0.dp)) {
                row.shares.forEachIndexed { index, share ->
                    if (index > 0) RowDivider(startInset = 64.dp)
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(name = share.person.name, seed = share.person.id, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (share.isYou) "${share.person.name} (you)" else share.person.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            share.amount,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentDetail(row: PaymentRow) {
    DetailHeader(
        icon = {
            IconTile(
                icon = Icons.Outlined.Payments,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                size = 48.dp,
                iconSize = 24.dp,
            )
        },
        title = row.title,
        meta = row.dateLabel.ifEmpty { "Payment" },
    )
    MoneyText(row.amount, style = MaterialTheme.typography.displaySmall)
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonColumn(row.payer, "Paid", Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PersonColumn(row.recipient, "Received", Modifier.weight(1f))
        }
    }
    row.note?.let { note ->
        Column {
            SectionHeader("Note")
            Text(note, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PersonColumn(person: PersonRef, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(name = person.name, seed = person.id, size = 44.dp)
        Spacer(Modifier.height(6.dp))
        Text(person.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
