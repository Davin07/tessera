package com.tessera.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.LruCache
import com.tessera.app.core.BrushStroke
import com.tessera.app.core.Painting
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Paper holding pigment, mixed the way pigment mixes.
 *
 * A pixel is not a colour here, it is an optical density per channel (K/S in
 * the Kubelka-Munk sense). A stroke adds density in proportion to its
 * pigment's absorption, so two pigments laid over one another add their
 * absorptions: red over yellow goes orange, blue over yellow goes green, all
 * three go brown. Nothing covers anything. The reflection is read back
 * through Kubelka-Munk, one lookup table per channel, so a pixel costs three
 * array reads.
 *
 * Water is what the paper itself does, and water does not stop where the
 * brush did. After every deposit the wash is run as a wet process over the
 * pigment that is already there: the water carries strength level, merges a
 * fresh swipe into the wash it lands on, gathers at the drying front, and
 * settles into the tooth of the paper. That is why several sweeps read as
 * one wash instead of a stack of bands.
 */
/** Colour distance from bare paper at which a pixel reads as painted. */
private const val PAINTED_DELTA = 24

internal class PigmentSurface(
    /** Width of the density grid; the bitmap is this square. */
    val side: Int,
    private val paperArgb: Int,
    private val inkArgb: Int,
) {
    private val paperLinear = DoubleArray(3) { channel(paperArgb, it) }
    private val rLut = lutFor(paperLinear[0])
    private val gLut = lutFor(paperLinear[1])
    private val bLut = lutFor(paperLinear[2])

    private val density = ByteArray(side * side * 3)
    private val pixels = IntArray(side * side) { paperArgb }
    val bitmap: Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas: Canvas = Canvas(bitmap)

    private val mask: Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    private val maskCanvas: Canvas = Canvas(mask)
    private val maskPixels = IntArray(side * side)

    // Scratch for one stroke's box, grown once and reused: the wet process
    // runs at every lift, and allocating three planes per stroke is garbage
    // the collector would come back for during painting.
    private var planeA = ByteArray(0)
    private var planeB = ByteArray(0)
    private var planeB2 = ByteArray(0)
    private var planeB3 = ByteArray(0)
    private var planeTmp = ByteArray(0)
    private var coverage = ByteArray(0)
    private var edgePlane = ByteArray(0)

    init {
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
    }

    fun clear() {
        java.util.Arrays.fill(density, 0)
        val paper = bitmap.getPixel(0, 0)
        java.util.Arrays.fill(pixels, paper)
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
        maskCanvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
    }

    /**
     * One stroke, deposited and then wetted. The path is stamped into a
     * ragged mask (the paper, not a Gaussian, frayes the edge), pigment is
     * laid under it, and the wet process then merges, pools and granulates
     * the wash as one body.
     */
    fun addStroke(stroke: BrushStroke, strength: Float) {
        if (stroke.count == 0 || strength <= 0f) return
        val half = BrushEngine.radiusPx(side.toFloat())
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var length = 0f
        var lastX = 0f
        var lastY = 0f
        for (i in 0 until stroke.count) {
            val x = stroke.x(i) * side
            val y = stroke.y(i) * side
            if (i > 0) {
                val dx = x - lastX
                val dy = y - lastY
                length += sqrt(dx * dx + dy * dy)
            }
            lastX = x
            lastY = y
            if (x < minX) minX = x
            if (y < minY) minY = y
            if (x > maxX) maxX = x
            if (y > maxY) maxY = y
        }
        // The box holds the mask's ragged tail and one wet reach of paper
        // around it, so a seam with the neighbouring sweep is inside the
        // box the water is run over.
        val pad = half * 1.55f + 4f
        val x0 = (minX - pad).toInt().coerceIn(0, side - 1)
        val y0 = (minY - pad).toInt().coerceIn(0, side - 1)
        val x1 = (maxX + pad).toInt().coerceIn(0, side - 1)
        val y1 = (maxY + pad).toInt().coerceIn(0, side - 1)
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        if (w < 2 || h < 2) return

        // A dot left by a still hand pools and blooms; a drag spends its
        // water along the way.
        val isDab = length < half * 0.9f

        // A quick stroke reports its points far apart, and a quick brush is
        // a drier, thinner one. Spacing is the only trace of speed a stored
        // stroke carries, and it is enough to keep a flick from lying on the
        // paper like a slow drag.
        val spacing = if (stroke.count > 1) length / (stroke.count - 1) else 0f
        val haste = (spacing / (half * 0.9f)).coerceIn(0f, 1f)
        val widthScale = 1.10f - 0.26f * haste

        stampMask(stroke, half, widthScale, x0, y0, w, h, stroke.wet)
        // The box, read where it was drawn. Reading from the mask's corner
        // instead took whatever a previous stroke had left up there.
        mask.getPixels(maskPixels, 0, w, x0, y0, w, h)

        val argb = stroke.argb.toInt()
        val ksR = pigmentKs(argb, 0)
        val ksG = pigmentKs(argb, 1)
        val ksB = pigmentKs(argb, 2)
        val strengthByte = (strength * (1f - 0.14f * haste) * 255f).toInt().coerceIn(0, 255)
        // Every stroke gets its own grain, so two strokes do not stipple the
        // same cells and the texture never repeats down the paper.
        val seed = (length.toInt() * 31 + stroke.count * 17 + argb) and 0xFFFF
        val granulation = granulationOf(argb)

        deposit(x0, y0, w, h, strengthByte, ksR, ksG, ksB, seed, granulation)

        if (side >= 64) {
            // Water keeps moving after the brush has gone: a drop left
            // standing spreads with a lobed front and gathers at its edge.
            // A drag spends its water along the way and its end pools
            // under the pooling pass; a second bloom there read as a pale
            // halo with a ring, which is a stain, not a wash.
            if (stroke.wet && isDab) {
                bloom(lastX, lastY, half, 0.85f, seed xor 0x5A5A)
            }
            wetProcess(x0, y0, w, h, half, stroke.wet, seed, granulation)
        }

        upload(x0, y0, w, h)
    }

    /**
     * Pigment under the mask. The mask is not a soft falloff: its edge is a
     * ragged cut made on the paper's tooth, and the faint surviving points
     * are the wicking fringe of a wash. Load varies across the stroke, and
     * pigment packs into the tooth as it lands.
     */
    private fun deposit(
        x0: Int,
        y0: Int,
        w: Int,
        h: Int,
        strengthByte: Int,
        ksR: Int,
        ksG: Int,
        ksB: Int,
        seed: Int,
        granulation: Int,
    ) {
        for (y in y0 until y0 + h) {
            val rowM = (y - y0) * w
            val toothRow = (y and 255) shl 8
            // The wash's clouds belong to the sheet, not to the stroke:
            // the same field under every coat is why a filled tile has
            // broad passages of lighter and deeper paint, and why that
            // structure survives when the water levels the brush marks.
            val texRow = ((y shr 1) and 255) shl 8
            for (x in x0 until x0 + w) {
                val covered = maskPixels[rowM + x - x0] ushr 24
                if (covered == 0) continue
                val tooth = TOOTH[toothRow or (x and 255)].toInt() and 0xFF
                // The edge of a wash is where water runs out on the paper's
                // tooth, not a Gaussian. Keeping the pixel only where the
                // tooth stands high leaves ragged points and pale fingers;
                // a smooth falloff there read as an airbrush.
                if (covered < 255 && (255 - covered) > tooth) continue
                // The brush runs wet and thin across the sheet, so the load
                // is not even along the stroke.
                val cloud = TEX[texRow or ((x shr 1) and 255)].toInt() and 0xFF
                val load = 158 + cloud * 96 / 255
                var amount = ((covered * strengthByte) shr 8) * load shr 8
                if (amount <= 0) continue
                // Granulation as it lands: pigment is particles and the
                // tooth decides where they stop.
                val settle = (tooth - 128) * granulation shr 10
                amount += (amount * settle) shr 8
                if (amount <= 0) continue

                val at = (y * side + x) * 3
                // Paper holds only so much pigment, so a further pass has a
                // little less room. A light bound: a heavy one reads as the
                // lower colour glazing through instead of mixing.
                val curR = density[at].toInt() and 0xFF
                val curG = density[at + 1].toInt() and 0xFF
                val curB = density[at + 2].toInt() and 0xFF
                val roomR = 255 - curR * curR / CAPACITY
                val roomG = 255 - curG * curG / CAPACITY
                val roomB = 255 - curB * curB / CAPACITY
                density[at] = (curR + ((amount * ksR * roomR) shr 16))
                    .coerceIn(0, 255).toByte()
                density[at + 1] = (curG + ((amount * ksG * roomG) shr 16))
                    .coerceIn(0, 255).toByte()
                density[at + 2] = (curB + ((amount * ksB * roomB) shr 16))
                    .coerceIn(0, 255).toByte()
            }
        }
    }

    /**
     * The wet process over one box: the wash already on the paper is water,
     * not paint, so a fresh stroke mingles with it (the two sweeps read as
     * one body, and no pale seam is left where the brush ran out), the
     * water gathers at the front where it meets dry paper, and the pigment
     * settles into the tooth. The pass blurs the paper once, the paper's
     * edge once, and each pigment channel once, then reads all three in a
     * single walk over the box: the texture is a property of the pixel, not
     * of the channel, so it is worked out once.
     */
    private fun wetProcess(
        x0: Int,
        y0: Int,
        w: Int,
        h: Int,
        half: Float,
        wet: Boolean,
        seed: Int,
        granulation: Int,
    ) {
        val n = w * h
        ensure(n)
        val cov = coverage
        val edge = edgePlane
        // Painted paper carries water; bare paper does not.
        var painted = false
        for (y in 0 until h) {
            val row = (y0 + y) * side
            val rowM = y * w
            for (x in 0 until w) {
                val at = (row + x0 + x) * 3
                val sum = (density[at].toInt() and 0xFF) +
                    (density[at + 1].toInt() and 0xFF) +
                    (density[at + 2].toInt() and 0xFF)
                val wetHere = sum > 12
                cov[rowM + x] = if (wetHere) 255.toByte() else 0
                if (wetHere) painted = true
            }
        }
        if (!painted) return

        // The local body of the wash: how far the water can reach in one
        // lift. It is also the scale the interior is levelled at, so a
        // filled tile is a wash with a grain, not a grid of ribbons. The
        // reach is wider than two brush widths, because the sweeps a hand
        // fills a tile with land about one brush width apart, and a
        // shorter reach left the step where each coat ended readable.
        val reach = (half * 1.55f).toInt().coerceIn(4, 36)
        // The gathered line is a property of the paper's edge, not of the
        // water's reach: reading it off the wide body blur put the whole
        // width of a narrow stroke inside the "edge", and a drag was
        // ringed like a drawn outline. The front is read at brush scale.
        val poolReach = (half * 0.40f).toInt().coerceIn(2, 10)
        java.lang.System.arraycopy(cov, 0, edge, 0, n)
        blur(cov, planeB, w, h, reach)
        blur(edge, planeB, w, h, poolReach)

        // The three pigment bodies, blurred: one per channel, the same
        // box walk as the pigment itself.
        val bodies = arrayOf(planeA, planeB2, planeB3)
        for (c in 0 until 3) {
            val plane = bodies[c]
            for (y in 0 until h) {
                val row = ((y0 + y) * side + x0) * 3 + c
                val rowP = y * w
                for (x in 0 until w) {
                    plane[rowP + x] = density[row + x * 3]
                }
            }
            blur(plane, planeTmp, w, h, reach)
        }

        val wetFlow = if (wet) DIFFUSE_WET else 0
        val settleFlow = if (wet) SETTLE_WET else SETTLE_DRY
        val ox = seed and 255
        val oy = (seed ushr 8) and 255
        val warp = 137

        for (y in 0 until h) {
            val rowD = (y0 + y) * side
            val rowM = y * w
            for (x in 0 until w) {
                val cb = cov[rowM + x].toInt() and 0xFF
                if (cb == 0) continue
                val ce = edge[rowM + x].toInt() and 0xFF
                val at = (rowD + x0 + x) * 3
                val bR = bodies[0][rowM + x].toInt() and 0xFF
                val bG = bodies[1][rowM + x].toInt() and 0xFF
                val bB = bodies[2][rowM + x].toInt() and 0xFF
                val baseR = (bR * 255 / cb).coerceIn(0, 255)
                val baseG = (bG * 255 / cb).coerceIn(0, 255)
                val baseB = (bB * 255 / cb).coerceIn(0, 255)
                var r = density[at].toInt() and 0xFF
                var g = density[at + 1].toInt() and 0xFF
                var b = density[at + 2].toInt() and 0xFF
                // The tape edge: a wash runs to the border of the paper.
                // Sweeps stop short of it by a brush width and their caps
                // leave cusps no water would leave, because on a taped
                // sheet the water is held by the tape, not by the brush.
                // Keyed on pigment, not on the mask: the tooth erosion
                // leaves bare pixels that still carry mask alpha, and that
                // was the row of paper teeth down the painted border.
                if (r == 0 && g == 0 && b == 0 && cb >= 48) {
                    val px = x0 + x
                    val py = y0 + y
                    val border = minOf(minOf(px, py), minOf(side - 1 - px, side - 1 - py))
                    if (border <= 14) {
                        val weight = if (border <= 8) {
                            200 + (8 - border) * 7
                        } else {
                            (14 - border) * 24
                        }.coerceAtMost(255)
                        r += ((baseR - r) * weight) shr 8
                        g += ((baseG - g) * weight) shr 8
                        b += ((baseB - b) * weight) shr 8
                    }
                }

                // The pigment the wash would carry if its water were
                // spread evenly here: the local body divided by the paper
                // that holds it. Unnormalised, the average at the outer
                // edge is half paper and dragging a stroke toward it
                // washed the rim pale; corrected, the edge is body, and
                // the only edge is the one pooling makes.
                //
                // Inside the wash the water is continuous: a stroke levels
                // with the wash around it, which fills the seam two
                // abutting sweeps would otherwise leave pale. Two steps of
                // the same relaxation, because one pass settles the local
                // mean but leaves the step between coats readable.
                if (wetFlow > 0 && cb >= WET_GATE) {
                    r += ((baseR - r) * wetFlow) shr 8
                    r += ((baseR - r) * wetFlow) shr 8
                    g += ((baseG - g) * wetFlow) shr 8
                    g += ((baseG - g) * wetFlow) shr 8
                    b += ((baseB - b) * wetFlow) shr 8
                    b += ((baseB - b) * wetFlow) shr 8
                }
                // Settling: the pigment follows the paper's tooth at every
                // scale, more in a thin film than in a deep pool. The
                // target is the local body, not the pixel, so a stroke's
                // shape is not re-printed by it. One texture per pixel,
                // stretched into the passages a wash shows, plus the fine
                // tooth it breaks into.
                if (cb >= SETTLE_GATE) {
                    val wash = (
                        (TEX[((y + 51) and 255) shl 8 or ((x + 23) and 255)].toInt() and 0xFF) +
                            (TEX[(((y + warp) and 255) shl 8) or
                                ((x + warp) and 255)].toInt() and 0xFF)
                        ) shr 1
                    val tooth = TOOTH[(y and 255) shl 8 or (x and 255)].toInt() and 0xFF
                    val thick = maxOf(baseR, maxOf(baseG, baseB))
                    val thin = 255 - thick
                    // A thin film granulates hard; a deep one fills the
                    // hollows it sits in and reads smoother.
                    val grainAmp = (granulation * (128 + thin / 2)) shr 8
                    val modGrain = ((tooth - 128) * grainAmp) shr 8
                    // The wash's broad unevenness is water, not pigment: a
                    // few per cent, the shape of a passage, never a pale
                    // cloud the size of the brush.
                    val modCloud = ((wash - 128) * 42) shr 8
                    val mod = modGrain + modCloud
                    val tR = baseR + ((baseR * mod) shr 8)
                    val tG = baseG + ((baseG * mod) shr 8)
                    val tB = baseB + ((baseB * mod) shr 8)
                    r += ((tR - r) * settleFlow) shr 8
                    r += ((tR - r) * settleFlow) shr 8
                    g += ((tG - g) * settleFlow) shr 8
                    g += ((tG - g) * settleFlow) shr 8
                    b += ((tB - b) * settleFlow) shr 8
                    b += ((tB - b) * settleFlow) shr 8
                }
                // Water stops at the front and leaves what it carried: the
                // edge of a wash is deeper than its middle. Only a front
                // this stroke reached - if the boundary was already painted
                // by someone else, the wash there is body, not edge.
                if ((maskPixels[rowM + x] ushr 24) > 0) {
                    // Only a front the water stood at gathers. Where two
                    // lobes of one puddle meet, the paper is surrounded by
                    // paint and the line there was a dark notch tracing
                    // the brush, not a tide line: the wide neighbourhood
                    // being fuller than the narrow one is a concave
                    // corner.
                    if (cb <= ce + 26) {
                        val front = 255 - ce
                        if (front in 12..160) {
                            val n1 = TEX[((y + oy) and 255) shl 8 or
                                ((x + ox) and 255)].toInt() and 0xFF
                            val n2 = TEX[((y + oy * 3) and 255) shl 8 or
                                ((x + ox * 5 + 41) and 255)].toInt() and 0xFF
                            // The first line sits a few pixels inside the
                            // front, the second is the older water line
                            // left further in. Both wander on the sheet's
                            // own grain, so neither is a halo of even
                            // width around the wash.
                            val centre1 = 110 + (n1 - 128) / 6
                            val centre2 = 76 + (n2 - 128) / 8
                            val band1 = 256 - abs(front - centre1) * 256 / 28
                            val band2 = 256 - abs(front - centre2) * 256 / 18
                            // A tide line is left in stretches where the
                            // water actually stood, broken where it ran
                            // off: a continuous ring around a stroke reads
                            // as a drawn outline.
                            val n3 = TOOTH[(((y + n1) and 255) shl 8) or
                                ((x + n2) and 255)].toInt() and 0xFF
                            val broken = ((n3 - 70) * 4).coerceIn(0, 256)
                            val strength = (
                                band1.coerceIn(0, 256) * POOL_A +
                                    band2.coerceIn(0, 256) * POOL_B
                                ) shr 8
                            val gather = (strength * broken) shr 8
                            if (gather > 0) {
                                // The line gathers from the wash, not from
                                // what the pale fringe holds: tinting a
                                // fringe darkens almost nothing. A
                                // projection keeps a coat that lands on an
                                // old rim from stacking it into a drawn
                                // outline.
                                r += ((baseR + ((baseR * gather) shr 7)) - r) shr 1
                                g += ((baseG + ((baseG * gather) shr 7)) - g) shr 1
                                b += ((baseB + ((baseB * gather) shr 7)) - b) shr 1
                            }
                        }
                    }
                }
                density[at] = r.coerceIn(0, 255).toByte()
                density[at + 1] = g.coerceIn(0, 255).toByte()
                density[at + 2] = b.coerceIn(0, 255).toByte()
            }
        }
    }

    /**
     * A drop of water on a wash keeps travelling after the hand has gone.
     * The pigment is carried outward through a front that the paper makes
     * uneven, and what stops at the front gathers there: a pale spreading
     * field with a ragged, darker edge. It is a function of the stroke that
     * caused it, so the tile replays identically.
     */
    private fun bloom(cx: Float, cy: Float, radius: Float, pour: Float, seed: Int) {
        if (radius < 2f || pour <= 0.02f) return
        val swing = 0.26f + ((seed ushr 5 and 31) / 31f) * 0.26f
        val reach = radius * (1.30f + swing)
        val x0 = (cx - reach).toInt().coerceIn(0, side - 1)
        val y0 = (cy - reach).toInt().coerceIn(0, side - 1)
        val x1 = (cx + reach).toInt().coerceIn(0, side - 1)
        val y1 = (cy + reach).toInt().coerceIn(0, side - 1)
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        if (w < 3 || h < 3) return
        val reachSq = reach * reach
        val core = radius * 0.55f
        for (y in y0..y1) {
            val dy = y - cy
            val rowD = y * side
            val frontRow = ((y + seed) and 255) shl 8
            for (x in x0..x1) {
                val dx = x - cx
                val distanceSq = dx * dx + dy * dy
                if (distanceSq > reachSq) continue
                val distance = sqrt(distanceSq)
                if (distance < core) continue
                // The front is uneven because the paper is: the same tooth
                // that frayed the brush edge holds the water out or lets it
                // run, so a bloom has lobes, not a rim of constant width.
                val n = TEX[frontRow or ((x - seed) and 255)].toInt() and 0xFF
                val localReach = reach * (0.64f + 0.36f * n / 255f)
                if (distance > localReach) continue
                val u = distance / localReach
                val spread = (1f - u) * u * 4f * pour
                // A bloom's rim is where the front died: it gathers in
                // stretches and is missing in others, so a full ring of
                // even weight reads as a drawn target. The tooth decides
                // where the line survives.
                val nRing = TOOTH[((y + seed * 3) and 255) shl 8 or
                    ((x + seed) and 255)].toInt() and 0xFF
                val band = if (u > 0.72f && nRing > 92) (u - 0.72f) / 0.28f else 0f
                val srcX = (cx + dx * 0.5f).toInt().coerceIn(0, side - 1)
                val srcY = (cy + dy * 0.5f).toInt().coerceIn(0, side - 1)
                val at = (rowD + x) * 3
                val src = (srcY * side + srcX) * 3
                for (c in 0 until 3) {
                    val carried = density[src + c].toInt() and 0xFF
                    val cur = density[at + c].toInt() and 0xFF
                    var value = cur + (carried * spread).toInt()
                    if (band > 0f) {
                        value += (carried * band * pour * 0.34f).toInt()
                    }
                    density[at + c] = value.coerceIn(0, 255).toByte()
                }
            }
        }
        upload(x0, y0, w, h)
    }

    /** Reads the density box back into screen pixels. */
    private fun upload(x0: Int, y0: Int, w: Int, h: Int) {
        for (y in y0 until y0 + h) {
            val row = (y * side + x0) * 3
            val rowP = y * side + x0
            for (x in 0 until w) {
                val at = row + x * 3
                pixels[rowP + x] = (0xFF shl 24) or
                    ((rLut[density[at].toInt() and 0xFF].toInt() and 0xFF) shl 16) or
                    ((gLut[density[at + 1].toInt() and 0xFF].toInt() and 0xFF) shl 8) or
                    (bLut[density[at + 2].toInt() and 0xFF].toInt() and 0xFF)
            }
        }
        bitmap.setPixels(pixels, y0 * side + x0, side, x0, y0, w, h)
    }

    private fun ensure(n: Int) {
        if (planeA.size < n) {
            planeA = ByteArray(n)
            planeB = ByteArray(n)
            planeB2 = ByteArray(n)
            planeB3 = ByteArray(n)
            planeTmp = ByteArray(n)
            coverage = ByteArray(n)
            edgePlane = ByteArray(n)
        }
    }

    /**
     * Two box passes, clamped at the box edges, result back in [src]. A
     * box blur is what water movement looks like at this size: a Gaussian
     * of the same reach costs three times as much for a difference no eye
     * finds in a wash.
     */
    private fun blur(src: ByteArray, dst: ByteArray, w: Int, h: Int, r: Int) {
        if (r <= 0 || w <= 0 || h <= 0) return
        val win = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (k in -r..r) sum += src[row + k.coerceIn(0, w - 1)].toInt() and 0xFF
            for (x in 0 until w) {
                dst[row + x] = (sum / win).toByte()
                sum += (src[row + (x + r + 1).coerceIn(0, w - 1)].toInt() and 0xFF) -
                    (src[row + (x - r).coerceIn(0, w - 1)].toInt() and 0xFF)
            }
        }
        for (x in 0 until w) {
            var sum = 0
            for (k in -r..r) sum += dst[k.coerceIn(0, h - 1) * w + x].toInt() and 0xFF
            for (y in 0 until h) {
                src[y * w + x] = (sum / win).toByte()
                sum += (dst[(y + r + 1).coerceIn(0, h - 1) * w + x].toInt() and 0xFF) -
                    (dst[(y - r).coerceIn(0, h - 1) * w + x].toInt() and 0xFF)
            }
        }
    }

    /**
     * Which cells of the painting grid the paper itself carries. Read from
     * the pigment, not from the stamped shape or from where the brush
     * points went: a wash's wicking fringe, the paint the water ran into
     * the cusps at the tape edge, is pigment the eye counts as coloured
     * in, and a cut mask left cells at the border reading bare.
     */
    fun cellCoverage(grid: Int): BooleanArray {
        val out = BooleanArray(grid * grid)
        val cell = side / grid
        if (cell < 4) return out
        val pr = (paperArgb shr 16) and 0xFF
        val pg = (paperArgb shr 8) and 0xFF
        val pb = paperArgb and 0xFF
        // Each cell is judged on a 4 by 4 lattice across its own area, not
        // at its centre alone: a cell used to count the moment one speck of
        // pigment touched its middle, so a stroke that grazed a row of cells
        // reported 100% while a bare band of paper was still staring at the
        // painter. A cell now counts only when three quarters of it carry
        // pigment, judged by the colour the paper shows (the same LUT every
        // grid draws with), so a faint fringe does not claim a cell either.
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                var inked = 0
                for (sy in 0 until 4) {
                    val y = (gy * cell + ((sy * 2 + 1) * cell) / 8).coerceIn(0, side - 1)
                    for (sx in 0 until 4) {
                        val x = (gx * cell + ((sx * 2 + 1) * cell) / 8).coerceIn(0, side - 1)
                        val at = (y * side + x) * 3
                        val dr = abs(
                            (rLut[density[at].toInt() and 0xFF].toInt() and 0xFF) - pr,
                        )
                        val dg = abs(
                            (gLut[density[at + 1].toInt() and 0xFF].toInt() and 0xFF) - pg,
                        )
                        val db = abs(
                            (bLut[density[at + 2].toInt() and 0xFF].toInt() and 0xFF) - pb,
                        )
                        if (dr + dg + db >= PAINTED_DELTA) inked++
                    }
                }
                out[gy * grid + gx] = inked >= 12
            }
        }
        return out
    }



    /**
     * The brush's footprint: one stroked band whose edge is the paper's
     * tooth. A chain of discs and a set of overlapping pieces were both
     * tried, and both broke when the same painting was replayed at another
     * size: the pieces doubled where they met, and a path of hundreds of
     * circles picked up ribs and white wedges at 320. One stroked path
     * scales with the paper.
     */
    private fun stampMask(
        stroke: BrushStroke,
        radius: Float,
        widthScale: Float,
        x0: Int,
        y0: Int,
        w: Int,
        h: Int,
        wet: Boolean,
    ) {
        // Only the stroke's own box is wiped and read back. Clearing the
        // whole sheet and copying it in and out cost more than the brush did.
        val wipe = AndroidPaint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        maskCanvas.drawRect(
            x0.toFloat(),
            y0.toFloat(),
            (x0 + w).toFloat(),
            (y0 + h).toFloat(),
            wipe,
        )
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
            color = AndroidColor.WHITE
            alpha = 255
            // One pixel of anti-aliasing, no more: the edge of a wash is
            // cut by the tooth at deposit time, not faded by a filter.
            // A wide blur there is what made every stroke look airbrushed.
            val feather = radius * if (wet) 0.13f else 0.07f
            if (feather > 0.4f) {
                maskFilter = android.graphics.BlurMaskFilter(
                    feather,
                    android.graphics.BlurMaskFilter.Blur.NORMAL,
                )
            }
        }

        val n = stroke.count
        val px = FloatArray(n)
        val py = FloatArray(n)
        for (i in 0 until n) {
            px[i] = stroke.x(i) * side
            py[i] = stroke.y(i) * side
        }
        val halfWidth = halfWidths(px, py, radius * widthScale)

        // A point is a dot, not an empty path.
        if (n == 1) {
            maskCanvas.drawCircle(px[0], py[0], halfWidth[0], paint)
            return
        }

        // The footprint is one filled outline that follows the width along
        // the stroke, so the mask is a single shape: no chain of pieces to
        // double up where they meet when the painting is replayed at another
        // size, and no fixed width that makes a swipe read as a bar.
        val path = Path()
        for (i in 0 until n) {
            val offset = normal(px, py, i)
            val x = px[i] + offset[0] * halfWidth[i]
            val y = py[i] + offset[1] * halfWidth[i]
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (i in n - 1 downTo 0) {
            val offset = normal(px, py, i)
            path.lineTo(px[i] - offset[0] * halfWidth[i], py[i] - offset[1] * halfWidth[i])
        }
        path.close()
        maskCanvas.drawPath(path, paint)
        // A loaded brush lands and lifts in a round end; the outline alone
        // would cut both ends square.
        maskCanvas.drawCircle(px[0], py[0], halfWidth[0], paint)
        maskCanvas.drawCircle(px[n - 1], py[n - 1], halfWidth[n - 1], paint)
    }

    /** Unit normal to the stroke at sample [i], averaged over its neighbours. */
    private fun normal(px: FloatArray, py: FloatArray, i: Int): FloatArray {
        val n = px.size
        val a = (i - 1).coerceAtLeast(0)
        val b = (i + 1).coerceAtMost(n - 1)
        val dx = px[b] - px[a]
        val dy = py[b] - py[a]
        val length = sqrt(dx * dx + dy * dy)
        if (length <= 0f) return floatArrayOf(0f, 1f)
        return floatArrayOf(-dy / length, dx / length)
    }

    /**
     * The half-width at every sample. A hand does not lay a ribbon of one
     * width: the brush's loading and the paper's drag change it along the
     * way. It lands a little narrow, swells as the water reaches the
     * bristles, and lifts away tapering. Two slow undulations, seeded from
     * the stroke itself so the shape replays.
     */
    private fun halfWidths(px: FloatArray, py: FloatArray, base: Float): FloatArray {
        val n = px.size
        val out = FloatArray(n)
        if (n == 1) {
            out[0] = base
            return out
        }
        var total = 0f
        for (i in 1 until n) {
            val dx = px[i] - px[i - 1]
            val dy = py[i] - py[i - 1]
            total += sqrt(dx * dx + dy * dy)
        }
        if (total <= 0f) {
            java.util.Arrays.fill(out, base)
            return out
        }
        val seed = (px[0] * 17f + py[0] * 29f + n * 7f).toInt()
        val phaseA = (seed % 628) / 100f
        val phaseB = ((seed / 628) % 628) / 100f
        var run = 0f
        for (i in 0 until n) {
            if (i > 0) {
                val dx = px[i] - px[i - 1]
                val dy = py[i] - py[i - 1]
                run += sqrt(dx * dx + dy * dy)
            }
            // In brush widths along the stroke, so the wave is the size of
            // the brush and not of the screen.
            val s = run / (base * 2f)
            var weight = 1f + 0.08f * sin(s * 2.1f + phaseA) + 0.05f * sin(s * 5.3f + phaseB)
            val land = (run / (base * 1.6f)).coerceAtMost(1f)
            val lift = ((total - run) / (base * 1.9f)).coerceAtMost(1f)
            weight *= 0.76f + 0.24f * land
            weight *= 0.52f + 0.48f * lift
            out[i] = base * weight.coerceIn(0.55f, 1.30f)
        }
        return out
    }

    /**
     * Wet pigment is glossy and sits deep; dry pigment lifts and the edge
     * draws in. The wash page animates [amount]; every other surface that
     * shows a finished tile draws it at full.
     */
    fun finish(amount: Float) {
        DryFinish.draw(canvas, side.toFloat(), paperArgb, inkArgb, amount)
    }

    /** K/S of one pigment channel, as a 0..255 byte. */
    private fun pigmentKs(argb: Int, channel: Int): Int {
        val pigment = channel(argb, channel)
        val paper = paperLinear[channel]
        val reflectance = (pigment / paper).coerceIn(0.008, 0.995)
        val ks = (1 - reflectance) * (1 - reflectance) / (2 * reflectance)
        return (ks / KS_MAX * 255.0).roundToInt().coerceIn(0, 255)
    }

    companion object {
        /** Density that reads as near-black: K/S 10 is about 1% reflectance. */
        private const val KS_MAX = 10.0

        /**
         * How strongly one pigment granulates, 76..255, fixed for its colour.
         * A heavy earth settles hard; a light dye leaves the paper almost
         * even. Deriving it from the colour keeps it stable across strokes
         * and replays, where a random amount per stroke would not.
         */
        fun granulationOf(argb: Int): Int {
            var h = argb xor 0x9E3779B9.toInt()
            h *= 0x85EBCA6B.toInt()
            h = h xor (h ushr 13)
            h *= 0xC2B2AE35.toInt()
            h = h xor (h ushr 16)
            return 76 + (h and 0xFF) * 180 / 255
        }

        /**
         * How much room a channel has left, over how much pigment is already
         * in it. This is a light bound, not a hard one: a heavy one reads as
         * the lower colour glazing through a new stroke instead of the two
         * mixing.
         */
        private const val CAPACITY = 1020

        /** How much a wet body levels toward the wash around it, per lift. */
        private const val DIFFUSE_WET = 200

        /** Coverage blur below which a pixel is edge, not wash body. */
        private const val WET_GATE = 170

        /** Only deep body is textured; the front is pooling's. */
        private const val SETTLE_GATE = 180

        /** How far the interior is pulled toward the tooth, wet and dry. */
        private const val SETTLE_WET = 170
        private const val SETTLE_DRY = 90

        /** Extra density the gathering front carries, per band unit. */
        private const val POOL_A = 88
        private const val POOL_B = 58

        /**
         * Multi-scale paper texture, 256 square and seamless: cells divide
         * the tile exactly, so the sheet's grain never shows a wrap line.
         * TEX is the wash field (mottle at brush, hand and sheet scale);
         * TOOTH is the fibre the pigment settles into and the brush edge
         * frays on, with fine random roughness on top.
         */
        private val TEX = texture(intArrayOf(4, 16, 64), intArrayOf(260, 200, 120), seed = 91, rough = 0)
        private val TOOTH = texture(intArrayOf(2, 4, 8), intArrayOf(300, 200, 110), seed = 37, rough = 30)

        private fun texture(cells: IntArray, weights: IntArray, seed: Int, rough: Int): ByteArray {
            val random = kotlin.random.Random(seed)
            val lattices = Array(cells.size) { i ->
                // A cell size that does not divide the tile leaves a
                // lattice row shorter than the pixels that sample it: the
                // sheet's own texture ran past the end of one on first
                // use. Divisors keep the grain seamless and in bounds.
                val n = 256 / cells[i]
                IntArray(n * n) { random.nextInt(256) }
            }
            val roughRandom = kotlin.random.Random(seed * 31 + 7)
            val out = ByteArray(256 * 256)
            for (y in 0 until 256) {
                for (x in 0 until 256) {
                    var acc = 0
                    var total = 0
                    for (o in cells.indices) {
                        val cell = cells[o]
                        val n = 256 / cell
                        val lx = (x / cell).coerceIn(0, n - 1)
                        val ly = (y / cell).coerceIn(0, n - 1)
                        val fx = (x % cell) / cell.toFloat()
                        val fy = (y % cell) / cell.toFloat()
                        val sx = fx * fx * (3 - 2 * fx)
                        val sy = fy * fy * (3 - 2 * fy)
                        val x1 = (lx + 1) % n
                        val y1 = (ly + 1) % n
                        val l = lattices[o]
                        val top = l[ly * n + lx] + (l[ly * n + x1] - l[ly * n + lx]) * sx
                        val bottom = l[y1 * n + lx] + (l[y1 * n + x1] - l[y1 * n + lx]) * sx
                        val value = top + (bottom - top) * sy
                        acc += value.toInt() * weights[o]
                        total += weights[o]
                    }
                    var value = acc / total
                    if (rough > 0) {
                        value += (roughRandom.nextInt(256) - 128) * rough / 256
                    }
                    out[y * 256 + x] = value.coerceIn(0, 255).toByte()
                }
            }
            return out
        }

        private fun channel(argb: Int, index: Int): Double {
            val value = when (index) {
                0 -> (argb shr 16) and 0xFF
                1 -> (argb shr 8) and 0xFF
                else -> argb and 0xFF
            } / 255.0
            return value.pow(2.2)
        }

        /** Kubelka-Munk reflectance back to a screen channel, on this paper. */
        private fun lutFor(paper: Double): ByteArray {
            val out = ByteArray(256)
            for (i in 0..255) {
                val ks = i / 255.0 * KS_MAX
                val reflectance = if (ks <= 0.0001) 1.0 else 1 + ks - sqrt(ks * ks + 2 * ks)
                val linear = (paper * reflectance).coerceIn(0.0, 1.0)
                out[i] = (linear.pow(1.0 / 2.2) * 255.0).roundToInt().coerceIn(0, 255).toByte()
            }
            return out
        }
    }
}

