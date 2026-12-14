package com.tessera.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.WeekReflection
import java.util.Locale

@Composable
internal fun HomeScreen(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    pendingIndex: Long?,
    onPlaceWeek: (Long) -> Unit,
    onOpenWeek: (Long) -> Unit,
    justPlacedIndex0: Long? = null,
) {
    val palette = TesseraColors
    val weekStart = LifeCalendar.weekStart(status.dob, status.currentIndex0, status.weekStartDay)
    val weekEnd = LifeCalendar.weekEnd(status.dob, status.currentIndex0, status.weekStartDay)
    val rowStart = LifeCalendar.weekStart(
        status.dob,
        status.currentRow * 52L,
        status.weekStartDay,
    )
    val rowEnd = LifeCalendar.weekEnd(
        status.dob,
        status.currentRow * 52L + 51,
        status.weekStartDay,
    )
    val latestUnmarked = remember(status.currentIndex0, reflections) {
        (status.currentIndex0 - 1 downTo 0L).firstOrNull { index ->
            reflections[index]?.isMarked != true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))

        if (status.isBeyondAssumption) {
            Text(
                "Beyond the horizon",
                style = MaterialTheme.typography.displayLarge,
                color = palette.ink,
            )
        } else {
            Row(
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "Week ${fmt(status.currentWeekNumber)}"
                },
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    "Week",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontStyle = FontStyle.Italic,
                        color = palette.soft,
                    ),
                    modifier = Modifier.padding(bottom = 7.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    fmt(status.currentWeekNumber),
                    style = Numerals.copy(
                        fontSize = 56.sp,
                        lineHeight = 58.sp,
                        letterSpacing = (-2.4).sp,
                    ),
                    color = palette.ink,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            weekRange(weekStart, weekEnd),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.soft,
        )

        Spacer(Modifier.height(22.dp))
        Hairline()
        Spacer(Modifier.height(14.dp))
        val lived = (status.completedWeeks + 1).coerceAtMost(status.totalWeeks.toLong())
        val livedPercent =
            if (status.totalWeeks == 0) 0.0 else lived.toDouble() / status.totalWeeks
        Ledger(status, livedPercent)
        Spacer(Modifier.height(12.dp))
        ProgressRule(livedPercent.toFloat())
        if (!status.isBeyondAssumption) {
            Spacer(Modifier.height(8.dp))
            Text(
                "If you reach ${status.lifespanYears}: a horizon, not a prediction.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.soft,
            )
        }

        Spacer(Modifier.height(22.dp))
        if (pendingIndex != null) {
            RitualCard(
                pendingIndex = pendingIndex,
                status = status,
                onPlace = { onPlaceWeek(pendingIndex) },
            )
        } else {
            QuietWeek(status)
            if (latestUnmarked != null) {
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = { onPlaceWeek(latestUnmarked) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.accent),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Catch up on an earlier week",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.accent,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                "Year ${status.currentRow + 1}",
                style = MaterialTheme.typography.titleLarge,
                color = palette.ink,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Weeks ${fmt(status.currentRow * 52L + 1)}–${fmt(status.currentRow * 52L + 52)} · " +
                weekRange(rowStart, rowEnd),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.soft,
        )
        Spacer(Modifier.height(12.dp))
        Legend()
        Spacer(Modifier.height(10.dp))
        YearStrip(
            status = status,
            reflections = reflections,
            onSelect = onOpenWeek,
            pendingIndex0 = pendingIndex,
            justPlacedIndex0 = justPlacedIndex0,
        )

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Ledger(status: LifeStatus, livedPercent: Double) {
    val palette = TesseraColors
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LedgerCell(
            value = if (status.isBeyondAssumption) "0" else fmt(status.weeksLeftAfterThis),
            label = "weeks to come",
            alignment = Alignment.Start,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(1.dp).height(38.dp).background(palette.hairline))
        LedgerCell(
            value = "%.1f%%".format(Locale.US, livedPercent * 100.0),
            label = "of ${status.lifespanYears} years",
            alignment = Alignment.Start,
            modifier = Modifier.weight(1f).padding(start = 14.dp),
        )
    }
}

@Composable
private fun LedgerCell(
    value: String,
    label: String,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    val palette = TesseraColors
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
    ) {
        Text(
            value,
            style = Numerals.copy(fontSize = 30.sp, lineHeight = 34.sp),
            color = palette.ink,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.soft,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProgressRule(fraction: Float) {
    val palette = TesseraColors
    val fill = fraction.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(CircleShape)
            .background(palette.line),
    ) {
        if (fill > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(fill)
                    .fillMaxHeight()
                    .background(palette.accent),
            )
        }
    }
}

@Composable
private fun RitualCard(
    pendingIndex: Long,
    status: LifeStatus,
    onPlace: () -> Unit,
) {
    val palette = TesseraColors
    val start = LifeCalendar.weekStart(status.dob, pendingIndex, status.weekStartDay)
    val end = LifeCalendar.weekEnd(status.dob, pendingIndex, status.weekStartDay)
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.ink.copy(alpha = 0.05f),
                spotColor = palette.ink.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(palette.surface)
            .border(1.dp, palette.hairline, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(palette.accent))
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .border(1.dp, palette.hairline, RoundedCornerShape(3.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(22.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.08f, size.height * 0.72f)
                            lineTo(size.width * 0.34f, size.height * 0.28f)
                            lineTo(size.width * 0.52f, size.height * 0.62f)
                            lineTo(size.width * 0.76f, size.height * 0.22f)
                            lineTo(size.width * 0.94f, size.height * 0.54f)
                        }
                        drawPath(
                            path = path,
                            color = palette.accent.copy(alpha = 0.7f),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "A blank tile",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.ink,
                    )
                    Text(
                        weekRange(start, end),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.soft,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Last week has no colour, no word and no line yet. " +
                    "Choose a feeling and give it a colour.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.soft,
            )
            Spacer(Modifier.height(16.dp))
            PrimaryAction(label = "Colour in last week's tile", onClick = onPlace)
        }
    }
}

@Composable
private fun QuietWeek(status: LifeStatus) {
    val palette = TesseraColors
    Column {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(palette.tileLived, RoundedCornerShape(3.dp))
                    .border(1.5.dp, palette.accent, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(4.dp)
                        .background(palette.accent, CircleShape),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "This week is still being lived.",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "The next tile is placed on ${nextRitualDay(status)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.soft,
                )
            }
        }
        Hairline()
    }
}

@Composable
private fun Legend() {
    val palette = TesseraColors
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem(fill = palette.tileLived, border = Color.Transparent, label = "Lived")
        LegendItem(
            fill = palette.tileLived,
            border = palette.accent,
            label = "This week",
            dot = true,
        )
        LegendItem(
            fill = palette.tileFutureFill,
            border = palette.tileFutureBorder,
            label = "To come",
        )
    }
}

@Composable
private fun LegendItem(
    fill: Color,
    border: Color,
    label: String,
    dot: Boolean = false,
) {
    val palette = TesseraColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(fill, RoundedCornerShape(1.dp))
                .border(1.dp, border, RoundedCornerShape(1.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (dot) {
                Box(
                    Modifier
                        .size(2.dp)
                        .background(palette.accent, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )
    }
}
