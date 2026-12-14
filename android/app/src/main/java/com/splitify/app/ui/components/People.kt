package com.splitify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splitify.app.ui.format.initialOf
import com.splitify.app.ui.theme.splitify
import kotlin.math.absoluteValue

/** Minimal person reference for avatar rendering. */
@Immutable
data class PersonRef(val id: Long, val name: String)

/** Circle with the person's initial on a color derived from their id. */
@Composable
fun Avatar(
    name: String,
    seed: Long,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val palette = MaterialTheme.splitify.avatarPalette
    val color = palette[(seed.hashCode().absoluteValue) % palette.size]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialOf(name),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.42f).sp,
            maxLines = 1,
        )
    }
}

/** Overlapping avatars, e.g. group members. Shows "+n" past [max]. */
@Composable
fun AvatarStack(
    people: List<PersonRef>,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    max: Int = 4,
    ring: Color = MaterialTheme.splitify.card,
) {
    val shown = people.take(max)
    val overflow = people.size - shown.size
    val step = size * 0.68f
    val count = shown.size + if (overflow > 0) 1 else 0
    Box(modifier.size(width = step * (count - 1).coerceAtLeast(0) + size, height = size)) {
        shown.forEachIndexed { index, person ->
            Avatar(
                name = person.name,
                seed = person.id,
                size = size,
                modifier = Modifier
                    .offset(x = step * index)
                    .border(2.dp, ring, CircleShape)
                    .background(ring, CircleShape),
            )
        }
        if (overflow > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * shown.size)
                    .size(size)
                    .border(2.dp, ring, CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
