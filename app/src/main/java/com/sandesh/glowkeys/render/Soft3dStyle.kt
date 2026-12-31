package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

/** Glossy raised keys: a bevelled rim lit from above around a shallow dish. */
class Soft3dStyle(private val accent: Int = Color.rgb(36, 114, 236)) : KeyboardStyle {
    override val name = "Soft 3D"
    override val bleedDp = 7f
    override val sinkDp = 1.4f

    private class Tones(val rimTop: Int, val rimBottom: Int, val dishTop: Int, val dishBottom: Int, val edge: Int, val shadow: Int)

    private fun tones(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> Tones(
            Color.rgb(246, 247, 247), Color.rgb(212, 214, 215), Color.rgb(214, 216, 217), Color.rgb(247, 248, 248),
            Color.rgb(190, 192, 192), Color.rgb(70, 80, 95),
        )
        KeyRole.ACTION -> coloured(accent)
        KeyRole.ENTER -> coloured(Color.rgb(58, 158, 66))
    }

    private fun coloured(c: Int) = Tones(
        mix(c, WHITE, .22f), mix(c, Color.BLACK, .16f), mix(c, Color.BLACK, .16f), mix(c, WHITE, .14f),
        mix(c, Color.BLACK, .28f), mix(c, Color.BLACK, .55f),
    )

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.drawColor(Color.rgb(252, 253, 252))

    private fun radius(f: RectF, shape: KeyShape, d: Float) = if (shape == KeyShape.DISC) f.height() / 2 else minOf(14f * d, f.height() / 2)

    private fun sunk(face: RectF, d: Float, pressed: Boolean) =
        RectF(face).apply { if (pressed) { inset(1.1f * d, 1.1f * d); offset(0f, sinkDp * d) } }

    override fun under(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean) {
        val f = sunk(face, density, pressed)
        val r = radius(f, shape, density)
        val t = tones(role)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun shadow(dy: Float, blur: Float, a: Float) {
            p.maskFilter = BlurMaskFilter(blur * density, BlurMaskFilter.Blur.NORMAL)
            p.color = alpha(t.shadow, a)
            canvas.drawRoundRect(RectF(f).apply { offset(0f, dy * density) }, r, r, p)
        }
        if (pressed) {
            // The well the key drops into; it also hides the resting key drawn underneath.
            p.color = mix(t.edge, Color.BLACK, .12f)
            canvas.drawRoundRect(face, radius(face, shape, density), radius(face, shape, density), p)
        } else { shadow(2.4f, 3f, .3f); shadow(.8f, .9f, .32f) }
    }

    override fun body(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean) {
        val f = sunk(face, density, pressed)
        val r = radius(f, shape, density)
        val t = tones(role)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val shade = if (pressed) .1f else 0f
        fun fill(rect: RectF, radius: Float, top: Int, bottom: Int) {
            p.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, mix(top, Color.BLACK, shade), mix(bottom, Color.BLACK, shade), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, p)
        }
        fill(f, r, t.edge, mix(t.edge, Color.BLACK, .06f))
        val hair = .6f * density
        val rim = RectF(f).apply { inset(hair, hair) }
        fill(rim, r - hair, mix(t.rimTop, WHITE, .5f), t.rimBottom)
        val lower = RectF(rim).apply { top += .9f * density }
        fill(lower, r - hair, t.rimTop, t.rimBottom)
        val bevel = if (shape == KeyShape.DISC) f.height() * .115f else 3.6f * density
        val dish = RectF(f).apply { inset(bevel, bevel) }
        fill(dish, (r - bevel).coerceAtLeast(2f * density), t.dishTop, t.dishBottom)
        p.shader = null
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = if (role == KeyRole.CHARACTER) Color.rgb(12, 14, 18) else WHITE
    override fun labelGlow(role: KeyRole) = 0
    override val stripColor = Color.rgb(24, 28, 36)
    override val stripAccent = mix(accent, Color.BLACK, .1f)
    override fun pressLevel(ms: Float) = 1f
}
