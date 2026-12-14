package com.tessera.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.WeekReflection
import java.util.Locale

/**
 * The sheet behind every tile: what this week is, what was left on it, and
 * the way back into the ritual. Tapping another tile in the year strip moves
 * the sheet with it, so a whole year can be read without leaving the sheet.
 */
@Composable
internal fun WeekSheet(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    index0: Long,
    onSelectIndex: (Long) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onEdit: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = TesseraColors
    val reflection = reflections[index0]
    val row = (index0 / LifeCalendar.WEEKS_PER_ROW).toInt()
    val start = LifeCalendar.weekStart(status.dob, index0, status.weekStartDay)
    val end = LifeCalendar.weekEnd(status.dob, index0, status.weekStartDay)
    val isCurrent = index0 == status.currentIndex0
    val isFuture = index0 > status.currentIndex0
    val canMark = !isFuture

    var note by remember(index0, reflection?.note) {
        mutableStateOf(reflection?.note.orEmpty())
    }
    val changed = note.trim() != reflection?.note.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Week ${fmt(index0 + 1)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
                Text(
                    weekRange(start, end),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.soft,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    relativeWeek(index0, status.currentIndex0),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCurrent) palette.accent else palette.soft,
                )
            }
            TextButton(
                onClick = onClose,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Text(
                    "Close",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.soft,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                "Year ${row + 1}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.soft,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "52 weeks",
                style = MaterialTheme.typography.labelMedium,
                color = palette.soft,
            )
        }
        Spacer(Modifier.height(8.dp))
        YearStrip(
            status = status,
            reflections = reflections,
            selectedIndex0 = index0,
            onSelect = onSelectIndex,
            row = row,
        )

        Spacer(Modifier.height(20.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))

        when {
            reflection?.isMarked == true -> {
                if (reflection.moods.isNotEmpty()) {
                    Text(
                        "It felt ${moodPhrase(reflection.moods)}.",
                        style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                        color = palette.ink,
                    )
                } else {
                    Text(
                        if (reflection.colourArgb != null) "A coloured tile." else "A marked tile.",
                        style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                        color = palette.ink,
                    )
                }
            }
            isFuture -> {
                Text(
                    "Still to come.",
                    style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                    color = palette.soft,
                )
            }
            else -> {
                Text(
                    "A blank tile.",
                    style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                    color = palette.soft,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    when {
                        isFuture -> "A line for when it comes"
                        isCurrent -> "A line about this week"
                        else -> "A line about that week"
                    },
                )
            },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.paper,
                unfocusedContainerColor = palette.paper,
                focusedIndicatorColor = palette.ink,
                unfocusedIndicatorColor = palette.line,
                cursorColor = palette.accent,
                focusedLabelColor = palette.soft,
                unfocusedLabelColor = palette.soft,
                focusedTextColor = palette.ink,
                unfocusedTextColor = palette.ink,
            ),
        )

        if (changed) {
            Spacer(Modifier.height(10.dp))
            PrimaryAction(
                label = "Save this line",
                onClick = { onSaveNote(index0, note) },
            )
            if (canMark) {
                Spacer(Modifier.height(6.dp))
                QuietLink(
                    label = "Change the tile",
                    onClick = { onEdit(index0) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (canMark) {
            Spacer(Modifier.height(16.dp))
            PrimaryAction(
                label = when {
                    isCurrent -> "Colour in this week"
                    reflection?.isMarked == true -> "Change the tile"
                    else -> "Colour in this tile"
                },
                onClick = { onEdit(index0) },
            )
        }
    }
}

@Composable
private fun TileBadge(
    colourArgb: Long?,
    marked: Boolean,
    size: Int,
    isPast: Boolean,
    isCurrent: Boolean,
    isFuture: Boolean,
) {
    val palette = TesseraColors
    val colour = colourArgb?.let { Color(it.toInt()) }
    val fill = when {
        colour != null -> colour
        isCurrent -> palette.accent
        isPast -> palette.tileLived
        else -> palette.tileFutureFill
    }
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier = Modifier
            .size(size.dp)
            .background(fill, shape)
            .border(
                width = when {
                    colour != null -> if (palette.isDark) 1.dp else 0.dp
                    isFuture -> 1.dp
                    else -> 0.dp
                },
                color = when {
                    colour != null -> if (palette.isDark) palette.paper.copy(alpha = 0.5f) else Color.Transparent
                    isFuture -> palette.tileFutureBorder
                    else -> Color.Transparent
                },
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if ((marked && colour == null) || isCurrent) {
            Box(
                Modifier
                    .size(7.dp)
                    .background(
                        if (isPast || isCurrent) palette.paper else palette.ink,
                        CircleShape,
                    ),
            )
        }
    }
}
