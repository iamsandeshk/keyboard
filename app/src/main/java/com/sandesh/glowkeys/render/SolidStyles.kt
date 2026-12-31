package com.sandesh.glowkeys.render

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.sin
import kotlin.random.Random

/**
 * Keys with real thickness: a cap standing on visible sides, so a press can push it down into the board.
 * Each theme supplies the material; this class supplies the shape, the shadow and the travel.
 */
abstract class SolidStyle(protected val depth: Float, private val travel: Float, private val corner: Float) : KeyboardStyle {
    final override val bleedDp = 8f
    final override val sinkDp get() = travel
    final override val raiseDp get() = depth / 2
    final override val popupOutlined get() = false

    protected abstract val shadowColor: Int
    protected open val shadowStrength = .4f

    /** The whole key as it stands now, sides included. */
    private fun block(f: Face) = RectF(f.rect).apply {
        if (f.shape == KeyShape.DISC) inset(f.dp(depth / 2), 0f)
        if (f.pressed) top += f.dp(travel)
    }

    /** The face you touch. On discs it is a true circle. */
    private fun cap(f: Face) = block(f).apply { bottom -= f.dp(if (f.pressed) depth - travel else depth) }

    protected fun radius(f: Face, r: RectF) = if (f.shape == KeyShape.DISC) r.width() / 2 else minOf(f.dp(corner), r.height() / 2)

    final override fun under(canvas: Canvas, face: Face) {
        val b = block(face)
        val r = radius(face, b)
        if (face.pressed) {
            // Hides the taller resting key that is still drawn underneath.
            val rest = RectF(face.rect).apply { if (face.shape == KeyShape.DISC) inset(face.dp(depth / 2), 0f) }
            canvas.shape(rest, r, solid(well))
        }
        canvas.blurred(b, r, alpha(shadowColor, shadowStrength), face.dp(if (face.pressed) 1.6f else 3.4f), 0f, face.dp(if (face.pressed) .8f else 2.6f))
    }

    final override fun body(canvas: Canvas, face: Face) {
        val b = block(face)
        val c = cap(face)
        side(canvas, face, b, radius(face, b))
        top(canvas, face, c, radius(face, c))
    }

    /** What shows around a key that has been pushed in. */
    protected abstract val well: Int
    protected abstract fun side(canvas: Canvas, face: Face, r: RectF, radius: Float)
    protected abstract fun top(canvas: Canvas, face: Face, r: RectF, radius: Float)
}

// Drawing helpers

private fun solid(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
private fun Canvas.shape(r: RectF, radius: Float, p: Paint) = drawRoundRect(r, radius, radius, p)
private fun RectF.shrunk(by: Float) = RectF(this).apply { inset(by, by) }

private fun ramp(r: RectF, vararg stops: Pair<Float, Int>, slant: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    shader = LinearGradient(r.left, r.top, r.left + r.width() * slant, r.bottom, stops.map { it.second }.toIntArray(), stops.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
}

private fun Canvas.blurred(r: RectF, radius: Float, color: Int, blur: Float, dx: Float, dy: Float) =
    shape(RectF(r).apply { offset(dx, dy) }, radius, solid(color).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) })

/** Shades the inside edge of a shape. The shade falls on the side the offset points away from. */
private fun Canvas.innerEdge(r: RectF, radius: Float, color: Int, blur: Float, dx: Float, dy: Float) {
    val layer = saveLayer(r, null)
    val outside = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(r.shrunk(-blur * 4 - r.height()), Path.Direction.CW)
        addRoundRect(RectF(r).apply { offset(dx, dy) }, radius, radius, Path.Direction.CW)
    }
    drawPath(outside, solid(color).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) })
    val keep = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    val mask = saveLayer(r, keep)
    shape(r, radius, solid(BLACK))
    restoreToCount(mask)
    restoreToCount(layer)
}

private fun Canvas.rim(r: RectF, radius: Float, width: Float, top: Int, bottom: Int) {
    val p = ramp(r, 0f to top, 1f to bottom).apply { style = Paint.Style.STROKE; strokeWidth = width }
    shape(r.shrunk(width / 2), radius - width / 2, p)
}

