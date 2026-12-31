package com.sandesh.glowkeys.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sandesh.glowkeys.core.Converter
import com.sandesh.glowkeys.data.Hand
import com.sandesh.glowkeys.data.Note
import com.sandesh.glowkeys.data.Prefs
import com.sandesh.glowkeys.data.Shortcut
import com.sandesh.glowkeys.data.ShortcutStore
import com.sandesh.glowkeys.data.Stores
import com.sandesh.glowkeys.ime.GlowIcon
import com.sandesh.glowkeys.ime.IconButton
import com.sandesh.glowkeys.ime.ThemeThumb
import com.sandesh.glowkeys.render.Family
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.Themes
import kotlin.math.roundToInt

private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

// Icon tiles keep their own colours, whatever the accent is.
private val BLUE = Color(0xFF3478F6)
private val GREEN = Color(0xFF1E9E5A)
private val ORANGE = Color(0xFFE5701E)
private val PURPLE = Color(0xFF8457E8)

// Home

private class Setup(val enabled: Boolean, val chosen: Boolean)

private fun setup(context: Context): Setup {
    val manager = context.getSystemService(InputMethodManager::class.java)
    val chosen = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
    return Setup(manager.enabledInputMethodList.any { it.packageName == context.packageName }, chosen.startsWith(context.packageName + "/"))
}

