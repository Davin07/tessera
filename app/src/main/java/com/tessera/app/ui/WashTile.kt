package com.tessera.app.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tessera.app.core.BrushStroke
import com.tessera.app.core.Coverage
import com.tessera.app.core.Painting
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val GRID = com.tessera.app.core.Coverage.GRID

/** Wet paper is still moving: the wash mixes while it is this fresh. */
private const val DRY_AFTER_MS = 3_600L

private const val MAX_STROKES = 400

private const val MAX_POINTS = 2_048

/** Points the live trail keeps before it is rebuilt from its tail. */
private const val TRAIL_POINTS = 72

/**
 * One square of paper and a wet brush. Strokes are stored in paper
 * coordinates and replayed through [BrushEngine], so the tile on this page,
 * the tile in the mosaic and the tile in the widget are the same painting.
 *
 * Wet strokes mix subtractively where they meet (a red laid over a yellow
 * goes orange, not salmon); the wash dries after a few still seconds, and a
 * stroke laid on dry paper glazes over the top instead of mixing.
 */
@Composable
internal fun WashTile(
    colour: Color?,
    brushColour: Color? = colour,
    complete: Boolean,
    resetKey: Int,
    weekNumber: Long,
    initial: Painting? = null,
    onCoverage: (Float) -> Unit,
    onFillForAccessibility: () -> Unit,
    onPaintingChanged: (Painting) -> Unit = {},
    modifier: Modifier = Modifier,
    side: Dp = 196.dp,
) {
    val palette = TesseraColors
    val shape = RoundedCornerShape(3.dp)
    val pigment = brushColour ?: colour ?: palette.accent
    val tileColour = colour ?: pigment
    // A tile is a physical thing: even on a dark desk it is cream paper, so
    // the pigment behaves the same in both themes.
    val tilePaper = if (palette.isDark) Color(0xFFF4F1E7) else palette.surface
    val density = LocalDensity.current

    val strokes = remember(resetKey) {
        mutableStateListOf<BrushStroke>().apply {
            initial?.strokes?.let(::addAll)
        }
    }
    // Layered pigment is not a cheap blend on a hardware canvas: multiplying
    // and darkening force the surface into software. So a committed stroke is
    // married into one bitmap at the moment the finger lifts, and a frame is
    // then one blit plus the stroke still under the finger.
    val sidePx = with(density) { side.toPx() }
    // Density at 320 is four times cheaper than at 630 and the wash is soft
    // enough that the upscale never shows.
    val surfaceSide = sidePx.toInt().coerceIn(32, 320)
    val paperArgb = tilePaper.toArgb()
    val inkArgb = palette.ink.toArgb()
    val surface = remember(resetKey, surfaceSide, paperArgb, inkArgb) {
        PigmentSurface(surfaceSide, paperArgb, inkArgb)
    }
    // The screen holds a texture of the paper, not the paper. A bitmap that
    // is painted into after it was wrapped keeps its first upload, so every
    // stroke after the first stayed invisible on the page while the bar
    // counted it: the tile looked unchanged, the pigment looked like it was
    // overwriting rather than mixing, and the last cells could never be
    // found. A new wrapper after each deposit is what refreshes the page.
    // A lift only redraws the tile: the wrapper stays, and the draw scope
    // reads this, so a stroke no longer recomposes every composable on the
    // page. The bitmap's own generation makes Skia re-upload it.
    var surfaceRevision by remember(surface) { mutableIntStateOf(0) }
    val surfaceImage = remember(surface) {
        surface.bitmap.asImageBitmap()
    }
    // The dry finish is one transparent layer drawn at full strength and
    // blended at whatever the paper has dried. It used to be twenty-one
    // bitmaps built as the animation crossed each twentieth, which put
    // twenty-one raster passes in the middle of the one animation that
    // must run smooth. Every layer of [DryFinish] scales its alpha by the
    // amount, so one layer and a draw-time alpha is the same picture.
    val finishLayer = remember(surfaceSide, paperArgb, inkArgb) {
        DryFinish.overlay(surfaceSide, paperArgb, inkArgb, 1f)?.asImageBitmap()
    }

    // The stroke under the finger is a vector path in the draw scope, not a
    // bitmap that has to be redrawn and re-uploaded every move: a 320 px
    // texture per touch move was most of the GPU frame on this phone.
    val previewPath = remember(resetKey) { androidx.compose.ui.graphics.Path() }
    var previewRevision by remember(resetKey) { mutableIntStateOf(0) }

    val drawing = remember(resetKey) { mutableStateListOf<Float>() }
    var pressing by remember { mutableStateOf(false) }
    var paperWet by remember { mutableStateOf(false) }
    var touchedAt by remember { mutableLongStateOf(0L) }

    // A page that is opened again starts from the cells the painting already
    // covered. Beginning empty meant the first new stroke reported the bar
    // from nothing and a tile 94% done fell back to 15%.
    val seeded = remember(resetKey) {
        val resumed = initial?.strokes.orEmpty()
        if (resumed.isEmpty()) null else Coverage.cells(resumed)
    }
    val covered = remember(resetKey) { seeded?.copyOf() ?: BooleanArray(GRID * GRID) }
    var coveredCount by remember(resetKey) { mutableIntStateOf(covered.count { it }) }
    var coverage by remember(resetKey) {
        mutableFloatStateOf(
            if (complete) 1f else covered.count { it }.toFloat() / covered.size,
        )
    }
    var reported by remember(resetKey) {
        mutableIntStateOf(
            if (complete) 100 else (covered.count { it } * 100f / covered.size).toInt(),
        )
    }

    // A reopened week is laid down once, here, and the bar is then read
    // from the paper rather than from the stroke points: a wash's fringe
    // covers a cell its brush path never entered, and the bar is what the
    // eye judges the paper by.
    LaunchedEffect(resetKey, surfaceSide) {
        surface.clear()
        strokes.forEach { surface.addStroke(it, Paint.strength(it.wet)) }
        if (strokes.isNotEmpty()) {
            surfaceRevision++
            val cells = surface.cellCoverage(GRID)
            var added = 0
            for (i in cells.indices) {
                if (!covered[i] && cells[i]) {
                    covered[i] = true
                    added++
                }
            }
            if (added > 0) {
                coveredCount += added
                val next = coveredCount.toFloat() / covered.size
                if (next > coverage) {
                    coverage = next
                    reported = (next * 100).toInt()
                    onCoverage(next)
                }
            }
        }
    }

    val settle by animateFloatAsState(
        targetValue = if (complete) 1f else 0f,
        animationSpec = tween(720, easing = FastOutSlowInEasing),
        label = "wash settle",
    )
    // Drying: the sheen leaves the paper, the edge takes a shadow, the wash
    // stops moving. One animation, run by the clock, never by the app.
    val dried by animateFloatAsState(
        targetValue = if (paperWet) 0f else 1f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "wash dry",
    )
    // Drying is drawn in sixths. Every layer of the finish scales its
    // alpha by the amount, so the fade is the same picture between steps
    // and a step is a sixth of a 5% veil: invisible. Animating sixty
    // frames of it redrew the whole tile sixty times, at 20-36 ms a frame
    // on this GPU (measured with the layers split out, which did not help:
    // the tile's display list is re-executed either way).
    val dryStep by remember { derivedStateOf { (dried.coerceIn(0f, 1f) * 6f).roundToInt() } }

    // The paper dries on its own, a few seconds after the last touch.
    LaunchedEffect(touchedAt) {
        if (touchedAt == 0L) return@LaunchedEffect
        while (true) {
            delay(220)
            if (SystemClock.elapsedRealtime() - touchedAt >= DRY_AFTER_MS) {
                paperWet = false
                break
            }
        }
    }
    Box(
        modifier = modifier
            .size(side)
            .shadow(
                elevation = if (complete) 18.dp else 12.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.ink.copy(alpha = 0.08f),
                spotColor = palette.ink.copy(alpha = 0.16f),
            )
            .clip(shape)
            .background(tilePaper)
            .border(
                width = 1.dp,
                color = if (complete) {
                    tileColour.copy(alpha = 0.55f)
                } else {
                    palette.soft.copy(alpha = 0.35f)
                },
                shape = shape,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = if (colour == null) {
                    "Blank tile for week ${fmt(weekNumber)}. Choose a feeling to begin."
                } else if (complete) {
                    "Week ${fmt(weekNumber)} coloured in."
                } else {
                    "Watercolour tile for week ${fmt(weekNumber)}. " +
                        "Drag across it to colour it in."
                }
                customActions = if (colour != null && !complete) {
                    listOf(
                        CustomAccessibilityAction("Fill the tile") {
                            onFillForAccessibility()
                            true
                        },
                    )
                } else {
                    emptyList()
                }
            }
            // Claim the gesture before the page scroll sees it: a quick
            // vertical brush stroke must colour the tile, never scroll.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(brushColour, resetKey, complete) {
                val ink = brushColour ?: colour ?: return@pointerInput
                if (complete) return@pointerInput
                val argb = ink.toArgb()

                // The preview is drawn by the tile's own Canvas from
                // [previewPath]; this only asks it for a new frame. The
                // trail is capped near 40 fps: at 60 the panel sampled
                // moves faster than the eye tracks a wet edge, and each
                // frame is a full-tile composite on this GPU. The stroke
                // itself is deposited at full quality at the lift either
                // way.
                var lastPreview = 0L
                fun renderLive() {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastPreview < 24L) return
                    lastPreview = now
                    previewRevision++
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val coverPx = size.width * BrushEngine.COVER_FRACTION
                    val coverSq = coverPx * coverPx
                    val cellW = w / GRID
                    val cellH = h / GRID

                    // The paper was wet or dry on arrival; that decides
                    // whether this stroke mixes or glazes.
                    val strokeWet = paperWet
                    paperWet = true
                    touchedAt = SystemClock.elapsedRealtime()

                    fun mark(x: Float, y: Float) {
                        val minX = ((x - coverPx) / cellW).toInt().coerceIn(0, GRID - 1)
                        val maxX = ((x + coverPx) / cellW).toInt().coerceIn(0, GRID - 1)
                        val minY = ((y - coverPx) / cellH).toInt().coerceIn(0, GRID - 1)
                        val maxY = ((y + coverPx) / cellH).toInt().coerceIn(0, GRID - 1)
                        var added = 0
                        for (gy in minY..maxY) {
                            val dy = (gy + 0.5f) * cellH - y
                            for (gx in minX..maxX) {
                                val dx = (gx + 0.5f) * cellW - x
                                if (dx * dx + dy * dy <= coverSq) {
                                    val key = gy * GRID + gx
                                    if (!covered[key]) {
                                        covered[key] = true
                                        added++
                                    }
                                }
                            }
                        }
                        if (added > 0) {
                            coveredCount += added
                            val next = coveredCount.toFloat() / covered.size
                            if (next > coverage) {
                                coverage = next
                                val percent = (next * 100).toInt()
                                if (percent != reported) {
                                    reported = percent
                                    onCoverage(next)
                                }
                            }
                        }
                    }

                    // A fast swipe reports two points; the water between them
                    // still counts, so the stroke is sampled along its length.
                    fun markAlong(fromX: Float, fromY: Float, toX: Float, toY: Float) {
                        val dx = toX - fromX
                        val dy = toY - fromY
                        val steps = (sqrt(dx * dx + dy * dy) / (coverPx * 0.35f))
                            .toInt()
                            .coerceIn(1, 128)
                        for (step in 1..steps) {
                            mark(fromX + dx * step / steps, fromY + dy * step / steps)
                        }
                    }

                    var previousX = down.position.x
                    var previousY = down.position.y
                    var previewPoints = 1
                    drawing.add(previousX / w)
                    drawing.add(previousY / h)
                    previewPath.reset()
                    previewPath.moveTo(previousX, previousY)
                    renderLive()
                    try {
                        pressing = true
                        down.consume()
                        mark(previousX, previousY)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // The lift is part of the stroke. A fast swipe
                            // reports its last move well short of where the
                            // finger left the paper, and that tail was the
                            // stretch no brush ever reached.
                            val x = change.position.x
                            val y = change.position.y
                            val dx = x - previousX
                            val dy = y - previousY
                            if (dx * dx + dy * dy > 1f) {
                                if (drawing.size < MAX_POINTS * 2) {
                                    drawing.add(x / w)
                                    drawing.add(y / h)
                                    previewPath.lineTo(x, y)
                                    // The live trail only needs the last
                                    // stretch of paper. Rebuilding it from
                                    // the tail keeps the stroke under the
                                    // finger at a fixed cost instead of
                                    // growing all the way through a sweep:
                                    // a stroked path re-tessellates every
                                    // join on the render thread each frame.
                                    if (previewPoints >= TRAIL_POINTS) {
                                        previewPath.reset()
                                        val from = (previewPoints - TRAIL_POINTS + 1) * 2
                                        val base = drawing.size - from
                                        previewPath.moveTo(drawing[base] * w, drawing[base + 1] * h)
                                        for (i in base + 2 until drawing.size step 2) {
                                            previewPath.lineTo(drawing[i] * w, drawing[i + 1] * h)
                                        }
                                        previewPoints = TRAIL_POINTS
                                    } else {
                                        previewPoints++
                                    }
                                    renderLive()
                                }
                                markAlong(previousX, previousY, x, y)
                                previousX = x
                                previousY = y
                            }
                            if (!change.pressed) break
                            change.consume()
                        }
                    } finally {
                        pressing = false
                    }
                    if (drawing.size >= 2 && strokes.size < MAX_STROKES) {
                        val stroke = BrushStroke(
                            points = drawing.toFloatArray(),
                            argb = argb.toLong() and 0xFFFFFFFFL,
                            wet = strokeWet,
                        )
                        strokes.add(stroke)
                        // Pay for the stroke once, at the lift, not on every
                        // frame it stays on the paper.
                        surface.addStroke(stroke, Paint.strength(stroke.wet))
                        surfaceRevision++
                        val cells = surface.cellCoverage(GRID)
                        var added = 0
                        for (i in cells.indices) {
                            if (!covered[i] && cells[i]) {
                                covered[i] = true
                                added++
                            }
                        }
                        if (added > 0) {
                            coveredCount += added
                            val next = coveredCount.toFloat() / covered.size
                            if (next > coverage) {
                                coverage = next
                                val percent = (next * 100).toInt()
                                if (percent != reported) {
                                    reported = percent
                                    onCoverage(next)
                                }
                            }
                        }
                        val encoded = Painting.of(strokes.toList())
                        onPaintingChanged(encoded)
                    }
                    drawing.clear()
                    previewPath.reset()
                    touchedAt = SystemClock.elapsedRealtime()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val sidePx = size.width
            // Subscribes this draw, and only this draw, to the paper.
            if (surfaceRevision < 0) return@Canvas

            // Every stroke laid so far, then the one under the finger.
            drawImage(
                image = surfaceImage,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(surfaceSide, surfaceSide),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            )
            // The stroke under the finger: the same band the lift will lay,
            // as vector paths. It re-shapes on the next frame without a
            // texture upload.
            if (pressing && previewRevision >= 0) {
                val scale = size.width / surfaceSide.toFloat()
                val brush = BrushEngine.radiusPx(surfaceSide.toFloat()) * 1.85f * scale
                if (drawing.size < 4) {
                    if (drawing.size == 2) {
                        drawCircle(
                            color = pigment.copy(alpha = 70f / 255f),
                            radius = brush * 0.5f,
                            center = Offset(drawing[0] * size.width, drawing[1] * size.height),
                        )
                    }
                } else {
                    // One pass: a second tessellated path under the finger
                    // doubled the stroke geometry for a shade the lift lays
                    // in pigment a moment later anyway.
                    drawPath(
                        path = previewPath,
                        color = pigment.copy(alpha = 66f / 255f),
                        style = Stroke(
                            width = brush * 0.86f,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            // A round join tessellates an arc at every
                            // sampled point; a bevel is invisible on a
                            // brushed stroke and leaves the joins to the
                            // blobs the finger itself draws.
                            join = androidx.compose.ui.graphics.StrokeJoin.Bevel,
                        ),
                    )
                }
            }


            // Nothing finishes the tile but the hand: once most of it is wet,
            // the cells still dry are hinted so the last gaps can be found
            // instead of hunted.
            // While the brush is down the hints are paper under the finger:
            // drawing thirty discs behind a live stroke is work nobody sees.
            if (!complete && !pressing && coverage > COLOUR_HINT_FROM) {
                val hint = ((coverage - COLOUR_HINT_FROM) / (1f - COLOUR_HINT_FROM))
                    .coerceIn(0f, 1f)
                val cellW = size.width / GRID
                val cellH = size.height / GRID
                // A dry patch is paper, so it is drawn as paper: a soft
                // paler disc. A ring around it read as a control, which is
                // the last thing a wash should look like.
                val glow = Color.White.copy(alpha = 0.30f + 0.34f * hint)
                for (gy in 0 until GRID) {
                    for (gx in 0 until GRID) {
                        if (covered[gy * GRID + gx]) continue
                        val cellCenter = Offset((gx + 0.5f) * cellW, (gy + 0.5f) * cellH)
                        // A flat disc, not a gradient: at ninety per cent
                        // there can be thirty of these, and they are drawn
                        // on every frame of every stroke.
                        drawCircle(
                            color = glow.copy(alpha = glow.alpha * 0.42f),
                            radius = cellW * 0.46f,
                            center = cellCenter,
                        )
                    }
                }
            }

            // Wet paper is glossy and the pigment sits deep in it. The sheet
            // is tilted toward the light, so the gloss is strongest along the
            // top and gone by a third of the way down. As the water leaves,
            // the gloss leaves with it.
            val wetness = 1f - dryStep.toFloat() / 6f
            if (wetness > 0.01f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.06f * wetness),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.42f,
                    ),
                )
            }
            // The dry look is the same finish the saved tile gets, blended
            // in at whatever amount the paper has dried. Bare paper has
            // nothing to dry.
            val dry = (dryStep.toFloat() / 6f).coerceAtLeast(settle)
            if (dry > 0.01f && (strokes.isNotEmpty() || complete)) {
                val layer = finishLayer
                if (layer != null) {
                    drawImage(
                        image = layer,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(layer.width, layer.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        alpha = dry.coerceIn(0f, 1f),
                    )
                }
            }

            if (!complete && strokes.isEmpty()) {
                val inset = 8.dp.toPx()
                drawRoundRect(
                    color = pigment.copy(alpha = 0.30f),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = Stroke(
                        width = 1.1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(5.dp.toPx(), 6.dp.toPx()),
                        ),
                    ),
                )
            }
        }
    }
}

/**
 * A finished painting on paper, drawn from its strokes at whatever size it is
 * asked for. Used where the tile is shown and cannot be painted.
 */
@Composable
internal fun PaintingTile(
    painting: Painting,
    paper: Color,
    modifier: Modifier = Modifier,
) {
    val ink = TesseraColors.ink
    val painted = remember(painting, paper, ink) {
        PaintRenderer.render(painting, 320, paper.toArgb(), ink.toArgb())
    }
    Canvas(modifier) {
        drawImage(
            image = painted.asImageBitmap(),
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(painted.width, painted.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        )
    }
}

private fun SnapshotStateList<Float>.toFloatArray(): FloatArray {
    val out = FloatArray(size)
    for (i in indices) out[i] = get(i)
    return out
}
