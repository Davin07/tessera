package com.tessera.app.core

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bar has to show the paper the person actually covered, including a
 * painting read back from storage, so this rule is pinned.
 */
class CoverageTest {

    private fun stroke(vararg points: Float) = BrushStroke(points, 0xFF4F7A45L)

    @Test
    fun nothingPaintedCoversNothing() {
        assertEquals(0f, Coverage.fraction(emptyList()), 0f)
    }

    @Test
    fun oneDotCoversTheBrushNotThePaper() {
        val fraction = Coverage.fraction(listOf(stroke(0.5f, 0.5f)))
        // A disc of the brush's reach inside 324 cells: a handful, not a tile.
        assertTrue("a dab painted $fraction of the paper", fraction in 0.005f..0.05f)
    }

    @Test
    fun aSweptTileReachesOne() {
        // Horizontal passes a third of a brush apart, edge to edge, is how a
        // tile is actually filled by hand.
        val rows = (0 until 24).map { row ->
            val y = (row + 0.5f) / 24f
            stroke(-0.1f, y, 1.1f, y)
        }
        assertEquals(1f, Coverage.fraction(rows), 0f)
    }

    @Test
    fun strokesAreCountedWhereTheHandWentNotWhereItWasStored() {
        // A corner stroke must not read as a full tile, and a diagonal across
        // the middle must cover more cells than one corner.
        val corner = Coverage.fraction(listOf(stroke(0.1f, 0.1f, 0.2f, 0.2f)))
        val diagonal = Coverage.fraction(listOf(stroke(0.1f, 0.1f, 0.9f, 0.9f)))
        assertTrue(diagonal > corner * 2f)
    }

    @Test
    fun aFastSwipeCountsTheWaterBetweenItsPoints() {
        // Two reported points a whole tile apart still painted the line
        // between them; a stroke is sampled along its length.
        val twoPoints = Coverage.fraction(listOf(stroke(0.05f, 0.5f, 0.95f, 0.5f)))
        val sameLineAsDots = Coverage.fraction(
            listOf(
                stroke(0.05f, 0.5f),
                stroke(0.5f, 0.5f),
                stroke(0.95f, 0.5f),
            ),
        )
        assertTrue(twoPoints > sameLineAsDots)
    }

    @Test
    fun cellsAndFractionAreOneRule() {
        // The page seeding its grid from a resumed painting and the bar's
        // fraction must come from the same cells, or a 94% tile reopens at
        // 15%.
        val strokes = listOf(stroke(0.1f, 0.2f, 0.9f, 0.2f), stroke(0.5f, 0.4f, 0.5f, 0.9f))
        val cells = Coverage.cells(strokes)
        assertEquals(cells.count { it }.toFloat() / cells.size, Coverage.fraction(strokes), 0f)
        assertTrue(Coverage.cells(emptyList()).none { it })
    }

    @Test
    fun coverageIsMonotonicAndBounded() {
        val ring = (0 until 16).map { i ->
            val a = i * 2.399f
            stroke(0.5f + 0.2f * cos(a), 0.5f + 0.2f * sin(a), 0.5f, 0.5f)
        }
        var previous = 0f
        for (take in 1..ring.size) {
            val value = Coverage.fraction(ring.take(take))
            assertTrue("coverage went backwards at $take", value >= previous)
            assertTrue(value <= 1f)
            previous = value
        }
    }
}
