package com.sandesh.glowkeys.core

import java.text.BreakIterator

/** The text being edited: an app's field through InputConnection, or a box inside the keyboard. */
interface Editor {
    fun before(count: Int): String
    fun after(count: Int): String
    fun hasSelection(): Boolean
    fun compose(text: String)
    /** Marks the [count] characters before the cursor as the word being typed. False if unsupported. */
    fun recompose(count: Int): Boolean
    fun finishComposing()
    fun commit(text: String)
    /** Deletes UTF-16 units before the cursor. Never called while composing. */
    fun delete(count: Int)
    fun deleteSelection()
    /** Runs edits as one step. Apps may hold them all until the end, so inside [block] never read back what it wrote. */
    fun batch(block: () -> Unit)
    fun capsNeeded(): Boolean
    fun moveCursor(by: Int)
}

enum class Shift { OFF, ON, LOCK }

/** What the current field allows. Built from its input type. */
data class FieldPolicy(
    /** Passwords and no-personalised-learning fields: nothing is learned, stored or looked up. */
    val isPrivate: Boolean = false,
    val composes: Boolean = true,
    val corrects: Boolean = true,
    val capitalises: Boolean = true,
)

data class TypingPrefs(
    val autocorrect: Boolean = true,
    val suggestions: Boolean = true,
    val autoCapitals: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val shortcuts: Boolean = true,
)

