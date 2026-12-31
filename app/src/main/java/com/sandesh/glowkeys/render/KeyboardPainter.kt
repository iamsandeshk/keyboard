package com.sandesh.glowkeys.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import kotlin.math.ceil

/**
 * Draws a whole keyboard on one canvas. Blurs and gradients are baked into bitmaps when the
 * painter is created, so a frame is only bitmap copies plus labels.
 */
class KeyboardPainter(val layout: KeyboardLayout, val style: KeyboardStyle, private val density: Float) {
    private class Sprite(val under: Bitmap, val body: Bitmap)
    private data class SpriteId(val w: Int, val h: Int, val role: KeyRole, val shape: KeyShape, val pressed: Boolean)

    private val bleed = ceil(style.bleedDp * density)
    private val sprites = HashMap<SpriteId, Sprite>()
    private val idle = layout.keys.map { sprite(it, false) }
    private val pressed = layout.keys.map { sprite(it, true) }
    /** The resting board, flattened: an untouched keyboard costs one bitmap copy. */
    private val resting: Bitmap

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val icons = HashMap<Pair<KeyIcon, Float>, Path>()
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    init {
        resting = createBitmap(layout.width, layout.height)
        val c = Canvas(resting)
        style.background(c, layout.width.toFloat(), layout.height.toFloat())
        drawStrip(c)
        layout.keys.indices.forEach { place(c, idle[it].under, layout.keys[it], 255) }
        layout.keys.indices.forEach { place(c, idle[it].body, layout.keys[it], 255) }
        layout.keys.forEach { drawLabel(c, it, 0f) }
    }

    private fun sprite(key: Key, isPressed: Boolean): Sprite {
        val w = ceil(key.face.width()).toInt()
        val h = ceil(key.face.height()).toInt()
        return sprites.getOrPut(SpriteId(w, h, key.role, key.shape, isPressed)) {
            fun bake(draw: (Canvas, RectF) -> Unit): Bitmap {
                val b = createBitmap(w + 2 * bleed.toInt(), h + 2 * bleed.toInt())
                draw(Canvas(b), RectF(bleed, bleed, bleed + key.face.width(), bleed + key.face.height()))
                return b
            }
            Sprite(
                bake { c, f -> style.under(c, f, key.role, key.shape, density, isPressed) },
                bake { c, f -> style.body(c, f, key.role, key.shape, density, isPressed) },
            )
        }
    }

    private fun place(c: Canvas, b: Bitmap, key: Key, alpha: Int) {
        bitmapPaint.alpha = alpha
        c.drawBitmap(b, key.face.left - bleed, key.face.top - bleed, bitmapPaint)
    }

    /** [level] returns 0 for a resting key and up to 1 for a fully pressed one. */
    fun draw(c: Canvas, level: (Int) -> Float) {
        bitmapPaint.alpha = 255
        c.drawBitmap(resting, 0f, 0f, bitmapPaint)
        for (i in layout.keys.indices) {
            val l = level(i)
            if (l <= 0f) continue
            val key = layout.keys[i]
            val a = (l * 255).toInt().coerceIn(0, 255)
            place(c, pressed[i].under, key, a)
            place(c, pressed[i].body, key, a)
            drawLabel(c, key, l)
        }
    }

    private fun drawLabel(c: Canvas, key: Key, level: Float) {
        val color = mix(style.labelColor(key.role, false), style.labelColor(key.role, true), level)
        val glow = if (level > 0f) 0 else style.labelGlow(key.role)
        val cx = key.face.centerX()
        val disc = key.shape == KeyShape.DISC
        val lift = if (disc && key.hint != null) 5f * density else 0f
        val cy = key.face.centerY() + style.sinkDp * density * level - lift
        if (key.icon != null) {
            if (glow != 0) line.setShadowLayer(3f * density, 0f, 0f, glow) else line.clearShadowLayer()
            drawIcon(c, key.icon, cx, cy, if (disc) 27f else 22f, color, 2f)
            line.clearShadowLayer()
        } else if (key.label != null) {
            val long = key.label.length > 1
            text.typeface = medium
            text.textSize = density * when {
                long && disc -> 18f
                long -> 14.5f
                disc && key.hint != null -> 22f
                disc -> 27f
                else -> 21.5f
            }
            text.color = color
            if (glow != 0) text.setShadowLayer(3f * density, 0f, 0f, glow) else text.clearShadowLayer()
            // Single letters share a baseline; words and digits are centred by their cap height.
            c.drawText(key.label, cx, cy + text.textSize * (if (disc || long) .355f else .32f), text)
            text.clearShadowLayer()
        }
        if (key.hint != null) {
            text.typeface = medium
            text.textSize = density * (if (disc) 10f else 9f)
            text.color = alpha(color, .82f)
            if (disc) c.drawText(key.hint, cx, cy + 22f * density, text)
            else c.drawText(key.hint, key.face.right - 10.5f * density, key.face.top + 15.5f * density, text)
        }
    }

    private fun drawIcon(c: Canvas, icon: KeyIcon, cx: Float, cy: Float, sizeDp: Float, color: Int, strokeDp: Float) {
        val path = icons.getOrPut(icon to sizeDp) {
            PathParser.createPathFromPathData(icon.pathData).apply {
                transform(Matrix().apply { setScale(sizeDp * density / 24f, sizeDp * density / 24f, 12f, 12f); postTranslate(-12f, -12f) })
            }
        }
        line.color = color
        line.strokeWidth = strokeDp * density
        c.save()
        c.translate(cx, cy)
        c.drawPath(path, line)
        c.restore()
    }

    private fun drawStrip(c: Canvas) {
        val y = layout.stripHeight / 2 + density
        when (val s = layout.strip) {
            is Strip.Tools -> s.icons.forEachIndexed { i, icon ->
                val cell = layout.width.toFloat() / s.icons.size
                drawIcon(c, icon, cell * (i + .5f), y, 23f, if (i == 0) style.stripAccent else style.stripColor, 1.8f)
            }
            is Strip.Suggestions -> {
                val side = 46f * density
                drawIcon(c, KeyIcon.GRID, side / 2, y, 22f, style.stripAccent, 1.8f)
                drawIcon(c, KeyIcon.MIC, layout.width - side / 2, y, 22f, style.stripAccent, 1.8f)
                val cell = (layout.width - 2 * side) / s.words.size
                s.words.forEachIndexed { i, w ->
                    text.textSize = 17f * density
                    text.typeface = if (i == s.words.size / 2) medium else regular
                    text.color = style.stripColor
                    c.drawText(w, side + cell * (i + .5f), y + 6f * density, text)
                    if (i > 0) {
                        line.color = alpha(style.stripColor, .25f)
                        line.strokeWidth = density
                        c.drawLine(side + cell * i, y - 9f * density, side + cell * i, y + 9f * density, line)
                    }
                }
            }
        }
    }
}
