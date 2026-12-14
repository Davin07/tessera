package com.tessera.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.data.WeekReflection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random

internal val DateDisplay: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
private val ShortDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale.US)
private val NumberFmt: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)

internal fun fmt(value: Long): String = NumberFmt.format(value)
internal fun fmt(value: Int): String = NumberFmt.format(value)

internal fun weekRange(start: LocalDate, end: LocalDate): String {
    val sameMonth = start.month == end.month && start.year == end.year
    return if (sameMonth) {
        "${start.dayOfMonth}–${end.dayOfMonth} ${end.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${end.year}"
    } else {
        val startYear = if (start.year != end.year) " ${start.year}" else ""
        "${start.format(ShortDate)}$startYear – ${end.format(ShortDate)} ${end.year}"
    }
}

internal fun relativeWeek(index0: Long, currentIndex0: Long): String = when {
    index0 == currentIndex0 -> "this week"
    index0 < currentIndex0 -> {
        val n = currentIndex0 - index0
        if (n == 1L) "last week" else "${fmt(n)} weeks ago"
    }
    else -> {
        val n = index0 - currentIndex0
        if (n == 1L) "next week" else "in ${fmt(n)} weeks"
    }
}

internal fun nextRitualDay(status: LifeStatus): String {
    val next = LifeCalendar.weekEnd(status.dob, status.currentIndex0, status.weekStartDay).plusDays(1)
    return "${next.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)}, ${next.format(ShortDate)}"
}

@Composable
internal fun Hairline(modifier: Modifier = Modifier, color: Color = TesseraColors.hairline) {
    Box(modifier = modifier.height(1.dp).fillMaxWidth().background(color))
}

/** A very quiet paper tooth. Drawn once per background, not per frame. */
@Composable
internal fun PaperBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = TesseraColors
    Box(modifier = modifier.fillMaxSize().background(palette.paper)) {
        Canvas(Modifier.matchParentSize()) {
            val random = Random(721)
            val speck = palette.ink.copy(alpha = if (palette.isDark) 0.035f else 0.022f)
            // Square dots, no anti-aliasing: the tooth is one flat pass, not
            // 760 blended circles on every screen entry.
            repeat(620) {
                val x = random.nextFloat() * size.width
                val y = random.nextFloat() * size.height
                val s = random.nextFloat() * 1.6f + 0.5f
                drawRect(color = speck, topLeft = Offset(x, y), size = Size(s, s))
            }
        }
        content()
    }
}

@Composable
internal fun PrimaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = TesseraColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
    )
    val shape = RoundedCornerShape(12.dp)
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp).scale(scale),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ink,
            contentColor = palette.paper,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = palette.soft,
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        border = if (!enabled) BorderStroke(1.dp, palette.line) else null,
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun GhostAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = TesseraColors.hairline,
    contentColor: Color = TesseraColors.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp).scale(scale),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = contentColor,
            disabledContentColor = contentColor.copy(alpha = 0.45f),
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun QuietLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = TesseraColors.accent,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun Segmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TesseraColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp)),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(3.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) palette.accentSoft else Color.Transparent)
                    .border(
                        1.dp,
                        if (selected) palette.accent else Color.Transparent,
                        RoundedCornerShape(9.dp),
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) palette.ink else palette.soft,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One tile, coloured in: the app's mark. */
@Composable
internal fun BrandMark(tile: Dp = 17.dp, gap: Dp = 3.dp, modifier: Modifier = Modifier) {
    val palette = TesseraColors
    val cell = (tile - gap * 2) / 3
    val shape = RoundedCornerShape(1.dp)
    val ink = Modifier.size(cell).background(palette.ink, shape)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(3) { Box(ink) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Spacer(Modifier.size(cell))
            Box(ink)
            Spacer(Modifier.size(cell))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Spacer(Modifier.size(cell))
            Box(Modifier.size(cell).background(palette.accent, shape))
            Spacer(Modifier.size(cell))
        }
    }
}

