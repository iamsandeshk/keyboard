package com.sandesh.glowkeys.ime

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.sandesh.glowkeys.core.Shift
import com.sandesh.glowkeys.data.Hand
import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.Key
import com.sandesh.glowkeys.render.KeyCode
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.Layouts
import com.sandesh.glowkeys.render.Themes

@Composable
fun KeyboardUi(controller: KeyboardController, painters: PainterCache) {
    val prefs = controller.stores.settings.value
    val style = remember(prefs.theme, prefs.accent) { Themes.byId(prefs.theme).style(prefs.accent) }
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current.containerSize.width.takeIf { it > 0 } ?: (LocalConfiguration.current.screenWidthDp * density).toInt()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val full = prefs.hand == Hand.FULL
    val spec = BoardSpec(
        controller.board, if (full) window else (window * .82f).toInt(), density, prefs.keyHeight, landscape, prefs.numberRow, controller.field.kind,
        if (controller.capture == null) controller.field.enter else if (controller.capture is Capture.ClipSearch) KeyIcon.DONE else KeyIcon.ENTER,
    )
    val keysHeight = (Layouts.keysHeightDp(spec) + 6).dp
    CompositionLocalProvider(LocalPanel provides style.panel) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { drawIntoCanvas { style.background(it.nativeCanvas, size.width, size.height) } }
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            val panel = controller.panel
            if (panel != null) {
                Column(Modifier.fillMaxWidth().background(Color(style.panel.surface))) {
                    PanelContent(controller, painters, panel, keysHeight, window, landscape)
                }
            } else {
                controller.capture?.let { CaptureBox(controller, it) }
                val painter = remember(spec, prefs.theme, prefs.accent, prefs.borders) { painters.get(spec, prefs.theme, prefs.accent, prefs.borders) }
                val listener = remember(controller) { BoardListener(controller) }
                Row(Modifier.fillMaxWidth()) {
                    if (prefs.hand == Hand.RIGHT) HandBar(controller, Modifier.weight(1f).height((Layouts.STRIP_DP + 6).dp + keysHeight))
                    KeyboardSurface(
                        painter, listener, popups = prefs.popups && !controller.field.policy.hidesPopups(controller),
                        strip = { controller.strip }, upper = { controller.shift != Shift.OFF }, litShift = { controller.shift == Shift.LOCK },
                    )
                    if (prefs.hand == Hand.LEFT) HandBar(controller, Modifier.weight(1f).height((Layouts.STRIP_DP + 6).dp + keysHeight))
                }
            }
        }
    }
}

/** Popups would show each password character to people nearby. */
private fun com.sandesh.glowkeys.core.FieldPolicy.hidesPopups(c: KeyboardController) = isPrivate && !composes && c.capture == null

private class BoardListener(private val c: KeyboardController) : KeyListener {
    override fun down(key: Key?) = c.feedback(key?.code)
    override fun key(key: Key, alternate: String?) = c.press(key, alternate)
    override fun strip(index: Int) = c.tapStrip(index)
    override fun cursor(by: Int) = c.moveCursor(by)
    override fun deleteWord() = c.deleteWord()
}

/** The side strip in one-handed mode: swap sides, or go back to full width. */
@Composable
private fun HandBar(c: KeyboardController, modifier: Modifier) = Column(modifier, Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
    val right = c.stores.settings.value.hand == Hand.RIGHT
    IconButton(if (right) KeyIcon.BACK else KeyIcon.FORWARD, "Move keyboard to the other side") {
        c.stores.settings.update { copy(hand = if (right) Hand.LEFT else Hand.RIGHT) }
    }
    IconButton(KeyIcon.EXPAND, "Full width keyboard") { c.stores.settings.update { copy(hand = Hand.FULL) } }
}

/** The text box shown above the keys while typing a note or searching the clipboard. */
@Composable
private fun CaptureBox(c: KeyboardController, capture: Capture) {
    val colors = LocalPanel.current
    c.captureTick
    val text = capture.editor.text
    val note = capture is Capture.NewNote
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.cardColor).heightIn(min = 44.dp, max = if (note) 96.dp else 44.dp)
                    .verticalScroll(rememberScrollState(), reverseScrolling = true).padding(12.dp, 10.dp),
            ) {
                if (text.isEmpty()) Label(if (note) "Type a note" else "Search the clipboard", color = colors.mutedColor)
                else Label(text.take(capture.editor.cursor) + "|" + text.drop(capture.editor.cursor), lines = 40)
            }
            if (note) Pill("Save", true, Modifier.padding(start = 6.dp)) { c.saveNote() }
            IconButton(KeyIcon.CLOSE, if (note) "Discard note" else "Close search") { c.closeCapture() }
        }
        if (!note) {
            val hits = c.stores.clips.clips.filter { it.text.contains(text, ignoreCase = true) }
            if (hits.isEmpty()) Label(if (c.stores.clips.clips.isEmpty()) "The clipboard shelf is empty" else "No matches", Modifier.padding(6.dp, 10.dp), color = colors.mutedColor)
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(hits, key = { it.id }) { clip ->
                    Box(
                        Modifier.width(150.dp).height(60.dp).clip(RoundedCornerShape(12.dp)).background(colors.cardColor)
                            .clickable { c.closeCapture(); c.insert(clip.text) }.padding(10.dp, 8.dp),
                    ) { Label(clip.text, lines = 2) }
                }
            }
        }
    }
}
