package com.tessera.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PigmentMathTest {

    private val paper = 0xFFF8F6EF.toInt()

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test
    fun oneStrokeOfBlueIsBlue() {
        val blue = 0xFF5D6E8A.toInt()
        val wash = PigmentMath.strokeColour(blue, paper, 0.62f)
        assertTrue("blue should stay blue: ${r(wash)},${g(wash)},${b(wash)}", b(wash) > r(wash))
        assertTrue("and it should be a wash, not ink: ${b(wash)}", b(wash) > 120)
    }

    @Test
    fun amberAndBlueMakeOlive() {
        val amber = 0xFFC08A3E.toInt()
        val blue = 0xFF5D6E8A.toInt()
        val mixed = PigmentMath.mix(listOf(amber, blue), listOf(0.62f, 0.62f), paper)
        assertTrue("red and blue both absorbed: ${r(mixed)}", r(mixed) < r(0xFFC08A3E.toInt()))
        assertTrue("green survives: ${g(mixed)}", g(mixed) >= b(mixed))
        assertTrue("nothing is black: $mixed", r(mixed) + g(mixed) + b(mixed) > 150)
    }

    @Test
    fun addingAbsorptionAlwaysDarkens() {
        val base = PigmentMath.mix(listOf(0xFFC08A3E.toInt()), listOf(0.6f), paper)
        val more = PigmentMath.mix(listOf(0xFFC08A3E.toInt()), listOf(1.0f), paper)
        assertTrue(r(more) <= r(base))
        assertTrue(g(more) <= g(base))
        assertTrue(b(more) <= b(base))
    }

    @Test
    fun redAndYellowLeanOrange() {
        val red = 0xFF7A3B3B.toInt()
        val yellow = 0xFFC08A3E.toInt()
        val mixed = PigmentMath.mix(listOf(red, yellow), listOf(0.6f, 0.6f), paper)
        assertTrue("warm: ${r(mixed)} vs ${b(mixed)}", r(mixed) > b(mixed))
        assertTrue("between the two in green: ${g(mixed)}", g(mixed) > g(red))
    }

    @Test
    fun paperAloneIsUntouched() {
        val none = PigmentMath.mix(emptyList(), emptyList(), paper)
        assertEquals(paper, none)
    }
}
