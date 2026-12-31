package com.sandesh.glowkeys.ime

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.sandesh.glowkeys.core.ActionKind
import com.sandesh.glowkeys.core.Converter
import com.sandesh.glowkeys.core.Quantity
import com.sandesh.glowkeys.core.TextAction
import com.sandesh.glowkeys.core.TextActions
import com.sandesh.glowkeys.data.Hand
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.Key
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.Themes
import java.math.BigDecimal

@Composable
fun PanelContent(c: KeyboardController, painters: PainterCache, panel: Panel, height: Dp, width: Int, landscape: Boolean) {
    val body = Modifier.fillMaxWidth().height(height)
    when (panel) {
        Panel.TOOLS -> Tools(c, body)
        Panel.CLIPBOARD -> Clipboard(c, body)
        Panel.SHORTCUTS -> Shortcuts(c, body)
        Panel.CALCULATOR -> Calculator(c, painters, width, landscape)
        Panel.CONVERTER -> ConverterPanel(c, body)
        Panel.NOTES -> Notes(c, body)
        Panel.EDIT -> EditText(c, body)
        Panel.THEMES -> ThemeStrip(c, body)
        Panel.EMOJI -> Emoji(c, body)
    }
}

private class Tool(val icon: KeyIcon, val name: String, val open: () -> Unit)

@Composable
private fun Tools(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    val tools = remember(c) {
        fun panel(icon: KeyIcon, name: String, p: Panel) = Tool(icon, name) { c.open(p) }
        listOf(
            panel(KeyIcon.CLIPBOARD, "Clipboard", Panel.CLIPBOARD), panel(KeyIcon.CALCULATOR, "Calculator", Panel.CALCULATOR),
            panel(KeyIcon.CONVERT, "Convert", Panel.CONVERTER), panel(KeyIcon.SHORTCUT, "Shortcuts", Panel.SHORTCUTS),
            panel(KeyIcon.NOTE, "Notes", Panel.NOTES), panel(KeyIcon.CURSOR, "Edit text", Panel.EDIT),
            panel(KeyIcon.THEMES, "Themes", Panel.THEMES), panel(KeyIcon.EMOJI, "Emoji", Panel.EMOJI),
            Tool(KeyIcon.HAND, "One hand") {
                c.stores.settings.update { copy(hand = if (hand == Hand.FULL) Hand.RIGHT else Hand.FULL) }
                c.open(null)
            },
            Tool(KeyIcon.SETTINGS, "Settings") { c.openApp("typing") },
        )
    }
    PanelBar("Tools", { c.open(null) }) { IconButton(KeyIcon.DOWN, "Hide keyboard") { c.hide() } }
    val tile = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 72.dp else 98.dp
    LazyVerticalGrid(GridCells.Adaptive(66.dp), body, contentPadding = PaddingValues(10.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tools) { t ->
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).background(colors.cardColor).clickable(onClickLabel = "Open", onClick = t.open).height(tile).padding(2.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                GlowIcon(t.icon, colors.accentColor, size = 27.dp)
                Label(t.name, Modifier.padding(top = 9.dp), 12.5.sp)
            }
        }
    }
}

@Composable
private fun Empty(text: String, body: Modifier) = Box(body.padding(24.dp), Alignment.Center) {
    androidx.compose.foundation.text.BasicText(text, style = androidx.compose.ui.text.TextStyle(color = LocalPanel.current.mutedColor, fontSize = 15.sp, textAlign = TextAlign.Center))
}

/** Opens [action] in whichever app handles it. False when none does. */
private fun Context.run(action: TextAction): Boolean {
    val intent = when (action.kind) {
        ActionKind.LINK -> Intent(Intent.ACTION_VIEW, Uri.parse(action.value))
        ActionKind.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", action.value, null))
        ActionKind.PHONE -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", action.value, null))
        ActionKind.ADDRESS -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(action.value)))
    }
    return try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Composable
