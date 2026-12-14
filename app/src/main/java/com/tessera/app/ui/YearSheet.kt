package com.tessera.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.WeekReflection

/**
 * A year opened out of the full mosaic: 52 tiles at a size a finger can hit,
 * with the row's real date span stated plainly.
 */
@Composable
internal fun YearSheet(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    row: Int,
    onOpenWeek: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = TesseraColors
    val firstIndex = row * LifeCalendar.WEEKS_PER_ROW.toLong()
    val start = LifeCalendar.weekStart(status.dob, firstIndex, status.weekStartDay)
    val end = LifeCalendar.weekEnd(
        status.dob,
        firstIndex + LifeCalendar.WEEKS_PER_ROW - 1,
        status.weekStartDay,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Year ${row + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    weekRange(start, end),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.soft,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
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
        }
        Spacer(Modifier.height(16.dp))
        YearStrip(
            status = status,
            reflections = reflections,
            selectedIndex0 = null,
            onSelect = onOpenWeek,
            row = row,
            reveal = true,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Tap a week to open it.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )
    }
}