/** Everything between a key press and the text field. Not thread-safe: call from the main thread. */
class TypingEngine(
    private val editor: () -> Editor?,
    private val suggester: () -> Suggester?,
    private val shortcut: (String) -> String?,
    private val learn: (previous: String?, word: String) -> Unit,
    private val now: () -> Long,
) {
    var prefs = TypingPrefs()
    var policy = FieldPolicy()
        private set
    var shift = Shift.OFF
        private set
    private val word = StringBuilder()
    val currentWord: String get() = word.toString()
    /** The answer to a sum such as `12*4=` just typed, ready to insert. */
    var inlineAnswer: String? = null
        private set

    private class Undo(val inserted: String, val original: String)

    private var undo: Undo? = null
    private var rejected: String? = null
    private var spaceAfterPick = false
    private var lastSpaceAt = Long.MIN_VALUE
    private var lastShiftAt = Long.MIN_VALUE

    fun start(policy: FieldPolicy) {
        this.policy = policy
        word.setLength(0)
        shift = Shift.OFF
        clearMemory()
        rejected = null
        autoShift()
    }

    private fun clearMemory() {
        undo = null
        spaceAfterPick = false
        lastSpaceAt = Long.MIN_VALUE
        inlineAnswer = null
    }

    fun type(text: String) {
        val e = editor() ?: return
        e.batch {
            val cased = if (shift != Shift.OFF) text.uppercase() else text
            val c = text.singleOrNull()
            when {
                c == ' ' -> space(e)
                policy.composes && isWordPart(c) -> letter(e, cased)
                else -> symbol(e, cased)
            }
        }
        autoShift()
    }

    private fun isWordPart(c: Char?) = c != null && (c.isLetter() || c == '\'' && word.isNotEmpty())

    private fun letter(e: Editor, text: String) {
        clearMemory()
        if (e.hasSelection()) e.deleteSelection()
        if (word.isEmpty()) resume(e)
        if (word.isEmpty() && e.before(1).lastOrNull()?.isLetterOrDigit() == true || word.length >= Dictionary.MAX_WORD) {
            // Joined to something we are not tracking, so leave it alone.
            endWord(e)
            e.commit(text)
            return
        }
        word.append(text)
        e.compose(word.toString())
    }

    /** Picks up the word the cursor is touching, so edits to it get suggestions again. */
    private fun resume(e: Editor) {
        if (!policy.composes || e.after(1).firstOrNull()?.isLetter() == true) return
        val before = e.before(Dictionary.MAX_WORD + 2)
        val tail = before.takeLastWhile { it.isLetter() || it == '\'' }.trimStart('\'')
        if (tail.isEmpty() || tail.length > Dictionary.MAX_WORD) return
        if (before.getOrNull(before.length - tail.length - 1)?.isDigit() == true) return
        if (e.recompose(tail.length)) word.append(tail)
    }

    private fun endWord(e: Editor) {
        if (word.isNotEmpty()) e.finishComposing()
        word.setLength(0)
    }

    private fun space(e: Editor) {
        val time = now()
        val quick = lastSpaceAt != Long.MIN_VALUE && time - lastSpaceAt < DOUBLE_SPACE_MS
        val swallowed = spaceAfterPick
        if (word.isEmpty() && prefs.doubleSpacePeriod && policy.capitalises && quick && !swallowed) {
            val two = e.before(2)
            if (two.length == 2 && two[1] == ' ' && (two[0].isLetterOrDigit() || two[0] in ")\"'")) {
                clearMemory()
                e.delete(1)
                e.commit(". ")
                return
            }
        }
        if (expandShortcut(e, " ")) return
        finishWord(e, " ")
        lastSpaceAt = time
    }

    private fun symbol(e: Editor, text: String) {
        val answer = if (text == "=" && !policy.isPrivate) Calculator.inlineResult(e.before(120) + "=") else null
        if (spaceAfterPick && text in CLOSERS && e.before(1) == " ") {
            clearMemory()
            e.delete(1)
            e.commit("$text ")
            spaceAfterPick = true
            return
        }
        if (text in CLOSERS) finishWord(e, text) else {
            clearMemory()
            endWord(e)
            e.commit(text)
        }
        inlineAnswer = answer
    }

    /** Commits the word plus [ending], correcting it first when that is allowed and clear-cut. */
    private fun finishWord(e: Editor, ending: String) {
        val typed = word.toString()
        clearMemory()
        if (typed.isEmpty()) {
            e.commit(ending)
            return
        }
        val previous = previousWord(e)
        val correction = if (prefs.autocorrect && policy.corrects && typed != rejected) suggester()?.forWord(typed, previous)?.correction else null
        val final = correction ?: typed
        word.setLength(0)
        e.commit(final + ending)
        if (correction != null && correction != typed) undo = Undo(final + ending, typed + ending)
        if (final != typed || typed != rejected) remember(previous, final)
        rejected = null
    }

    private fun remember(previous: String?, final: String) {
        if (!policy.isPrivate && policy.composes) learn(previous, final)
    }

    private fun expandShortcut(e: Editor, ending: String): Boolean {
        if (!prefs.shortcuts || policy.isPrivate) return false
        val token = e.before(MAX_TRIGGER + 1).takeLastWhile { !it.isWhitespace() }
        if (token.isEmpty() || token.length > MAX_TRIGGER) return false
        val text = shortcut(token) ?: return false
        endWord(e)
        clearMemory()
        e.delete(token.length)
        e.commit(text + ending)
        undo = Undo(text + ending, token + ending)
        return true
    }

    /** Replaces the word being typed (or adds to it) with a tapped suggestion. */
    fun pick(suggestion: String) {
        val e = editor() ?: return
        e.batch {
            val previous = previousWord(e)
            val typed = word.toString()
            word.setLength(0)
            clearMemory()
            e.commit("$suggestion ")
            if (typed.isNotEmpty() && typed != suggestion) undo = Undo("$suggestion ", typed)
            spaceAfterPick = true
            remember(previous, suggestion)
        }
        autoShift()
    }

    /** Puts [text] in as it is: pastes, emoji, answers and notes. */
    fun insert(text: String) {
        val e = editor() ?: return
        e.batch {
            endWord(e)
            clearMemory()
            e.commit(text)
        }
        autoShift()
    }

    /** Swaps a typed trigger for its replacement when its suggestion is tapped. */
    fun expandNow(trigger: String, text: String) {
        val e = editor() ?: return
        e.batch {
            endWord(e)
            clearMemory()
            if (e.before(trigger.length) == trigger) e.delete(trigger.length)
            e.commit("$text ")
            undo = Undo("$text ", trigger)
        }
        autoShift()
    }

    fun triggerBeforeCursor(): String =
        if (policy.isPrivate) "" else editor()?.before(MAX_TRIGGER + 1)?.takeLastWhile { !it.isWhitespace() }?.takeIf { it.length <= MAX_TRIGGER }.orEmpty()

    fun backspace() {
        val e = editor() ?: return
        var plain = false
        e.batch {
            val u = undo
            clearMemory()
            when {
                e.hasSelection() -> {
                    endWord(e)
                    e.deleteSelection()
                }
                u != null && e.before(u.inserted.length) == u.inserted -> {
                    e.delete(u.inserted.length)
                    e.commit(u.original)
                    u.original.trimEnd().trimEnd(*CLOSERS.joinToString("").toCharArray()).let { rejected = it; if (it.isNotEmpty()) remember(null, it) }
                }
                word.isNotEmpty() -> {
                    word.setLength(lastCharacterStart(word.toString()))
                    if (word.isEmpty()) { e.compose(""); e.finishComposing() } else e.compose(word.toString())
                }
                else -> {
                    val before = e.before(32)
                    if (before.isNotEmpty()) e.delete(before.length - lastCharacterStart(before)) else e.delete(1)
                    plain = true
                }
            }
        }
        if (plain) resume(e)
        autoShift()
    }

    fun deleteWord() {
        val e = editor() ?: return
        e.batch {
            clearMemory()
            if (e.hasSelection()) {
                e.deleteSelection()
            } else {
                endWord(e)
                val before = e.before(80)
                val spaces = before.takeLastWhile { it.isWhitespace() }.length
                val rest = before.dropLast(spaces)
                val wordPart = rest.takeLastWhile { it.isLetterOrDigit() || it == '\'' }.length
                val size = if (wordPart > 0) wordPart else if (rest.isEmpty()) 0 else rest.length - lastCharacterStart(rest)
                if (spaces + size > 0) e.delete(spaces + size)
            }
        }
        autoShift()
    }

    fun newline() {
        val e = editor() ?: return
        e.batch { if (!expandShortcut(e, "\n")) finishWord(e, "\n") }
        autoShift()
    }

    /** Called before an editor action such as Send, so the last word gets corrected too. */
    fun finishForAction() {
        val e = editor() ?: return
        e.batch { if (!expandShortcut(e, "") && word.isNotEmpty()) finishWord(e, "") }
    }

    /** Settles the current word as typed before typing goes somewhere else. */
    fun finishForCapture() {
        editor()?.let(::endWord)
        clearMemory()
    }

    fun moveCursor(by: Int) {
        val e = editor() ?: return
        endWord(e)
        clearMemory()
        e.moveCursor(by)
        autoShift()
    }

    fun tapShift() {
        val time = now()
        shift = when {
            shift == Shift.LOCK -> Shift.OFF
            lastShiftAt != Long.MIN_VALUE && time - lastShiftAt < DOUBLE_TAP_MS -> Shift.LOCK
            shift == Shift.ON -> Shift.OFF
            else -> Shift.ON
        }
        lastShiftAt = time
    }

    fun lockShift() { shift = Shift.LOCK }

    /** The app moved the cursor or changed the text itself. */
    fun cursorMoved() {
        val e = editor() ?: return
        if (word.isNotEmpty() && (e.hasSelection() || !e.before(word.length).contentEquals(word))) {
            e.finishComposing()
            word.setLength(0)
            clearMemory()
        }
        if (word.isEmpty()) autoShift()
    }

    /** True in an empty field, on a new line, or after a finished sentence. */
    fun atSentenceStart(): Boolean {
        val before = editor()?.before(word.length + 40)?.dropLast(word.length)?.trimEnd(' ') ?: return false
        return before.isEmpty() || before.last() in ".!?\n"
    }

    /** The word before the one being typed, or null at the start of a sentence. */
    fun previousWord(): String? = editor()?.let(::previousWord)

    private fun previousWord(e: Editor): String? {
        val before = e.before(80).dropLast(word.length)
        val trimmed = before.trimEnd(' ')
        if (trimmed.length == before.length && trimmed.isNotEmpty()) return null
        return trimmed.takeLastWhile { it.isLetter() || it == '\'' }.ifEmpty { null }
    }

    private fun autoShift() {
        if (shift == Shift.LOCK) return
        shift = if (prefs.autoCapitals && policy.capitalises && word.isEmpty() && editor()?.capsNeeded() == true) Shift.ON else Shift.OFF
    }

    companion object {
        const val MAX_TRIGGER = 24
        private const val DOUBLE_SPACE_MS = 700
        private const val DOUBLE_TAP_MS = 350
        private val CLOSERS = setOf(".", ",", "!", "?", ";", ":")

        /** Where the last user-visible character starts, so an emoji goes in one press. */
        fun lastCharacterStart(s: String): Int {
            if (s.isEmpty()) return 0
            var start = BreakIterator.getCharacterInstance().run { setText(s); last(); previous() }.coerceAtLeast(0)
            // Older break rules split joined emoji, skin tones and flags; put them back together.
            while (start > 0) {
                val cp = s.codePointAt(start)
                val before = s.codePointBefore(start)
                val joins = before == 0x200D || cp == 0x200D || cp in 0x1F3FB..0x1F3FF || cp == 0xFE0F
                val flag = cp in 0x1F1E6..0x1F1FF && before in 0x1F1E6..0x1F1FF && s.codePointCount(start, s.length) == 1 && leadingFlags(s, start) % 2 == 1
                if (!joins && !flag) break
                start -= Character.charCount(before)
            }
            return start
        }

        private fun leadingFlags(s: String, end: Int): Int {
            var i = end
            var n = 0
            while (i > 0 && s.codePointBefore(i) in 0x1F1E6..0x1F1FF) { n++; i -= 2 }
            return n
        }
    }
}

