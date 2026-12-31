package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Clear panes catching light on their top edge, over a deep wash of colour. */
class GlassStyle(private val accent: Int) : KeyboardStyle {
    override val bleedDp = 5f
    private val deep = mix(accent, Color.rgb(8, 12, 40), .72f)
    private val warm = Color.rgb(214, 72, 140)
    private val cool = Color.rgb(24, 150, 190)

    override fun background(canvas: Canvas, width: Float, height: Float) {
        canvas.drawColor(deep)
        val p = Paint()
        fun wash(x: Float, y: Float, r: Float, c: Int, a: Float) {
            p.shader = RadialGradient(x * width, y * height, r * width, alpha(c, a), alpha(c, 0f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width, height, p)
        }
        wash(.05f, .1f, .75f, accent, .8f)
        wash(1f, .3f, .6f, warm, .5f)
        wash(.45f, 1.05f, .7f, cool, .55f)
    }

    override fun under(canvas: Canvas, face: Face) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.maskFilter = BlurMaskFilter(face.dp(2.6f), BlurMaskFilter.Blur.NORMAL)
        p.color = alpha(BLACK, .22f)
        val r = face.radius(12f)
        canvas.drawRoundRect(RectF(face.rect).apply { offset(0f, face.dp(1.4f)) }, r, r, p)
    }

    override fun body(canvas: Canvas, face: Face) {
        val r = face.radius(12f)
        val f = RectF(face.rect)
        val (a, b) = when {
            face.pressed -> alpha(WHITE, .96f) to alpha(WHITE, .86f)
            face.role == KeyRole.ENTER -> alpha(WHITE, .92f) to alpha(WHITE, .8f)
            face.role == KeyRole.ACTION -> alpha(WHITE, .12f) to alpha(WHITE, .06f)
            else -> alpha(WHITE, .3f) to alpha(WHITE, .15f)
        }
        canvas.fillGradient(f, r, a, b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = face.dp(1f)
            shader = android.graphics.LinearGradient(0f, f.top, 0f, f.bottom, alpha(WHITE, .75f), alpha(WHITE, .1f), Shader.TileMode.CLAMP)
        }
        val h = face.dp(.5f)
        canvas.drawRoundRect(RectF(f).apply { inset(h, h) }, r - h, r - h, p)
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = if (pressed || role == KeyRole.ENTER) mix(deep, BLACK, .2f) else WHITE
    override val popupLit = true
    override val panel = mix(accent, WHITE, .72f).let { PanelColors(deep, mix(deep, WHITE, .13f), WHITE, mix(deep, WHITE, .72f), it, readableOn(it)) }
}

/** Chunky two-part keycaps: a sculpted top sitting on a darker skirt. The whole cap travels when pressed. */
class RetroStyle(private val accent: Int) : KeyboardStyle {
    override val bleedDp = 5f
    override val sinkDp = 2.2f
    private val case = Color.rgb(74, 72, 68)
    private val cream = Color.rgb(240, 232, 212)
    private val grey = Color.rgb(146, 150, 148)

    private fun cap(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> cream
        KeyRole.ACTION -> grey
        KeyRole.ENTER -> accent
    }

    override fun background(canvas: Canvas, width: Float, height: Float) =
        canvas.fillGradient(RectF(0f, 0f, width, height), 0f, mix(case, WHITE, .06f), mix(case, BLACK, .2f))

    override fun under(canvas: Canvas, face: Face) {
        val r = face.radius(7f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // The switch well stays put while the cap moves inside it.
        p.color = mix(case, BLACK, .6f)
        canvas.drawRoundRect(RectF(face.rect).apply { inset(face.dp(-.8f), face.dp(-.8f)) }, r, r, p)
    }

    override fun body(canvas: Canvas, face: Face) {
        val c = cap(face.role)
        val r = face.radius(7f)
        val f = RectF(face.rect)
        if (face.pressed) { f.top += face.dp(2.2f) }
        val shade = if (face.pressed) .1f else 0f
        canvas.fillGradient(f, r, mix(c, BLACK, .2f + shade), mix(c, BLACK, .42f + shade))
        val top = RectF(f.left + face.dp(2.6f), f.top + face.dp(1.4f), f.right - face.dp(2.6f), f.bottom - face.dp(if (face.pressed) 4f else 6f))
        val tr = (r - face.dp(1.5f)).coerceAtLeast(face.dp(3f))
        canvas.fillGradient(top, tr, mix(mix(c, WHITE, .42f), BLACK, shade), mix(mix(c, WHITE, .1f), BLACK, shade))
        canvas.fillGradient(RectF(top).apply { inset(face.dp(.9f), face.dp(.9f)) }, tr, mix(mix(c, BLACK, .05f), BLACK, shade), mix(mix(c, WHITE, .16f), BLACK, shade))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when (role) {
        KeyRole.CHARACTER -> Color.rgb(48, 44, 38)
        KeyRole.ACTION -> Color.rgb(24, 26, 26)
        KeyRole.ENTER -> readableOn(accent)
    }

    override val panel = mix(accent, WHITE, .3f).let { PanelColors(mix(case, BLACK, .16f), mix(case, WHITE, .05f), Color.rgb(248, 242, 228), Color.rgb(214, 208, 194), it, readableOn(it)) }
}

/** Flat keys with a hairline of depth. The quiet option. */
class CleanStyle(private val dark: Boolean, private val accent: Int) : KeyboardStyle {
    override val bleedDp = 2f
    private val board = if (dark) mix(Color.rgb(24, 26, 30), accent, .04f) else mix(Color.rgb(228, 232, 238), accent, .05f)
    private val character = if (dark) Color.rgb(58, 62, 70) else WHITE
    private val action = if (dark) Color.rgb(40, 43, 50) else Color.rgb(200, 207, 218)

    private fun fill(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> character
        KeyRole.ACTION -> action
        KeyRole.ENTER -> accent
    }

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.drawColor(board)

    override fun under(canvas: Canvas, face: Face) {
        val r = face.radius(9f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alpha(BLACK, if (dark) .5f else .2f) }
        canvas.drawRoundRect(RectF(face.rect).apply { offset(0f, face.dp(1f)) }, r, r, p)
    }

    override fun body(canvas: Canvas, face: Face) {
        val r = face.radius(9f)
        val c = fill(face.role)
        val pressed = if (dark) mix(c, WHITE, .24f) else mix(c, if (face.role == KeyRole.ENTER) BLACK else accent, .26f)
        canvas.drawRoundRect(face.rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (face.pressed) pressed else c })
    }

    private val ink = if (dark) Color.rgb(238, 241, 246) else Color.rgb(22, 26, 34)
    override fun labelColor(role: KeyRole, pressed: Boolean) = if (role == KeyRole.ENTER) readableOn(accent) else ink
    override val panel = PanelColors(board, character, ink, if (dark) Color.rgb(166, 174, 188) else Color.rgb(80, 88, 102), accent, readableOn(accent))
}
