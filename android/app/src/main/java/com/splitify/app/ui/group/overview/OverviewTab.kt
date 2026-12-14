package com.splitify.app.ui.group.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.splitify.app.data.auth.SessionManager
import com.splitify.app.data.debts.DebtRepository
import com.splitify.app.data.dto.UserBalanceDto
import com.splitify.app.data.transactions.TransactionRepository
import com.splitify.app.ui.common.appViewModel
import com.splitify.app.ui.common.stateInUi
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.Avatar
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.ListRow
import com.splitify.app.ui.components.LoadingState
import com.splitify.app.ui.components.Money
import com.splitify.app.ui.components.MoneyText
import com.splitify.app.ui.components.PageGutter
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.components.RowDivider
import com.splitify.app.ui.components.SectionHeader
import com.splitify.app.ui.components.Tone
import com.splitify.app.ui.format.formatMoney
import com.splitify.app.ui.group.activity.ActivityRow
import com.splitify.app.ui.group.activity.ActivitySheetsHost
import com.splitify.app.ui.group.activity.DayHeaderRow
import com.splitify.app.ui.group.activity.ExpenseDraft
import com.splitify.app.ui.group.activity.ExpenseItem
import com.splitify.app.ui.group.activity.PaymentDraft
import com.splitify.app.ui.group.activity.PaymentItem
import com.splitify.app.ui.group.activity.PaymentRow
import com.splitify.app.ui.group.activity.ExpenseRow
import com.splitify.app.ui.group.activity.buildActivityRows
import com.splitify.app.ui.group.activity.rememberActivitySheetsState
import com.splitify.app.ui.theme.splitify
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** One of your relationships: who owes whom, and the prefilled settle-up if you owe. */
@Immutable
data class RelationLine(
    val key: String,
    val person: PersonRef,
    val text: String,
    val money: Money,
    val settle: PaymentDraft?,
)

/** Another member's overall position in the group. */
@Immutable
data class MemberNetLine(
    val person: PersonRef,
    val status: String,
    val money: Money,
)

@Immutable
data class OverviewUi(
    val loading: Boolean = true,
    val balance: Money = Money("", Tone.Neutral),
    val sentence: String = "",
    val settleDraft: PaymentDraft = PaymentDraft(),
    val canSettle: Boolean = false,
    val relations: List<RelationLine> = emptyList(),
    val members: List<MemberNetLine> = emptyList(),
    val recent: List<ActivityRow> = emptyList(),
)

class OverviewViewModel(
    groupId: Long,
    debts: DebtRepository,
    transactions: TransactionRepository,
    session: SessionManager,
) : ViewModel() {

    private val me = session.user.map { it?.id }

    private val recent = combine(
        debts.observeDebts(groupId),
        debts.observeShares(groupId),
        transactions.observeTransactions(groupId),
        me,
    ) { debtList, shares, transactionList, myId ->
        buildActivityRows(debtList, shares, transactionList, myId, limit = RecentCount)
    }

    val state = combine(transactions.observeBalances(groupId), me, recent) { balances, myId, recentRows ->
        toUi(balances, myId, recentRows)
    }.stateInUi(viewModelScope, OverviewUi())

    private fun toUi(balances: List<UserBalanceDto>, myId: Long?, recentRows: List<ActivityRow>): OverviewUi {
        val mine = balances.firstOrNull { it.userId == myId }
        val (balance, sentence) = when (mine?.netType) {
            "Positive" -> Money(formatMoney(mine.netAmount), Tone.Positive) to "You are owed overall"
            "Negative" -> Money(formatMoney(mine.netAmount), Tone.Negative) to "You owe overall"
            else -> Money(formatMoney("0"), Tone.Neutral) to "You're all settled up"
        }
        val relations = mine?.relationships.orEmpty().map { rel ->
            val person = PersonRef(rel.otherUserId, rel.otherUsername)
            if (rel.relationshipType == "Owes") {
                RelationLine(
                    key = "r-${rel.otherUserId}",
                    person = person,
                    text = "You owe ${rel.otherUsername}",
                    money = Money(formatMoney(rel.amount), Tone.Negative),
                    settle = PaymentDraft(recipientId = rel.otherUserId, amount = rel.amount),
                )
            } else {
                RelationLine(
                    key = "r-${rel.otherUserId}",
                    person = person,
                    text = "${rel.otherUsername} owes you",
                    money = Money(formatMoney(rel.amount), Tone.Positive),
                    settle = null,
                )
            }
        }
        val owed = relations.mapNotNull { it.settle }
        val members = balances
            .filter { it.userId != myId }
            .sortedBy { it.username.lowercase() }
            .map { balance ->
                val person = PersonRef(balance.userId, balance.username)
                when (balance.netType) {
                    "Positive" -> MemberNetLine(person, "Gets back", Money(formatMoney(balance.netAmount, showPlus = true), Tone.Positive))
                    "Negative" -> MemberNetLine(person, "Owes", Money(formatMoney("-${balance.netAmount}"), Tone.Negative))
                    else -> MemberNetLine(person, "Settled up", Money(formatMoney("0"), Tone.Neutral))
                }
            }
        return OverviewUi(
            loading = false,
            balance = balance,
            sentence = sentence,
            settleDraft = owed.singleOrNull() ?: PaymentDraft(),
            canSettle = members.isNotEmpty(),
            relations = relations,
            members = members,
            recent = recentRows,
        )
    }

    private companion object {
        const val RecentCount = 3
    }
}

