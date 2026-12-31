package com.sandesh.glowkeys.ime

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.sandesh.glowkeys.render.Alternates
import com.sandesh.glowkeys.render.Key
import com.sandesh.glowkeys.render.KeyCode
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.StripItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val FADE_MS = 90f
private const val LONG_PRESS_MS = 330L
private const val REPEAT_AFTER_MS = 380L
private const val REPEAT_MS = 48L

/** What the surface tells its owner. */
interface KeyListener {
    fun down(key: Key?)
    fun key(key: Key, alternate: String?)
    fun strip(index: Int) = Unit
    fun cursor(by: Int) = Unit
    fun deleteWord() = Unit
}

/** Press times live outside composition; only [frame] is observed, and only by the draw phase. */
private class PressState(count: Int) {
    val downAt = LongArray(count)
    val upAt = LongArray(count)
    val frame = mutableLongStateOf(0L)
    val wake = Channel<Unit>(Channel.CONFLATED)
    var popup = -1
    var alternates: Alternates? = null
    var selected = 0
    var strip: Int? = null

    fun down(i: Int) { downAt[i] = System.nanoTime(); upAt[i] = 0L; poke() }
    fun up(i: Int) { if (upAt[i] == 0L) upAt[i] = System.nanoTime(); poke() }
    fun poke() { frame.longValue++; wake.trySend(Unit) }

    fun level(i: Int, now: Long, painter: KeyboardPainter): Float {
        if (downAt[i] == 0L) return 0f
        val on = painter.style.pressLevel((now - downAt[i]) / 1e6f)
        if (upAt[i] == 0L) return on
        // A quick tap still shows for at least the strike before it fades.
        val held = maxOf(upAt[i], downAt[i] + 60_000_000L)
        return on * (1f - (now - held) / 1e6f / FADE_MS).coerceIn(0f, 1f)
    }

    fun busy(now: Long): Boolean = downAt.indices.any { i ->
        downAt[i] != 0L && (now - downAt[i] < 200_000_000L || (upAt[i] != 0L && now - upAt[i] < 200_000_000L))
    }
}

/** One finger, from touch down to lift. */
private class Touch(val start: Offset, var index: Int, val strip: Int?) {
    var job: Job? = null
    var sliding = false
    var steps = 0
    var done = false
}

/**
 * The key canvas. [strip], [upper] and [litShift] are lambdas so their state is read while drawing,
 * which keeps key presses out of composition.
 */