private fun Canvas.spot(w: Float, h: Float, x: Float, y: Float, size: Float, color: Int) {
    val p = Paint().apply { shader = RadialGradient(x * w, y * h, size * w, color, alpha(color, 0f), Shader.TileMode.CLAMP) }
    drawRect(0f, 0f, w, h, p)
}

/** Thick see-through sweets: light enters at the top, pools at the bottom and leaves a wet highlight. */
class JellyStyle(private val accent: Int) : SolidStyle(5f, 3.2f, 15f) {
    private val flavours = intArrayOf(Color.rgb(255, 112, 146), Color.rgb(255, 150, 92), Color.rgb(252, 196, 66), Color.rgb(104, 208, 134), Color.rgb(84, 184, 250), Color.rgb(172, 142, 255))
    private val ink = Color.rgb(48, 18, 62)
    private val board = Color.rgb(255, 240, 246)
    override val usesSlots = true
    override val well = Color.rgb(226, 196, 216)
    override val shadowColor = Color.rgb(150, 60, 120)
    override val shadowStrength = .34f

    private fun flavour(f: Face) = when (f.role) {
        KeyRole.CHARACTER -> flavours[f.slot]
        KeyRole.ACTION -> Color.rgb(236, 206, 234)
        KeyRole.ENTER -> accent
    }

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.fillGradient(RectF(0f, 0f, width, height), 0f, board, Color.rgb(246, 220, 238))

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = flavour(face)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, BLACK, .1f), .8f to mix(c, BLACK, .22f), 1f to mix(c, BLACK, .08f)))
        canvas.rim(r, radius, face.dp(.8f), alpha(WHITE, 0f), alpha(WHITE, .6f))
    }

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = if (face.pressed) mix(flavour(face), WHITE, .22f) else flavour(face)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, WHITE, .12f), .45f to c, 1f to mix(c, WHITE, .5f)))
        canvas.innerEdge(r, radius, alpha(WHITE, .75f), face.dp(2.6f), 0f, face.dp(-2.2f))
        canvas.innerEdge(r, radius, alpha(mix(c, BLACK, .3f), .4f), face.dp(2f), face.dp(-.6f), face.dp(1.4f))
        // The wet highlight, brightest where it meets the upper edge.
        val shine = RectF(r.left + r.width().coerceAtMost(r.height() * 1.6f) * .15f, r.top + face.dp(2.4f), r.right - r.width().coerceAtMost(r.height() * 1.6f) * .15f, r.top + r.height() * .36f)
        canvas.shape(shine, shine.height() / 2, ramp(shine, 0f to alpha(WHITE, if (face.pressed) .6f else .88f), 1f to alpha(WHITE, .1f)))
        canvas.rim(r, radius, face.dp(.9f), alpha(WHITE, .85f), alpha(WHITE, .35f))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = if (role == KeyRole.ENTER) readableOn(accent) else ink
    override val panel = mix(accent, BLACK, .18f).let { PanelColors(board, WHITE, ink, Color.rgb(112, 80, 122), it, readableOn(it)) }
}

/** Polished black keys in a bevelled metal frame. */
class LacquerStyle(private val metal: Int) : SolidStyle(4.5f, 2.8f, 10f) {
    private val bright = mix(metal, WHITE, .62f)
    private val deep = mix(metal, BLACK, .52f)
    private val board = Color.rgb(20, 18, 20)
    override val well = Color.rgb(4, 4, 5)
    override val shadowColor = BLACK
    override val shadowStrength = .8f