@Composable
fun HomeScreen(stores: Stores, go: (Screen) -> Unit) {
    val context = LocalContext.current
    // Both setup steps happen in system windows, so check again each time focus returns.
    val focused = LocalWindowInfo.current.isWindowFocused
    var state by remember { mutableStateOf(setup(context)) }
    LaunchedEffect(focused) { state = setup(context) }
    val prefs = stores.settings.value
    val theme = Themes.byId(prefs.theme)
    Page("GlowKeys") {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Change theme") { go(Screen.THEMES) }) { ThemeThumb(theme, prefs.accent, prefs.borders) }
        if (!state.enabled || !state.chosen) Group("Set up the keyboard", {
            Step(1, "Turn on GlowKeys", "Android will warn that a keyboard can read what you type. GlowKeys has no internet access.", state.enabled, "Open settings") {
                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }, {
            Step(2, "Make it your keyboard", "Pick GlowKeys from the list.", state.chosen, "Choose", state.enabled) {
                context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        })
        var text by rememberSaveable { mutableStateOf("") }
        Field(text, { text = it }, "Try it here", options = SENTENCES, min = 2, back = card)
        Group(null,
            { Entry("Theme", theme.name, KeyIcon.THEMES, PURPLE, { go(Screen.THEMES) }) },
            { Entry("Typing", if (prefs.autocorrect) "Autocorrect is on" else "Autocorrect is off", KeyIcon.KEYBOARD, BLUE, { go(Screen.TYPING) }) },
            { Entry("Tools", "Shortcuts, notes and currency rates", KeyIcon.GRID, GREEN, { go(Screen.TOOLS) }) },
        )
        Group("Good to know",
            { Entry("Work out sums as you type", "Type 12*4= and tap the answer above the keys", KeyIcon.CALCULATOR, ORANGE) },
            { Entry("Insert today's date", "Type ;date and press space", KeyIcon.SHORTCUT, PURPLE) },
            { Entry("Move the cursor", "Slide on the space bar", KeyIcon.CURSOR, BLUE) },
            { Entry("Remove whole words", "Slide left from delete", KeyIcon.BACKSPACE, GREEN) },
        )
    }
}

@Composable
private fun Step(number: Int, title: String, about: String, done: Boolean, action: String, ready: Boolean = true, act: () -> Unit) = Padded {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (done) GREEN else accent.copy(alpha = .18f)), Alignment.Center) {
            if (done) GlowIcon(KeyIcon.DONE, Color.White, size = 20.dp) else Text("$number", fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            Text(if (done) "Done" else about, color = muted, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
    if (!done) PillButton(action, Modifier.padding(top = 14.dp).fillMaxWidth(), enabled = ready, click = act)
}

// Themes

private val ACCENTS = listOf(0xFF0066FF, 0xFF00A6C7, 0xFF12906E, 0xFF6B4DFF, 0xFFB43BD6, 0xFFE0337B, 0xFFE0452F, 0xFFD97706).map { it.toInt() }

@Composable
fun ThemesScreen(stores: Stores) {
    val prefs = stores.settings.value
    var custom by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val offset = { if (grid.firstVisibleItemIndex == 0) grid.firstVisibleItemScrollOffset.toFloat() else 10_000f }
    CollapsingFrame("Themes", offset) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), grid, PaddingValues(14.dp, 0.dp, 14.dp, barClearance()),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { BigTitle("Themes", offset) }
            Family.entries.forEach { family ->
                item(key = family.name, span = { GridItemSpan(maxLineSpan) }) { GroupTitle(family.title) }
                items(Themes.all.filter { it.family == family }, key = { it.id }) { t ->
                    val on = t.id == prefs.theme
                    Column(Modifier.clip(RoundedCornerShape(28.dp)).background(card).selectable(on, role = Role.RadioButton) { stores.settings.update { copy(theme = t.id) } }.padding(8.dp)) {
                        Box(Modifier.border(3.dp, if (on) accent else Color.Transparent, RoundedCornerShape(22.dp)).padding(5.dp).clip(RoundedCornerShape(17.dp))) { ThemeThumb(t, if (on) prefs.accent else 0, prefs.borders) }
                        Text(t.name, Modifier.padding(start = 10.dp, top = 8.dp, end = 6.dp), color = if (on) accent else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(t.about, Modifier.padding(start = 10.dp, end = 6.dp, bottom = 8.dp), color = muted, fontSize = 13.sp, lineHeight = 17.sp, minLines = 2)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Group("Accent colour", {
                    Padded {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Swatch(Themes.byId(prefs.theme).defaultAccent, "Theme default", prefs.accent == 0) { stores.settings.update { copy(accent = 0) } }
                            ACCENTS.forEach { a -> Swatch(a, "Accent #%06X".format(a and 0xFFFFFF), prefs.accent == a) { stores.settings.update { copy(accent = a) } } }
                            val own = prefs.accent != 0 && prefs.accent !in ACCENTS
                            Box(
                                Modifier.size(48.dp).border(3.dp, if (own) accent else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape)
                                    .background(Brush.sweepGradient(HUES)).clickable { custom = true }.semantics { contentDescription = "Custom colour" },
                            )
                        }
                    }
                })
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Group("Size and shape",
                    { Toggle("Key borders", "Off shows letters without key shapes", prefs.borders) { stores.settings.update { copy(borders = it) } } },
                    { Toggle("Number row", "Keep 1 to 0 above the letters", prefs.numberRow) { stores.settings.update { copy(numberRow = it) } } },
                    { Level("Key height", (prefs.keyHeight * 100).roundToInt(), 80..125, "%") { stores.settings.update { copy(keyHeight = it / 100f) } } },
                    {
                        Padded {
                            Text("One-handed mode", Modifier.padding(bottom = 10.dp), fontSize = 17.sp)
                            Choices(listOf("Off", "Left", "Right"), prefs.hand.ordinal) { stores.settings.update { copy(hand = Hand.entries[it]) } }
                        }
                    },
                )
            }
        }
    }
    if (custom) ColourDialog(if (prefs.accent == 0) Themes.byId(prefs.theme).defaultAccent else prefs.accent, { custom = false }) { stores.settings.update { copy(accent = it) }; custom = false }
}

private val HUES = (0..6).map { Color.hsv(it * 60f % 360f, .85f, .95f) }

@Composable
private fun Swatch(color: Int, name: String, on: Boolean, pick: () -> Unit) =
    Box(Modifier.size(48.dp).border(3.dp, if (on) accent else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(Color(color)).selectable(on, role = Role.RadioButton, onClick = pick).semantics { contentDescription = name })

@Composable
private fun ColourDialog(start: Int, close: () -> Unit, save: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(.3f)) }
    val color = Color.hsv(hue.coerceIn(0f, 359.9f), sat, value)
    BottomDialog("Custom colour", "Use colour", close, act = { save(color.toArgb()) }) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color).padding(28.dp))
        Text("Hue"); GlassSlider("Hue", "${hue.roundToInt()} degrees", hue, 0f..359f, fill = Brush.horizontalGradient(HUES)) { hue = it }
        Text("Strength"); GlassSlider("Strength", "${(sat * 100).roundToInt()}%", sat, 0f..1f) { sat = it }
        Text("Brightness"); GlassSlider("Brightness", "${(value * 100).roundToInt()}%", value, .3f..1f) { value = it }
    }
}

