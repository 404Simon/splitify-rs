package com.splitify.app.ui.group.activity

import androidx.compose.runtime.Immutable
import com.splitify.app.data.dto.SharedDebtDto
import com.splitify.app.data.dto.TransactionDto
import com.splitify.app.data.dto.UserShareDto
import com.splitify.app.ui.components.Money
import com.splitify.app.ui.components.PersonRef
import com.splitify.app.ui.components.Tone
import com.splitify.app.ui.format.formatDate
import com.splitify.app.ui.format.formatMoney
import com.splitify.app.ui.format.relativeDate
import java.math.BigDecimal
import java.math.RoundingMode

/** Prefill for the expense form. `debtId == null` creates; `memberIds == null` selects everyone. */
@Immutable
data class ExpenseDraft(
    val debtId: Long? = null,
    val name: String = "",
    val amount: String = "",
    val memberIds: List<Long>? = null,
)

/** Prefill for the payment form. `transactionId == null` creates. */
@Immutable
data class PaymentDraft(
    val transactionId: Long? = null,
    val recipientId: Long? = null,
    val amount: String = "",
    val note: String = "",
)

/** One rendered line of the activity timeline. Everything is preformatted. */
@Immutable
sealed interface ActivityRow {
    val key: String
}

@Immutable
data class DayHeaderRow(override val key: String, val label: String) : ActivityRow

@Immutable
data class ShareLine(val person: PersonRef, val amount: String, val isYou: Boolean)

@Immutable
data class ExpenseRow(
    override val key: String,
    val id: Long,
    val at: String,
    val title: String,
    val subtitle: String,
    val total: Money,
    val yourShare: Money?,
    val creator: PersonRef,
    val creatorLabel: String,
    val dateLabel: String,
    val shares: List<ShareLine>,
    val canManage: Boolean,
    val draft: ExpenseDraft,
) : ActivityRow

@Immutable
data class PaymentRow(
    override val key: String,
    val id: Long,
    val at: String,
    val title: String,
    val note: String?,
    val amount: Money,
    val payer: PersonRef,
    val recipient: PersonRef,
    val dateLabel: String,
    val canManage: Boolean,
    val draft: PaymentDraft,
) : ActivityRow

private fun String.toDecimalOrNull(): BigDecimal? = runCatching { BigDecimal(trim()) }.getOrNull()

/** Server timestamps may use a space separator, local ones a `T`; normalize for ordering. */
private fun normalizeTimestamp(raw: String): String = raw.trim().replace(' ', 'T')

private fun expenseRow(debt: SharedDebtDto, shares: List<UserShareDto>, me: Long?): ExpenseRow {
    val isCreator = me != null && debt.createdBy == me
    val creatorName = if (isCreator) "you" else debt.creatorUsername
    val subtitle = when (shares.size) {
        0 -> "Paid by $creatorName"
        1 -> "Paid by $creatorName · for ${if (shares[0].userId == me) "you" else shares[0].username}"
        else -> "Paid by $creatorName · split ${shares.size} ways"
    }
    val myShare = shares.firstOrNull { it.userId == me }?.shareAmount?.toDecimalOrNull()
    val yourShare = when {
        me == null -> null
        isCreator -> {
            val total = debt.amount.toDecimalOrNull()
            val lent = total?.subtract(myShare ?: BigDecimal.ZERO)?.setScale(2, RoundingMode.HALF_UP)
            if (lent != null && lent > BigDecimal.ZERO) {
                Money("you lent ${formatMoney(lent.toPlainString())}", Tone.Positive)
            } else {
                null
            }
        }
        myShare != null -> Money("you owe ${formatMoney(myShare.toPlainString())}", Tone.Negative)
        else -> Money("not involved", Tone.Neutral)
    }
    return ExpenseRow(
        key = "d-${debt.id}",
        id = debt.id,
        at = normalizeTimestamp(debt.createdAt),
        title = debt.name,
        subtitle = subtitle,
        total = Money(formatMoney(debt.amount)),
        yourShare = yourShare,
        creator = PersonRef(debt.createdBy, debt.creatorUsername),
        creatorLabel = if (isCreator) "You" else debt.creatorUsername,
        dateLabel = formatDate(debt.createdAt) ?: "",
        shares = shares.map { share ->
            ShareLine(
                person = PersonRef(share.userId, share.username),
                amount = formatMoney(share.shareAmount),
                isYou = share.userId == me,
            )
        },
        // Same rule as before: only the creator may edit or delete an expense.
        canManage = debt.isCreator || isCreator,
        draft = ExpenseDraft(
            debtId = debt.id,
            name = debt.name,
            amount = debt.amount,
            memberIds = shares.map { it.userId }.takeIf { it.isNotEmpty() },
        ),
    )
}

