package com.sandesh.glowkeys.render

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import kotlin.math.ceil

/** One slot of the suggestion strip. [strong] marks the word a space will choose. */
class StripItem(val text: String, val strong: Boolean = false, val icon: KeyIcon? = null)

/** The open long-press panel above a key. */
class Alternates(val key: Key, val options: List<String>, val bounds: RectF, val cell: Float) {
    fun indexAt(x: Float) = ((x - bounds.left) / cell).toInt().coerceIn(0, options.lastIndex)
}

/**
 * Draws a whole keyboard on one canvas. Blurs and gradients are baked into bitmaps when the
 * painter is created, so a frame is only bitmap copies plus labels.
 */
class KeyboardPainter(val layout: KeyboardLayout, val style: KeyboardStyle, private val density: Float, private val borders: Boolean = true) {
    private class Sprite(val under: Bitmap, val body: Bitmap)
    private data class SpriteId(val w: Int, val h: Int, val role: KeyRole, val shape: KeyShape, val pressed: Boolean, val slot: Int)

    private val bleed = ceil(style.bleedDp * density)
    private val sprites = HashMap<SpriteId, Sprite>()
    private val backing = style.panel.surface or (0xFF shl 24)
    private val plates = HashMap<Triple<Int, Int, Int>, Bitmap>()
    private val idle = layout.keys.map { sprite(it, false) }
    private val pressed = layout.keys.map { sprite(it, true) }
    private val popups = layout.keys.map { if (it.code == KeyCode.TEXT && layout.stripHeight > 0) popupRect(it) else null }
    private val popupArt = layout.keys.mapIndexed { i, k -> popups[i]?.let { plate(it, k.slot) } }

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = HashMap<KeyIcon, Path>()
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    /** The resting board, flattened, for lower and upper case: an untouched keyboard costs one bitmap copy. */
    private val resting = arrayOf(flatten(false), if (layout.keys.any { it.code == KeyCode.SHIFT }) flatten(true) else null)

    private fun flatten(upper: Boolean): Bitmap {
        val b = createBitmap(layout.width, layout.height)
        val c = Canvas(b)
        style.background(c, layout.width.toFloat(), layout.height.toFloat())
        val shown = layout.keys.indices.filter { borders || layout.keys[it].role == KeyRole.ENTER || layout.keys[it].code == KeyCode.SPACE }
        shown.forEach { place(c, idle[it].under, layout.keys[it], 255) }
        shown.forEach { place(c, idle[it].body, layout.keys[it], 255) }
        layout.keys.forEachIndexed { i, k -> drawLabel(c, k, 0f, upper, plain = i !in shown) }
        return b
    }

    private fun sprite(key: Key, isPressed: Boolean): Sprite {
        val w = ceil(key.face.width()).toInt()
        val h = ceil(key.face.height()).toInt()
        val slot = if (style.usesSlots && key.role != KeyRole.ACTION) key.slot else 0
        return sprites.getOrPut(SpriteId(w, h, key.role, key.shape, isPressed, slot)) {
            fun bake(draw: (Canvas, Face) -> Unit): Bitmap {
                val b = createBitmap(w + 2 * bleed.toInt(), h + 2 * bleed.toInt())
                draw(Canvas(b), Face(RectF(bleed, bleed, bleed + key.face.width(), bleed + key.face.height()), key.role, key.shape, density, isPressed, slot))
                return b
            }
            Sprite(bake(style::under), bake(style::body))
        }
    }


