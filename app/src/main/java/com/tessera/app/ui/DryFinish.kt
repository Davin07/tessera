package com.tessera.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.roundToInt

/**
 * What a wash looks like once the water has gone: the sheet lifts a touch,
 * the corners settle into shadow, and the top edge catches the light while
 * the bottom edge sits under it.
 *
 * There used to be two versions of this, one drawn into the baked tile and
 * one drawn over the live one, and they drifted apart by a few levels. There
 * is now one: [draw] is the whole look, and a tile that is being painted
 * blends the same drawing in as a cached overlay. The saved tile and the one
 * on the wash page are then the same pixels, not merely the same intention.
 */
internal object DryFinish {

    /** The sheet lifts evenly: a hint of cream over everything. */
    private const val VEIL = 0.04f

    /** Pigment and paper both settle away from the middle. */
    private const val SETTLE = 0.05f

    private const val TOP_LIGHT = 0.14f
    private const val BOTTOM_SHADE = 0.10f
    private const val SIDE_SHADE = 0.05f

    /**
     * Draws the finish at [amount] 0..1 onto [canvas] for a square of [side]
     * pixels. Nothing here reads the canvas, so the same call works on a
     * bare transparent overlay.
     */
    fun draw(canvas: Canvas, side: Float, paperArgb: Int, inkArgb: Int, amount: Float) {
        if (amount <= 0.01f || side <= 0f) return

        val veil = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        veil.color = paperArgb
        veil.alpha = (255f * VEIL * amount).toInt()
        canvas.drawRect(0f, 0f, side, side, veil)

        val settle = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        settle.shader = RadialGradient(
            side / 2f,
            side / 2f,
            side * 0.60f,
            intArrayOf(0x00000000, 0x00000000, withAlpha(inkArgb, SETTLE * amount)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, side, side, settle)

        val edge = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
        edge.color = 0xFFFFFFFF.toInt()
        edge.alpha = (255f * TOP_LIGHT * amount).toInt()
        canvas.drawRect(0f, 0f, side, side * 0.004f + 1f, edge)

        edge.color = inkArgb
        edge.alpha = (255f * BOTTOM_SHADE * amount).toInt()
        canvas.drawRect(0f, side - (side * 0.005f + 1.2f), side, side, edge)

        edge.alpha = (255f * SIDE_SHADE * amount).toInt()
        canvas.drawRect(side - (side * 0.0035f + 0.8f), 0f, side, side, edge)
    }

    /**
     * The finish as a transparent layer, for a tile that is still drying and
     * has to show the finish at a partial amount. Quantised and cached at one
     * entry: the amount only ever creeps upward while the paper dries, so a
     * single bitmap covers the whole animation.
     */
    fun overlay(side: Int, paperArgb: Int, inkArgb: Int, amount: Float): Bitmap? {
        if (side <= 0 || amount <= 0.01f) return null
        val step = (amount.coerceIn(0f, 1f) * STEPS).roundToInt()
        if (step <= 0) return null
        val key = ((side * 31 + (paperArgb and 0xFFFFFF)) * 31 + (inkArgb and 0xFFFFFF)) * 32 + step
        if (key == cachedKey) return cached

        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), side.toFloat(), paperArgb, inkArgb, step / STEPS.toFloat())
        cachedKey = key
        cached = bitmap
        return bitmap
    }

    private const val STEPS = 20f
    private var cachedKey = 0
    private var cached: Bitmap? = null

    private fun withAlpha(argb: Int, alpha: Float): Int {
        val a = (alpha * 255f).toInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }
}
