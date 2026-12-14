package com.splitify.app.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.splitify.app.ui.theme.splitify

/** Direction of a money amount from the current user's point of view. */
enum class Tone { Positive, Negative, Neutral }

/** Preformatted amount + tone. Build it in the ViewModel, not in composition. */
@Immutable
data class Money(val text: String, val tone: Tone = Tone.Neutral)

@Composable
fun Tone.color(): Color = when (this) {
    Tone.Positive -> MaterialTheme.splitify.positive
    Tone.Negative -> MaterialTheme.splitify.negative
    Tone.Neutral -> LocalContentColor.current
}

@Composable
fun Tone.container(): Color = when (this) {
    Tone.Positive -> MaterialTheme.splitify.positiveContainer
    Tone.Negative -> MaterialTheme.splitify.negativeContainer
    Tone.Neutral -> MaterialTheme.colorScheme.surfaceVariant
}

/** Tabular-figure amount text colored by [Money.tone]. */
@Composable
fun MoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
) {
    Text(
        text = money.text,
        modifier = modifier,
        style = style.merge(TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold)),
        color = money.tone.color(),
        maxLines = 1,
    )
}
