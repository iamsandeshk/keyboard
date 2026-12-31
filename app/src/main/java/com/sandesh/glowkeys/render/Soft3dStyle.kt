package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/** Glossy raised keys: a bevelled rim lit from above around a shallow dish. */
class Soft3dStyle(private val dark: Boolean, private val accent: Int) : KeyboardStyle {
    override val bleedDp = 7f
    override val sinkDp = 1.4f

    private class Tones(val rimTop: Int, val rimBottom: Int, val dishTop: Int, val dishBottom: Int, val edge: Int, val shadow: Int)

    private val board = if (dark) Color.rgb(26, 28, 33) else Color.rgb(252, 253, 252)
    private val character = if (dark) Tones(
        Color.rgb(88, 92, 101), Color.rgb(46, 49, 56), Color.rgb(48, 51, 58), Color.rgb(72, 76, 85), Color.rgb(16, 17, 20), BLACK,
    ) else Tones(
        Color.rgb(246, 247, 247), Color.rgb(212, 214, 215), Color.rgb(214, 216, 217), Color.rgb(247, 248, 248), Color.rgb(190, 192, 192), Color.rgb(70, 80, 95),
    )
    private val actionTones = coloured(accent)
    private val enterTones = coloured(Color.rgb(58, 158, 66))

    private fun tones(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> character
        KeyRole.ACTION -> actionTones
        KeyRole.ENTER -> enterTones
    }

    private fun coloured(c: Int) = Tones(
        mix(c, WHITE, .22f), mix(c, BLACK, .16f), mix(c, BLACK, .16f), mix(c, WHITE, .14f), mix(c, BLACK, .28f), if (dark) BLACK else mix(c, BLACK, .55f),
    )

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.drawColor(board)

    private fun sunk(face: Face) = RectF(face.rect).apply {
        if (face.pressed) { inset(face.dp(1.1f), face.dp(1.1f)); offset(0f, face.dp(sinkDp)) }
    }

    override fun under(canvas: Canvas, face: Face) {
        val f = sunk(face)
        val r = face.radius(14f)
        val t = tones(face.role)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun shadow(dy: Float, blur: Float, a: Float) {
            p.maskFilter = BlurMaskFilter(face.dp(blur), BlurMaskFilter.Blur.NORMAL)
            p.color = alpha(t.shadow, a)
            canvas.drawRoundRect(RectF(f).apply { offset(0f, face.dp(dy)) }, r, r, p)
        }
        if (face.pressed) {
            // The well the key drops into; it also hides the resting key drawn underneath.
            p.color = mix(t.edge, BLACK, .12f)
            canvas.drawRoundRect(face.rect, r, r, p)
        } else {
            val strength = if (dark) 1.9f else 1f
            shadow(2.4f, 3f, .3f * strength)
            shadow(.8f, .9f, .32f * strength)
        }
    }

    override fun body(canvas: Canvas, face: Face) {
        val f = sunk(face)
        val r = face.radius(14f)
        val t = tones(face.role)
        val shade = if (face.pressed) (if (dark) .22f else .1f) else 0f
        fun fill(rect: RectF, radius: Float, a: Int, b: Int) = canvas.fillGradient(rect, radius, mix(a, BLACK, shade), mix(b, BLACK, shade))
        fill(f, r, t.edge, mix(t.edge, BLACK, .06f))
        val hair = face.dp(.6f)
        val rim = RectF(f).apply { inset(hair, hair) }
        fill(rim, r - hair, mix(t.rimTop, WHITE, if (dark && face.role == KeyRole.CHARACTER) .22f else .5f), t.rimBottom)
        fill(RectF(rim).apply { top += face.dp(.9f) }, r - hair, t.rimTop, t.rimBottom)
        val bevel = if (face.shape == KeyShape.DISC) f.height() * .115f else face.dp(3.6f)
        fill(RectF(f).apply { inset(bevel, bevel) }, (r - bevel).coerceAtLeast(face.dp(2f)), t.dishTop, t.dishBottom)
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when (role) {
        KeyRole.CHARACTER -> if (dark) Color.rgb(242, 244, 248) else Color.rgb(12, 14, 18)
        KeyRole.ACTION -> readableOn(accent)
        KeyRole.ENTER -> WHITE
    }

    override val panel = if (dark) {
        val ink = mix(accent, WHITE, .42f)
        PanelColors(board, Color.rgb(46, 49, 56), Color.rgb(242, 244, 248), Color.rgb(166, 172, 184), ink, readableOn(ink))
    } else {
        val ink = mix(accent, BLACK, .1f)
        PanelColors(board, Color.rgb(238, 240, 242), Color.rgb(20, 24, 32), Color.rgb(92, 98, 110), ink, readableOn(ink))
    }
}
