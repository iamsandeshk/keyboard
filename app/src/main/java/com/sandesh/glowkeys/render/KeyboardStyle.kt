package com.sandesh.glowkeys.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils

/** What a style is asked to paint. */
class Face(val rect: RectF, val role: KeyRole, val shape: KeyShape, val density: Float, val pressed: Boolean, val slot: Int = 0) {
    fun radius(dp: Float) = if (shape == KeyShape.DISC) rect.height() / 2 else minOf(dp * density, rect.height() / 2)
    fun dp(v: Float) = v * density
}

/** Flat colours for panels and the toolbar, taken from the theme. */
class PanelColors(val surface: Int, val card: Int, val text: Int, val muted: Int, val accent: Int, val onAccent: Int)

/**
 * Paints the static artwork of a theme. Everything here may be slow (blurs, gradients):
 * it only runs while [KeyboardPainter] fills its bitmap cache, never during a key press.
 */
interface KeyboardStyle {
    /** Space around the face, in dp, that glow or shadow may use. */
    val bleedDp: Float
    fun background(canvas: Canvas, width: Float, height: Float)
    fun under(canvas: Canvas, face: Face)
    fun body(canvas: Canvas, face: Face)
    fun labelColor(role: KeyRole, pressed: Boolean): Int
    fun labelGlow(role: KeyRole, slot: Int): Int = 0
    val panel: PanelColors
    /** How strongly the pressed artwork shows, [ms] after touch down. */
    fun pressLevel(ms: Float): Float = 1f
    /** Label travel in dp when fully pressed. */
    val sinkDp: Float get() = 0f
    /** Whether key popups use the lit, pressed artwork. */
    val popupLit: Boolean get() = false
    /** True when key colour depends on [Key.slot]. */
    val usesSlots: Boolean get() = false
}

/** Blends two colours. Rounding can leave opaque inputs at alpha 254, so that is put back. */
internal fun mix(a: Int, b: Int, t: Float): Int = ColorUtils.blendARGB(a, b, t).let { if (Color.alpha(a) == 255 && Color.alpha(b) == 255) it or (0xFF shl 24) else it }
internal fun alpha(c: Int, a: Float) = ColorUtils.setAlphaComponent(c, (a * 255).toInt().coerceIn(0, 255))
internal const val WHITE = Color.WHITE
internal const val BLACK = Color.BLACK

/** Dark or white, whichever reads better on [background]. */
internal fun readableOn(background: Int): Int {
    val dark = Color.rgb(10, 16, 30)
    val solid = background or (0xFF shl 24)
    return if (ColorUtils.calculateContrast(WHITE, solid) >= 3.2) WHITE else dark
}

internal fun Canvas.fillGradient(r: RectF, radius: Float, top: Int, bottom: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, r.top, 0f, r.bottom, top, bottom, Shader.TileMode.CLAMP)
    drawRoundRect(r, radius, radius, p)
}

class ThemeSpec(val id: String, val name: String, val about: String, val dark: Boolean, val defaultAccent: Int, private val make: (Int) -> KeyboardStyle) {
    fun style(accent: Int = 0): KeyboardStyle = make(if (accent == 0) defaultAccent else accent or (0xFF shl 24))
}

object Themes {
    val all = listOf(
        ThemeSpec("neon-dark", "Neon Glow", "Lit glass tubes on a dark panel", true, Color.rgb(0, 102, 255)) { NeonStyle(true, it) },
        ThemeSpec("neon-light", "Neon Day", "The same tubes on a bright panel", false, Color.rgb(0, 102, 255)) { NeonStyle(false, it) },
        ThemeSpec("neon-aurora", "Neon Aurora", "Tubes shift from cyan to violet to pink", true, Color.rgb(124, 77, 255)) { NeonStyle(true, it, aurora = true) },
        ThemeSpec("soft-light", "Soft 3D", "Glossy raised keys from your calculator", false, Color.rgb(36, 114, 236)) { Soft3dStyle(false, it) },
        ThemeSpec("soft-dark", "Soft 3D Night", "Raised graphite keys", true, Color.rgb(36, 114, 236)) { Soft3dStyle(true, it) },
        ThemeSpec("glass", "Frosted Glass", "Clear keys over a colour wash", true, Color.rgb(92, 84, 235)) { GlassStyle(it) },
        ThemeSpec("retro", "Retro Caps", "Sculpted keycaps from an old desktop", false, Color.rgb(222, 92, 40)) { RetroStyle(it) },
        ThemeSpec("clean-light", "Clean", "Flat and quiet", false, Color.rgb(26, 105, 214)) { CleanStyle(false, it) },
        ThemeSpec("clean-dark", "Clean Night", "Flat, quiet and dark", true, Color.rgb(122, 176, 255)) { CleanStyle(true, it) },
    )
    fun byId(id: String) = all.find { it.id == id } ?: all[0]
}
