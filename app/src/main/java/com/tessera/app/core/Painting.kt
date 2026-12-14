package com.tessera.app.core

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * One line the brush laid down, in paper coordinates: x then y, interleaved,
 * 0..1 with the origin at the top left. [wet] says whether the paper was
 * still wet when it was laid, because a wet stroke mixes with the pigment
 * under it and a dry one sits over the top as a glaze.
 */
class BrushStroke(
    val points: FloatArray,
    val argb: Long,
    val wet: Boolean = true,
) {
    val count: Int get() = points.size / 2

    fun x(index: Int): Float = points[index * 2]

    fun y(index: Int): Float = points[index * 2 + 1]
}

/**
 * The painting on one week's paper: the strokes, in the order they were laid.
 * Nothing here is sized, so the same painting replays at any tile size and
 * every grid in the app shows the week that was actually painted.
 */
class Painting private constructor(
    val strokes: List<BrushStroke>,
    val encoded: String,
) {
    val key: Int get() = encoded.hashCode()

    val isEmpty: Boolean get() = strokes.isEmpty()

    override fun equals(other: Any?): Boolean = other is Painting && other.encoded == encoded

    override fun hashCode(): Int = encoded.hashCode()

    override fun toString(): String = "Painting(${strokes.size} strokes)"

    companion object {
        val EMPTY = Painting(emptyList(), "")

        /** 1/255 of the paper: about two pixels on a phone-sized tile. */
        private const val STEPS = 255f
        private const val VERSION = 1
        private const val MAX_STROKES = 512
        private const val MAX_POINTS = 2048

        fun of(strokes: List<BrushStroke>): Painting {
            val usable = strokes.filter { it.count > 0 }
            if (usable.isEmpty()) return EMPTY
            return Painting(usable, encode(usable))
        }

        fun decode(text: String?): Painting? {
            if (text.isNullOrEmpty()) return null
            val bytes = base64Decode(text) ?: return null
            if (bytes.size < 3 || (bytes[0].toInt() and 0xFF) != VERSION) return null
            var at = 1
            fun u16(): Int {
                if (at + 2 > bytes.size) throw IndexOutOfBoundsException()
                val value = ((bytes[at].toInt() and 0xFF) shl 8) or (bytes[at + 1].toInt() and 0xFF)
                at += 2
                return value
            }
            fun i32(): Int {
                if (at + 4 > bytes.size) throw IndexOutOfBoundsException()
                val value = ((bytes[at].toInt() and 0xFF) shl 24) or
                    ((bytes[at + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[at + 2].toInt() and 0xFF) shl 8) or
                    (bytes[at + 3].toInt() and 0xFF)
                at += 4
                return value
            }
            return try {
                val strokeCount = u16()
                if (strokeCount > MAX_STROKES) return null
                val strokes = ArrayList<BrushStroke>(strokeCount)
                repeat(strokeCount) {
                    val argb = i32().toLong() and 0xFFFFFFFFL
                    if (at >= bytes.size) throw IndexOutOfBoundsException()
                    val wet = (bytes[at++].toInt() and 0xFF) != 0
                    val pointCount = u16()
                    if (pointCount > MAX_POINTS) throw IndexOutOfBoundsException()
                    val points = FloatArray(pointCount * 2)
                    for (i in 0 until pointCount) {
                        if (at + 2 > bytes.size) throw IndexOutOfBoundsException()
                        points[i * 2] = (bytes[at++].toInt() and 0xFF) / STEPS
                        points[i * 2 + 1] = (bytes[at++].toInt() and 0xFF) / STEPS
                    }
                    strokes.add(BrushStroke(points, argb, wet))
                }
                if (strokes.isEmpty()) null else Painting(strokes, text)
            } catch (_: IndexOutOfBoundsException) {
                null
            }
        }

        private fun encode(strokes: List<BrushStroke>): String {
            val out = ByteArrayOutputStream(256)
            out.write(VERSION)
            out.write((strokes.size ushr 8) and 0xFF)
            out.write(strokes.size and 0xFF)
            for (stroke in strokes) {
                val argb = stroke.argb.toInt()
                out.write((argb ushr 24) and 0xFF)
                out.write((argb ushr 16) and 0xFF)
                out.write((argb ushr 8) and 0xFF)
                out.write(argb and 0xFF)
                out.write(if (stroke.wet) 1 else 0)
                out.write((stroke.count ushr 8) and 0xFF)
                out.write(stroke.count and 0xFF)
                for (i in 0 until stroke.count) {
                    out.write((stroke.x(i) * STEPS).roundToInt().coerceIn(0, 255))
                    out.write((stroke.y(i) * STEPS).roundToInt().coerceIn(0, 255))
                }
            }
            return base64Encode(out.toByteArray())
        }
    }
}

private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

internal fun base64Encode(bytes: ByteArray): String {
    val out = StringBuilder((bytes.size + 2) / 3 * 4)
    var at = 0
    while (at < bytes.size) {
        val b0 = bytes[at].toInt() and 0xFF
        val b1 = if (at + 1 < bytes.size) bytes[at + 1].toInt() and 0xFF else -1
        val b2 = if (at + 2 < bytes.size) bytes[at + 2].toInt() and 0xFF else -1
        out.append(ALPHABET[b0 shr 2])
        out.append(ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
        if (b1 >= 0) {
            out.append(ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
        }
        if (b2 >= 0) out.append(ALPHABET[b2 and 0x3F])
        at += 3
    }
    return out.toString()
}

internal fun base64Decode(text: String): ByteArray? {
    val out = ByteArrayOutputStream(text.length * 3 / 4 + 3)
    var buffer = 0
    var bits = 0
    for (char in text) {
        val value = when (char) {
            in 'A'..'Z' -> char - 'A'
            in 'a'..'z' -> char - 'a' + 26
            in '0'..'9' -> char - '0' + 52
            '-' -> 62
            '_' -> 63
            else -> return null
        }
        buffer = (buffer shl 6) or value
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.write((buffer shr bits) and 0xFF)
        }
    }
    return out.toByteArray()
}
