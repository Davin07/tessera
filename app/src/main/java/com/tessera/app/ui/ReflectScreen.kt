package com.tessera.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tessera.app.core.Coverage
import com.tessera.app.core.LifeCalendar
import com.tessera.app.core.LifeStatus
import com.tessera.app.core.Painting
import com.tessera.app.data.MarkMode
import com.tessera.app.data.WeekDraft
import com.tessera.app.data.WeekReflection
import java.util.Locale

/**
 * The weekly ritual, in three windows: how the week felt (which is also the
 * colour it gets, and the line it is remembered by), a wash laid over the
 * tile by hand, and the tile placed into the mosaic.
 */
/** A box for the painting in progress: written every lift, never read by layout. */
internal class PaintingHolder(var value: Painting?)

@Composable
internal fun ReflectScreen(
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    initialIndex: Long,
    onSave: (Long, WeekReflection) -> Unit,
    onClose: () -> Unit,
    draftsFlow: kotlinx.coroutines.flow.Flow<Map<Long, WeekDraft>> =
        kotlinx.coroutines.flow.flowOf(emptyMap()),
    onDraft: (Long, WeekDraft?) -> Unit = { _, _ -> },
) {
    var target by remember(initialIndex) {
        mutableLongStateOf(initialIndex.coerceIn(0L, status.currentIndex0))
    }
    val existing = reflections[target]
    // Only the ritual listens to drafts, so a lift writes here and nowhere
    // the shell has to recompose.
    val drafts by draftsFlow.collectAsState(initial = emptyMap())
    val draft = drafts[target]
    var step by remember(target) { mutableIntStateOf(0) }
    // Feelings come back with the painting: asking for them again would be
    // asking the person to start over, and picking them clears the paper.
    var moods by remember(target) {
        mutableStateOf<List<String>>(
            existing?.moods.orEmpty().ifEmpty { draft?.moods.orEmpty() },
        )
    }
    var note by remember(target) { mutableStateOf(existing?.note.orEmpty()) }
    // A painting read back from storage knows how much of the paper it has
    // already covered. The bar has to show that, or the person is told to
    // paint a tile that is standing in front of them.
    val coverage = remember(target) {
        mutableFloatStateOf(
            if (existing?.colourArgb != null) 1f
            else Coverage.fraction(draft?.painting?.strokes.orEmpty()),
        )
    }
    var complete by remember(target) {
        val resumed = Coverage.fraction(draft?.painting?.strokes.orEmpty())
        mutableStateOf(existing?.colourArgb != null || resumed >= COLOUR_THRESHOLD)
    }
    var painting by remember(target) { mutableStateOf(existing?.painting) }
    // The painting in progress is not screen state. Every lift used to write
    // it back, which recomposed the whole page in the frame that also had to
    // deposit the last stroke, and that was the hitch at the end of a stroke.
    // The tile writes here instead; the page reads it only to save.
    val inFlight = remember(target) { PaintingHolder(existing?.painting ?: draft?.painting) }
    fun draftOf(strokes: Painting?): WeekDraft = WeekDraft(
        mood = moods.getOrNull(0).orEmpty(),
        moodSecondary = moods.getOrNull(1).orEmpty(),
        painting = strokes,
    )
    // The store arrives a frame or two after the window opens. A draft that
    // lands while the paper is still untouched is the work being resumed;
    // once a stroke is down it is not overwritten. The tile lays its strokes
    // down from [initial] on the reset key, so the resume goes through it.
    var draftTaken by remember(target) { mutableStateOf(false) }
    var resetNonce by remember(target) { mutableIntStateOf(0) }
    LaunchedEffect(draft?.painting?.encoded, draft?.moods) {
        val resume = draft?.painting ?: return@LaunchedEffect
        if (draftTaken || inFlight.value != null || coverage.floatValue > 0f) {
            return@LaunchedEffect
        }
        val resumed = Coverage.fraction(resume.strokes)
        if (resumed <= 0f) return@LaunchedEffect
        draftTaken = true
        if (moods.isEmpty()) moods = draft.moods
        painting = resume
        inFlight.value = resume
        coverage.floatValue = resumed
        if (resumed >= COLOUR_THRESHOLD) complete = true
        resetNonce++
    }
    var brushIndex by remember(target) { mutableIntStateOf(0) }
    var previousComplete by remember(target) {
        mutableStateOf(existing?.colourArgb != null)
    }

    val pigments = remember(moods) { moods.mapNotNull { feeling(it) } }
    val mixedArgb = remember(moods) { reflectionColour(moods) }
    val brushArgb = pigments.getOrNull(brushIndex)?.argb ?: mixedArgb

    val haptic = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    val weekStart = LifeCalendar.weekStart(status.dob, target, status.weekStartDay)
    val weekEnd = LifeCalendar.weekEnd(status.dob, target, status.weekStartDay)
    val isCurrent = target == status.currentIndex0

    LaunchedEffect(step, target) { scroll.animateScrollTo(0) }
    LaunchedEffect(complete) {
        if (complete && !previousComplete) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousComplete = complete
    }

    fun chooseFeeling(word: String) {
        val next = when {
            moods.contains(word) -> moods - word
            moods.size < 2 -> moods + word
            else -> listOf(moods[0], word)
        }
        if (next == moods) return
        moods = next
        brushIndex = 0
        if (coverage.floatValue > 0f || painting?.isEmpty == false) {
            coverage.floatValue = 0f
            complete = false
            // An empty painting, not null: the wash step falls back to
            // the week's saved painting when this is null, so "null"
            // brought the old wash back with the bar at zero.
            painting = Painting.EMPTY
            inFlight.value = null
            draftTaken = true
            onDraft(target, null)
            resetNonce++
        }
    }

    fun startAgain() {
        coverage.floatValue = 0f
        complete = false
        painting = Painting.EMPTY
        inFlight.value = null
        draftTaken = true
        onDraft(target, null)
        resetNonce++
    }

    // Placed is the end of the ritual: back closes it rather than returning
    // to a wash that is already on the paper. "Change the tile" is the way
    // back in, and it is offered on the placed screen.
    BackHandler {
        if (step == 2) onClose() else if (step > 0) step-- else onClose()
    }

    PaperBackdrop(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
            ) {
                TextButton(
                    onClick = {
                        if (step == 2) onClose() else if (step > 0) step-- else onClose()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .align(Alignment.CenterStart),
                ) {
                    Text(
                        if (step == 1) "Back" else "Close",
                        style = MaterialTheme.typography.labelLarge,
                        color = TesseraColors.soft,
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(3) { index ->
                        Box(
                            Modifier
                                .width(20.dp)
                                .height(2.dp)
                                .background(
                                    color = when {
                                        index == step -> TesseraColors.accent
                                        index < step -> TesseraColors.accent.copy(alpha = 0.55f)
                                        else -> TesseraColors.soft.copy(alpha = 0.45f)
                                    },
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
                Text(
                    "Week ${fmt(target + 1)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TesseraColors.soft,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .border(1.dp, TesseraColors.hairline, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // The wash page does not scroll: a vertical brush stroke
                    // must colour the tile, never move the page under it.
                    .then(if (step == 1) Modifier else Modifier.verticalScroll(scroll))
                    .padding(horizontal = 20.dp),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (fadeIn(tween(150)) + slideInHorizontally(tween(180)) { it / 18 }) togetherWith
                            (fadeOut(tween(90)) + slideOutHorizontally(tween(140)) { -it / 22 })
                    },
                    label = "reflect step",
                    modifier = Modifier.fillMaxWidth(),
                ) { current ->
                    Column(
                        modifier = if (current == 1) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    ) {
                        when (current) {
                            0 -> FeelStep(
                                moods = moods,
                                onFeeling = ::chooseFeeling,
                                note = note,
                                onNoteChange = { note = it },
                                weekNumber = target + 1,
                                weekStart = weekStart,
                                weekEnd = weekEnd,
                                isCurrent = isCurrent,
                                mixedArgb = mixedArgb,
                                onTargetChange = { next ->
                                    if (next in 0L..status.currentIndex0) target = next
                                },
                                canGoBack = target > 0,
                                canGoForward = target < status.currentIndex0,
                            )
                            1 -> WashStep(
                                target = target,
                                colour = mixedArgb,
                                pigments = pigments,
                                brushIndex = brushIndex,
                                onBrush = { brushIndex = it },
                                coverage = coverage,
                                complete = complete,
                                resetNonce = resetNonce,
                                onCoverage = { value ->
                                    coverage.floatValue = value
                                    if (!complete && value >= COLOUR_THRESHOLD) complete = true
                                },
                                onStartAgain = ::startAgain,
                                onFill = {
                                    coverage.floatValue = 1f
                                    complete = true
                                },
                                painting = painting ?: existing?.painting ?: draft?.painting,
                                onPainting = {
                                    inFlight.value = it
                                    onDraft(target, draftOf(it))
                                },
                            )
                            else -> PlacedStep(
                                target = target,
                                moods = moods,
                                colourArgb = mixedArgb,
                                note = note,
                                status = status,
                                reflections = reflections,
                                painting = painting,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(30.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TesseraColors.surface)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Hairline()
                Spacer(Modifier.height(12.dp))
                when (step) {
                    0 -> if (moods.isEmpty()) {
                        QuietHint("Pick a feeling to begin.")
                    } else {
                        PrimaryAction(
                            label = "Colour the tile",
                            onClick = { step = 1 },
                        )
                    }
                    1 -> if (!complete) {
                        CoverageHint(coverage)
                    } else {
                        PrimaryAction(
                            label = "Place the tile",
                            enabled = mixedArgb != null,
                            onClick = {
                            onSave(
                                target,
                                WeekReflection(
                                    note = note.trim(),
                                    mood = moods.getOrNull(0).orEmpty(),
                                    moodSecondary = moods.getOrNull(1).orEmpty(),
                                    colourArgb = mixedArgb,
                                    mode = MarkMode.COLOUR,
                                    painting = inFlight.value,
                                ),
                            )
                                painting = inFlight.value
                                step = 2
                            },
                        )
                    }
                    else -> {
                        PrimaryAction(label = "Back to this week", onClick = onClose)
                        Spacer(Modifier.height(6.dp))
                        QuietLink(
                            label = "Change the tile",
                            onClick = { step = 0 },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekPager(
    weekStart: java.time.LocalDate,
    weekEnd: java.time.LocalDate,
    isCurrent: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onTargetChange: (Long) -> Unit,
    target: Long,
) {
    val palette = TesseraColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = { onTargetChange(target - 1) },
            enabled = canGoBack,
            modifier = Modifier.size(48.dp),
        ) {
            Text(
                "‹",
                style = MaterialTheme.typography.headlineMedium,
                color = if (canGoBack) palette.soft else palette.hairline,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                weekRange(weekStart, weekEnd),
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) palette.accent else palette.soft,
            )
        }
        TextButton(
            onClick = { onTargetChange(target + 1) },
            enabled = canGoForward,
            modifier = Modifier.size(48.dp),
        ) {
            Text(
                "›",
                style = MaterialTheme.typography.headlineMedium,
                color = if (canGoForward) palette.soft else palette.hairline,
            )
        }
    }
}

@Composable
private fun FeelStep(
    moods: List<String>,
    onFeeling: (String) -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
    weekNumber: Long,
    weekStart: java.time.LocalDate,
    weekEnd: java.time.LocalDate,
    isCurrent: Boolean,
    mixedArgb: Long?,
    onTargetChange: (Long) -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
) {
    val palette = TesseraColors
    WeekPager(
        weekStart = weekStart,
        weekEnd = weekEnd,
        isCurrent = isCurrent,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        onTargetChange = onTargetChange,
        target = weekNumber - 1,
    )

    Spacer(Modifier.height(8.dp))
    Text(
        "How did it feel?",
        style = MaterialTheme.typography.headlineMedium,
        color = palette.ink,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        "The feeling is the colour. Two, if the week held two things.",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.soft,
    )

    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Feelings.chunked(2).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { feeling ->
                    val selected = moods.contains(feeling.word)
                    val pigment = Color(feeling.argb.toInt())
                    // The chip takes the pigment when it is chosen: a short
                    // swell and a colour that arrives, rather than a jump.
                    val fill by animateColorAsState(
                        targetValue = if (selected) pigment.copy(alpha = 0.16f) else palette.surface,
                        animationSpec = tween(180),
                        label = "feel fill",
                    )
                    val edge by animateColorAsState(
                        targetValue = if (selected) {
                            pigment.copy(alpha = 0.80f)
                        } else {
                            palette.hairline
                        },
                        animationSpec = tween(180),
                        label = "feel edge",
                    )
                    val edgeWidth by animateDpAsState(
                        targetValue = if (selected) 1.5.dp else 1.dp,
                        animationSpec = spring(stiffness = 900f),
                        label = "feel edge width",
                    )
                    val lift by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 620f),
                        label = "feel lift",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .graphicsLayer {
                                val s = 1f + 0.014f * lift
                                scaleX = s
                                scaleY = s
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(fill)
                            .border(
                                width = edgeWidth,
                                color = edge,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .toggleable(
                                value = selected,
                                role = Role.Checkbox,
                                onValueChange = { onFeeling(feeling.word) },
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    val s = 1f + 0.18f * lift
                                    scaleX = s
                                    scaleY = s
                                }
                                .background(pigment, CircleShape)
                                .border(
                                    width = 1.dp,
                                    color = palette.ink.copy(alpha = 0.12f),
                                    shape = CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            feeling.word,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.ink,
                            maxLines = 1,
                        )
                    }
                }
                if (line.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    val mixed = mixedArgb
    if (moods.size == 2 && mixed != null) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            pigmentsRow(moods)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(mixed.toInt()))
                    .border(1.dp, palette.ink.copy(alpha = 0.14f), RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                mixedPhrase(moods),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                ),
                color = palette.soft,
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    Text(
        "A line about this week",
        style = MaterialTheme.typography.titleMedium,
        color = palette.ink,
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = {
            Text(
                "The week the letter came. I knew before I opened it.",
                style = MaterialTheme.typography.bodyMedium,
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
    Spacer(Modifier.height(6.dp))
    Text(
        "Only on this phone. Nobody else reads it.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.soft,
    )
}

@Composable
private fun pigmentsRow(moods: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        moods.forEach { word ->
            feeling(word)?.let { f ->
                Box(
                    Modifier
                        .size(18.dp)
                        .background(Color(f.argb.toInt()), CircleShape),
                )
            }
        }
    }
}

/** "Heavy and hopeful" or "Heavy with hopeful", lowercased after the first. */
internal fun mixedPhrase(moods: List<String>): String = when {
    moods.isEmpty() -> ""
    moods.size == 1 -> moods[0]
    else -> "${moods[0]} and ${moods[1].lowercase(Locale.US)}"
}

@Composable
private fun WashStep(
    target: Long,
    colour: Long?,
    pigments: List<Feeling>,
    brushIndex: Int,
    onBrush: (Int) -> Unit,
    coverage: androidx.compose.runtime.MutableFloatState,
    complete: Boolean,
    resetNonce: Int,
    onCoverage: (Float) -> Unit,
    onStartAgain: () -> Unit,
    onFill: () -> Unit,
    painting: Painting?,
    onPainting: (Painting) -> Unit,
) {
    val palette = TesseraColors
    val active = pigments.getOrNull(brushIndex)?.argb ?: colour

    Column(modifier = Modifier.fillMaxSize()) {
    Spacer(Modifier.height(6.dp))
    Text(
        "Colour it in",
        style = MaterialTheme.typography.headlineMedium,
        color = palette.ink,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        when {
            complete -> "It has dried."
            pigments.size > 1 -> "Drag the wet brush across the tile. Wet paint mixes."
            else -> "Drag the wet brush across the tile."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = palette.soft,
    )

    if (pigments.size > 1) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pigments.forEachIndexed { index, pigment ->
                val selected = index == brushIndex
                val fill by animateColorAsState(
                    targetValue = if (selected) palette.surface else Color.Transparent,
                    animationSpec = tween(160),
                    label = "pigment fill",
                )
                val edge by animateColorAsState(
                    targetValue = if (selected) palette.ink else palette.hairline,
                    animationSpec = tween(160),
                    label = "pigment edge",
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(fill)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = edge,
                            shape = RoundedCornerShape(11.dp),
                        )
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onBrush(index) },
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .background(Color(pigment.argb.toInt()), CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pigment.word,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.ink,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Tap a feeling to switch pigment. The two mix where they meet.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.soft,
        )
    }

    Spacer(Modifier.height(6.dp))
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        contentAlignment = Alignment.Center,
    ) {
        // The tile takes what is left of the page, never more: this step does
        // not scroll, because a vertical stroke belongs to the paper.
        val side = minOf(240.dp, maxHeight - 30.dp)
        WashTile(
            colour = colour?.let { Color(it.toInt()) },
            brushColour = (active ?: colour)?.let { Color(it.toInt()) },
            complete = complete,
            resetKey = resetNonce,
            weekNumber = target + 1,
            onCoverage = onCoverage,
            onFillForAccessibility = onFill,
            initial = painting,
            onPaintingChanged = onPainting,
            side = side,
        )
    }
    Spacer(Modifier.height(12.dp))
    CoverageBar(coverage = coverage, complete = complete)
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverageLabel(coverage = coverage, complete = complete, modifier = Modifier.weight(1f))
        QuietLink(
            label = "Start again",
            onClick = onStartAgain,
            color = palette.soft,
        )
    }
    }
}

@Composable
private fun PlacedStep(
    target: Long,
    moods: List<String>,
    colourArgb: Long?,
    note: String,
    status: LifeStatus,
    reflections: Map<Long, WeekReflection>,
    painting: Painting?,
) {
    val palette = TesseraColors
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
    )
    val alpha by animateFloatAsState(targetValue = if (shown) 1f else 0f)
    val placedReflection = remember(target, moods, colourArgb, note, painting) {
        WeekReflection(
            note = note,
            mood = moods.getOrNull(0).orEmpty(),
            moodSecondary = moods.getOrNull(1).orEmpty(),
            colourArgb = colourArgb,
            mode = MarkMode.COLOUR,
            painting = painting,
        )
    }
    val shownReflections = remember(reflections, target, placedReflection) {
        reflections + (target to placedReflection)
    }

    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.weight(1f))
        PlacedTile(
            target = target,
            colourArgb = colourArgb,
            painting = painting,
            modifier = Modifier.scale(scale).alpha(alpha),
        )
        Spacer(Modifier.weight(1f))
    }

    Spacer(Modifier.height(22.dp))
    Text(
        "Placed.",
        style = MaterialTheme.typography.displayMedium,
        color = palette.ink,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(2.dp))
    Text(
        "It is part of the mosaic now.",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.soft,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    if (moods.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
            "It felt ${moodPhrase(moods)}.",
            style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
            color = palette.ink,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }

    if (note.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Text(
            "“$note”",
            style = MaterialTheme.typography.bodyLarge,
            color = palette.soft,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }

    Spacer(Modifier.height(24.dp))
    Hairline()
    Spacer(Modifier.height(16.dp))
    val targetYear = (target / LifeCalendar.WEEKS_PER_ROW).toInt()
    val chunk = ((target % LifeCalendar.WEEKS_PER_ROW) / 13).toInt()
    val chunkStart0 = targetYear * LifeCalendar.WEEKS_PER_ROW + chunk * 13L
    val rowStart = LifeCalendar.weekStart(status.dob, chunkStart0, status.weekStartDay)
    val rowEnd = LifeCalendar.weekEnd(status.dob, chunkStart0 + 12, status.weekStartDay)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(
            "Year ${targetYear + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.soft,
        )
        Spacer(Modifier.weight(1f))
        Text(
            weekRange(rowStart, rowEnd),
            style = MaterialTheme.typography.labelMedium,
            color = palette.soft,
        )
    }
    Spacer(Modifier.height(8.dp))
    YearStrip(
        status = status,
        reflections = shownReflections,
        selectedIndex0 = target,
        onSelect = {},
        row = targetYear,
        interactive = false,
        onlyChunk = chunk,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PlacedTile(
    target: Long,
    colourArgb: Long?,
    painting: Painting?,
    modifier: Modifier = Modifier,
) {
    val palette = TesseraColors
    val fill = colourArgb?.let { Color(it.toInt()) } ?: palette.surface
    val paper = if (palette.isDark) Color(0xFFF4F1E7) else palette.surface
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(3.dp)
        if (painting != null && !painting.isEmpty) {
            PaintingTile(
                painting = painting,
                paper = paper,
                modifier = Modifier
                    .size(196.dp)
                    .shadow(18.dp, shape, clip = false)
                    .clip(shape)
                    .border(1.dp, fill.copy(alpha = 0.55f), shape),
            )
        } else {
            WashTile(
                colour = fill,
                complete = true,
                resetKey = 0,
                weekNumber = target + 1,
                onCoverage = {},
                onFillForAccessibility = {},
            )
        }
    }
}

@Composable
private fun QuietHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = TesseraColors.soft,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(top = 16.dp),
        textAlign = TextAlign.Center,
    )
}

/** Small leaves read the coverage state themselves, so a stroke does not
 *  recompose the step around it. */
@Composable
private fun CoverageBar(
    coverage: androidx.compose.runtime.MutableFloatState,
    complete: Boolean,
) {
    val palette = TesseraColors
    val shown by animateFloatAsState(
        targetValue = if (complete) 1f else coverage.floatValue,
        animationSpec = tween(320),
        label = "coverage",
    )
    Box(
        modifier = Modifier
            .width(214.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(palette.hairline),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(shown.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(palette.accent, CircleShape),
        )
    }
}

@Composable
private fun CoverageLabel(
    coverage: androidx.compose.runtime.MutableFloatState,
    complete: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = TesseraColors
    val percent = (coverage.floatValue * 100).toInt()
    Text(
        if (complete) "Coloured in. The tile is yours." else "$percent% coloured",
        style = MaterialTheme.typography.bodySmall.copy(
            fontStyle = if (complete) FontStyle.Italic else FontStyle.Normal,
        ),
        color = if (complete) palette.ink else palette.soft,
        modifier = modifier,
    )
}

@Composable
private fun CoverageHint(coverage: androidx.compose.runtime.MutableFloatState) {
    val percent = (coverage.floatValue * 100).toInt()
    QuietHint(
        if (coverage.floatValue >= COLOUR_HINT_FROM) {
            "$percent% coloured. A few dry patches left."
        } else {
            "$percent% coloured. Keep going."
        },
    )
}