private fun Clipboard(c: KeyboardController, body: Modifier) {
    val context = LocalContext.current
    val colors = LocalPanel.current
    val on = c.stores.settings.value.clipboard
    var problem by remember { mutableStateOf<String?>(null) }
    PanelBar("Clipboard", c::back) {
        if (!c.isPrivate && c.stores.clips.clips.isNotEmpty()) {
            IconButton(KeyIcon.SEARCH, "Search the clipboard") { c.startClipSearch() }
            IconButton(KeyIcon.TRASH, "Clear unpinned") { c.stores.clips.clearUnpinned() }
        }
    }
    val clips = c.stores.clips.clips
    when {
        c.isPrivate -> Empty("Hidden in private fields.", body)
        !on -> Empty("The clipboard shelf is off. Turn it on in Settings.", body)
        clips.isEmpty() -> Empty("Text you copy appears here. Codes, card numbers and anything marked sensitive are never kept.", body)
        else -> LazyColumn(body, contentPadding = PaddingValues(10.dp, 2.dp, 10.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            problem?.let { item { Label(it, color = colors.accentColor) } }
            items(clips, key = { it.id }) { clip ->
                val actions = remember(clip.text) { TextActions.find(clip.text) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.cardColor).clickable(onClickLabel = "Paste") { c.insert(clip.text) }.padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(clip.text, Modifier.weight(1f).padding(vertical = 10.dp), lines = 2)
                        IconButton(KeyIcon.PIN, if (clip.pinned) "Unpin" else "Pin", if (clip.pinned) colors.accentColor else colors.mutedColor) { c.stores.clips.togglePin(clip.id) }
                        IconButton(KeyIcon.CLOSE, "Remove", colors.mutedColor) { c.stores.clips.remove(clip.id) }
                    }
                    if (actions.isNotEmpty()) PillRow(Modifier.padding(bottom = 10.dp, end = 10.dp)) {
                        actions.forEach { a ->
                            Label(
                                a.kind.label, Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, colors.accentColor, RoundedCornerShape(10.dp))
                                    .clickable { problem = if (context.run(a)) null else "No app can open that" }.padding(14.dp, 8.dp), 14.sp, colors.accentColor, true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shortcuts(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    PanelBar("Shortcuts", c::back) { Pill("Edit") { c.openApp("tools") } }
    val list = c.stores.shortcuts.shortcuts
    if (list.isEmpty()) Empty("Add a shortcut in the app, then type it and press space.", body)
    else LazyColumn(body, contentPadding = PaddingValues(10.dp, 2.dp, 10.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(list, key = { it.trigger }) { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.cardColor).clickable(onClickLabel = "Insert") { c.insert(c.stores.shortcuts.fill(s.text)) }.padding(14.dp, 13.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                Label(s.trigger, color = colors.accentColor, bold = true)
                Label(c.stores.shortcuts.fill(s.text), Modifier.weight(1f), lines = 2)
            }
        }
    }
}

@Composable
private fun Calculator(c: KeyboardController, painters: PainterCache, width: Int, landscape: Boolean) {
    val colors = LocalPanel.current
    val prefs = c.stores.settings.value
    val calc = c.calculator
    var tick by remember { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    tick
    PanelBar("Calculator", c::back) {
        if (calc.history.isNotEmpty()) Pill("History", showHistory) { showHistory = !showHistory }
        IconButton(KeyIcon.BACKSPACE, "Delete last") { calc.press("⌫"); tick++ }
        Pill("Insert", true) { calc.answer?.let { c.insert(it) } }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).background(colors.cardColor).padding(16.dp, if (landscape) 4.dp else 8.dp), horizontalAlignment = Alignment.End) {
        if (showHistory && calc.history.isNotEmpty()) PillRow { calc.history.forEach { (sum, answer) -> Pill("$sum = $answer") { calc.load(answer); showHistory = false; tick++ } } }
        else Label(calc.expression.ifEmpty { "0" }.let { if (it.length > 22) "…" + it.takeLast(21) else it }, size = if (calc.expression.length > 14) 22.sp else if (landscape) 24.sp else 32.sp)
        if (!landscape || calc.error != null) Label(calc.error ?: calc.preview.let { if (it.isEmpty()) " " else "= $it" }, size = 17.sp, color = if (calc.error != null) colors.accentColor else colors.mutedColor)
    }
    val density = LocalDensity.current.density
    val spec = BoardSpec(Board.CALCULATOR, width, density, prefs.keyHeight, landscape)
    val painter = remember(spec, prefs.theme, prefs.accent) { painters.get(spec, prefs.theme, prefs.accent, true) }
    val listener = remember(c) {
        object : KeyListener {
            override fun down(key: Key?) = c.feedback(key?.code)
            override fun key(key: Key, alternate: String?) { calc.press(alternate ?: key.text); tick++ }
        }
    }
    KeyboardSurface(painter, listener, Modifier.padding(top = 4.dp))
}

@Composable
private fun ConverterPanel(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    // -1 is currency; the rest index Quantity.
    var kind by remember { mutableIntStateOf(0) }
    var from by remember { mutableIntStateOf(0) }
    var to by remember { mutableIntStateOf(1) }
    var typed by remember { mutableStateOf("1") }
    var fresh by remember { mutableStateOf(true) }
    val money = kind < 0
    val names = if (money) Converter.CURRENCIES else Quantity.entries[kind].units.map { it.symbol }
    val value = typed.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val result = if (money) Converter.currency(value, names[from], names[to], c.stores.rates.rates)
    else Quantity.entries[kind].units.let { Converter.convert(value, it[from], it[to]) }
    val shown = result?.let { Converter.format(it, money) }
    PanelBar("Convert", c::back) { Pill("Insert", true) { shown?.let { c.insert(it) } } }
    Row(body.padding(horizontal = 10.dp), Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1.25f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            fun choose(k: Int) { kind = k; from = 0; to = 1 }
            PillRow {
                Quantity.entries.forEachIndexed { i, q -> Pill(q.title, kind == i) { choose(i) } }
                Pill("Currency", money) { choose(-1); from = 1; to = 0 }
            }
            Label("$typed ${names[from]}", Modifier.padding(top = 2.dp), 20.sp)
            PillRow { names.forEachIndexed { i, n -> Pill(n, i == from) { from = i } } }
            if (shown != null) Label("= $shown ${names[to]}", size = 20.sp, color = colors.accentColor, bold = true)
            else {
                val missing = listOf(names[from], names[to]).filter { it != "INR" && it !in c.stores.rates.rates }.distinct().joinToString(" and ")
                Pill("Set a rate for $missing") { c.openApp("tools") }
            }
            PillRow { names.forEachIndexed { i, n -> Pill(n, i == to) { to = i } } }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = 8.dp), Arrangement.spacedBy(5.dp)) {
            listOf("789", "456", "123", ".0⌫").forEach { row ->
                Row(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                    row.forEach { d ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(colors.cardColor).clickable {
                                c.feedback(null)
                                typed = when {
                                    d == '⌫' -> typed.dropLast(1).ifEmpty { "0" }
                                    d == '.' -> if ('.' in typed) typed else "$typed."
                                    typed.length >= 12 -> typed
                                    typed == "0" || fresh -> d.toString()
                                    else -> typed + d
                                }
                                fresh = false
                            },
                            Alignment.Center,
                        ) { if (d == '⌫') GlowIcon(KeyIcon.BACKSPACE, colors.textColor) else Label(d.toString(), size = 20.sp, bold = true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notes(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    PanelBar("Notes", c::back) { IconButton(KeyIcon.PLUS, "New note", colors.accentColor) { c.startNote() } }
    val notes = c.stores.notes.notes
    if (notes.isEmpty()) Empty("Tap + to write a note without leaving this app.", body)
    else LazyColumn(body, contentPadding = PaddingValues(10.dp, 2.dp, 10.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items(notes, key = { it.id }) { n ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.cardColor).clickable(onClickLabel = "Insert") { c.insert(n.text) }.padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(n.text, Modifier.weight(1f).padding(vertical = 12.dp), lines = 3)
                IconButton(KeyIcon.NOTE, "Edit note", colors.mutedColor) { c.startNote(n.id, n.text) }
                IconButton(KeyIcon.TRASH, "Delete note", colors.mutedColor) { c.stores.notes.remove(n.id) }
            }
        }
    }
}

@Composable
private fun EditText(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    var selecting by remember { mutableStateOf(false) }
    PanelBar("Edit text", c::back)
    @Composable fun arrow(icon: KeyIcon, name: String, code: Int, m: Modifier) = Box(
        m.clip(RoundedCornerShape(16.dp)).background(colors.cardColor).clickable { c.feedback(null); c.arrow(code, selecting) },
        Alignment.Center,
    ) { GlowIcon(icon, colors.textColor, Modifier.semantics { contentDescription = name }, 26.dp) }
    Row(body.padding(10.dp, 0.dp, 10.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.4f), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Pill("Start", modifier = Modifier.weight(1f).fillMaxHeight()) { c.arrow(KeyEvent.KEYCODE_MOVE_HOME, selecting) }
                arrow(KeyIcon.UP, "Up", KeyEvent.KEYCODE_DPAD_UP, Modifier.weight(1f).fillMaxHeight())
                Pill("End", modifier = Modifier.weight(1f).fillMaxHeight()) { c.arrow(KeyEvent.KEYCODE_MOVE_END, selecting) }
            }
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                arrow(KeyIcon.BACK, "Left", KeyEvent.KEYCODE_DPAD_LEFT, Modifier.weight(1f).fillMaxHeight())
                Pill("Select", selecting, Modifier.weight(1f).fillMaxHeight()) { selecting = !selecting }
                arrow(KeyIcon.FORWARD, "Right", KeyEvent.KEYCODE_DPAD_RIGHT, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Pill("Undo", modifier = Modifier.weight(1f).fillMaxHeight()) { c.editMenu(android.R.id.undo) }
                arrow(KeyIcon.DOWN, "Down", KeyEvent.KEYCODE_DPAD_DOWN, Modifier.weight(1f).fillMaxHeight())
                Pill("Redo", modifier = Modifier.weight(1f).fillMaxHeight()) { c.editMenu(android.R.id.redo) }
            }
        }
        Column(Modifier.weight(.7f), Arrangement.spacedBy(8.dp)) {
            listOf("Select all" to android.R.id.selectAll, "Copy" to android.R.id.copy, "Cut" to android.R.id.cut, "Paste" to android.R.id.paste).forEach { (name, id) ->
                Pill(name, modifier = Modifier.weight(1f).fillMaxWidth()) { c.editMenu(id); if (id != android.R.id.selectAll) selecting = false }
            }
        }
    }
}

@Composable
private fun ThemeStrip(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    val current = c.stores.settings.value.theme
    PanelBar("Themes", c::back) { Pill("More") { c.openApp("themes") } }
    LazyRow(body, contentPadding = PaddingValues(12.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        items(Themes.all, key = { it.id }) { t ->
            Column(Modifier.clickable(onClickLabel = "Use theme") { c.stores.settings.update { copy(theme = t.id, accent = 0) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.border(3.dp, if (t.id == current) colors.accentColor else androidx.compose.ui.graphics.Color.Transparent, shape).padding(4.dp).clip(shape)) {
                    ThemeThumb(t, 0, true, 190.dp)
                }
                Label(t.name, Modifier.padding(top = 6.dp), 14.sp, bold = t.id == current)
            }
        }
    }
}

@Composable
private fun Emoji(c: KeyboardController, body: Modifier) {
    val colors = LocalPanel.current
    PanelBar("Emoji", c::back) { IconButton(KeyIcon.BACKSPACE, "Delete", colors.textColor) { c.feedback(null); c.engine.backspace() } }
    val dark = androidx.core.graphics.ColorUtils.calculateLuminance(colors.surface) < .4
    AndroidView({ context ->
        val themed = android.view.ContextThemeWrapper(context, if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light)
        EmojiPickerView(themed).apply {
            emojiGridColumns = 9
            setOnEmojiPickedListener { c.insert(it.emoji, close = false) }
        }
    }, body.fillMaxSize())
}