private fun paymentRow(transaction: TransactionDto, me: Long?): PaymentRow {
    val iPaid = me != null && transaction.payerId == me
    val iReceived = me != null && transaction.recipientId == me
    val title = when {
        iPaid -> "You paid ${transaction.recipientUsername}"
        iReceived -> "${transaction.payerUsername} paid you"
        else -> "${transaction.payerUsername} paid ${transaction.recipientUsername}"
    }
    val tone = when {
        iReceived -> Tone.Positive
        iPaid -> Tone.Negative
        else -> Tone.Neutral
    }
    return PaymentRow(
        key = "t-${transaction.id}",
        id = transaction.id,
        at = normalizeTimestamp(transaction.createdAt),
        title = title,
        note = transaction.description?.trim()?.takeIf { it.isNotEmpty() },
        amount = Money(formatMoney(transaction.amount), tone),
        payer = PersonRef(transaction.payerId, transaction.payerUsername),
        recipient = PersonRef(transaction.recipientId, transaction.recipientUsername),
        dateLabel = formatDate(transaction.createdAt) ?: "",
        // Same rule as before: only the payer may edit or delete a payment.
        canManage = iPaid,
        draft = PaymentDraft(
            transactionId = transaction.id,
            recipientId = transaction.recipientId,
            amount = transaction.amount,
            note = transaction.description.orEmpty(),
        ),
    )
}

/** Expenses and payments merged, newest first. Call off the main thread. */
internal fun buildActivityRows(
    debts: List<SharedDebtDto>,
    shares: Map<Long, List<UserShareDto>>,
    transactions: List<TransactionDto>,
    me: Long?,
    limit: Int = Int.MAX_VALUE,
): List<ActivityRow> {
    // With a small limit (Overview's "recent"), only the newest few DTOs of each
    // kind can make the cut, so skip formatting the whole history.
    val debtSource = if (limit < debts.size) {
        debts.sortedByDescending { normalizeTimestamp(it.createdAt) }.take(limit)
    } else {
        debts
    }
    val transactionSource = if (limit < transactions.size) {
        transactions.sortedByDescending { normalizeTimestamp(it.createdAt) }.take(limit)
    } else {
        transactions
    }
    val rows = ArrayList<ActivityRow>(debtSource.size + transactionSource.size)
    debtSource.mapTo(rows) { expenseRow(it, shares[it.id].orEmpty(), me) }
    transactionSource.mapTo(rows) { paymentRow(it, me) }
    val sorted = rows.sortedWith(
        compareByDescending<ActivityRow> { it.timestamp() }.thenByDescending { it.key },
    )
    return if (limit < sorted.size) sorted.take(limit) else sorted
}

private fun ActivityRow.timestamp(): String = when (this) {
    is ExpenseRow -> at
    is PaymentRow -> at
    is DayHeaderRow -> ""
}

/** Inserts a [DayHeaderRow] before each new calendar day. Input must be sorted. */
internal fun withDayHeaders(rows: List<ActivityRow>): List<ActivityRow> {
    val out = ArrayList<ActivityRow>(rows.size + 8)
    var lastDay: String? = null
    for (row in rows) {
        val at = row.timestamp()
        val day = at.take(10)
        if (day != lastDay) {
            out += DayHeaderRow(key = "h-$day", label = relativeDate(at) ?: "Earlier")
            lastDay = day
        }
        out += row
    }
    return out
}