/**
 * How much pigment a stroke leaves, wet paper or dry. One definition, because
 * the wash page and the baked tile must lay down the same paint.
 */
internal object Paint {
    // Watercolour is a transparent medium: the paper and whatever is already
    // on it show through every wash. Laid on as dense as the brush will go,
    // a second colour hides the first and every crossing reads as a new
    // stroke on top, which is not mixing even when the pigments add.
    fun strength(wet: Boolean): Float = if (wet) 0.62f else 0.46f
}

/**
 * Turns a stored painting into pixels, at any size. Small sizes are rendered
 * on their own grid so a mosaic tile keeps its grain; the result is cached,
 * so a grid of a thousand tiles paints each finished week once.
 */
internal object PaintRenderer {

    fun render(painting: Painting, px: Int, paperArgb: Int, inkArgb: Int): Bitmap {
        val side = px.coerceIn(12, 512)
        val surface = PigmentSurface(side, paperArgb, inkArgb)
        painting.strokes.forEachIndexed { index, stroke ->
            // A wet stroke deposits a little more than one laid on dry paper,
            // because the paper already carries water to move it.
            surface.addStroke(stroke, Paint.strength(stroke.wet))
        }
        surface.finish(1f)
        return surface.bitmap
    }

    private class Key(val painting: Int, val side: Int, val paper: Int) {
        override fun equals(other: Any?): Boolean =
            other is Key && other.painting == painting && other.side == side &&
                other.paper == paper

        override fun hashCode(): Int = (painting * 31 + side) * 31 + paper
    }

    private val cache = object : LruCache<Key, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.byteCount
    }

    private val buckets = intArrayOf(12, 16, 24, 32, 48, 64, 96, 128, 160, 220, 320)

    fun bitmap(painting: Painting, px: Int, paperArgb: Int, inkArgb: Int): Bitmap? {
        if (painting.isEmpty) return null
        // The tile is rendered at twice the size it is drawn, downscaled by
        // the draw: at the size of a strip tile the brush's own ragged edge
        // is most of a stroke, and the same painting read pale and eaten
        // next to its own preview. A wash needs pixels to fray in.
        val wanted = (px * 2).coerceAtLeast(96)
        val side = buckets.firstOrNull { it >= wanted } ?: 320
        val key = Key(painting.key, side, paperArgb xor inkArgb)
        cache.get(key)?.let { return it }
        val bitmap = render(painting, side, paperArgb, inkArgb)
        cache.put(key, bitmap)
        return bitmap
    }
}
