package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF

/** Bent glass tubes with a white-hot core, a coloured halo, and dark electrode caps joined by wire. */
class NeonStyle(private val dark: Boolean, private val accent: Int, private val aurora: Boolean = false) : KeyboardStyle {
    override val bleedDp = 11f
    override val popupLit = true
    override val usesSlots = aurora

    private val cyan = mix(accent, Color.rgb(40, 200, 255), .72f)
    private val top = if (aurora) Color.rgb(17, 11, 32) else if (dark) Color.rgb(9, 14, 27) else Color.rgb(243, 249, 255)
    private val bottom = if (aurora) Color.rgb(6, 4, 14) else if (dark) Color.rgb(3, 5, 12) else Color.rgb(222, 237, 252)

    private fun hue(role: KeyRole, slot: Int) = when {
        aurora && role != KeyRole.ACTION -> SWEEP[slot]
        role == KeyRole.CHARACTER -> accent
        role == KeyRole.ACTION -> if (aurora) Color.rgb(205, 196, 255) else if (dark) mix(accent, Color.rgb(150, 200, 255), .8f) else cyan
        else -> cyan
    }

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.fillGradient(RectF(0f, 0f, width, height), 0f, top, bottom)

    override fun under(canvas: Canvas, face: Face) {
        val r = face.radius(13f)
        val hue = hue(face.role, face.slot)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tube = RectF(face.rect).apply { inset(face.dp(3f), face.dp(3f)) }
        p.style = Paint.Style.STROKE
        p.strokeWidth = face.dp(if (face.pressed) 9f else 6f)
        p.maskFilter = BlurMaskFilter(face.dp(if (face.pressed) 6f else 4.5f), BlurMaskFilter.Blur.NORMAL)
        p.color = alpha(hue, if (face.pressed) 1f else if (dark) .66f else .42f)
        canvas.drawRoundRect(tube, r, r, p)
        // Light spilling on to the panel inside the loop.
        p.style = Paint.Style.FILL
        p.maskFilter = BlurMaskFilter(face.dp(4f), BlurMaskFilter.Blur.NORMAL)
        p.color = when {
            face.pressed -> alpha(if (aurora) mix(hue, BLACK, .12f) else hue, .94f)
            face.role == KeyRole.ENTER -> alpha(hue, if (dark) .45f else .5f)
            dark -> alpha(hue, .17f)
            else -> alpha(mix(hue, WHITE, .78f), .8f)
        }
        canvas.drawRoundRect(tube, r, r, p)
    }

    override fun body(canvas: Canvas, face: Face) {
        val hue = hue(face.role, face.slot)
        val inset = face.dp(3.4f)
        val rect = RectF(face.rect).apply { inset(inset, inset) }
        val r = face.radius(13f) - inset
        val measure = PathMeasure(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }, false)
        val length = measure.length
        val pieces = when {
            face.shape == KeyShape.DISC -> 4
            rect.width() > rect.height() * 2 -> 2
            else -> 1
        }
        val gap = face.dp(9f)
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
            segment(measure, cut + gap / 2 - face.dp(2.2f), cut + gap / 2 + face.dp(1f), caps)
            segment(measure, end - gap / 2 - face.dp(1f), end - gap / 2 + face.dp(2.2f), caps)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        fun stroke(path: Path, dp: Float, color: Int, blurDp: Float = 0f, cap: Paint.Cap = Paint.Cap.ROUND) {
            p.strokeCap = cap
            p.strokeWidth = face.dp(dp)
            p.color = color
            p.maskFilter = if (blurDp > 0) BlurMaskFilter(face.dp(blurDp), BlurMaskFilter.Blur.NORMAL) else null
            canvas.drawPath(path, p)
        }
        // Glass wall, inner gas, then the core.
        stroke(glass, 5.4f, alpha(mix(hue, WHITE, if (dark) .3f else .1f), .95f))
        stroke(glass, 4.4f, if (dark) mix(hue, BLACK, if (face.pressed) 0f else .3f) else mix(hue, WHITE, .3f))
        stroke(glass, 2.6f, mix(hue, WHITE, .6f), .9f)
        stroke(glass, if (face.pressed) 2.8f else 1.7f, WHITE)
        // Solid sleeves over the tube ends, joined by a thin wire.
        stroke(wire, 1.2f, if (dark) Color.rgb(70, 84, 112) else Color.rgb(62, 76, 100), cap = Paint.Cap.BUTT)
        stroke(caps, 6.6f, if (dark) Color.rgb(84, 100, 132) else Color.rgb(38, 50, 72), cap = Paint.Cap.BUTT)
        stroke(caps, 5.2f, if (dark) Color.rgb(30, 38, 56) else Color.rgb(58, 72, 98), cap = Paint.Cap.BUTT)
    }

    private fun distanceTo(m: PathMeasure, x: Float, y: Float): Float {
        val pos = FloatArray(2)
        return (0 until 720).map { m.length * it / 720 }.minBy {
            m.getPosTan(it, pos, null)
            (pos[0] - x) * (pos[0] - x) + (pos[1] - y) * (pos[1] - y)
        }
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
        aurora -> if (pressed) (if (role == KeyRole.CHARACTER) WHITE else NAVY) else WHITE
        role == KeyRole.CHARACTER && pressed -> readableOn(accent)
        dark && !pressed -> WHITE
        else -> NAVY
    }

    override fun labelGlow(role: KeyRole, slot: Int) = if (dark) alpha(hue(role, slot), .9f) else 0

    override val panel = if (dark) {
        val glow = if (aurora) Color.rgb(190, 160, 255) else mix(cyan, WHITE, .15f)
        PanelColors(top, mix(top, mix(accent, WHITE, .3f), .16f), Color.rgb(234, 242, 255), Color.rgb(154, 172, 204), glow, readableOn(glow))
    } else {
        val ink = mix(accent, BLACK, .15f)
        PanelColors(Color.rgb(236, 245, 255), WHITE, NAVY, Color.rgb(74, 94, 128), ink, readableOn(ink))
    }

    /** A tube striking: two short dropouts, then steady. Under 130 ms and at most two dips. */
    override fun pressLevel(ms: Float) = when {
        ms < 34f -> 1f
        ms < 58f -> .3f
        ms < 100f -> .95f
        ms < 124f -> .55f
        else -> 1f
    }

    private companion object {
        val NAVY = Color.rgb(6, 26, 64)
        val SWEEP = intArrayOf(
            Color.rgb(0, 190, 230), Color.rgb(38, 132, 255), Color.rgb(96, 92, 255),
            Color.rgb(150, 70, 250), Color.rgb(206, 58, 220), Color.rgb(242, 60, 150),
        )
    }
}
