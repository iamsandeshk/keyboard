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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.heading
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
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.Themes
import kotlin.math.roundToInt

private val muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val accent @Composable get() = MaterialTheme.colorScheme.primary

private val SENTENCES = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

@Composable
private fun Page(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        PageTitle(title)
        content()
    }

@Composable
private fun PageTitle(title: String) = Text(title, Modifier.padding(top = 22.dp, bottom = 2.dp).semantics { heading() }, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(18.dp), content = content)

@Composable
private fun SectionTitle(text: String) = Text(text, Modifier.padding(bottom = 8.dp).semantics { heading() }, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)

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
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = "Change theme") { go(Screen.THEMES) }) { ThemeThumb(theme, prefs.accent, prefs.borders) }
        if (!state.enabled || !state.chosen) Card {
            SectionTitle("Set up the keyboard")
            Step(1, "Turn on GlowKeys", "Android will warn that a keyboard can read what you type. GlowKeys has no internet access.", state.enabled, "Open settings") {
                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
            Step(2, "Make it your keyboard", "Pick GlowKeys from the list.", state.chosen, "Choose", state.enabled) {
                context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            GlowIcon(KeyIcon.DONE, accent)
            Text("GlowKeys is your keyboard", Modifier.padding(start = 10.dp), fontWeight = FontWeight.Medium)
        }
        var text by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Try it here") }, keyboardOptions = SENTENCES, shape = RoundedCornerShape(18.dp), minLines = 2)
        Card {
            SectionTitle("Good to know")
            listOf(
                KeyIcon.CALCULATOR to "Type 12*4= and tap the answer above the keys",
                KeyIcon.SHORTCUT to "Type ;date and press space to insert today's date",
                KeyIcon.SPACE to "Slide on the space bar to move the cursor",
                KeyIcon.BACKSPACE to "Slide left from delete to remove whole words",
            ).forEach { (icon, tip) ->
                Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlowIcon(icon, accent)
                    Text(tip, Modifier.padding(start = 14.dp))
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, title: String, about: String, done: Boolean, action: String, ready: Boolean = true, act: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (done) accent else accent.copy(alpha = .2f)), Alignment.Center) {
            if (done) GlowIcon(KeyIcon.DONE, MaterialTheme.colorScheme.onPrimary, size = 18.dp) else Text("$number", fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 17.sp)
            if (!done) {
                Text(about, color = muted, fontSize = 14.sp)
                Button(act, Modifier.padding(top = 8.dp), enabled = ready) { Text(action) }
            }
        }
    }

// Themes

private val ACCENTS = listOf(0xFF0066FF, 0xFF00A6C7, 0xFF12906E, 0xFF6B4DFF, 0xFFB43BD6, 0xFFE0337B, 0xFFE0452F, 0xFFD97706).map { it.toInt() }

@Composable
fun ThemesScreen(stores: Stores) {
    val prefs = stores.settings.value
    var custom by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        GridCells.Adaptive(158.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { PageTitle("Themes") }
        items(Themes.all, key = { it.id }) { t ->
            val on = t.id == prefs.theme
            Column(Modifier.selectable(on, role = Role.RadioButton) { stores.settings.update { copy(theme = t.id) } }) {
                val shape = RoundedCornerShape(18.dp)
                Box(Modifier.border(3.dp, if (on) accent else Color.Transparent, shape).padding(4.dp).clip(RoundedCornerShape(15.dp))) { ThemeThumb(t, if (on) prefs.accent else 0, prefs.borders) }
                Text(t.name, Modifier.padding(start = 6.dp, top = 4.dp), fontWeight = FontWeight.Medium, fontSize = 17.sp)
                Text(t.about, Modifier.padding(start = 6.dp), color = muted, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card {
                SectionTitle("Accent colour")
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Swatch(Themes.byId(prefs.theme).defaultAccent, "Theme default", prefs.accent == 0) { stores.settings.update { copy(accent = 0) } }
                    ACCENTS.forEach { a -> Swatch(a, "Accent #%06X".format(a and 0xFFFFFF), prefs.accent == a) { stores.settings.update { copy(accent = a) } } }
                    val own = prefs.accent != 0 && prefs.accent !in ACCENTS
                    Box(
                        Modifier.size(46.dp).border(3.dp, if (own) accent else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape)
                            .background(Brush.sweepGradient(HUES)).clickable { custom = true }.semantics { contentDescription = "Custom colour" },
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card {
                SectionTitle("Size and shape")
                Toggle("Key borders", "Off shows letters without key shapes", prefs.borders) { stores.settings.update { copy(borders = it) } }
                Toggle("Number row", "Keep 1 to 0 above the letters", prefs.numberRow) { stores.settings.update { copy(numberRow = it) } }
                Level("Key height", (prefs.keyHeight * 100).roundToInt(), 80..125, "%") { stores.settings.update { copy(keyHeight = it / 100f) } }
                Text("One-handed mode", Modifier.padding(top = 8.dp, bottom = 6.dp))
                Choices(listOf("Off", "Left", "Right"), prefs.hand.ordinal) { stores.settings.update { copy(hand = Hand.entries[it]) } }
            }
        }
    }
    if (custom) ColourDialog(if (prefs.accent == 0) Themes.byId(prefs.theme).defaultAccent else prefs.accent, { custom = false }) { stores.settings.update { copy(accent = it) }; custom = false }
}

private val HUES = (0..6).map { Color.hsv(it * 60f % 360f, .85f, .95f) }

@Composable
private fun Swatch(color: Int, name: String, on: Boolean, pick: () -> Unit) =
    Box(Modifier.size(46.dp).border(3.dp, if (on) accent else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(Color(color)).selectable(on, role = Role.RadioButton, onClick = pick).semantics { contentDescription = name })

@Composable
private fun ColourDialog(start: Int, close: () -> Unit, save: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(.3f)) }
    val color = Color.hsv(hue.coerceIn(0f, 359.9f), sat, value)
    AlertDialog(
        close, { TextButton({ save(color.toArgb()) }) { Text("Use colour") } }, dismissButton = { TextButton(close) { Text("Cancel") } }, title = { Text("Custom colour") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(color).padding(24.dp))
                Text("Hue"); Slider(hue, { hue = it }, Modifier.semantics { contentDescription = "Hue" }, valueRange = 0f..359f)
                Text("Strength"); Slider(sat, { sat = it }, Modifier.semantics { contentDescription = "Strength" })
                Text("Brightness"); Slider(value, { value = it }, Modifier.semantics { contentDescription = "Brightness" }, valueRange = .3f..1f)
            }
        },
    )
}

// Shared controls

@Composable
private fun Toggle(title: String, about: String?, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            if (about != null) Text(about, color = muted, fontSize = 14.sp, lineHeight = 18.sp)
        }
        Switch(on, null)
    }

@Composable
private fun Level(title: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    var live by remember(value) { mutableIntStateOf(value) }
    Column(Modifier.padding(top = 8.dp)) {
        Row { Text(title, Modifier.weight(1f)); Text(if (live == 0) "Off" else "$live$unit", color = muted) }
        Slider(live.toFloat(), { live = it.roundToInt() }, Modifier.semantics { contentDescription = title }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { change(live) })
    }
}

@Composable
private fun Choices(names: List<String>, selected: Int, pick: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    names.forEachIndexed { i, n ->
        val on = i == selected
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) accent else accent.copy(alpha = .14f)).selectable(on, role = Role.RadioButton) { pick(i) }.padding(vertical = 13.dp),
            Alignment.Center,
        ) { Text(n, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) }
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
        Card {
            SectionTitle("Suggestions")
            Toggle("Show suggestions", "Words above the keys, and likely next words", p.suggestions) { set { copy(suggestions = it) } }
            Toggle("Autocorrect", "Press delete straight after a correction to undo it", p.autocorrect) { set { copy(autocorrect = it) } }
            Toggle("Text shortcuts", "Replace ;date and your own shortcuts as you type", p.shortcuts) { set { copy(shortcuts = it) } }
            Toggle("Capitalise sentences", null, p.autoCapitals) { set { copy(autoCapitals = it) } }
            Toggle("Double space adds a full stop", null, p.doubleSpacePeriod) { set { copy(doubleSpacePeriod = it) } }
        }
        Card {
            SectionTitle("Key press")
            Toggle("Show the letter above the key", "Never shown in password fields", p.popups) { set { copy(popups = it) } }
            Level("Vibration", p.haptics, 0..100, "%") { set { copy(haptics = it) } }
            Level("Sound", p.sound, 0..100, "%") { set { copy(sound = it) } }
        }
        Card {
            SectionTitle("Privacy")
            Text("GlowKeys has no internet permission and no analytics. In password and private-browsing fields it learns nothing and keeps no clipboard.", color = muted, fontSize = 14.sp)
            Toggle("Learn my words", "Kept on this phone only", p.learn) { set { copy(learn = it) } }
            Toggle("Clipboard shelf", "Codes, card numbers and sensitive items are never kept", p.clipboard) { on ->
                set { copy(clipboard = on) }
                if (!on) stores.clips.clear()
            }
            if (p.clipboard) {
                Text("Forget unpinned clips after", Modifier.padding(top = 6.dp, bottom = 6.dp))
                val times = listOf(10, 60, 1440)
                Choices(listOf("10 min", "1 hour", "1 day"), times.indexOf(p.clipMinutes)) { set { copy(clipMinutes = times[it]) }; stores.clips.expire(times[it]) }
            }
            Button({ asking = true }, Modifier.padding(top = 16.dp).fillMaxWidth()) { Text("Erase learned words") }
            Text(if (learned == 0) "Nothing learned" else if (learned == 1) "1 word learned" else "$learned words learned", Modifier.padding(top = 6.dp), color = muted, fontSize = 14.sp)
        }
        Card {
            SectionTitle("Dictionary")
            Text("English words and word pairs come from SymSpell, used under the MIT licence.", color = muted, fontSize = 14.sp)
        }
    }
    if (asking) AlertDialog(
        { asking = false }, { TextButton({ stores.learned.erase(); learned = 0; asking = false }) { Text("Erase") } }, dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        title = { Text("Erase learned words?") }, text = { Text("This removes every word and word pair GlowKeys has learned from you. Notes, shortcuts and pinned clips stay.") },
    )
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
                Text("Type the short form and press space. Use {date} and {time} for today's date and the time now.", color = muted)
                stores.shortcuts.shortcuts.forEach { s ->
                    Item({ editing = s }, { stores.shortcuts.remove(s.trigger) }, "shortcut ${s.trigger}") {
                        Text(s.trigger, color = accent, fontWeight = FontWeight.SemiBold)
                        Text(s.text, maxLines = 3)
                    }
                }
                Button({ editing = Shortcut("", "") }, Modifier.fillMaxWidth()) { Text("Add shortcut") }
            }
            1 -> {
                if (stores.notes.notes.isEmpty()) Text("Notes you write here or on the keyboard are one tap away while typing.", color = muted)
                stores.notes.notes.forEach { n -> Item({ note = n }, { stores.notes.remove(n.id) }, "note") { Text(n.text, maxLines = 4) } }
                Button({ note = Note(0, "", 0) }, Modifier.fillMaxWidth()) { Text("Add note") }
            }
            else -> {
                Text("GlowKeys is offline, so currency conversion uses the rates you enter. Type how many rupees one unit is worth.", color = muted)
                Card { Converter.CURRENCIES.filter { it != "INR" }.forEach { code -> Rate(stores, code) } }
            }
        }
    }
    editing?.let { old ->
        var trigger by remember(old) { mutableStateOf(old.trigger) }
        var text by remember(old) { mutableStateOf(old.text) }
        val problem = ShortcutStore.problem(trigger, text) ?: if (trigger != old.trigger && stores.shortcuts.shortcuts.any { it.trigger == trigger }) "$trigger is already used" else null
        AlertDialog(
            { editing = null }, { TextButton({ stores.shortcuts.put(old.trigger.ifEmpty { null }, Shortcut(trigger, text)); editing = null }, enabled = problem == null) { Text("Save") } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } }, title = { Text(if (old.trigger.isEmpty()) "New shortcut" else "Edit shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(trigger, { trigger = it.trim() }, label = { Text("Short form, such as ;mail") }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                    OutlinedTextField(text, { text = it }, label = { Text("Replace with") }, maxLines = 5, keyboardOptions = SENTENCES)
                    if (problem != null && (trigger.isNotEmpty() || text.isNotEmpty())) Text(problem, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
            },
        )
    }
    note?.let { old ->
        var text by remember(old) { mutableStateOf(old.text) }
        AlertDialog(
            { note = null }, { TextButton({ stores.notes.save(old.id.takeIf { it != 0L }, text); note = null }, enabled = text.isNotBlank()) { Text("Save") } },
            dismissButton = { TextButton({ note = null }) { Text("Cancel") } }, title = { Text(if (old.id == 0L) "New note" else "Edit note") },
            text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4, maxLines = 10, keyboardOptions = SENTENCES) },
        )
    }
}

@Composable
private fun Item(open: () -> Unit, remove: () -> Unit, name: String, content: @Composable ColumnScope.() -> Unit) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClickLabel = "Edit", onClick = open).padding(start = 18.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp), content = content)
        IconButton(KeyIcon.TRASH, "Delete $name", muted, remove)
    }

@Composable
private fun Rate(stores: Stores, code: String) {
    var text by rememberSaveable(code) { mutableStateOf(stores.rates.shown(code)) }
    val bad = text.isNotEmpty() && (text.toBigDecimalOrNull()?.signum() ?: -1) <= 0
    OutlinedTextField(
        text, { text = it.trim(); if (text.isEmpty()) stores.rates.set(code, null) else text.toBigDecimalOrNull()?.takeIf { r -> r.signum() > 0 }?.let { r -> stores.rates.set(code, r) } },
        Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text("1 $code in rupees") }, isError = bad, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = if (bad) ({ Text("Enter a number above zero") }) else null,
    )
}