@Composable
fun OverviewTab(groupId: Long, contentPadding: PaddingValues, onSeeActivity: () -> Unit) {
    val vm = appViewModel(key = "overview-$groupId") {
        OverviewViewModel(groupId, it.debtRepository, it.transactionRepository, it.session)
    }
    val ui by vm.state.collectAsStateWithLifecycle()
    val sheets = rememberActivitySheetsState()

    if (ui.loading) {
        LoadingState(Modifier.padding(contentPadding))
    } else {
        OverviewList(
            ui = ui,
            contentPadding = contentPadding,
            onAddExpense = { sheets.openExpense(ExpenseDraft()) },
            onSettle = sheets::openPayment,
            onOpen = sheets::openDetail,
            onSeeActivity = onSeeActivity,
        )
    }

    ActivitySheetsHost(groupId = groupId, state = sheets, rows = ui.recent)
}

@Composable
private fun OverviewList(
    ui: OverviewUi,
    contentPadding: PaddingValues,
    onAddExpense: () -> Unit,
    onSettle: (PaymentDraft) -> Unit,
    onOpen: (String) -> Unit,
    onSeeActivity: () -> Unit,
) {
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
        item(key = "hero", contentType = "hero") {
            HeroCard(
                balance = ui.balance,
                sentence = ui.sentence,
                canSettle = ui.canSettle,
                onAddExpense = onAddExpense,
                onSettle = { onSettle(ui.settleDraft) },
            )
        }

        item(key = "balances-header", contentType = "header") {
            SectionHeader("Balances", Modifier.padding(top = 8.dp))
        }
        item(key = "balances", contentType = "card") {
            RelationsCard(ui.relations, onSettle)
        }

        if (ui.members.isNotEmpty()) {
            item(key = "group-header", contentType = "header") {
                SectionHeader("Group balances", Modifier.padding(top = 8.dp))
            }
            item(key = "group", contentType = "card") {
                MembersCard(ui.members)
            }
        }

        item(key = "recent-header", contentType = "header") {
            SectionHeader("Recent activity", Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onSeeActivity) {
                    Text("See all")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (ui.recent.isEmpty()) {
            item(key = "recent-empty", contentType = "card") {
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    ListRow(
                        title = "No activity yet",
                        subtitle = "Add the first expense to get things going.",
                        leading = {
                            IconTile(
                                icon = Icons.Outlined.History,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                container = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        },
                    )
                }
            }
        }
        items(
            items = ui.recent,
            key = { it.key },
            contentType = { if (it is PaymentRow) "payment" else "expense" },
        ) { row ->
            when (row) {
                is ExpenseRow -> ExpenseItem(row, onClick = { onOpen(row.key) }, modifier = Modifier.animateItem())
                is PaymentRow -> PaymentItem(row, onClick = { onOpen(row.key) }, modifier = Modifier.animateItem())
                is DayHeaderRow -> Unit
            }
        }
    }
}

@Composable
private fun HeroCard(
    balance: Money,
    sentence: String,
    canSettle: Boolean,
    onAddExpense: () -> Unit,
    onSettle: () -> Unit,
) {
    val colors = MaterialTheme.splitify
    val amountColor = when (balance.tone) {
        Tone.Positive -> colors.heroPositive
        Tone.Negative -> colors.heroNegative
        Tone.Neutral -> colors.heroContent
    }
    AppCard(
        color = colors.hero,
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
    ) {
        Text("Your balance", style = MaterialTheme.typography.labelLarge, color = colors.heroMuted)
        Spacer(Modifier.height(6.dp))
        Text(
            text = balance.text,
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = amountColor,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(sentence, style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAddExpense,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add expense", maxLines = 1)
            }
            Button(
                onClick = onSettle,
                enabled = canSettle,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.heroContent.copy(alpha = 0.12f),
                    contentColor = colors.heroContent,
                    disabledContainerColor = colors.heroContent.copy(alpha = 0.06f),
                    disabledContentColor = colors.heroMuted,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Settle up", maxLines = 1)
            }
        }
    }
}

@Composable
private fun RelationsCard(relations: List<RelationLine>, onSettle: (PaymentDraft) -> Unit) {
    AppCard(contentPadding = PaddingValues(0.dp)) {
        if (relations.isEmpty()) {
            ListRow(
                title = "Everyone is settled up",
                subtitle = "Nobody owes you and you owe nobody.",
                leading = {
                    IconTile(
                        icon = Icons.Outlined.TaskAlt,
                        tint = MaterialTheme.splitify.positive,
                        container = MaterialTheme.splitify.positiveContainer,
                    )
                },
            )
        } else {
            relations.forEachIndexed { index, line ->
                if (index > 0) RowDivider(startInset = 70.dp)
                val settle = line.settle
                ListRow(
                    title = line.text,
                    subtitle = if (settle != null) "Tap to settle up" else null,
                    onClick = settle?.let { draft -> { onSettle(draft) } },
                    leading = { Avatar(name = line.person.name, seed = line.person.id) },
                    trailing = { MoneyText(line.money) },
                )
            }
        }
    }
}

@Composable
private fun MembersCard(members: List<MemberNetLine>) {
    AppCard(contentPadding = PaddingValues(vertical = 4.dp)) {
        Column {
            members.forEachIndexed { index, line ->
                if (index > 0) RowDivider(startInset = 62.dp)
                ListRow(
                    title = line.person.name,
                    subtitle = line.status,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    leading = { Avatar(name = line.person.name, seed = line.person.id, size = 32.dp) },
                    trailing = { MoneyText(line.money, style = MaterialTheme.typography.titleSmall) },
                )
            }
        }
    }
}
