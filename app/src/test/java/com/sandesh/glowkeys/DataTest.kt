package com.sandesh.glowkeys

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.sandesh.glowkeys.core.ActionKind
import com.sandesh.glowkeys.core.Sensitive
import com.sandesh.glowkeys.core.TextActions
import com.sandesh.glowkeys.data.ClipStore
import com.sandesh.glowkeys.data.JsonFile
import com.sandesh.glowkeys.data.LearnedStore
import com.sandesh.glowkeys.data.NoteStore
import com.sandesh.glowkeys.data.Shortcut
import com.sandesh.glowkeys.data.ShortcutStore
import com.sandesh.glowkeys.ime.Field
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.FieldKind
import com.sandesh.glowkeys.render.KeyIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataTest {
    @get:Rule val folder = TemporaryFolder()

    private val direct = object : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() = Unit
        override fun shutdownNow() = emptyList<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    private fun file(name: String) = JsonFile(java.io.File(folder.root, name), direct)

    @Test fun clipsPinExpireAndSurviveARestart() {
        var t = 1_000_000L
        val clips = ClipStore(file("c")) { t }
        assertTrue(clips.add("first", false))
        t += 1000
        clips.add("second", false)
        clips.add("second", false)
        assertEquals(listOf("second", "first"), clips.clips.map { it.text })
        clips.togglePin(clips.clips.last().id)
        t += 61 * 60_000
        clips.expire(60)
        assertEquals(listOf("first"), clips.clips.map { it.text })
        assertEquals(listOf("first"), ClipStore(file("c")).clips.map { it.text })
    }

    @Test fun sensitiveClipsAreRefused() {
        val clips = ClipStore(file("c"))
        assertFalse(clips.add("anything", sensitive = true))
        listOf("482913", "4111 1111 1111 1111", "Your OTP is 3321", " ").forEach { assertFalse(it, clips.add(it, false)) }
        assertTrue(clips.clips.isEmpty())
        listOf("Meet at 5", "+91 98765 43210", "2026").forEach { assertEquals(it, it == "2026", Sensitive.looksSecret(it)) }
    }

    @Test fun notesAndShortcuts() {
        var t = 5L
        val notes = NoteStore(file("n")) { t++ }
        notes.save(null, "milk"); notes.save(null, "eggs")
        val milk = notes.notes.first { it.text == "milk" }
        notes.save(milk.id, "milk and bread")
        assertEquals(listOf("milk and bread", "eggs"), NoteStore(file("n")).notes.map { it.text })
        notes.save(milk.id, " ")
        assertEquals(listOf("eggs"), notes.notes.map { it.text })

        val s = ShortcutStore(file("s"))
        s.put(null, Shortcut(";mail", "me@example.com"))
        s.put(";mail", Shortcut(";m2", "you@example.com"))
        assertNull(s.expand(";mail"))
        assertEquals("you@example.com", ShortcutStore(file("s")).expand(";m2"))
        assertFalse(s.expand(";date")!!.contains("{"))
        assertEquals(null, ShortcutStore.problem(";a", "x"))
        assertTrue(ShortcutStore.problem("a b", "x") != null && ShortcutStore.problem("to", "x") != null)
    }

    @Test fun learnedWordsPersistAndErase() {
        val l = LearnedStore(file("l"))
        repeat(2) { l.record("hi", "Sandeshk") }
        l.record(null, "abc123")
        l.flush()
        val again = LearnedStore(file("l"))
        assertEquals(2, again.count("sandeshk"))
        assertEquals(listOf("sandeshk" to 2), again.after("hi"))
        assertEquals(1, again.size)
        again.erase()
        assertEquals(0, LearnedStore(file("l")).size)
    }

    @Test fun actionChips() {
        fun kinds(s: String) = TextActions.find(s).map { it.kind }
        assertEquals(listOf(ActionKind.EMAIL), kinds("write to asha@example.co.in please"))
        assertEquals("https://example.com/a", TextActions.find("see www.example.com/a.").single().value.replace("www.", ""))
        assertEquals("+919876543210", TextActions.find("+91 98765 43210").single().value)
        assertEquals(listOf(ActionKind.ADDRESS), kinds("12, 4th Cross, Jayanagar, Bengaluru 560011"))
        listOf("2026-12-31 10:20", "hello there", "I ran 5 km", "31-12-2026").forEach { assertTrue(it, kinds(it).isEmpty()) }
    }

    private fun field(type: Int, options: Int = 0) = Field.of(EditorInfo().apply { inputType = type; imeOptions = options })

    @Test fun fieldTypes() {
        val text = InputType.TYPE_CLASS_TEXT
        field(text).run { assertTrue(policy.composes && policy.corrects && !policy.isPrivate); assertEquals(Board.LETTERS, board) }
        for (v in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            field(text or v).policy.run { assertTrue(isPrivate); assertFalse(composes || corrects || capitalises) }
        assertTrue(field(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).policy.isPrivate)
        field(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).policy.run { assertTrue(isPrivate && composes) }
        assertFalse(field(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS).policy.composes)
        assertEquals(FieldKind.EMAIL, field(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).kind)
        assertEquals(Board.NUMBERS, field(InputType.TYPE_CLASS_NUMBER).board)
        assertEquals(Board.PHONE, field(InputType.TYPE_CLASS_PHONE).board)
        assertEquals(KeyIcon.SEND, field(text, EditorInfo.IME_ACTION_SEND).enter)
        assertNull(field(text, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION).action)
        assertTrue(field(0).raw)
    }
}
