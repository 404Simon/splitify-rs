package com.splitify.app.ui.group.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.splitify.app.ui.components.AppCard
import com.splitify.app.ui.components.IconTile
import com.splitify.app.ui.components.ListRow
import com.splitify.app.ui.components.MoneyText
import com.splitify.app.ui.components.SectionHeader

/** Timeline card for an expense: icon, name, who paid, total and your part. */
@Composable
internal fun ExpenseItem(row: ExpenseRow, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(0.dp)) {
        ListRow(
            title = row.title,
            subtitle = row.subtitle,
            leading = {
                IconTile(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    container = MaterialTheme.colorScheme.primaryContainer,
                )
            },
            trailing = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MoneyText(row.total, style = MaterialTheme.typography.titleMedium)
                    row.yourShare?.let { share ->
                        MoneyText(share, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        )
    }
}

/** Timeline card for a payment between two members. */
@Composable
internal fun PaymentItem(row: PaymentRow, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(0.dp)) {
        ListRow(
            title = row.title,
            subtitle = row.note ?: "Payment",
            leading = {
                IconTile(
                    icon = Icons.Outlined.Payments,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                )
            },
            trailing = { MoneyText(row.amount, style = MaterialTheme.typography.titleMedium) },
        )
    }
}

/** Day label above a group of timeline items. */
@Composable
internal fun DayHeader(label: String, modifier: Modifier = Modifier) {
    SectionHeader(text = label, modifier = modifier.padding(top = 8.dp))
}