    override fun background(canvas: Canvas, width: Float, height: Float) {
        canvas.fillGradient(RectF(0f, 0f, width, height), 0f, Color.rgb(32, 28, 30), Color.rgb(10, 9, 11))
        canvas.spot(width, height, .5f, 0f, .6f, alpha(metal, .16f))
    }

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) =
        canvas.shape(r, radius, ramp(r, 0f to deep, .86f to mix(metal, BLACK, .4f), .93f to mix(metal, WHITE, .2f), 1f to mix(metal, BLACK, .7f)))

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val frame = face.dp(if (face.shape == KeyShape.DISC) 3f else 2.2f)
        // Metal reads as metal because light and dark bands alternate across it.
        canvas.shape(r, radius, ramp(r, 0f to bright, .2f to metal, .42f to deep, .6f to bright, .8f to metal, 1f to deep, slant = .5f))
        val inner = r.shrunk(frame)
        val ir = (radius - frame).coerceAtLeast(face.dp(3f))
        if (face.role == KeyRole.ENTER) {
            canvas.shape(inner, ir, ramp(inner, 0f to mix(metal, WHITE, .5f), .5f to metal, 1f to mix(metal, WHITE, .24f)))
            canvas.innerEdge(inner, ir, alpha(WHITE, .5f), face.dp(1f), 0f, face.dp(1f))
        } else {
            val lift = if (face.role == KeyRole.ACTION) .1f else 0f
            fun tone(v: Int) = mix(Color.rgb(v, v, v + 3), metal, lift)
            canvas.shape(inner, ir, if (face.pressed) ramp(inner, 0f to mix(BLACK, metal, .5f), 1f to mix(BLACK, metal, .3f)) else ramp(inner, 0f to tone(74), .47f to tone(34), .5f to tone(12), 1f to tone(30)))
            canvas.innerEdge(inner, ir, alpha(BLACK, .8f), face.dp(1.2f), 0f, face.dp(1f))
        }
        if (face.pressed) canvas.shape(r, radius, solid(alpha(BLACK, .12f)))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when {
        role == KeyRole.ENTER -> readableOn(mix(metal, WHITE, .2f))
        pressed -> WHITE
        else -> mix(metal, WHITE, .55f)
    }

    override val panel = mix(metal, WHITE, .3f).let { PanelColors(board, Color.rgb(42, 38, 40), Color.rgb(250, 244, 230), Color.rgb(190, 180, 164), it, readableOn(it)) }
}

/** Machined metal: brushed grain, a bright chamfer and a shallow dish for the fingertip. */
class SteelStyle(private val accent: Int) : SolidStyle(4.5f, 2.8f, 9f) {
    private val steel = Color.rgb(196, 201, 208)
    private val dark = Color.rgb(86, 92, 102)
    private val board = Color.rgb(46, 50, 57)
    override val well = Color.rgb(18, 20, 24)
    override val shadowColor = BLACK
    override val shadowStrength = .65f

    private fun metal(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> steel
        KeyRole.ACTION -> dark
        KeyRole.ENTER -> accent
    }

    private fun Canvas.brushed(r: RectF, radius: Float, density: Float, strength: Float, seed: Int) {
        val layer = saveLayer(r, null)
        val random = Random(seed)
        val p = Paint().apply { strokeWidth = density * .45f }
        var y = r.top
        while (y < r.bottom) {
            p.color = alpha(if (random.nextBoolean()) WHITE else BLACK, random.nextFloat() * strength)
            val x = r.left + random.nextFloat() * r.width() * .5f - r.width() * .25f
            drawLine(x, y, x + r.width() * (.6f + random.nextFloat()), y, p)
            y += density * .45f
        }
        val mask = saveLayer(r, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        shape(r, radius, solid(BLACK))
        restoreToCount(mask)
        restoreToCount(layer)
    }

    override fun background(canvas: Canvas, width: Float, height: Float) {
        val all = RectF(0f, 0f, width, height)
        canvas.fillGradient(all, 0f, Color.rgb(64, 69, 78), Color.rgb(32, 35, 41))
        canvas.brushed(all, 0f, 3f, .07f, 7)
    }

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = metal(face.role)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, BLACK, .3f), .84f to mix(c, BLACK, .5f), .92f to mix(c, BLACK, .2f), 1f to mix(c, BLACK, .66f)))
    }

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = if (face.pressed) mix(metal(face.role), if (face.role == KeyRole.CHARACTER) accent else BLACK, .24f) else metal(face.role)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, WHITE, .85f), .3f to mix(c, WHITE, .3f), .7f to mix(c, BLACK, .16f), 1f to mix(c, BLACK, .34f), slant = .25f))
        val inset = face.dp(1.9f)
        val dish = r.shrunk(inset)
        val dr = (radius - inset).coerceAtLeast(face.dp(3f))
        canvas.shape(dish, dr, ramp(dish, 0f to mix(c, BLACK, .14f), .42f to mix(c, WHITE, .16f), .58f to mix(c, WHITE, .04f), 1f to mix(c, WHITE, .36f), slant = .35f))
        canvas.brushed(dish, dr, face.density, .13f, 3 + face.role.ordinal)
        canvas.innerEdge(dish, dr, alpha(BLACK, .34f), face.dp(1.3f), 0f, face.dp(1.1f))
        canvas.innerEdge(dish, dr, alpha(WHITE, .5f), face.dp(.7f), 0f, face.dp(-.8f))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when (role) {
        KeyRole.CHARACTER -> Color.rgb(22, 25, 31)
        KeyRole.ACTION -> WHITE
        KeyRole.ENTER -> readableOn(accent)
    }

    override val panel = mix(accent, WHITE, .5f).let { PanelColors(board, Color.rgb(66, 71, 80), Color.rgb(244, 246, 250), Color.rgb(196, 202, 212), it, readableOn(it)) }
}