// Typing

@Composable
fun TypingScreen(stores: Stores) {
    val p = stores.settings.value
    fun set(change: Prefs.() -> Prefs) = stores.settings.update(change)
    var asking by remember { mutableStateOf(false) }
    var learned by remember { mutableIntStateOf(stores.learned.size) }
    Page("Typing") {
        Group("Suggestions",
            { Toggle("Show suggestions", "Words above the keys, and likely next words", p.suggestions) { set { copy(suggestions = it) } } },
            { Toggle("Autocorrect", "Press delete straight after a correction to undo it", p.autocorrect) { set { copy(autocorrect = it) } } },
            { Toggle("Text shortcuts", "Replace ;date and your own shortcuts as you type", p.shortcuts) { set { copy(shortcuts = it) } } },
            { Toggle("Capitalise sentences", null, p.autoCapitals) { set { copy(autoCapitals = it) } } },
            { Toggle("Double space adds a full stop", null, p.doubleSpacePeriod) { set { copy(doubleSpacePeriod = it) } } },
        )
        Group("Key press",
            { Toggle("Show the letter above the key", "Never shown in password fields", p.popups) { set { copy(popups = it) } } },
            { Level("Vibration", p.haptics, 0..100, "%") { set { copy(haptics = it) } } },
            { Level("Sound", p.sound, 0..100, "%") { set { copy(sound = it) } } },
        )
        val rows = mutableListOf<@Composable () -> Unit>(
            { Toggle("Learn my words", "Kept on this phone only", p.learn) { set { copy(learn = it) } } },
            {
                Toggle("Clipboard shelf", "Codes, card numbers and sensitive items are never kept", p.clipboard) { on ->
                    set { copy(clipboard = on) }
                    if (!on) stores.clips.clear()
                }
            },
        )
        if (p.clipboard) rows += {
            Padded {
                Text("Forget unpinned clips after", Modifier.padding(bottom = 10.dp), fontSize = 17.sp)
                val times = listOf(10, 60, 1440)
                Choices(listOf("10 min", "1 hour", "1 day"), times.indexOf(p.clipMinutes)) { set { copy(clipMinutes = times[it]) }; stores.clips.expire(times[it]) }
            }
        }
        rows += { Entry("Erase learned words", if (learned == 0) "Nothing learned" else if (learned == 1) "1 word learned" else "$learned words learned", open = { asking = true }) }
        Group("Privacy", *rows.toTypedArray())
        Note("GlowKeys has no internet permission and no analytics. In password and private-browsing fields it learns nothing and keeps no clipboard.")
        Note("English words and word pairs come from SymSpell, used under the MIT licence.")
    }
    if (asking) BottomDialog("Erase learned words?", "Erase", { asking = false }, act = { stores.learned.erase(); learned = 0; asking = false }) {
        Text("This removes every word and word pair GlowKeys has learned from you. Notes, shortcuts and pinned clips stay.", color = muted)
    }
}

// Tools