    /** Popups and long-press panels: the theme's own key, on an opaque backing. */
    private fun plate(r: RectF, slot: Int): Bitmap {
        val s = if (style.usesSlots) slot else 0
        return plates.getOrPut(Triple(r.width().toInt(), r.height().toInt(), s)) {
            val b = createBitmap(ceil(r.width()).toInt() + 2 * bleed.toInt(), ceil(r.height()).toInt() + 2 * bleed.toInt())
            val c = Canvas(b)
            val f = Face(RectF(bleed, bleed, bleed + r.width(), bleed + r.height()), KeyRole.CHARACTER, KeyShape.ROUNDED, density, style.popupLit, s)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = f.radius(12f)
            // A shadow and a hairline lift the popup off keys of the same colour.
            p.color = alpha(BLACK, .45f)
            p.maskFilter = BlurMaskFilter(bleed * .6f, BlurMaskFilter.Blur.NORMAL)
            c.drawRoundRect(RectF(f.rect).apply { offset(0f, density) }, radius, radius, p)
            p.maskFilter = null
            p.color = backing
            c.drawRoundRect(RectF(f.rect).apply { inset(density, density) }, radius, radius, p)
            if (style.popupLit) style.under(c, f)
            style.body(c, f)
            if (style.popupOutlined) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.5f * density
                p.color = style.panel.accent
                c.drawRoundRect(f.rect, f.radius(9f), f.radius(9f), p)
            }
            b
        }
    }

    private fun popupRect(key: Key): RectF {
        val w = maxOf(key.face.width() + 10f * density, 46f * density)
        val h = minOf(50f * density, layout.stripHeight + 4 * density)
        val left = (key.face.centerX() - w / 2).coerceIn(2f * density, layout.width - w - 2f * density)
        val bottom = key.face.top - 1f * density
        val top = maxOf(1f * density, bottom - h)
        return RectF(left, top, left + w, bottom)
    }

    /** Lays out the long-press panel for [key], kept inside the keyboard. */
    fun alternates(key: Key, upper: Boolean): Alternates {
        val options = key.alternates.map { if (upper) it.uppercase() else it }
        val cell = minOf(42f * density, (layout.width - 12f * density) / options.size)
        val w = cell * options.size
        val left = (key.face.centerX() - cell / 2).coerceIn(6f * density, layout.width - w - 6f * density)
        val h = 50f * density
        val bottom = maxOf(key.face.top - density, h + density)
        return Alternates(key, options, RectF(left, bottom - h, left + w, bottom), cell)
    }

    private fun place(c: Canvas, b: Bitmap, key: Key, alpha: Int) {
        bitmapPaint.alpha = alpha
        c.drawBitmap(b, key.face.left - bleed, key.face.top - bleed, bitmapPaint)
    }

    /** [level] returns 0 for a resting key and up to 1 for a fully pressed one. */
    fun draw(c: Canvas, upper: Boolean = false, level: (Int) -> Float) {
        bitmapPaint.alpha = 255
        c.drawBitmap(resting[if (upper) 1 else 0] ?: resting[0]!!, 0f, 0f, bitmapPaint)
        for (i in layout.keys.indices) {
            val l = level(i)
            if (l <= 0f) continue
            val key = layout.keys[i]
            val a = (l * 255).toInt().coerceIn(0, 255)
            place(c, pressed[i].under, key, a)
            place(c, pressed[i].body, key, a)
            drawLabel(c, key, l, upper)
        }
    }

    /** The enlarged character above a pressed key. */
    fun drawPopup(c: Canvas, index: Int, upper: Boolean) {
        val r = popups[index] ?: return
        val art = popupArt[index] ?: return
        val key = layout.keys[index]
        bitmapPaint.alpha = 255
        c.drawBitmap(art, r.left - bleed, r.top - bleed, bitmapPaint)
        text.typeface = medium
        text.textSize = 27f * density
        text.color = style.labelColor(KeyRole.CHARACTER, style.popupLit)
        c.drawText(cased(key.label ?: key.text, upper), r.centerX(), r.centerY() - style.raiseDp * density + text.textSize * .33f, text)
    }

    fun drawAlternates(c: Canvas, a: Alternates, selected: Int) {
        val art = plate(a.bounds, a.key.slot)
        bitmapPaint.alpha = 255
        c.drawBitmap(art, a.bounds.left - bleed, a.bounds.top - bleed, bitmapPaint)
        text.typeface = medium
        text.textSize = 22f * density
        val ink = style.labelColor(KeyRole.CHARACTER, style.popupLit)
        val mid = a.bounds.centerY() - style.raiseDp * density
        a.options.forEachIndexed { i, s ->
            val cx = a.bounds.left + a.cell * (i + .5f)
            if (i == selected) {
                fill.color = ink
                val half = minOf(a.cell / 2 - 2 * density, 17f * density)
                c.drawRoundRect(cx - half, mid - 17f * density, cx + half, mid + 17f * density, 9f * density, 9f * density, fill)
            }
            text.color = if (i == selected) readableOn(ink) else ink
            c.drawText(s, cx, mid + text.textSize * .34f, text)
        }
    }

    private fun cased(s: String, upper: Boolean) = if (upper && s.length == 1) s.uppercase() else s

    private fun drawLabel(c: Canvas, key: Key, level: Float, upper: Boolean, plain: Boolean = false) {
        val color = if (plain) style.panel.text else mix(style.labelColor(key.role, false), style.labelColor(key.role, true), level)
        val glow = if (level > 0f || plain) 0 else style.labelGlow(key.role, key.slot)
        val disc = key.shape == KeyShape.DISC
        // Labels follow the key size, so short rows in landscape stay tidy.
        val scale = (key.face.height() / density / if (disc) 58f else 46f).coerceIn(.72f, 1.1f)
        val lift = if (disc && key.hint != null) 5f * density * scale else 0f
        val cx = key.face.centerX()
        val cy = key.face.centerY() + (style.sinkDp * level - style.raiseDp) * density - lift
        if (key.icon != null) {
            if (glow != 0) line.setShadowLayer(3f * density, 0f, 0f, glow) else line.clearShadowLayer()
            drawIcon(c, key.icon, cx, cy, (if (disc) 27f else 22f) * scale, color, 2f)
            line.clearShadowLayer()
        } else if (key.label != null) {
            val long = key.label.length > 1
            text.typeface = medium
            text.textSize = density * scale * when {
                long && disc -> 18f
                long && key.face.width() < 45f * density -> 12f
                long -> 14.5f
                disc && key.hint != null -> 22f
                disc -> 27f
                else -> 21.5f
            }
            text.color = color
            if (glow != 0) text.setShadowLayer(3f * density, 0f, 0f, glow) else text.clearShadowLayer()
            c.drawText(if (key.code == KeyCode.TEXT) cased(key.label, upper) else key.label, cx, cy + text.textSize * (if (disc || long) .355f else .32f), text)
            text.clearShadowLayer()
        }
        if (key.hint != null) {
            text.typeface = medium
            text.textSize = density * scale * (if (disc) 10f else 9f)
            text.color = alpha(color, .82f)
            if (disc) c.drawText(key.hint, cx, cy + 22f * density * scale, text)
            else c.drawText(key.hint, key.face.right - 10.5f * density, key.face.top + (15.5f * scale - style.raiseDp * .7f) * density, text)
        }
    }

    private fun drawIcon(c: Canvas, icon: KeyIcon, cx: Float, cy: Float, sizeDp: Float, color: Int, strokeDp: Float) {
        val path = icons.getOrPut(icon) { PathParser.createPathFromPathData(icon.pathData) }
        val s = sizeDp * density / 24f
        line.color = color
        line.strokeWidth = strokeDp * density / s
        c.withTranslation(cx, cy) {
            scale(s, s)
            translate(-12f, -12f)
            drawPath(path, line)
        }
    }

    // The strip changes with every letter, so it is drawn live rather than baked.

    private val stripSide = 48f * density
    private fun stripCell(count: Int) = (layout.width - 2 * stripSide) / count.coerceAtLeast(1)

    /** -1 for the tools button, -2 for the calculator button, null for nothing, else a suggestion index. */
    fun stripHit(x: Float, count: Int): Int? = when {
        x < stripSide -> TOOLS
        x > layout.width - stripSide -> CALCULATOR
        count == 0 -> null
        else -> ((x - stripSide) / stripCell(count)).toInt().coerceIn(0, count - 1)
    }

    fun stripBounds(index: Int, count: Int): RectF = when (index) {
        TOOLS -> RectF(0f, 0f, stripSide, layout.stripHeight)
        CALCULATOR -> RectF(layout.width - stripSide, 0f, layout.width.toFloat(), layout.stripHeight)
        else -> stripCell(count).let { RectF(stripSide + it * index, 0f, stripSide + it * (index + 1), layout.stripHeight) }
    }

    fun drawStrip(c: Canvas, items: List<StripItem>, pressed: Int?) {
        val y = layout.stripHeight / 2 + density
        val colors = style.panel
        if (pressed != null && (pressed < 0 || pressed < items.size)) {
            fill.color = alpha(colors.text, .14f)
            val r = stripBounds(pressed, items.size).apply { inset(3 * density, 6 * density) }
            c.drawRoundRect(r, 10 * density, 10 * density, fill)
        }
        drawIcon(c, KeyIcon.GRID, stripSide / 2, y, 22f, colors.accent, 1.8f)
        drawIcon(c, KeyIcon.CALCULATOR, layout.width - stripSide / 2, y, 22f, colors.accent, 1.8f)
        val cell = stripCell(items.size)
        items.forEachIndexed { i, item ->
            val cx = stripSide + cell * (i + .5f)
            text.typeface = if (item.strong) medium else regular
            text.color = if (item.strong) colors.accent else colors.text
            text.textSize = 17f * density
            val iconSpace = if (item.icon != null) 24f * density else 0f
            val room = cell - 14f * density - iconSpace
            val full = text.measureText(item.text)
            if (full > room) text.textSize *= (room / full).coerceAtLeast(.75f)
            val shown = if (text.measureText(item.text) <= room) item.text else {
                val n = text.breakText(item.text, true, room - text.measureText("…"), null)
                item.text.take(n) + "…"
            }
            val w = text.measureText(shown)
            if (item.icon != null) drawIcon(c, item.icon, cx - w / 2, y, 18f, colors.accent, 1.8f)
            c.drawText(shown, cx + iconSpace / 2, y + 6f * density, text)
            if (i > 0) {
                line.color = alpha(colors.text, .25f)
                line.strokeWidth = density
                c.drawLine(stripSide + cell * i, y - 9f * density, stripSide + cell * i, y + 9f * density, line)
            }
        }
    }

    companion object {
        const val TOOLS = -1
        const val CALCULATOR = -2
    }
}