@Composable
fun KeyboardSurface(
    painter: KeyboardPainter,
    listener: KeyListener,
    modifier: Modifier = Modifier,
    popups: Boolean = true,
    strip: () -> List<StripItem> = { emptyList() },
    upper: () -> Boolean = { false },
    litShift: () -> Boolean = { false },
) {
    val density = LocalDensity.current
    val presses = remember(painter) { PressState(painter.layout.keys.size) }
    val current = rememberUpdatedState(listener)
    val showPopups = rememberUpdatedState(popups)
    LaunchedEffect(presses) {
        for (ignored in presses.wake) {
            while (presses.busy(System.nanoTime())) withFrameNanos { presses.frame.longValue++ }
        }
    }
    val size = with(density) { Modifier.size(painter.layout.width.toDp(), painter.layout.height.toDp()) }
    Box(modifier.then(size)) {
        Canvas(
            size.testTag("keys").pointerInput(painter) {
                coroutineScope {
                    awaitEachGesture {
                        val touches = HashMap<PointerId, Touch>()
                        val g = KeyGestures(this@coroutineScope, painter, presses, current.value, showPopups.value, density.density, strip, upper)
                        try {
                            do {
                                val event = awaitPointerEvent()
                                for (change in event.changes) {
                                    if (change.changedToDown()) {
                                        // Rolling on to the next key settles the last one, so fast typing keeps its order.
                                        touches.values.forEach(g::finish)
                                        g.begin(change.position)?.let { touches[change.id] = it }
                                    } else {
                                        val t = touches[change.id] ?: continue
                                        if (change.pressed) g.move(t, change.position) else { g.finish(t); touches.remove(change.id) }
                                    }
                                    change.consume()
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            touches.values.forEach(g::cancel)
                        }
                    }
                }
            },
        ) {
            presses.frame.longValue
            val now = System.nanoTime()
            val caps = upper()
            val shiftLit = litShift()
            drawIntoCanvas { canvas ->
                val c = canvas.nativeCanvas
                painter.draw(c, caps) { i ->
                    if (shiftLit && painter.layout.keys[i].code == KeyCode.SHIFT) 1f else presses.level(i, now, painter)
                }
                if (painter.layout.stripHeight > 0) painter.drawStrip(c, strip(), presses.strip)
                val open = presses.alternates
                if (open != null) painter.drawAlternates(c, open, presses.selected)
                else if (presses.popup >= 0) painter.drawPopup(c, presses.popup, caps)
            }
        }
        if (touchExploration()) SpokenKeys(painter, listener, strip, upper)
    }
}

private class KeyGestures(
    private val scope: CoroutineScope,
    private val painter: KeyboardPainter,
    private val presses: PressState,
    private val listener: KeyListener,
    private val popups: Boolean,
    private val density: Float,
    private val strip: () -> List<StripItem>,
    private val upper: () -> Boolean,
) {
    private val keys = painter.layout.keys

    fun begin(at: Offset): Touch? {
        if (at.y < painter.layout.stripHeight) {
            val hit = painter.stripHit(at.x, strip().size) ?: return null
            presses.strip = hit
            presses.poke()
            listener.down(null)
            return Touch(at, -1, hit)
        }
        val i = painter.layout.indexAt(at.x, at.y)
        if (i < 0) return null
        val key = keys[i]
        val t = Touch(at, i, null)
        presses.down(i)
        listener.down(key)
        if (popups && key.code == KeyCode.TEXT) presses.popup = i
        when {
            // Delete acts at once and repeats while held.
            key.code == KeyCode.BACKSPACE || key.icon != null && key.text == "⌫" -> {
                listener.key(key, null)
                t.job = scope.launch {
                    delay(REPEAT_AFTER_MS)
                    while (true) { listener.key(key, null); delay(REPEAT_MS) }
                }
            }
            key.code == KeyCode.SHIFT -> listener.key(key, null)
            key.alternates.isNotEmpty() -> t.job = scope.launch {
                delay(LONG_PRESS_MS)
                val a = painter.alternates(key, upper())
                presses.alternates = a
                presses.selected = a.indexAt(at.x)
                presses.poke()
                listener.down(key)
            }
        }
        return t
    }

    fun move(t: Touch, at: Offset) {
        if (t.strip != null || t.done) return
        val key = keys[t.index]
        val dx = at.x - t.start.x
        when {
            presses.alternates?.key === key -> {
                val s = presses.alternates!!.indexAt(at.x)
                if (s != presses.selected) { presses.selected = s; presses.poke() }
            }
            key.code == KeyCode.SPACE -> {
                if (!t.sliding && abs(dx) > 14 * density) t.sliding = true
                if (t.sliding) step(t, dx, 9f) { listener.cursor(it) }
            }
            key.code == KeyCode.BACKSPACE -> {
                if (!t.sliding && dx < -22 * density) { t.sliding = true; t.job?.cancel() }
                if (t.sliding && dx < 0) step(t, dx, 26f) { if (it < 0) repeat(-it) { listener.deleteWord() } }
            }
            key.code == KeyCode.TEXT -> {
                val i = painter.layout.indexAt(at.x, at.y)
                val far = abs(dx) > 12 * density || abs(at.y - t.start.y) > 12 * density
                if (far && i >= 0 && i != t.index && keys[i].code == KeyCode.TEXT) {
                    t.job?.cancel()
                    presses.up(t.index)
                    t.index = i
                    presses.down(i)
                    if (popups) presses.popup = i
                }
            }
        }
    }

    private inline fun step(t: Touch, dx: Float, dp: Float, act: (Int) -> Unit) {
        val n = (dx / (dp * density)).toInt()
        if (n != t.steps) { act(n - t.steps); t.steps = n }
    }

    fun finish(t: Touch) {
        if (t.done) return
        t.done = true
        t.job?.cancel()
        if (t.strip != null) {
            presses.strip = null
            presses.poke()
            listener.strip(t.strip)
            return
        }
        val key = keys[t.index]
        val open = presses.alternates?.takeIf { it.key === key }
        val choice = open?.options?.get(presses.selected)
        release(t)
        if (t.sliding || key.code == KeyCode.BACKSPACE || key.code == KeyCode.SHIFT || key.text == "⌫") return
        listener.key(key, choice)
    }

    fun cancel(t: Touch) {
        if (t.done) return
        t.done = true
        t.job?.cancel()
        presses.strip = null
        if (t.index >= 0) release(t) else presses.poke()
    }

    private fun release(t: Touch) {
        presses.alternates = null
        if (presses.popup == t.index) presses.popup = -1
        presses.up(t.index)
    }
}

@Composable
private fun touchExploration(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    return remember(manager) { ExplorationState(manager) }.on
}

private class ExplorationState(manager: AccessibilityManager) : androidx.compose.runtime.RememberObserver {
    private val state = androidx.compose.runtime.mutableStateOf(manager.isTouchExplorationEnabled)
    private val listener = AccessibilityManager.TouchExplorationStateChangeListener { state.value = it }
    private val manager = manager
    val on get() = state.value
    override fun onRemembered() { manager.addTouchExplorationStateChangeListener(listener) }
    override fun onForgotten() { manager.removeTouchExplorationStateChangeListener(listener) }
    override fun onAbandoned() = Unit
}

/** Invisible labelled buttons over each key, present only while a screen reader explores by touch. */
@Composable
private fun SpokenKeys(painter: KeyboardPainter, listener: KeyListener, strip: () -> List<StripItem>, upper: () -> Boolean) {
    val density = LocalDensity.current
    @Composable fun spot(r: android.graphics.RectF, name: String, act: () -> Unit) = with(density) {
        Box(Modifier.offset(r.left.toDp(), r.top.toDp()).size(r.width().toDp(), r.height().toDp()).semantics {
            contentDescription = name
            role = Role.Button
            onClick { act(); true }
        })
    }
    if (painter.layout.stripHeight > 0) {
        val items = strip()
        spot(painter.stripBounds(KeyboardPainter.TOOLS, items.size), "Tools") { listener.strip(KeyboardPainter.TOOLS) }
        items.forEachIndexed { i, item -> spot(painter.stripBounds(i, items.size), "Suggestion ${item.text}") { listener.strip(i) } }
        spot(painter.stripBounds(KeyboardPainter.CALCULATOR, items.size), "Calculator") { listener.strip(KeyboardPainter.CALCULATOR) }
    }
    val caps = upper()
    painter.layout.keys.forEach { k ->
        val name = if (caps && k.code == KeyCode.TEXT && k.text.single().isLetter()) "Capital ${k.text.uppercase()}" else k.description
        spot(k.touch, name) { listener.down(k); listener.key(k, null) }
    }
}
