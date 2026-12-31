package com.sandesh.glowkeys.preview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.sandesh.glowkeys.render.KeyboardLayout
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.KeyboardStyle
import kotlinx.coroutines.channels.Channel

private const val FADE_MS = 90f

/** Press times live outside composition; only [frame] is observed, and only by the draw phase. */
private class PressState(count: Int) {
    val downAt = LongArray(count)
    val upAt = LongArray(count)
    val frame = mutableLongStateOf(0L)
    val wake = Channel<Unit>(Channel.CONFLATED)

    fun down(i: Int) { downAt[i] = System.nanoTime(); upAt[i] = 0L; poke() }
    fun up(i: Int) { if (upAt[i] == 0L) upAt[i] = System.nanoTime(); poke() }
    private fun poke() { frame.longValue++; wake.trySend(Unit) }

    fun level(i: Int, now: Long, style: KeyboardStyle): Float {
        if (downAt[i] == 0L) return 0f
        val on = style.pressLevel((now - downAt[i]) / 1e6f)
        if (upAt[i] == 0L) return on
        // A quick tap still shows for at least the strike before it fades.
        val held = maxOf(upAt[i], downAt[i] + 60_000_000L)
        return on * (1f - (now - held) / 1e6f / FADE_MS).coerceIn(0f, 1f)
    }

    fun busy(now: Long): Boolean = downAt.indices.any { i ->
        downAt[i] != 0L && (now - downAt[i] < 200_000_000L || (upAt[i] != 0L && now - upAt[i] < 200_000_000L))
    }
}

@Composable
fun KeyboardSurface(style: KeyboardStyle, modifier: Modifier = Modifier, layout: (Int, Float) -> KeyboardLayout) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth
        val painter = remember(style, width, density.density, layout) {
            KeyboardPainter(layout(width, density.density), style, density.density)
        }
        val presses = remember(painter) { PressState(painter.layout.keys.size) }
        LaunchedEffect(presses) {
            for (ignored in presses.wake) {
                while (presses.busy(System.nanoTime())) withFrameNanos { presses.frame.longValue++ }
            }
        }
        Canvas(
            Modifier.fillMaxWidth().height(with(density) { painter.layout.height.toDp() }).pointerInput(painter) {
                awaitEachGesture {
                    val held = HashMap<PointerId, Int>()
                    try {
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                if (change.changedToDown()) {
                                    val i = painter.layout.indexAt(change.position.x, change.position.y)
                                    if (i >= 0) { held[change.id] = i; presses.down(i) }
                                } else if (!change.pressed) {
                                    held.remove(change.id)?.let(presses::up)
                                }
                                change.consume()
                            }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        held.values.forEach(presses::up)
                    }
                }
            },
        ) {
            presses.frame.longValue
            val now = System.nanoTime()
            drawIntoCanvas { c -> painter.draw(c.nativeCanvas) { presses.level(it, now, style) } }
        }
    }
}