@Composable
fun ToolsScreen(stores: Stores) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Shortcut?>(null) }
    var note by remember { mutableStateOf<Note?>(null) }
    Page("Tools") {
        Choices(listOf("Shortcuts", "Notes", "Rates"), tab) { tab = it }
        when (tab) {
            0 -> {
                Note("Type the short form and press space. Use {date} and {time} for today's date and the time now.")
                val rows = stores.shortcuts.shortcuts.map { s -> row({ editing = s }, { stores.shortcuts.remove(s.trigger) }, "shortcut ${s.trigger}") {
                    Text(s.trigger, color = accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(s.text, maxLines = 3)
                } }
                if (rows.isNotEmpty()) Group(null, *rows.toTypedArray())
                PillButton("Add shortcut", Modifier.fillMaxWidth()) { editing = Shortcut("", "") }
            }
            1 -> {
                if (stores.notes.notes.isEmpty()) Note("Notes you write here or on the keyboard are one tap away while typing.")
                else Group(null, *stores.notes.notes.map { n -> row({ note = n }, { stores.notes.remove(n.id) }, "note") { Text(n.text, maxLines = 4) } }.toTypedArray())
                PillButton("Add note", Modifier.fillMaxWidth()) { note = Note(0, "", 0) }
            }
            else -> {
                Note("GlowKeys is offline, so currency conversion uses the rates you enter. Type how many rupees one unit is worth.")
                Group(null, { Padded { Converter.CURRENCIES.filter { it != "INR" }.forEach { code -> Rate(stores, code) } } })
            }
        }
    }
    editing?.let { old ->
        var trigger by remember(old) { mutableStateOf(old.trigger) }
        var text by remember(old) { mutableStateOf(old.text) }
        val problem = ShortcutStore.problem(trigger, text) ?: if (trigger != old.trigger && stores.shortcuts.shortcuts.any { it.trigger == trigger }) "$trigger is already used" else null
        BottomDialog(if (old.trigger.isEmpty()) "New shortcut" else "Edit shortcut", "Save", { editing = null }, problem == null, { stores.shortcuts.put(old.trigger.ifEmpty { null }, Shortcut(trigger, text)); editing = null }) {
            Field(trigger, { trigger = it.trim() }, "Short form, such as ;mail", options = KeyboardOptions(autoCorrectEnabled = false), single = true)
            Field(text, { text = it }, "Replace with", options = SENTENCES, max = 5)
            if (problem != null && (trigger.isNotEmpty() || text.isNotEmpty())) Text(problem, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        }
    }
    note?.let { old ->
        var text by remember(old) { mutableStateOf(old.text) }
        BottomDialog(if (old.id == 0L) "New note" else "Edit note", "Save", { note = null }, text.isNotBlank(), { stores.notes.save(old.id.takeIf { it != 0L }, text); note = null }) {
            Field(text, { text = it }, "Note", options = SENTENCES, min = 4)
        }
    }
}

private fun row(open: () -> Unit, remove: () -> Unit, name: String, content: @Composable ColumnScope.() -> Unit): @Composable () -> Unit = {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = open).padding(start = 22.dp, top = 10.dp, bottom = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp), content = content)
        IconButton(KeyIcon.TRASH, "Delete $name", muted, remove)
    }
}

@Composable
private fun Rate(stores: Stores, code: String) {
    var text by rememberSaveable(code) { mutableStateOf(stores.rates.shown(code)) }
    val bad = text.isNotEmpty() && (text.toBigDecimalOrNull()?.signum() ?: -1) <= 0
    Field(
        text, { text = it.trim(); if (text.isEmpty()) stores.rates.set(code, null) else text.toBigDecimalOrNull()?.takeIf { r -> r.signum() > 0 }?.let { r -> stores.rates.set(code, r) } },
        "1 $code in rupees", Modifier.padding(vertical = 5.dp), KeyboardOptions(keyboardType = KeyboardType.Decimal), single = true, error = if (bad) "Enter a number above zero" else null,
    )
}
