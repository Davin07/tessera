package com.tessera.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PaintingTest {

    private fun stroke(
        argb: Long,
        wet: Boolean,
        vararg points: Float,
    ) = BrushStroke(points, argb, wet)

    @Test
    fun roundTripsStrokesAndPigments() {
        val original = Painting.of(
            listOf(
                stroke(0xFF4E5B62, true, 0f, 0f, 0.5f, 0.25f, 1f, 1f),
                stroke(0xFFCE7246, false, 0.2f, 0.8f),
            ),
        )
        val decoded = Painting.decode(original.encoded) ?: error("decode returned null")
        assertEquals(2, decoded.strokes.size)

        val first = decoded.strokes[0]
        assertEquals(0xFF4E5B62L, first.argb)
        assertTrue(first.wet)
        assertEquals(3, first.count)
        assertEquals(0f, first.x(0), 0.004f)
        assertEquals(0.5f, first.x(1), 0.004f)
        assertEquals(1f, first.y(2), 0.004f)

        val second = decoded.strokes[1]
        assertEquals(0xFFCE7246L, second.argb)
        assertFalse(second.wet)
        assertEquals(1, second.count)
    }

    @Test
    fun keepsPaintingsApart() {
        val a = Painting.of(listOf(stroke(0xFF000000, true, 0.1f, 0.1f)))
        val b = Painting.of(listOf(stroke(0xFF000000, true, 0.1f, 0.2f)))
        assertNotEquals(a.key, b.key)
        assertFalse(a == b)
    }

    @Test
    fun emptyStrokesAreAnEmptyPainting() {
        val empty = Painting.of(emptyList())
        assertTrue(empty.isEmpty)
        assertEquals("", empty.encoded)
        assertNull(Painting.decode(""))
    }

    @Test
    fun refusesGarbage() {
        assertNull(Painting.decode("not base64 !"))
        assertNull(Painting.decode("AAAA"))
        assertNull(Painting.decode("AQAAAAE")) // truncated: no points
    }

    @Test
    fun survivesAQuantisedLongStroke() {
        val points = FloatArray(400)
        for (i in 0 until 200) {
            points[i * 2] = i / 199f
            points[i * 2 + 1] = abs((i % 40) / 40f - 0.5f) * 2f
        }
        val original = Painting.of(listOf(BrushStroke(points, 0xFF7A3B3B, true)))
        val decoded = Painting.decode(original.encoded) ?: error("decode returned null")
        assertEquals(200, decoded.strokes[0].count)
        for (i in 0 until 200) {
            assertEquals(points[i * 2], decoded.strokes[0].x(i), 1f / 255f)
            assertEquals(points[i * 2 + 1], decoded.strokes[0].y(i), 1f / 255f)
        }
    }
}
