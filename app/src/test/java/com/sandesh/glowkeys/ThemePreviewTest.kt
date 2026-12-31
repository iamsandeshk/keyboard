package com.sandesh.glowkeys

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.ColorUtils
import com.sandesh.glowkeys.render.KeyboardLayout
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.NeonStyle
import com.sandesh.glowkeys.render.PreviewLayouts
import com.sandesh.glowkeys.render.Soft3dStyle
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
class ThemePreviewTest {
    private val density = 3f
    private val width = 1236
    private val boards = mapOf<String, (Int, Float) -> KeyboardLayout>(
        "letters" to PreviewLayouts::letters, "numbers" to PreviewLayouts::numberPad,
    )
    private val styles = mapOf("neon-dark" to NeonStyle(true), "neon-light" to NeonStyle(false), "soft-3d" to Soft3dStyle())

    private fun render(p: KeyboardPainter, level: (Int) -> Float) =
        Bitmap.createBitmap(p.layout.width, p.layout.height, Bitmap.Config.ARGB_8888).also { p.draw(Canvas(it), level) }

    /** Writes the approval images to app/build/previews and checks a press changes the pressed key. */
    @Test
    fun rendersEveryThemeRestingAndPressed() {
        val out = File("build/previews").apply { mkdirs() }
        for ((styleName, style) in styles) for ((boardName, board) in boards) {
            val painter = KeyboardPainter(board(width, density), style, density)
            val up = render(painter) { 0f }
            val down = render(painter) { 1f }
            up.save(File(out, "$styleName-$boardName-up.png"))
            down.save(File(out, "$styleName-$boardName-down.png"))
            painter.layout.keys.forEach { k ->
                val x = k.face.left.toInt() + 14
                val y = k.face.centerY().toInt()
                assertTrue("$styleName ${k.id} looks the same when pressed", (0..12).any { up.getPixel(x + it, y) != down.getPixel(x + it, y) })
            }
        }
        for ((name, board) in boards) File(out, "$name.json").writeText(
            board(width, density).run {
                keys.joinToString(",", "{\"w\":$width,\"h\":$height,\"keys\":[", "]}") {
                    "[\"${it.description}\",${it.touch.left},${it.touch.top},${it.touch.width()},${it.touch.height()}]"
                }
            },
        )
    }

    @Test
    fun touchAreasLeaveNoGapsBetweenKeys() {
        for (board in boards.values) {
            val l = board(width, density)
            for (k in l.keys) {
                assertEquals(l.keys.indexOf(k), l.indexAt(k.face.centerX(), k.face.centerY()))
                assertTrue("${k.id} is under 36 dp wide", k.touch.width() >= 36 * density)
                assertTrue("${k.id} is under 48 dp tall", k.touch.height() >= 48 * density)
            }
        }
    }

    @Test
    fun flickerIsShortAndSettles() {
        val neon = NeonStyle(true)
        assertEquals(1f, neon.pressLevel(0f))
        assertTrue((0..160).any { neon.pressLevel(it.toFloat()) < .5f })
        assertTrue((130..1000).all { neon.pressLevel(it.toFloat()) == 1f })
    }

    @Test
    fun labelsStayReadableRestingAndPressed() {
        val l = PreviewLayouts.letters(width, density)
        for ((name, style) in styles) for (level in listOf(0f, 1f)) {
            val image = render(KeyboardPainter(l, style, density)) { level }
            for (k in l.keys) {
                val behind = image.getPixel((k.face.left + 8.5f * density).toInt(), k.face.centerY().toInt())
                val ratio = ColorUtils.calculateContrast(style.labelColor(k.role, level == 1f), behind or (0xFF shl 24))
                assertTrue("$name ${k.id} at $level: contrast is $ratio", ratio >= 3.0)
            }
        }
    }

    private fun Bitmap.save(f: File) = f.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
}
