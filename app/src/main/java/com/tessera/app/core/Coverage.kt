package com.tessera.app.core

import kotlin.math.sqrt

/**
 * How much of the paper a painting has actually covered, in cells of an
 * 18×18 grid.
 *
 * This is the same rule the finger uses while it paints: a touch claims the
 * brush's own radius, and the water between two reported points counts too.
 * It lives here so a painting read back from storage shows the bar it was
 * left with, instead of starting at nothing and asking to be painted again.
 */
object Coverage {

    const val GRID = 18

    /** The brush's reach in cell widths: 33 of a 480-wide paper. */
    private const val REACH = 33f / 480f * GRID

    /** How finely the water between two points is sampled, of the reach. */
    private const val STEP = 0.35f

    /** The fraction of the paper a set of strokes has painted, 0..1. */
    fun fraction(strokes: List<BrushStroke>): Float {
        if (strokes.isEmpty()) return 0f
        val cells = cells(strokes)
        return cells.count { it }.toFloat() / cells.size
    }

    /**
     * Which cells a painting has covered, for a page that is being picked up
     * again: the bar has to grow from the work already on the paper, not
     * from nothing.
     */
    fun cells(strokes: List<BrushStroke>): BooleanArray {
        val covered = BooleanArray(GRID * GRID)
        if (strokes.isEmpty()) return covered
        var count = 0
        val reachSq = REACH * REACH

        fun mark(x: Float, y: Float) {
            val cx = x * GRID
            val cy = y * GRID
            val minX = (cx - REACH).toInt().coerceIn(0, GRID - 1)
            val maxX = (cx + REACH).toInt().coerceIn(0, GRID - 1)
            val minY = (cy - REACH).toInt().coerceIn(0, GRID - 1)
            val maxY = (cy + REACH).toInt().coerceIn(0, GRID - 1)
            for (gy in minY..maxY) {
                val dy = gy + 0.5f - cy
                for (gx in minX..maxX) {
                    val dx = gx + 0.5f - cx
                    if (dx * dx + dy * dy <= reachSq) {
                        val key = gy * GRID + gx
                        if (!covered[key]) {
                            covered[key] = true
                            count++
                        }
                    }
                }
            }
        }

        for (stroke in strokes) {
            if (stroke.count == 0) continue
            var lastX = stroke.x(0)
            var lastY = stroke.y(0)
            mark(lastX, lastY)
            for (i in 1 until stroke.count) {
                val x = stroke.x(i)
                val y = stroke.y(i)
                val dx = (x - lastX) * GRID
                val dy = (y - lastY) * GRID
                val steps = (sqrt(dx * dx + dy * dy) / (REACH * STEP))
                    .toInt()
                    .coerceIn(1, 128)
                for (step in 1..steps) {
                    mark(lastX + (x - lastX) * step / steps, lastY + (y - lastY) * step / steps)
                }
                lastX = x
                lastY = y
            }
        }
        return covered
    }
}
