package com.tessera.app.core

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pigment on paper, in numbers.
 *
 * A pigment is not a colour, it is an absorption per channel: how much of the
 * light that reaches it it fails to return. Two pigments in the same water add
 * their absorptions, which is why blue and yellow paint make green and blue
 * and red make violet, and why laying one over the other never behaves like
 * drawing a second colour on top. Kubelka-Munk turns absorption back into the
 * colour you see.
 *
 * Pure arithmetic, no Android types, so the mixing can be tested.
 */
object PigmentMath {

    /** Absorption that reads as near-black: K/S 10 is about 1% reflectance. */
    const val KS_MAX = 10.0

    /** The brightest a pigment can be: paper itself. */
    private const val REFLECTANCE_FLOOR = 0.008
    private const val REFLECTANCE_MAX = 0.995

    fun linear(argb: Int, channel: Int): Double {
        val value = when (channel) {
            0 -> (argb shr 16) and 0xFF
            1 -> (argb shr 8) and 0xFF
            else -> argb and 0xFF
        } / 255.0
        return value.pow(2.2)
    }

    /**
     * Absorption of a pigment, as a 0..255 byte, for the colour it shows on
     * [paperArgb]. 255 is black; 0 leaves the paper untouched.
     */
    fun ksByte(pigmentArgb: Int, paperArgb: Int, channel: Int): Int {
        val pigment = linear(pigmentArgb, channel)
        val paper = linear(paperArgb, channel)
        if (paper <= 0.0001) return 255
        val reflectance = (pigment / paper).coerceIn(REFLECTANCE_FLOOR, REFLECTANCE_MAX)
        val ks = (1 - reflectance) * (1 - reflectance) / (2 * reflectance)
        return (ks / KS_MAX * 255.0).roundToInt().coerceIn(0, 255)
    }

    /** Absorption back to a screen channel over [paperArgb]. */
    fun reflectance(ksByte: Int, paperArgb: Int, channel: Int): Int {
        val ks = ksByte / 255.0 * KS_MAX
        val r = if (ks <= 0.0001) 1.0 else 1 + ks - sqrt(ks * ks + 2 * ks)
        val linear = (linear(paperArgb, channel) * r).coerceIn(0.0, 1.0)
        return (linear.pow(1.0 / 2.2) * 255.0).roundToInt().coerceIn(0, 255)
    }

    /**
     * The colour of several pigments in the same water, each at its own
     * strength (0..1). Addition happens in absorption, so the result is a
     * mixture and not the last colour laid down.
     */
    fun mix(
        pigments: List<Int>,
        strengths: List<Float>,
        paperArgb: Int,
    ): Int {
        require(pigments.size == strengths.size) { "one strength per pigment" }
        var rgb = 0xFF000000.toInt()
        for (channel in 0..2) {
            var density = 0.0
            for (i in pigments.indices) {
                density += ksByte(pigments[i], paperArgb, channel) * strengths[i]
            }
            val value = reflectance(density.roundToInt().coerceIn(0, 255), paperArgb, channel)
            rgb = rgb or (value shl ((2 - channel) * 8))
        }
        return rgb
    }

    /**
     * The colour a single stroke of [pigmentArgb] puts on the paper, at the
     * strength one pass deposits. Used where a live stroke has to be drawn
     * before it is committed.
     */
    fun strokeColour(pigmentArgb: Int, paperArgb: Int, strength: Float): Int =
        mix(listOf(pigmentArgb), listOf(strength), paperArgb)
}
