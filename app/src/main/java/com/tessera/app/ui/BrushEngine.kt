package com.tessera.app.ui

import kotlin.math.max

/**
 * The brush's geometry, in paper units. One number decides the width of a
 * stroke at every size, so a week painted on the wash page looks the same in
 * the mosaic and in the widget.
 */
internal object BrushEngine {

    /** 33 dp of a 240 dp tile. */
    const val BRUSH_FRACTION = 33f / 240f

    /**
     * How far one touch claims paper. It is the brush's own radius, not more:
     * "100% coloured" has to mean the paper is painted, and a wider claim let
     * the last row of tiles be counted as covered while the band the finger
     * could not reach stayed bare along the edge.
     */
    const val COVER_FRACTION = 33f / 480f

    fun radiusPx(sidePx: Float): Float = max(sidePx * BRUSH_FRACTION * 0.5f, 0.7f)
}