/** A text box that lives inside the keyboard, used for notes and search. */
class LocalEditor(initial: String = "", private val capitals: Boolean = true, private val onChange: (String) -> Unit = {}) : Editor {
    private val sb = StringBuilder(initial)
    var cursor = sb.length
        private set
    private var composing = -1
    val text: String get() = sb.toString()

    fun placeCursor(at: Int) { cursor = at.coerceIn(0, sb.length); composing = -1 }
    override fun before(count: Int) = sb.substring((cursor - count).coerceAtLeast(0), cursor)
    override fun after(count: Int) = sb.substring(cursor, (cursor + count).coerceAtMost(sb.length))
    override fun hasSelection() = false
    override fun compose(text: String) {
        val start = if (composing >= 0) composing else cursor
        sb.replace(start, cursor, text)
        composing = start
        cursor = start + text.length
        onChange(this.text)
    }
    override fun recompose(count: Int): Boolean { composing = cursor - count; return true }
    override fun finishComposing() { composing = -1 }
    override fun commit(text: String) { compose(text); composing = -1 }
    override fun delete(count: Int) {
        val n = count.coerceAtMost(cursor)
        sb.delete(cursor - n, cursor)
        cursor -= n
        composing = -1
        onChange(text)
    }
    override fun deleteSelection() = Unit
    override fun capsNeeded(): Boolean {
        val t = before(40).trimEnd(' ')
        return capitals && (t.isEmpty() || t.last() == '\n' || t.last() in ".!?" && before(1) == " ")
    }
    override fun moveCursor(by: Int) = placeCursor(cursor + by)
    override fun batch(block: () -> Unit) = block()
}
