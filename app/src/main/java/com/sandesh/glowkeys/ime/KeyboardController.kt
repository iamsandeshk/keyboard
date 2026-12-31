package com.sandesh.glowkeys.ime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sandesh.glowkeys.core.CalculatorState
import com.sandesh.glowkeys.core.Editor
import com.sandesh.glowkeys.core.FieldPolicy
import com.sandesh.glowkeys.core.LocalEditor
import com.sandesh.glowkeys.core.NothingLearned
import com.sandesh.glowkeys.core.Shift
import com.sandesh.glowkeys.core.Suggester
import com.sandesh.glowkeys.core.TypingEngine
import com.sandesh.glowkeys.data.Clip
import com.sandesh.glowkeys.data.Stores
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.FieldKind
import com.sandesh.glowkeys.render.Key
import com.sandesh.glowkeys.render.KeyCode
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.StripItem

enum class Panel { TOOLS, CLIPBOARD, SHORTCUTS, CALCULATOR, CONVERTER, NOTES, EDIT, THEMES, EMOJI }

/** What typing goes into when it is not the app's text field. */
sealed class Capture(val editor: LocalEditor) {
    class NewNote(editor: LocalEditor, val id: Long?) : Capture(editor)
    class ClipSearch(editor: LocalEditor) : Capture(editor)
}

/** The parts of Android the controller needs. */
interface Host {
    val appEditor: Editor
    fun performEnter(field: Field)
    fun editMenu(id: Int)
    fun key(code: Int, shift: Boolean = false)
    fun openApp(screen: String)
    fun hide()
    fun background(task: () -> Unit)
    fun main(task: () -> Unit)
    fun feedback(code: KeyCode?)
    fun now(): Long
}

/** Keyboard state and behaviour, free of views. */
class KeyboardController(private val host: Host, val stores: Stores) {
    private sealed interface Choice {
        class Word(val text: String) : Choice
        class Insert(val text: String) : Choice
        class Expand(val trigger: String, val text: String) : Choice
    }

    var suggester: Suggester? = null
        set(value) { field = value; refresh() }
    var field by mutableStateOf(Field(FieldPolicy(), Board.LETTERS, FieldKind.TEXT, KeyIcon.ENTER, null, false))
        private set
    var board by mutableStateOf(Board.LETTERS)
        private set
    var panel by mutableStateOf<Panel?>(null)
        private set
    var capture by mutableStateOf<Capture?>(null)
        private set
    /** Read only while drawing, so typing never recomposes the keyboard. */
    var strip by mutableStateOf<List<StripItem>>(emptyList())
        private set
    var shift by mutableStateOf(Shift.OFF)
        private set
    /** Bumped when the capture box text changes. */
    var captureTick by mutableIntStateOf(0)
        private set
    val calculator = CalculatorState()
    private var choices: List<Choice> = emptyList()
    private var request = 0
    private var freshClip: Clip? = null

    val engine = TypingEngine(
        editor = { capture?.editor ?: host.appEditor },
        suggester = { suggester },
        shortcut = { stores.shortcuts.expand(it) },
        learn = { previous, word -> if (stores.settings.value.learn && !field.policy.isPrivate) stores.learned.record(previous, word) },
        now = host::now,
    )

    /** Nothing personal is read or written in private fields. */
    val isPrivate get() = field.policy.isPrivate

    /** Popups here would show each character to people nearby. */
    val isPassword get() = isPrivate && !field.policy.composes && capture == null

    fun start(field: Field, restarting: Boolean) {
        this.field = field
        if (!restarting) {
            keepNote()
            board = field.board
            panel = null
            capture = null
        }
        engine.prefs = stores.settings.value.typing
        suggester?.learned = if (field.policy.isPrivate || !stores.settings.value.learn) NothingLearned else stores.learned
        engine.start(if (capture == null) field.policy else CAPTURE_POLICY)
        stores.clips.expire(stores.settings.value.clipMinutes)
        freshClip = null
        refresh()
    }

    fun clipAdded(clip: Clip) {
        freshClip = clip
        refresh()
    }

    fun press(key: Key, alternate: String? = null) {
        when (key.code) {
            KeyCode.TEXT -> engine.type(alternate ?: key.text)
            KeyCode.SPACE -> engine.type(" ")
            KeyCode.SHIFT -> engine.tapShift()
            KeyCode.BACKSPACE -> engine.backspace()
            KeyCode.ENTER -> enter()
            KeyCode.LETTERS -> board = Board.LETTERS
            KeyCode.SYMBOLS -> board = Board.SYMBOLS
            KeyCode.SYMBOLS_MORE -> board = Board.SYMBOLS_MORE
            KeyCode.NUMBERS -> board = Board.NUMBERS
            KeyCode.EMOJI -> panel = Panel.EMOJI
        }
        // A space after symbols means the user is back to words.
        if (key.code == KeyCode.SPACE && (board == Board.SYMBOLS || board == Board.SYMBOLS_MORE)) board = Board.LETTERS
        freshClip = null
        refresh()
    }

