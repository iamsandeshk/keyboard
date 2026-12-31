package com.sandesh.glowkeys

import com.sandesh.glowkeys.core.Dictionary
import com.sandesh.glowkeys.core.Editor
import com.sandesh.glowkeys.core.FieldPolicy
import com.sandesh.glowkeys.core.LearnedWords
import com.sandesh.glowkeys.core.LocalEditor
import com.sandesh.glowkeys.core.Shift
import com.sandesh.glowkeys.core.Suggester
import com.sandesh.glowkeys.core.TypingEngine
import com.sandesh.glowkeys.core.TypingPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TypingTest {
    private companion object {
        val dictionary by lazy {
            val dir = File("src/main/assets/dict")
            Dictionary.read(File(dir, "en_words.txt").bufferedReader(), File(dir, "en_next.txt").bufferedReader())
        }
    }

    /** Behaves like Compose text fields: nothing written in a batch can be read until the batch ends. */
    private class HoldingEditor(private val inner: LocalEditor) : Editor by inner {
        private var held: ArrayList<() -> Unit>? = null
        private fun write(act: () -> Unit) { held?.add(act) ?: act() }
        override fun compose(text: String) = write { inner.compose(text) }
        override fun recompose(count: Int): Boolean { write { inner.recompose(count) }; return true }
        override fun finishComposing() = write { inner.finishComposing() }
        override fun commit(text: String) = write { inner.commit(text) }
        override fun delete(count: Int) = write { inner.delete(count) }
        override fun batch(block: () -> Unit) {
            val list = ArrayList<() -> Unit>()
            held = list
            block()
            held = null
            list.forEach { it() }
        }
    }

    private class Bench(policy: FieldPolicy = FieldPolicy(), prefs: TypingPrefs = TypingPrefs(), start: String = "", holding: Boolean = false) {
        val editor = LocalEditor(start)
        val target: Editor = if (holding) HoldingEditor(editor) else editor
        var time = 0L
        val learned = ArrayList<Pair<String?, String>>()
        val suggester = Suggester(dictionary)
        val engine = TypingEngine({ target }, { suggester }, { mapOf(";mail" to "me@example.com", ";omw" to "On my way!")[it] }, { p, w -> learned += p to w }, { time })

        init { engine.prefs = prefs; engine.start(policy) }

        fun type(s: String): Bench {
            for (c in s) { time += 1000; if (c == '⌫') engine.backspace() else if (c == '\n') engine.newline() else engine.type(c.toString()) }
            return this
        }
        val text get() = editor.text
    }

    @Test fun plainTyping() = assertEquals("Hello world. This is good", Bench().type("hello world. this is good").text)

    @Test fun correctsCommonSlips() {
        mapOf(
            "teh " to "The ", "helo " to "Hello ", "i dont know " to "I don't know ", "recieve " to "Receive ", "im here " to "I'm here ", "wprld " to "World ",
            "becuase " to "Because ", "tommorow " to "Tomorrow ", "definately " to "Definitely ", "thsi is " to "This is ",
        ).forEach { (typed, want) -> assertEquals(typed, want, Bench().type(typed).text) }
    }

    @Test fun leavesGoodAndUnknownWordsAlone() {
        listOf("The quick brown fox ", "Bengaluru ", "Xqzvkj ", "OK ", "Whatsapp ", "Its ").forEach { assertEquals(it, Bench().type(it.lowercase()).text.let { t -> if (it == "OK ") t.uppercase() else t }) }
    }

    @Test fun deleteUndoesACorrectionAndItStaysUndone() {
        val b = Bench().type("teh ⌫")
        assertEquals("Teh ", b.text)
        assertEquals("Teh ", b.type("⌫ ").text)
    }

    @Test fun autocorrectCanBeTurnedOff() = assertEquals("Teh ", Bench(prefs = TypingPrefs(autocorrect = false)).type("teh ").text)

    @Test fun shortcutsExpandAndUndo() {
        assertEquals("Write to me@example.com ", Bench().type("write to ;mail ").text)
        assertEquals("On my way!\n", Bench().type(";omw\n").text)
        assertEquals(";mail ", Bench().type(";mail ⌫").text)
        assertEquals("a;mail ", Bench(FieldPolicy(corrects = false, capitalises = false)).type("a;mail ").text)
        assertEquals(";mail ", Bench(prefs = TypingPrefs(shortcuts = false)).type(";mail ").text)
    }

    @Test fun sentenceCapitalsAndShift() {
        val b = Bench()
        assertEquals(Shift.ON, b.engine.shift)
        b.type("a")
        assertEquals(Shift.OFF, b.engine.shift)
        b.engine.tapShift(); b.time += 100; b.engine.tapShift()
        assertEquals(Shift.LOCK, b.engine.shift)
        assertEquals("ABC", b.type("bc").text)
        b.engine.tapShift()
        assertEquals("ABCd", b.type("d").text)
    }

    @Test fun doubleSpaceMakesAFullStop() {
        val b = Bench().type("hello ")
        b.time += 200
        b.engine.type(" ")
        assertEquals("Hello. ", b.text)
        assertEquals("slow spaces stay", "Hello  ", Bench().type("hello  ").text)
    }

    @Test fun pickedWordsGetASpaceThatPunctuationTakesBack() {
        val b = Bench().type("hel")
        b.engine.pick("Hello")
        assertEquals("Hello ", b.text)
        assertEquals("Hello, ", b.type(",").text)
    }

    @Test fun deletingBackIntoAWordResumesIt() {
        val b = Bench().type("hello ⌫")
        assertEquals("Hello", b.engine.currentWord)
        assertEquals("Help", b.type("⌫⌫p").text)
    }

    @Test fun deletesWholeEmojiAndWords() {
        listOf("👍", "👍🏽", "👨‍👩‍👧", "🇮🇳", "❤️").forEach { assertEquals(it, "a", Bench(start = "a$it").type("⌫").text) }
        assertEquals("one flag at a time", "🇮🇳", Bench(start = "🇮🇳🇯🇵").type("⌫").text)
        val b = Bench(start = "one two  ")
        b.engine.deleteWord()
        assertEquals("one ", b.text)
        b.engine.deleteWord(); b.engine.deleteWord()
        assertEquals("", b.text)
    }

    @Test fun editingInTheMiddleOfAWordTouchesNothingElse() {
        val b = Bench(start = "helo there")
        b.editor.placeCursor(3)
        assertEquals("hello there", b.type("l").text)
    }

    @Test fun privateFieldsLearnAndExpandNothing() {
        val b = Bench(FieldPolicy(isPrivate = true, composes = false, corrects = false, capitalises = false)).type("teh ;mail 2+2=")
        assertEquals("teh ;mail 2+2=", b.text)
        assertTrue(b.learned.isEmpty())
        assertNull(b.engine.inlineAnswer)
    }

    @Test fun learnsWordsWithTheirContext() = assertEquals(listOf(null to "Good", "Good" to "morning"), Bench().type("good morning ").learned)

    @Test fun inlineSum() {
        val b = Bench().type("12*4=")
        assertEquals("48", b.engine.inlineAnswer)
        b.engine.insert("48")
        assertEquals("12*4=48", b.text)
        assertNull(b.engine.inlineAnswer)
    }

    @Test fun appsThatHoldBackBatchesGetTheSameText() {
        listOf("teh cat ", "teh ⌫", "hello ⌫⌫⌫p ", "write to ;mail ⌫", ";omw\n", "one two⌫⌫⌫⌫⌫x ", "12*4=", "i dont. ok", "abc1⌫⌫d ").forEach { keys ->
            val plain = Bench().type(keys)
            val held = Bench(holding = true).type(keys)
            assertEquals(keys, plain.text, held.text)
            assertEquals(keys, plain.engine.currentWord, held.engine.currentWord)
            assertEquals(keys, plain.engine.inlineAnswer, held.engine.inlineAnswer)
        }
    }

    @Test fun knowsWhereSentencesStart() {
        listOf("" to true, "Hi. " to true, "Hi\n" to true, "12*4" to false, "hi, " to false).forEach { (t, want) -> assertEquals(t, want, Bench(start = t).engine.atSentenceStart()) }
    }

    @Test fun suggestions() {
        val s = Suggester(dictionary)
        assertTrue(s.forWord("hel", null).words.any { it in setOf("help", "hello") })
        assertEquals("the typed word stays reachable", "helo", s.forWord("helo", null).words.first())
        assertEquals("HELLO", s.forWord("HELO", null).correction)
        assertTrue(s.nextWords("thank").contains("you"))
        assertTrue(s.nextWords("zzzz").isEmpty())
        assertFalse(s.forWord("shi", null).words.any { it.startsWith("shit") })
        assertFalse("xxx" in s.forWord("x", null).words)
        assertNull("rude words are never corrected", s.forWord("shit", null).correction)
    }

    @Test fun learnedWordsAreSuggestedAndNotCorrected() {
        val mine = object : LearnedWords {
            override fun count(word: String) = if (word == "sandeshk") 5 else 0
            override fun completions(prefix: String) = if ("sandeshk".startsWith(prefix)) listOf("sandeshk" to 5) else emptyList()
            override fun after(word: String) = if (word == "hi") listOf("sandeshk" to 3) else emptyList()
        }
        val s = Suggester(dictionary, mine)
        assertTrue("sandeshk" in s.forWord("sande", null).words)
        assertNull(s.forWord("sandeshk", null).correction)
        assertEquals("sandeshk", s.nextWords("hi").first())
    }

    /** Guards the scan against becoming slow; phones are slower than this machine, so the bar is low. */
    @Test fun lookupIsQuick() {
        val s = Suggester(dictionary)
        val words = listOf("teh", "definately", "recieve", "a", "beautifull", "wprld", "tommorow", "hel")
        repeat(30) { words.forEach { s.forWord(it, "the") } }
        val start = System.nanoTime()
        repeat(20) { words.forEach { s.forWord(it, "the") } }
        val ms = (System.nanoTime() - start) / 1e6 / (20 * words.size)
        println("LOOKUP_MS=%.2f".format(ms))
        assertTrue("$ms ms per lookup", ms < 40)
    }
}
