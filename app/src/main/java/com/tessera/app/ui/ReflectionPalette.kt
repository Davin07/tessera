package com.tessera.app.ui

/**
 * A feeling and the pigment it is remembered by. One word, one colour: the
 * mosaic is legible because the hue *is* the feeling, not a separate choice.
 */
internal data class Feeling(
    val word: String,
    val argb: Long,
)

internal val Feelings = listOf(
    Feeling("Heavy", 0xFF4E5B62),
    Feeling("Ordinary", 0xFFA44A2A),
    Feeling("Bright", 0xFFC08A3E),
    Feeling("Hard", 0xFF7A3B3B),
    Feeling("Restful", 0xFFC2AD89),
    Feeling("Lonely", 0xFF5D6E8A),
    Feeling("Alive", 0xFF4F7A45),
    Feeling("Hopeful", 0xFFC0776B),
    Feeling("Grieving", 0xFF6A5A6E),
    Feeling("Numb", 0xFF8C8F86),
)

internal fun feeling(word: String): Feeling? = Feelings.firstOrNull { it.word == word }

/**
 * Two pigments in water, not two lights: average in linear light so the mix
 * keeps the weight of paint, then pull it down a touch so a mixed week never
 * reads brighter than either feeling alone.
 */
internal fun mixPigments(argbs: List<Long>): Long? {
    if (argbs.isEmpty()) return null
    if (argbs.size == 1) return argbs[0]
    var r = 0.0
    var g = 0.0
    var b = 0.0
    for (argb in argbs) {
        r += Math.pow(((argb shr 16) and 0xFF) / 255.0, 2.2)
        g += Math.pow(((argb shr 8) and 0xFF) / 255.0, 2.2)
        b += Math.pow((argb and 0xFF) / 255.0, 2.2)
    }
    val n = argbs.size
    fun encode(value: Double): Long {
        val linear = (value / n) * 0.92
        val srgb = Math.pow(linear.coerceIn(0.0, 1.0), 1.0 / 2.2)
        return Math.round(srgb * 255.0)
    }
    return (0xFFL shl 24) or (encode(r) shl 16) or (encode(g) shl 8) or encode(b)
}

/** The colour a week is stored under, from the feelings it was given. */
internal fun reflectionColour(moods: List<String>): Long? =
    mixPigments(moods.mapNotNull { feeling(it)?.argb })

/**
 * Every cell has to carry water. The tile is coloured by the hand, not
 * finished by the app: nothing dries until the paper is covered.
 */
internal const val COLOUR_THRESHOLD = 1f

/** From here on the dry patches are tinted, so the last gaps are findable. */
internal const val COLOUR_HINT_FROM = 0.88f
