package com.tessera.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tessera.app.core.LifeCalendar
import java.time.LocalDate

@Composable
internal fun SetupScreen(onBegin: (LocalDate, Int) -> Unit) {
    val palette = TesseraColors
    var chosenDob by remember { mutableStateOf<LocalDate?>(null) }
    var lifespan by remember { mutableIntStateOf(LifeCalendar.DEFAULT_LIFESPAN_YEARS) }
    var showPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(30.dp))
        SetupMosaic()
        Spacer(Modifier.height(28.dp))
        Text(
            "Tessera",
            style = MaterialTheme.typography.displayLarge,
            color = palette.ink,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "One tile for every week.",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = MaterialTheme.typography.titleLarge.fontSize * 0.9f,
            ),
            color = palette.ink,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "${fmt(LifeCalendar.totalWeeks(LifeCalendar.DEFAULT_LIFESPAN_YEARS))} weeks, if you " +
                "live to ${LifeCalendar.DEFAULT_LIFESPAN_YEARS}. One week, one tile.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.soft,
        )

        Spacer(Modifier.height(34.dp))
        Text(
            "When did your story start?",
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(palette.surface, RoundedCornerShape(12.dp))
                .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                chosenDob?.format(DateDisplay) ?: "Choose your date of birth",
                style = MaterialTheme.typography.bodyLarge,
                color = if (chosenDob == null) palette.soft else palette.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                "›",
                style = MaterialTheme.typography.titleLarge,
                color = palette.soft,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Used only to count your weeks. It never leaves this phone.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )

        Spacer(Modifier.height(26.dp))
        Text(
            "How long might the story run?",
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(8.dp))
        Segmented(
            options = LifespanOptions.map { "$it" },
            selectedIndex = LifespanOptions.indexOf(lifespan).coerceAtLeast(0),
            onSelect = { lifespan = LifespanOptions[it] },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "${fmt(LifeCalendar.totalWeeks(lifespan))} tiles. A horizon, not a prediction.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )

        Spacer(Modifier.height(34.dp))
        if (chosenDob == null) {
            Text(
                "Choose your date of birth to begin.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.soft,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
        }
        PrimaryAction(
            label = "Begin",
            enabled = chosenDob != null,
            onClick = { chosenDob?.let { onBegin(it, lifespan) } },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "No account. No network. Just you and your weeks.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))
    }

    if (showPicker) {
        DobPickerDialog(
            initial = chosenDob,
            onDismiss = { showPicker = false },
            onPick = {
                chosenDob = it
                showPicker = false
            },
        )
    }
}

@Composable
private fun SetupMosaic() {
    val palette = TesseraColors
    val lived = 23
    val accentIndex = 23
    val colours = mapOf(
        4 to Color(0xFFA44A2A),
        9 to Color(0xFF2E5A4C),
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp)
            .semantics {
                contentDescription =
                    "A mosaic of weeks: some lived, one now, the rest still to come."
            },
    ) {
        val cols = 13
        val rows = 4
        val gap = 3.dp.toPx()
        val cell = minOf(
            (size.width - gap * (cols - 1)) / cols,
            (size.height - gap * (rows - 1)) / rows,
        )
        val totalWidth = cell * cols + gap * (cols - 1)
        val totalHeight = cell * rows + gap * (rows - 1)
        val originX = (size.width - totalWidth) / 2f
        val originY = (size.height - totalHeight) / 2f
        val radius = CornerRadius(cell * 0.12f, cell * 0.12f)
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val index = row * cols + col
                val topLeft = Offset(
                    originX + col * (cell + gap),
                    originY + row * (cell + gap),
                )
                val colour = when {
                    index == accentIndex -> palette.accent
                    colours.containsKey(index) -> colours[index]!!
                    index < lived -> palette.tileLived
                    index < lived + 10 -> palette.tileLived.copy(alpha = 0.9f)
                    else ->             palette.tileFutureFill
                }
                drawRoundRect(
                    color = colour,
                    topLeft = topLeft,
                    size = Size(cell, cell),
                    cornerRadius = radius,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DobPickerDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val initialDate = initial ?: today.minusYears(25)
    val minMillis = LocalDate.of(1900, 1, 1).toEpochDay() * 86_400_000L
    val maxMillis = today.toEpochDay() * 86_400_000L
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toEpochDay() * 86_400_000L,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                utcTimeMillis in minMillis..maxMillis

            override fun isSelectableYear(year: Int): Boolean = year in 1900..today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onPick(LocalDate.ofEpochDay(millis / 86_400_000L))
                    }
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = state)
    }
}
