package com.tessera.app.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.WeekReflection
import java.util.Locale

private data class MosaicMetrics(
    val cellWidth: Float,
    val cellHeight: Float,
    val gap: Float,
    val gridWidth: Float,
    val originX: Float,
    val originY: Float,
    val rows: Int,
)

private fun mosaicMetrics(width: Float, height: Float, rows: Int, gutter: Float): MosaicMetrics {
    val availableWidth = (width - gutter).coerceAtLeast(1f)
    val byWidth = availableWidth / LifeCalendar.WEEKS_PER_ROW
    val byHeight = height / rows
    val cell = minOf(byWidth, byHeight).coerceAtLeast(0.8f)
    val gridWidth = cell * LifeCalendar.WEEKS_PER_ROW
    return MosaicMetrics(
        cellWidth = cell,
        cellHeight = cell,
        gap = (cell * 0.16f).coerceAtLeast(0.6f),
        gridWidth = gridWidth,
        originX = gutter + (availableWidth - gridWidth) / 2f,
        originY = 0f,
        rows = rows,
    )
}

/**
 * The whole life at once: every year a row, every week a tile, drawn full
 * bleed so the shape of a life is the thing on screen. Tapping a tile opens
 * that week; the whole canvas is one accessible node that opens this week.
 */
@Composable
internal fun LifeScreen(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    onOpenWeek: (Long) -> Unit,
    onOpenYear: (Int) -> Unit,
) {
    val palette = TesseraColors
    val rows = status.lifespanYears
    val current = status.currentIndex0
    val lived = (status.completedWeeks + 1).coerceAtMost(status.totalWeeks.toLong())
    val livedPercent =
        if (status.totalWeeks == 0) 0.0 else lived.toDouble() / status.totalWeeks

    Column(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "Your life",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.ink,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "%.1f%%".format(Locale.US, livedPercent * 100.0),
                    style = Numerals.copy(fontSize = 32.sp, lineHeight = 36.sp),
                    color = palette.accent,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${fmt(status.totalWeeks)} tiles. ${fmt(lived)} lived. " +
                    "One row for every year.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.soft,
            )
        }

        val gutter = 22.dp
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription =
                            "Life mosaic: ${fmt(status.totalWeeks)} weeks, " +
                                "${fmt(status.completedWeeks)} lived. " +
                                "Opens week ${fmt(status.currentWeekNumber)}."
                        onClick(label = "Open this week") {
                            onOpenWeek(current)
                            true
                        }
                    }
                    .pointerInput(status.dob, status.currentIndex0, status.lifespanYears) {
                        detectTapGestures { point ->
                            val gutterPx = 22.dp.toPx()
                            val metrics = mosaicMetrics(
                                size.width.toFloat(),
                                size.height.toFloat(),
                                rows,
                                gutterPx,
                            )
                            val row = ((point.y - metrics.originY) / metrics.cellHeight).toInt()
                            if (row in 0 until rows) {
                                onOpenYear(row)
                            }
                        }
                    },
            ) {
                val gutterPx = gutter.toPx()
                val metrics = mosaicMetrics(size.width, size.height, rows, gutterPx)
                val cellW = metrics.cellWidth
                val cellH = metrics.cellHeight
                val gap = metrics.gap
                val tileW = (cellW - gap).coerceAtLeast(0.5f)
                val tileH = (cellH - gap).coerceAtLeast(0.5f)
                val corner = CornerRadius(
                    minOf(cellW, cellH) * 0.08f,
                    minOf(cellW, cellH) * 0.08f,
                )

                val labelPaint = Paint().apply {
                    textSize = (cellH * 1.35f).coerceIn(16f, 28f)
                    color = palette.soft.toArgb()
                    isAntiAlias = true
                    textAlign = Paint.Align.RIGHT
                }
                val currentPaint = Paint(labelPaint).apply {
                    color = palette.accent.toArgb()
                    textAlign = Paint.Align.LEFT
                    textSize = (cellH * 1.2f).coerceIn(14f, 24f)
                }

                for (row in 0 until rows) {
                    if (row % 10 == 0 || row == rows - 1) {
                        drawContext.canvas.nativeCanvas.drawText(
                            if (row == rows - 1) "${rows}" else "${row}",
                            metrics.originX - 5.dp.toPx(),
                            metrics.originY + row * cellH + cellH * 0.82f,
                            labelPaint,
                        )
                    }
                    for (col in 0 until LifeCalendar.WEEKS_PER_ROW) {
                        val index0 = row * 52L + col
                        val reflection = reflections[index0]
                        val isPast = index0 < current
                        val isCurrent = index0 == current
                        val colour = reflection?.colourArgb?.let { Color(it.toInt()) }
                        val painting = reflection?.painting
                        val topLeft = Offset(
                            metrics.originX + col * cellW + gap / 2f,
                            metrics.originY + row * cellH + gap / 2f,
                        )
                        val tileSize = Size(tileW, tileH)

                        when {
                            colour != null -> {
                                val painted = painting?.let {
                                    PaintRenderer.bitmap(
                                        it,
                                        tileW.toInt().coerceAtLeast(1),
                                        if (palette.isDark) {
                                            android.graphics.Color.parseColor("#F4F1E7")
                                        } else {
                                            palette.surface.toArgb()
                                        },
                                        palette.ink.toArgb(),
                                    )
                                }
                                if (painted != null) {
                                    drawImage(
                                        image = painted.asImageBitmap(),
                                        srcOffset = IntOffset.Zero,
                                        srcSize = IntSize(painted.width, painted.height),
                                        dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                                        dstSize = IntSize(
                                            tileW.toInt().coerceAtLeast(1),
                                            tileH.toInt().coerceAtLeast(1),
                                        ),
                                        filterQuality = FilterQuality.Medium,
                                    )
                                } else {
                                    drawRoundRect(
                                        color = colour,
                                        topLeft = topLeft,
                                        size = tileSize,
                                        cornerRadius = corner,
                                    )
                                }
                                if (palette.isDark) {
                                    drawRoundRect(
                                        color = palette.paper.copy(alpha = 0.45f),
                                        topLeft = topLeft,
                                        size = tileSize,
                                        cornerRadius = corner,
                                        style = Stroke(width = 0.7.dp.toPx()),
                                    )
                                }
                            }
                            isCurrent -> {
                                drawRoundRect(
                                    color = palette.tileLived,
                                    topLeft = topLeft,
                                    size = tileSize,
                                    cornerRadius = corner,
                                )
                                drawRoundRect(
                                    color = palette.accent,
                                    topLeft = topLeft,
                                    size = tileSize,
                                    cornerRadius = corner,
                                    style = Stroke(width = 1.4f),
                                )
                                drawCircle(
                                    color = palette.accent,
                                    radius = (minOf(tileW, tileH) * 0.18f)
                                        .coerceAtLeast(0.8f),
                                    center = Offset(
                                        topLeft.x + tileW / 2f,
                                        topLeft.y + tileH / 2f,
                                    ),
                                )
                            }
                            isPast -> drawRoundRect(
                                color = palette.tileLived,
                                topLeft = topLeft,
                                size = tileSize,
                                cornerRadius = corner,
                            )
                            else -> {
                                drawRoundRect(
                                    color = palette.tileFutureFill,
                                    topLeft = topLeft,
                                    size = tileSize,
                                    cornerRadius = corner,
                                )
                                if (palette.isDark) {
                                    drawRoundRect(
                                        color = palette.tileFutureBorder,
                                        topLeft = topLeft,
                                        size = tileSize,
                                        cornerRadius = corner,
                                        style = Stroke(width = 1f),
                                    )
                                }
                            }
                        }

                        if (isCurrent && colour != null) {
                            drawCircle(
                                color = palette.paper,
                                radius = (minOf(tileW, tileH) * 0.16f).coerceAtLeast(0.7f),
                                center = Offset(
                                    topLeft.x + tileW / 2f,
                                    topLeft.y + tileH / 2f,
                                ),
                            )
                        }

                        if (reflection?.isMarked == true && colour == null) {
                            val dotRadius = (minOf(tileW, tileH) * 0.16f).coerceAtLeast(0.7f)
                            drawCircle(
                                color = if (isPast) palette.paper else palette.ink,
                                radius = dotRadius,
                                center = Offset(
                                    topLeft.x + tileW / 2f,
                                    topLeft.y + tileH / 2f,
                                ),
                            )
                        }
                    }
                }

                val markerX = metrics.originX + metrics.gridWidth + 5.dp.toPx()
                val markerTop = metrics.originY + status.currentRow * cellH
                drawLine(
                    color = palette.accent,
                    start = Offset(markerX, markerTop),
                    end = Offset(markerX, markerTop + cellH),
                    strokeWidth = 2.dp.toPx(),
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "${status.currentRow}",
                    markerX + 5.dp.toPx(),
                    markerTop + cellH * 0.8f,
                    currentPaint,
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LifeLegend(palette.tileLived, "Lived")
                LifeLegend(palette.accent, "This week", dot = true)
                LifeLegend(palette.tileFutureFill, "To come")
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap a row to open its year. Coloured weeks keep their colour.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.soft,
            )
        }
    }
}

@Composable
private fun LifeLegend(color: Color, label: String, dot: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(1.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (dot) {
                Box(
                    Modifier
                        .size(2.dp)
                        .background(TesseraColors.paper, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = TesseraColors.soft,
        )
    }
}
