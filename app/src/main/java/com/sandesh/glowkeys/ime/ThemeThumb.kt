package com.sandesh.glowkeys.ime

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.createBitmap
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.Layouts
import com.sandesh.glowkeys.render.StripItem
import com.sandesh.glowkeys.render.ThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbs = LruCache<String, Bitmap>(20)
private const val THUMB_WIDTH = 620
private const val THUMB_DENSITY = THUMB_WIDTH / 400f

/** Draws a whole keyboard in [theme], with one key pressed. Slow: call off the main thread. */
fun themeBitmap(theme: ThemeSpec, accent: Int, borders: Boolean, width: Int = THUMB_WIDTH, density: Float = THUMB_DENSITY, pressed: String? = "g"): Bitmap {
    val painter = KeyboardPainter(Layouts.build(BoardSpec(Board.LETTERS, width, density, enter = KeyIcon.SEND)), theme.style(accent), density, borders)
    return createBitmap(painter.layout.width, painter.layout.height).also { b ->
        val c = Canvas(b)
        painter.draw(c) { if (painter.layout.keys[it].text == pressed) 1f else 0f }
        painter.drawStrip(c, listOf(StripItem("the"), StripItem("hello", true), StripItem("help")), null)
    }
}

@Composable
fun ThemeThumb(theme: ThemeSpec, accent: Int, borders: Boolean, width: Dp? = null) {
    val key = "${theme.id}/$accent/$borders"
    val ratio = remember { Layouts.build(BoardSpec(Board.LETTERS, THUMB_WIDTH, THUMB_DENSITY)).run { this.width.toFloat() / height } }
    val image by produceState(thumbs.get(key)?.asImageBitmap(), key) {
        if (value == null || thumbs.get(key) == null) value = withContext(Dispatchers.Default) { themeBitmap(theme, accent, borders).also { thumbs.put(key, it) } }.asImageBitmap()
        else value = thumbs.get(key).asImageBitmap()
    }
    Box((if (width != null) Modifier.width(width) else Modifier).aspectRatio(ratio).background(Color(theme.style(accent).panel.surface))) {
        image?.let { Image(it, "${theme.name} theme", Modifier.fillMaxSize()) }
    }
}
