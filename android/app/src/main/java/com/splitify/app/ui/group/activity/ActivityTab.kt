package com.splitify.app.ui.group.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.debts.DebtRepository
import com.splitify.app.data.transactions.TransactionRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.EmptyState
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PrimaryButton
import com.splitify.app.ui.components.SegmentedChoice
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Immutable
data class ActivityUi(
    val loading: Boolean = true,
    val all: List<ActivityRow> = emptyList(),
    val expenses: List<ActivityRow> = emptyList(),
    val payments: List<ActivityRow> = emptyList(),
)

class ActivityViewModel(
    groupId: Long,
    debts: DebtRepository,
    transactions: TransactionRepository,
    session: SessionManager,
) : ViewModel() {
    val state = combine(
        debts.observeDebts(groupId),
        debts.observeShares(groupId),
        transactions.observeTransactions(groupId),
        session.user.map { it?.id },
    ) { debtList, shares, transactionList, me ->
        val rows = buildActivityRows(debtList, shares, transactionList, me)
        ActivityUi(
            loading = false,
            all = withDayHeaders(rows),
            expenses = withDayHeaders(rows.filter { it is ExpenseRow }),
            payments = withDayHeaders(rows.filter { it is PaymentRow }),
        )
    }.stateInUi(viewModelScope, ActivityUi())
}

private val Filters = listOf("All", "Expenses", "Payments")

@Composable
fun ActivityTab(groupId: Long, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "activity-$groupId") {
        ActivityViewModel(groupId, it.debtRepository, it.transactionRepository, it.session)
    }
    val ui by vm.state.collectAsStateWithLifecycle()
    val sheets = rememberActivitySheetsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        if (ui.loading) {
            LoadingState(Modifier.padding(contentPadding))
        } else {
            val rows = when (filter) {
                1 -> ui.expenses
                2 -> ui.payments
                else -> ui.all
            }
            ActivityList(
                rows = rows,
                filter = filter,
                onFilter = { filter = it },
                contentPadding = contentPadding,
                onOpen = sheets::openDetail,
                onAddExpense = { sheets.openExpense() },
                onAddPayment = { sheets.openPayment() },
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = contentPadding.calculateBottomPadding() + 20.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = { sheets.openPayment() },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Outlined.Payments, contentDescription = "Record a payment")
                }
                ExtendedFloatingActionButton(
                    onClick = { sheets.openExpense() },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Add expense") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                )
            }
        }
    }

    ActivitySheetsHost(groupId = groupId, state = sheets, rows = ui.all)
}

@Composable
private fun ActivityList(
    rows: List<ActivityRow>,
    filter: Int,
    onFilter: (Int) -> Unit,
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
    onAddExpense: () -> Unit,
    onAddPayment: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PageGutter,
            end = PageGutter,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "filter", contentType = "filter") {
            SegmentedChoice(
                options = Filters,
                selectedIndex = filter,
                onSelect = onFilter,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (rows.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                when (filter) {
                    2 -> EmptyState(
                        icon = Icons.Outlined.Payments,
                        title = "No payments yet",
                        message = "Record a payment whenever someone settles up, and balances update instantly.",
                        action = { PrimaryButton("Record a payment", onAddPayment, icon = Icons.Outlined.Payments) },
                    )
                    1 -> EmptyState(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "No expenses yet",
                        message = "Add an expense once and Splitify works out who owes what.",
                        action = { PrimaryButton("Add expense", onAddExpense, icon = Icons.Rounded.Add) },
                    )
                    else -> EmptyState(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "Nothing here yet",
                        message = "Expenses and payments in this group will show up here, newest first.",
                        action = { PrimaryButton("Add the first expense", onAddExpense, icon = Icons.Rounded.Add) },
                    )
                }
            }
        }
        items(
            items = rows,
            key = { it.key },
            contentType = { row ->
                when (row) {
                    is DayHeaderRow -> "header"
                    is ExpenseRow -> "expense"
                    is PaymentRow -> "payment"
                }
            },
        ) { row ->
            val itemModifier = Modifier.animateItem()
            when (row) {
                is DayHeaderRow -> DayHeader(row.label, itemModifier)
                is ExpenseRow -> ExpenseItem(row, onClick = { onOpen(row.key) }, modifier = itemModifier)
                is PaymentRow -> PaymentItem(row, onClick = { onOpen(row.key) }, modifier = itemModifier)
            }
        }
    }
}
