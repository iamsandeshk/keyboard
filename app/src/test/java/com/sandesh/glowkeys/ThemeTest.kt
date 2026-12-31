package com.sandesh.glowkeys

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.ColorUtils
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.Layouts
import com.sandesh.glowkeys.render.StripItem
import com.sandesh.glowkeys.render.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeTest {
    private val density = 3f
    private val width = 1236
    private fun spec(b: Board, landscape: Boolean = false) = BoardSpec(b, if (landscape) 2400 else width, density, landscape = landscape)
    private fun bitmap(p: KeyboardPainter) = Bitmap.createBitmap(p.layout.width, p.layout.height, Bitmap.Config.ARGB_8888)
    private fun Bitmap.save(name: String) = File("build/previews").apply { mkdirs() }.resolve(name).outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
    private val words = listOf(StripItem("helo"), StripItem("hello", true), StripItem("help"))

    /** Also writes the images people look at, to app/build/previews. */
    @Test fun everyThemeIsReadableAndShowsPresses() {
        for (theme in Themes.all) {
            val style = theme.style()
            val p = KeyboardPainter(Layouts.build(spec(Board.LETTERS)), style, density)
            val up = bitmap(p).also { p.draw(Canvas(it)) { 0f } }
            val down = bitmap(p).also { p.draw(Canvas(it)) { 1f } }
            for (k in p.layout.keys) {
                val y = k.face.centerY().toInt()
                val left = k.face.left.toInt()
                assertTrue("${theme.id} ${k.description}: no press feedback", (12..30).any { up.getPixel(left + it, y) != down.getPixel(left + it, y) })
                for ((image, pressed) in listOf(up to false, down to true)) {
                    val behind = image.getPixel((k.face.left + 8.5f * density).toInt(), y) or (0xFF shl 24)
                    val ratio = ColorUtils.calculateContrast(style.labelColor(k.role, pressed), behind)
                    assertTrue("${theme.id} ${k.description} pressed=$pressed: contrast %.2f".format(ratio), ratio >= 3.0)
                }
            }
            val c = style.panel
            listOf(Triple("text", c.text, c.card), Triple("text on surface", c.text, c.surface), Triple("muted", c.muted, c.card)).forEach { (n, ink, back) ->
                assertTrue("${theme.id} panel $n", ColorUtils.calculateContrast(ink, back or (0xFF shl 24)) >= 4.5)
            }
            assertTrue("${theme.id} accent", ColorUtils.calculateContrast(c.accent, c.surface) >= 3.0)
            assertTrue("${theme.id} on accent", ColorUtils.calculateContrast(c.onAccent, c.accent) >= 3.0)
            val g = p.layout.keys.indexOfFirst { it.text == "g" }
            bitmap(p).also { b -> Canvas(b).let { cv -> p.draw(cv) { if (it == g) 1f else 0f }; p.drawStrip(cv, words, null); p.drawPopup(cv, g, false) } }.save("${theme.id}.png")
            KeyboardPainter(Layouts.build(spec(Board.NUMBERS)), style, density).let { n -> bitmap(n).also { b -> Canvas(b).let { cv -> n.draw(cv) { 0f }; n.drawStrip(cv, emptyList(), null) } }.save("${theme.id}-numbers.png") }
        }
    }

    @Test fun touchAreasLeaveNoGaps() {
        for (b in Board.entries) for (landscape in listOf(false, true)) {
            val l = Layouts.build(spec(b, landscape))
            for (k in l.keys) {
                assertEquals("$b ${k.description}", l.keys.indexOf(k), l.indexAt(k.face.centerX(), k.face.centerY()))
                assertTrue("$b ${k.description} is under 36 dp wide", k.touch.width() >= 36 * density)
                assertTrue("$b ${k.description} is outside the keyboard", k.touch.right <= l.width + 1 && k.touch.bottom <= l.height)
            }
            var y = l.stripHeight + 1
            while (y < l.height) { for (x in 0 until l.width step 7) assertTrue("$b hole at $x,$y", l.indexAt(x.toFloat(), y) >= 0); y += 11 }
        }
    }

    @Test fun passwordsOfferNoHiddenAccents() {
        val keys = Layouts.build(spec(Board.LETTERS).copy(accents = false)).keys.filter { it.text.length == 1 && it.text[0] in 'a'..'z' }
        assertEquals(26, keys.size)
        keys.forEach { k -> assertTrue(k.text, k.alternates.all { it[0].isDigit() }) }
    }

    @Test fun boardsShareOneHeight() =
        assertEquals(1, listOf(Board.LETTERS, Board.SYMBOLS, Board.SYMBOLS_MORE, Board.NUMBERS, Board.PHONE).map { Layouts.build(spec(it)).height }.toSet().size)

    @Test fun longPressPanelsStayOnScreen() {
        val p = KeyboardPainter(Layouts.build(spec(Board.LETTERS)), Themes.all[0].style(), density)
        p.layout.keys.filter { it.alternates.isNotEmpty() }.forEach { k ->
            val a = p.alternates(k, true)
            assertTrue(k.description, a.bounds.left >= 0 && a.bounds.right <= width && a.bounds.top >= 0)
            assertEquals(a.options.lastIndex, a.indexAt(99999f))
        }
        val e = p.alternates(p.layout.keys.first { it.text == "e" }, false)
        assertEquals("3", e.options[e.indexAt(p.layout.keys.first { it.text == "e" }.face.centerX())])
    }

    @Test fun flickerIsShortAndSettles() {
        val neon = Themes.byId("neon-dark").style()
        assertEquals(1f, neon.pressLevel(0f))
        assertTrue((0..160).any { neon.pressLevel(it.toFloat()) < .5f })
        assertTrue((130..1000).all { neon.pressLevel(it.toFloat()) == 1f })
    }
}