    private fun enter() {
        when (val c = capture) {
            is Capture.NewNote -> engine.newline()
            is Capture.ClipSearch -> closeCapture()
            null -> if (field.action != null) { engine.finishForAction(); host.performEnter(field) } else if (field.raw) host.performEnter(field) else engine.newline()
        }
    }

    fun deleteWord() { engine.deleteWord(); refresh() }
    fun moveCursor(by: Int) { engine.moveCursor(by); refresh() }
    fun cursorMoved() { if (capture == null) { engine.cursorMoved(); refresh() } }

    fun tapStrip(index: Int) {
        when (index) {
            KeyboardPainter.TOOLS -> panel = Panel.TOOLS
            KeyboardPainter.CALCULATOR -> openCalculator()
            else -> when (val c = choices.getOrNull(index)) {
                is Choice.Word -> engine.pick(c.text)
                is Choice.Insert -> { engine.insert(c.text); freshClip = null }
                is Choice.Expand -> engine.expandNow(c.trigger, c.text)
                null -> Unit
            }
        }
        refresh()
    }

    /** Works out the strip. Word lookups run off the main thread; late answers are dropped. */
    fun refresh() {
        shift = engine.shift
        val id = ++request
        val prefs = stores.settings.value
        val answer = engine.inlineAnswer
        val trigger = if (prefs.shortcuts) engine.triggerBeforeCursor() else ""
        val match = stores.shortcuts.startingWith(trigger)?.takeIf { trigger.isNotEmpty() }
        val clip = freshClip?.takeIf { !isPrivate && capture == null && engine.currentWord.isEmpty() && host.now() - it.at < 60_000 }
        when {
            answer != null -> show(listOf(StripItem("= $answer", true, KeyIcon.CALCULATOR)), listOf(Choice.Insert(answer)))
            match != null && (match.trigger == trigger || !trigger[0].isLetterOrDigit()) -> {
                val text = stores.shortcuts.fill(match.text)
                show(listOf(StripItem(text.replace('\n', ' '), true, KeyIcon.SHORTCUT)), listOf(Choice.Expand(trigger, text)))
            }
            clip != null -> show(listOf(StripItem(clip.text.replace('\n', ' ').take(80), true, KeyIcon.CLIPBOARD)), listOf(Choice.Insert(clip.text)))
            !prefs.suggestions || !engine.policy.composes || suggester == null -> show(emptyList(), emptyList())
            else -> {
                val word = engine.currentWord
                val previous = engine.previousWord()
                val capital = engine.shift != Shift.OFF
                if (word.isEmpty() && previous == null && !engine.atSentenceStart()) return show(emptyList(), emptyList())
                val s = suggester!!
                host.background {
                    val r = s.forWord(word, previous)
                    val words = if (word.isEmpty()) r.words.map { if (capital) it.replaceFirstChar(Char::uppercase) else it.takeIf { w -> previous != null || w == "I" } ?: it.lowercase() } else r.words
                    host.main {
                        if (id == request) show(
                            words.map { StripItem(it, strong = it == r.correction && prefs.autocorrect && engine.policy.corrects) },
                            words.map { Choice.Word(it) },
                        )
                    }
                }
            }
        }
    }

    private fun show(items: List<StripItem>, picks: List<Choice>) { strip = items; choices = picks }

    fun open(p: Panel?) { panel = p }
    fun back() { panel = if (panel == Panel.TOOLS || panel == Panel.EMOJI || panel == null) null else Panel.TOOLS }
    fun openCalculator() { panel = Panel.CALCULATOR }

    fun insert(text: String, close: Boolean = true) {
        engine.insert(text)
        if (close) panel = null
        refresh()
    }

    fun startNote(id: Long? = null, text: String = "") = beginCapture(Capture.NewNote(localEditor(text, true), id))
    fun startClipSearch() = beginCapture(Capture.ClipSearch(localEditor("", false)))

    private fun localEditor(text: String, capitals: Boolean) = LocalEditor(text, capitals) { captureTick++ }

    private fun beginCapture(c: Capture) {
        engine.finishForCapture()
        capture = c
        panel = null
        board = Board.LETTERS
        engine.start(CAPTURE_POLICY)
        refresh()
    }

    fun saveNote() {
        val c = capture as? Capture.NewNote ?: return
        stores.notes.save(c.id, c.editor.text)
        closeCapture()
        panel = Panel.NOTES
    }

    /** Saves a half-written note when the keyboard goes away, so only the close button throws one out. */
    fun keepNote() {
        val c = capture as? Capture.NewNote ?: return
        if (c.editor.text.isNotBlank()) stores.notes.save(c.id, c.editor.text)
        closeCapture()
    }

    fun closeCapture() {
        capture = null
        board = field.board
        engine.start(field.policy)
        refresh()
    }

    fun feedback(code: KeyCode?) = host.feedback(code)
    fun editMenu(id: Int) = host.editMenu(id)
    fun arrow(code: Int, select: Boolean) { engine.finishForCapture(); host.key(code, select) }
    fun openApp(screen: String) = host.openApp(screen)
    fun hide() = host.hide()

    private companion object { val CAPTURE_POLICY = FieldPolicy(isPrivate = true, corrects = false) }
}