@Composable
internal fun TabGlyph(
    kind: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val palette = TesseraColors
    val color = tint ?: if (selected) palette.accent else palette.soft
    Canvas(modifier = modifier.size(21.dp)) {
        val stroke = 1.5.dp.toPx()
        when (kind) {
            0 -> {
                // One tile: the week you are inside. Selected, it is the same
                // mark the current week wears: a copper keyline and a dot, not
                // a block of copper in the footer.
                drawRoundRect(
                    color = color,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = if (selected) 1.6.dp.toPx() else stroke),
                )
                if (selected) {
                    drawCircle(
                        color = color,
                        radius = 2.6.dp.toPx(),
                        center = center,
                    )
                }
            }
            1 -> {
                // The life: nine tiles, the middle one lit.
                val cell = 5.2.dp.toPx()
                val gap = 2.1.dp.toPx()
                val total = cell * 3 + gap * 2
                val start = (size.width - total) / 2f
                for (row in 0 until 3) for (col in 0 until 3) {
                    val lit = row == 1 && col == 1
                    drawRoundRect(
                        color = color.copy(
                            alpha = when {
                                lit -> 1f
                                selected -> 0.82f
                                else -> 0.55f
                            },
                        ),
                        topLeft = Offset(start + col * (cell + gap), start + row * (cell + gap)),
                        size = Size(cell, cell),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
            }
            else -> {
                // Three quiet sliders.
                val ys = listOf(size.height * 0.24f, size.height * 0.5f, size.height * 0.76f)
                val knobs = listOf(0.66f, 0.36f, 0.56f)
                ys.forEachIndexed { i, y ->
                    drawLine(
                        color = color.copy(alpha = 0.55f),
                        start = Offset(2.dp.toPx(), y),
                        end = Offset(size.width - 2.dp.toPx(), y),
                        strokeWidth = stroke,
                    )
                    drawCircle(
                        color = color,
                        radius = 2.2.dp.toPx(),
                        center = Offset(size.width * knobs[i], y),
                    )
                }
            }
        }
    }
}

/**
 * One year: 52 tiles, 13 to a row. Tiles fill the width evenly; each keeps
 * a square aspect. The current week is copper, lived weeks are ink, future
 * weeks are an outline, and coloured weeks keep their crayon colour.
 */
@Composable
internal fun YearStrip(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    selectedIndex0: Long? = null,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 13,
    row: Int = status.currentRow,
    interactive: Boolean = true,
    pendingIndex0: Long? = null,
    justPlacedIndex0: Long? = null,
    reveal: Boolean = false,
    /**
     * Index of the 13-week chunk to draw, 0..3. Null draws the year.
     * `row` stays the year; the chunk picks which of its four rows.
     */
    onlyChunk: Int? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val chunks = onlyChunk?.let { listOf(it * columns) }
            ?: (0 until LifeCalendar.WEEKS_PER_ROW step columns).toList()
        for (chunkStart in chunks) {
            val rowIndex = chunkStart / columns
            val appear = remember { Animatable(if (reveal) 0f else 1f) }
            LaunchedEffect(Unit) {
                if (!reveal) return@LaunchedEffect
                delay(rowIndex * 42L)
                appear.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(240, easing = LinearOutSlowInEasing),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.then(
                    if (appear.value < 0.999f) {
                        Modifier.graphicsLayer {
                            alpha = appear.value
                            translationY = (1f - appear.value) * 5.dp.toPx()
                        }
                    } else {
                        Modifier
                    },
                ),
            ) {
                for (col in chunkStart until chunkStart + columns) {
                    val index0 = row * 52L + col
                    WeekTile(
                        index0 = index0,
                        currentIndex0 = status.currentIndex0,
                        reflection = reflections[index0],
                        selected = index0 == selectedIndex0,
                        onClick = { onSelect(index0) },
                        modifier = Modifier.weight(1f),
                        interactive = interactive,
                        pending = index0 == pendingIndex0,
                        justPlaced = index0 == justPlacedIndex0,
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeekTile(
    index0: Long,
    currentIndex0: Long,
    reflection: WeekReflection?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    pending: Boolean = false,
    justPlaced: Boolean = false,
) {
    val palette = TesseraColors
    val shape = RoundedCornerShape(2.dp)
    // A tile that has just been placed drops into the mosaic: it lands a
    // little large, settles with one soft overshoot, and pushes a copper
    // ring out into the paper as it arrives.
    val settle = remember { Animatable(1f) }
    LaunchedEffect(justPlaced) {
        if (!justPlaced) return@LaunchedEffect
        settle.snapTo(0f)
        settle.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 420f))
    }
    val drop = (1f - settle.value).coerceAtLeast(0f)
    val isCurrent = index0 == currentIndex0
    val isPast = index0 < currentIndex0
    val colour = reflection?.colourArgb?.let { Color(it.toInt()) }
    val fill = when {
        colour != null -> colour
        isCurrent -> palette.tileLived
        isPast -> palette.tileLived
        else -> palette.tileFutureFill
    }
    val border = when {
        selected -> when {
            colour != null -> onTileColor(reflection!!.colourArgb!!)
            isCurrent -> palette.paper
            else -> palette.accent
        }
        pending -> palette.accent
        colour != null -> if (palette.isDark) palette.paper.copy(alpha = 0.5f) else Color.Transparent
        isCurrent -> palette.accent
        isPast -> Color.Transparent
        else -> if (palette.isDark) palette.tileFutureBorder else Color.Transparent
    }
    val borderWidth = when {
        selected -> 1.5.dp
        pending -> 2.dp
        isCurrent -> 1.5.dp
        else -> 1.dp
    }
    val painting = reflection?.painting
    val paper = if (palette.isDark) Color(0xFFF4F1E7) else palette.surface
    val noteDot = reflection?.isMarked == true && colour == null && !isCurrent
    val state = relativeWeek(index0, currentIndex0)
    val extra = buildString {
        if (colour != null) append(", coloured in")
        reflection?.moods?.takeIf { it.isNotEmpty() }?.let {
            append(", felt ${it.joinToString(" and ").lowercase(Locale.US)}")
        }
        if (!reflection?.note.isNullOrBlank()) append(", has a note")
    }

    Box(
        modifier = modifier
            .then(
                if (drop > 0.001f) {
                    Modifier.graphicsLayer {
                        val s = 1f + 0.30f * drop
                        scaleX = s
                        scaleY = s
                    }
                } else {
                    Modifier
                },
            )
            .aspectRatio(1f)
            .drawBehind {
                if (drop > 0.001f) {
                    val spread = (1f - drop) * 15.dp.toPx()
                    drawRoundRect(
                        color = palette.accent.copy(alpha = drop * 0.7f),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2, size.height + spread * 2),
                        cornerRadius = CornerRadius(3.dp.toPx() + spread),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                if (selected && !isCurrent) {
                    val gap = 2.dp.toPx()
                    drawRoundRect(
                        color = palette.accent,
                        topLeft = Offset(-gap, -gap),
                        size = Size(size.width + gap * 2, size.height + gap * 2),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }
            .clip(shape)
            .background(fill)
            .then(
                // A painted week shows the painting itself, not its average:
                // one bitmap per week and size, shared by every grid.
                if (painting != null && colour != null) {
                    Modifier.drawWithCache {
                        val px = size.width.toInt().coerceAtLeast(1)
                        val bitmap = PaintRenderer.bitmap(painting, px, paper.toArgb(), palette.ink.toArgb())
                        onDrawBehind {
                            if (bitmap != null) {
                                drawImage(
                                    image = bitmap.asImageBitmap(),
                                    srcOffset = IntOffset.Zero,
                                    srcSize = IntSize(bitmap.width, bitmap.height),
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                                    filterQuality = FilterQuality.Medium,
                                )
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .border(borderWidth, border, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = "Week ${fmt(index0 + 1)}, $state$extra"
            }
            .then(if (interactive) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (noteDot) {
            Box(
                Modifier
                    .size(3.dp)
                    .background(if (isPast) palette.paper else palette.ink, CircleShape),
            )
        } else if (isCurrent) {
            Box(
                Modifier
                    .size(3.dp)
                    .background(palette.accent, CircleShape),
            )
        }
    }
}

@Composable
internal fun SheetHandle() {
    val palette = TesseraColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(40.dp)
                .height(4.dp)
                .background(palette.line, CircleShape),
        )
    }
}

/** "heavy and hopeful", lowercase, for prose. */
internal fun moodPhrase(moods: List<String>): String = when {
    moods.isEmpty() -> ""
    moods.size == 1 -> moods[0].lowercase(java.util.Locale.US)
    else -> "${moods[0].lowercase(java.util.Locale.US)} and ${moods[1].lowercase(java.util.Locale.US)}"
}

/**
 * A sheet that answers the finger: it is on screen in about 200ms, moves
 * with the thumb from the handle, and leaves before you can tap twice. The
 * material one felt heavy next to a screen this quiet.
 */
@Composable
internal fun TesseraSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = TesseraColors
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }

    fun dismiss() {
        if (closing) return
        closing = true
        scope.launch {
            reveal.animateTo(1f, androidx.compose.animation.core.tween(140))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        reveal.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.92f, stiffness = 900f),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxPanel = maxHeight * 0.93f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.ink.copy(alpha = 0.38f * (1f - reveal.value)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismiss() },
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxPanel)
                .graphicsLayer {
                    translationY = reveal.value * size.height + drag
                }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(palette.surface)
                .imePadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, delta ->
                                change.consume()
                                drag = (drag + delta).coerceAtLeast(0f)
                            },
                            onDragEnd = {
                                if (drag > 96.dp.toPx()) {
                                    dismiss()
                                } else {
                                    scope.launch {
                                        val from = drag
                                        animate(0f, from, animationSpec = spring(stiffness = 900f)) {
                                                value,
                                                _,
                                            ->
                                            drag = value
                                        }
                                    }
                                }
                            },
                            onDragCancel = { drag = 0f },
                        )
                    },
            ) {
                SheetHandle()
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                content()
            }
        }
    }
}