/** Soft modelling clay: matte, puffy and rounded, with no hard edge anywhere. */
class ClayStyle(private val accent: Int) : SolidStyle(3.5f, 2.4f, 19f) {
    private val board = Color.rgb(222, 214, 244)
    private val ink = Color.rgb(58, 44, 92)
    override val well = Color.rgb(194, 183, 226)
    override val shadowColor = Color.rgb(92, 70, 150)
    override val shadowStrength = .42f

    private fun clay(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> Color.rgb(252, 247, 255)
        KeyRole.ACTION -> Color.rgb(188, 172, 240)
        KeyRole.ENTER -> accent
    }

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.fillGradient(RectF(0f, 0f, width, height), 0f, mix(board, WHITE, .2f), mix(board, shadowColor, .08f))

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) = canvas.shape(r, radius, solid(mix(clay(face.role), shadowColor, .34f)))

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = if (face.pressed) mix(clay(face.role), shadowColor, .2f) else clay(face.role)
        canvas.shape(r, radius, solid(c))
        if (face.pressed) canvas.innerEdge(r, radius, alpha(shadowColor, .5f), face.dp(3f), face.dp(1f), face.dp(2f))
        else {
            canvas.innerEdge(r, radius, alpha(mix(c, shadowColor, .55f), .62f), face.dp(4f), face.dp(-2f), face.dp(-3.4f))
            canvas.innerEdge(r, radius, alpha(WHITE, .95f), face.dp(2.4f), face.dp(1.6f), face.dp(2.2f))
        }
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = if (role == KeyRole.ENTER) readableOn(accent) else ink
    override val panel = mix(accent, BLACK, .3f).let { PanelColors(board, Color.rgb(246, 242, 254), ink, Color.rgb(94, 80, 130), it, readableOn(it)) }
}

/** Big toy bricks: strong flat colour, very thick sides and a long, bouncy push. */
class BlockStyle(private val accent: Int) : SolidStyle(7f, 5f, 12f) {
    private val bricks = intArrayOf(Color.rgb(230, 62, 74), Color.rgb(222, 100, 20), Color.rgb(30, 150, 80), Color.rgb(0, 142, 156), Color.rgb(34, 116, 232), Color.rgb(140, 84, 226))
    private val board = Color.rgb(24, 28, 58)
    override val usesSlots = true
    override val well = Color.rgb(12, 14, 34)
    override val shadowColor = Color.rgb(4, 6, 24)
    override val shadowStrength = .6f

    private fun brick(f: Face) = when (f.role) {
        KeyRole.CHARACTER -> bricks[f.slot]
        KeyRole.ACTION -> Color.rgb(78, 86, 134)
        KeyRole.ENTER -> accent
    }

    override fun background(canvas: Canvas, width: Float, height: Float) = canvas.fillGradient(RectF(0f, 0f, width, height), 0f, Color.rgb(34, 40, 78), board)

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = brick(face)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, BLACK, .34f), .86f to mix(c, BLACK, .4f), 1f to mix(c, BLACK, .56f)))
    }

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = if (face.pressed) mix(brick(face), BLACK, .14f) else brick(face)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, WHITE, .12f), 1f to c))
        canvas.innerEdge(r, radius, alpha(WHITE, if (face.pressed) .2f else .55f), face.dp(.5f), 0f, face.dp(1.8f))
        canvas.innerEdge(r, radius, alpha(BLACK, .16f), face.dp(.5f), 0f, face.dp(-1.6f))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = if (role == KeyRole.ENTER) readableOn(accent) else WHITE
    override val panel = mix(accent, WHITE, .45f).let { PanelColors(board, Color.rgb(48, 54, 98), WHITE, Color.rgb(188, 194, 226), it, readableOn(it)) }
}

