package com.tessera.app.ui

import kotlin.math.max

/**
 * The brush's geometry, in paper units. One number decides the width of a
 * stroke at every size, so a week painted on the wash page looks the same in
 * the mosaic and in the widget.
 */
internal object BrushEngine {

    /** 33 dp of a 240 dp tile: the brush's full width. */
    const val BRUSH_FRACTION = 33f / 240f

    fun radiusPx(sidePx: Float): Float = max(sidePx * BRUSH_FRACTION * 0.5f, 0.7f)
}
