package com.sandesh.glowkeys.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils

/**
 * Paints the static artwork of a theme. Everything here may be slow (blurs, gradients):
 * it only runs while [KeyboardPainter] fills its bitmap cache, never during a key press.
 */
interface KeyboardStyle {
    val name: String
    /** Space around the face, in dp, that glow or shadow may use. */
    val bleedDp: Float
    fun background(canvas: Canvas, width: Float, height: Float)
    fun under(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean)
    fun body(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean)
    fun labelColor(role: KeyRole, pressed: Boolean): Int
    fun labelGlow(role: KeyRole): Int
    val stripColor: Int
    val stripAccent: Int
    /** How strongly the pressed artwork shows, [ms] after touch down. */
    fun pressLevel(ms: Float): Float
    /** Label travel in dp when fully pressed. */
    val sinkDp: Float
}

internal fun mix(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t)
internal fun alpha(c: Int, a: Float) = ColorUtils.setAlphaComponent(c, (a * 255).toInt().coerceIn(0, 255))
internal const val WHITE = Color.WHITE