/** Oiled wooden tiles, each cut from a different part of the plank. */
class WoodStyle(private val accent: Int) : SolidStyle(5f, 3.2f, 9f) {
    private val maple = Color.rgb(226, 182, 124)
    private val walnut = Color.rgb(116, 72, 44)
    private val board = Color.rgb(52, 32, 22)
    override val usesSlots = true
    override val well = Color.rgb(24, 14, 9)
    override val shadowColor = Color.rgb(12, 6, 2)
    override val shadowStrength = .7f

    private fun wood(role: KeyRole) = when (role) {
        KeyRole.CHARACTER -> maple
        KeyRole.ACTION -> walnut
        KeyRole.ENTER -> accent
    }

    private fun Canvas.grain(r: RectF, radius: Float, density: Float, dark: Int, strength: Float, seed: Int) {
        val layer = saveLayer(r, null)
        val random = Random(seed)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val bend = random.nextFloat() * 6f
        val step = r.width() / 14
        var y = r.top - 6 * density
        while (y < r.bottom + 6 * density) {
            p.strokeWidth = density * (.4f + random.nextFloat() * 1.1f)
            p.color = alpha(dark, strength * (.25f + random.nextFloat() * .75f))
            val line = Path()
            val sway = density * (1.4f + random.nextFloat() * 1.2f)
            for (i in 0..14) {
                val x = r.left + i * step
                val at = y + sin(bend + (x - r.left) / (34f * density)) * sway + sin(bend * 2 + (x - r.left) / (13f * density)) * sway * .25f
                if (i == 0) line.moveTo(x, at) else line.lineTo(x, at)
            }
            drawPath(line, p)
            y += density * (1.6f + random.nextFloat() * 2.6f)
        }
        val mask = saveLayer(r, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        shape(r, radius, solid(BLACK))
        restoreToCount(mask)
        restoreToCount(layer)
    }

    override fun background(canvas: Canvas, width: Float, height: Float) {
        val all = RectF(0f, 0f, width, height)
        canvas.fillGradient(all, 0f, Color.rgb(66, 42, 29), Color.rgb(40, 24, 16))
        canvas.grain(all, 0f, 3f, BLACK, .34f, 11)
    }

    override fun side(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val c = wood(face.role)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, BLACK, .3f), .85f to mix(c, BLACK, .42f), 1f to mix(c, BLACK, .62f)))
    }

    override fun top(canvas: Canvas, face: Face, r: RectF, radius: Float) {
        val base = wood(face.role)
        val c = if (face.pressed) mix(base, BLACK, .16f) else mix(base, if (face.slot % 2 == 0) WHITE else walnut, .06f)
        canvas.shape(r, radius, ramp(r, 0f to mix(c, WHITE, .16f), 1f to mix(c, BLACK, .06f)))
        if (face.role != KeyRole.ENTER) canvas.grain(r, radius, face.density, mix(base, BLACK, .6f), if (face.role == KeyRole.CHARACTER) .34f else .5f, 20 + face.slot * 7 + face.role.ordinal)
        canvas.innerEdge(r, radius, alpha(WHITE, if (face.pressed) .2f else .6f), face.dp(.8f), 0f, face.dp(1.1f))
        canvas.innerEdge(r, radius, alpha(BLACK, .3f), face.dp(1.2f), 0f, face.dp(-1.2f))
    }

    override fun labelColor(role: KeyRole, pressed: Boolean) = when (role) {
        KeyRole.CHARACTER -> Color.rgb(48, 26, 14)
        KeyRole.ACTION -> Color.rgb(255, 240, 216)
        KeyRole.ENTER -> readableOn(accent)
    }

    override val panel = mix(accent, WHITE, .5f).let { PanelColors(board, Color.rgb(82, 54, 38), Color.rgb(255, 243, 224), Color.rgb(222, 198, 170), it, readableOn(it)) }
}
