package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader

/** Bent glass tubes with a white-hot core, a coloured halo, and dark electrode caps joined by wire. */
class NeonStyle(private val dark: Boolean, private val accent: Int = Color.rgb(0, 102, 255)) : KeyboardStyle {
    override val name = if (dark) "Neon Glow dark" else "Neon Glow light"
    override val bleedDp = 11f
    override val sinkDp = 0f

    private val cyan = mix(accent, Color.rgb(40, 200, 255), .72f)

    private fun hue(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> accent
        KeyRole.ACTION -> if (dark) mix(accent, Color.rgb(150, 200, 255), .8f) else cyan
        KeyRole.ENTER -> cyan
    }

    override fun background(canvas: Canvas, width: Float, height: Float) {
        val (a, b) = if (dark) Color.rgb(9, 14, 27) to Color.rgb(3, 5, 12) else Color.rgb(243, 249, 255) to Color.rgb(222, 237, 252)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, height, a, b, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, 0f, width, height, p)
    }

    private fun radius(face: RectF, shape: KeyShape, d: Float) = if (shape == KeyShape.DISC) face.height() / 2 else 13f * d

    override fun under(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean) {
        val r = radius(face, shape, density)
        val hue = hue(role)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tube = RectF(face).apply { inset(3f * density, 3f * density) }
        p.style = Paint.Style.STROKE
        p.strokeWidth = (if (pressed) 9f else 6f) * density
        p.maskFilter = BlurMaskFilter((if (pressed) 6f else 4.5f) * density, BlurMaskFilter.Blur.NORMAL)
        p.color = alpha(hue, if (pressed) 1f else if (dark) .72f else .42f)
        canvas.drawRoundRect(tube, r, r, p)
        // Light spilling on to the panel inside the loop.
        p.style = Paint.Style.FILL
        p.maskFilter = BlurMaskFilter(4f * density, BlurMaskFilter.Blur.NORMAL)
        p.color = when {
            pressed -> alpha(hue, .92f)
            role == KeyRole.ENTER -> alpha(hue, if (dark) .55f else .5f)
            dark -> alpha(hue, .2f)
            else -> alpha(mix(hue, WHITE, .75f), .8f)
        }
        canvas.drawRoundRect(tube, r, r, p)
    }

    override fun body(canvas: Canvas, face: RectF, role: KeyRole, shape: KeyShape, density: Float, pressed: Boolean) {
        val hue = hue(role)
        val rect = RectF(face).apply { inset(3.4f * density, 3.4f * density) }
        val r = (radius(face, shape, density) - 3.4f * density)
        val ring = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        val measure = PathMeasure(ring, false)
        val length = measure.length
        val pieces = when {
            shape == KeyShape.DISC -> 4
            face.width() > face.height() * 2 -> 2
            else -> 1
        }
        val gap = 8f * density
        // Rotate the cuts so a single cut sits at the bottom centre and paired cuts top and bottom.
        val firstCut = distanceTo(measure, rect.centerX(), rect.bottom)
        val glass = Path()
        val wire = Path()
        val caps = Path()
        repeat(pieces) { i ->
            val cut = firstCut + length * i / pieces
            val end = cut + length / pieces
            segment(measure, cut + gap / 2, end - gap / 2, glass)
            segment(measure, cut - gap / 2, cut + gap / 2, wire)
            segment(measure, cut + gap / 2 - .8f * density, cut + gap / 2 + 2.6f * density, caps)
            segment(measure, end - gap / 2 - 2.6f * density, end - gap / 2 + .8f * density, caps)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun stroke(path: Path, dp: Float, color: Int, blurDp: Float = 0f) {
            p.strokeWidth = dp * density
            p.color = color
            p.maskFilter = if (blurDp > 0) BlurMaskFilter(blurDp * density, BlurMaskFilter.Blur.NORMAL) else null
            canvas.drawPath(path, p)
        }
        // Wire and electrode caps, with a faint rim so they still show on the dark panel.
        stroke(wire, 2.2f, if (dark) Color.rgb(104, 126, 164) else Color.rgb(120, 140, 165))
        stroke(wire, 1.3f, Color.rgb(20, 26, 38))
        stroke(caps, 7.2f, if (dark) Color.rgb(104, 126, 164) else Color.rgb(96, 116, 142))
        stroke(caps, 6.2f, Color.rgb(22, 28, 41))
        // Glass wall, inner gas, then the core.
        stroke(glass, 5.4f, mix(hue, WHITE, if (dark) .3f else .1f).let { alpha(it, .95f) })
        stroke(glass, 4.4f, if (dark) mix(hue, Color.BLACK, if (pressed) 0f else .3f) else mix(hue, WHITE, .3f))
        stroke(glass, 2.6f, alpha(mix(hue, WHITE, .6f), 1f), .9f)
        stroke(glass, if (pressed) 2.8f else 1.7f, WHITE)
    }

    private fun distanceTo(m: PathMeasure, x: Float, y: Float): Float {
        val pos = FloatArray(2)
        var best = 0f
        var bestD = Float.MAX_VALUE
        val steps = 720
        for (i in 0 until steps) {
            val at = m.length * i / steps
            m.getPosTan(at, pos, null)
            val d = (pos[0] - x) * (pos[0] - x) + (pos[1] - y) * (pos[1] - y)
            if (d < bestD) { bestD = d; best = at }
        }
        return best
    }

    /** Appends a stretch of a closed contour, wrapping past its start point. */
    private fun segment(m: PathMeasure, from: Float, to: Float, out: Path) {
        val len = m.length
        val a = ((from % len) + len) % len
        val b = a + (to - from)
        if (b <= len) {
            m.getSegment(a, b, out, true)
        } else {
            m.getSegment(a, len, out, true)
            m.getSegment(0f, b - len, out, false)
        }
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when {
        dark && !(pressed && role != KeyRole.CHARACTER) -> WHITE
        pressed && role == KeyRole.CHARACTER -> WHITE
        else -> Color.rgb(6, 26, 64)
    }

    override fun labelGlow(role: KeyRole) = if (dark) alpha(hue(role), .9f) else 0
    override val stripColor = if (dark) Color.rgb(226, 238, 255) else Color.rgb(6, 26, 64)
    override val stripAccent = if (dark) cyan else mix(accent, Color.BLACK, .15f)

    /** A tube striking: two short dropouts, then steady. Under 170 ms and at most two dips. */
    override fun pressLevel(ms: Float) = when {
        ms < 34f -> 1f
        ms < 58f -> .3f
        ms < 100f -> .95f
        ms < 124f -> .55f
        else -> 1f
    }
}
