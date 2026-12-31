package com.sandesh.glowkeys.data

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sandesh.glowkeys.core.Calculator
import com.sandesh.glowkeys.core.Dictionary
import com.sandesh.glowkeys.core.LearnedWords
import com.sandesh.glowkeys.core.Sensitive
import com.sandesh.glowkeys.core.Suggester
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class Clip(val id: Long, val text: String, val at: Long, val pinned: Boolean)
data class Note(val id: Long, val text: String, val at: Long)
data class Shortcut(val trigger: String, val text: String)

/** One private JSON file. Writes happen in order on a background thread. */
class JsonFile(file: File, private val io: ExecutorService) {
    private val atomic = AtomicFile(file)

    fun read(): JSONObject = try {
        JSONObject(String(atomic.readFully(), Charsets.UTF_8))
    } catch (_: IOException) {
        JSONObject()
    } catch (_: JSONException) {
        JSONObject()
    }

    fun write(json: JSONObject) {
        val bytes = json.toString().toByteArray()
        io.execute {
            val out = try { atomic.startWrite() } catch (_: IOException) { return@execute }
            try {
                out.write(bytes)
                atomic.finishWrite(out)
            } catch (_: IOException) {
                atomic.failWrite(out)
            }
        }
    }

    fun delete() = io.execute { atomic.delete() }
}

private fun <T> JSONObject.list(name: String, read: (JSONObject) -> T): List<T> =
    optJSONArray(name)?.let { a -> List(a.length()) { read(a.getJSONObject(it)) } }.orEmpty()

private fun <T> List<T>.json(write: JSONObject.(T) -> Unit) = JSONArray().also { a -> forEach { a.put(JSONObject().apply { write(it) }) } }

class ClipStore(private val file: JsonFile, private val now: () -> Long = System::currentTimeMillis) {
    var clips by mutableStateOf(file.read().list("clips") { Clip(it.getLong("id"), it.getString("text"), it.getLong("at"), it.getBoolean("pinned")) })
        private set

    /** Returns false when [text] was refused. */
    fun add(text: String, sensitive: Boolean): Boolean {
        if (text.isBlank() || text.length > MAX_CHARS || sensitive || Sensitive.looksSecret(text)) return false
        val old = clips.find { it.text == text }
        val t = now()
        save((listOf(Clip(old?.id ?: nextId(clips.maxOfOrNull { it.id }, t), text, t, old?.pinned ?: false)) + clips.filter { it.text != text }))
        return true
    }

    fun togglePin(id: Long) = save(clips.map { if (it.id == id) it.copy(pinned = !it.pinned, at = now()) else it })
    fun remove(id: Long) = save(clips.filter { it.id != id })
    fun clearUnpinned() = save(clips.filter { it.pinned })
    fun clear() { clips = emptyList(); file.delete() }

    /** Drops unpinned clips older than [minutes]. */
    fun expire(minutes: Int) {
        val limit = now() - minutes * 60_000L
        if (clips.any { !it.pinned && it.at < limit }) save(clips.filter { it.pinned || it.at >= limit })
    }

    private fun save(list: List<Clip>) {
        val (pinned, loose) = list.sortedByDescending { it.at }.partition { it.pinned }
        clips = pinned + loose.take(MAX_LOOSE)
        file.write(JSONObject().put("clips", clips.json { put("id", it.id).put("text", it.text).put("at", it.at).put("pinned", it.pinned) }))
    }

    private companion object { const val MAX_CHARS = 20_000; const val MAX_LOOSE = 40 }
}

private fun nextId(last: Long?, now: Long) = maxOf((last ?: 0) + 1, now)

class NoteStore(private val file: JsonFile, private val now: () -> Long = System::currentTimeMillis) {
    var notes by mutableStateOf(file.read().list("notes") { Note(it.getLong("id"), it.getString("text"), it.getLong("at")) })
        private set

    fun save(id: Long?, text: String) {
        val t = now()
        val rest = notes.filter { it.id != id }
        update(if (text.isBlank()) rest else listOf(Note(id ?: nextId(notes.maxOfOrNull { it.id }, t), text.trim(), t)) + rest)
    }

    fun remove(id: Long) = update(notes.filter { it.id != id })

    private fun update(list: List<Note>) {
        notes = list.sortedByDescending { it.at }
        file.write(JSONObject().put("notes", notes.json { put("id", it.id).put("text", it.text).put("at", it.at) }))
    }
}

class ShortcutStore(private val file: JsonFile, private val now: () -> Long = System::currentTimeMillis) {
    var shortcuts by mutableStateOf(file.read().let { j ->
        if (j.has("shortcuts")) j.list("shortcuts") { Shortcut(it.getString("trigger"), it.getString("text")) } else STARTERS
    })
        private set

    fun put(old: String?, item: Shortcut) = save(shortcuts.filter { it.trigger != old && it.trigger != item.trigger } + item)
    fun remove(trigger: String) = save(shortcuts.filter { it.trigger != trigger })

    /** The replacement for an exact [trigger], with dates and times filled in. */
    fun expand(trigger: String): String? = shortcuts.find { it.trigger == trigger }?.let { fill(it.text) }
    fun startingWith(prefix: String): Shortcut? = if (prefix.length < 2) null else shortcuts.find { it.trigger.startsWith(prefix) }

    fun fill(text: String): String {
        val d = Date(now())
        return text.replace("{date}", DateFormat.getDateInstance(DateFormat.MEDIUM).format(d)).replace("{time}", DateFormat.getTimeInstance(DateFormat.SHORT).format(d))
    }

    private fun save(list: List<Shortcut>) {
        shortcuts = list.sortedBy { it.trigger }
        file.write(JSONObject().put("shortcuts", shortcuts.json { put("trigger", it.trigger).put("text", it.text) }))
    }

    companion object {
        private val STARTERS = listOf(Shortcut(";date", "{date}"), Shortcut(";omw", "On my way!"), Shortcut(";time", "{time}"))
        fun problem(trigger: String, text: String): String? = when {
            trigger.length < 2 -> "Use at least 2 characters"
            trigger.any { it.isWhitespace() } -> "A shortcut can't contain spaces"
            trigger.length > 24 -> "Use at most 24 characters"
            trigger.all { it.isLetter() } && trigger.length < 3 -> "Start short ones with a symbol, such as ;$trigger"
            text.isBlank() -> "Add the text to insert"
            else -> null
        }
    }
}

class RateStore(private val file: JsonFile) {
    /** Rupees for one unit of each currency. Empty until the user types a rate. */
    var rates by mutableStateOf(file.read().let { j -> j.keys().asSequence().mapNotNull { k -> j.getString(k).toBigDecimalOrNull()?.let { k to it } }.toMap() })
        private set

    fun set(code: String, rate: BigDecimal?) {
        rates = if (rate == null || rate.signum() <= 0) rates - code else rates + (code to rate)
        file.write(JSONObject().also { j -> rates.forEach { (k, v) -> j.put(k, v.toPlainString()) } })
    }

    fun shown(code: String) = rates[code]?.let(Calculator::format).orEmpty()
}

/** Words and word pairs the user types. Read from the suggestion thread, written from the main one. */
class LearnedStore(private val file: JsonFile) : LearnedWords {
    private val words = HashMap<String, Int>()
    private val pairs = HashMap<String, HashMap<String, Int>>()
    private var unsaved = 0

    init {
        val j = file.read()
        j.optJSONObject("words")?.let { w -> w.keys().forEach { words[it] = w.getInt(it) } }
        j.optJSONObject("pairs")?.let { p -> p.keys().forEach { a -> pairs[a] = HashMap<String, Int>().also { m -> p.getJSONObject(a).let { o -> o.keys().forEach { b -> m[b] = o.getInt(b) } } } } }
    }

    val size: Int @Synchronized get() = words.size

    @Synchronized fun record(previous: String?, word: String) {
        val w = word.lowercase()
        if (w.length > Dictionary.MAX_WORD || w.any { !it.isLetter() && it != '\'' }) return
        words.merge(w, 1, Int::plus)
        if (previous != null) pairs.getOrPut(previous.lowercase()) { HashMap() }.merge(w, 1, Int::plus)
        if (words.size > MAX_WORDS) words.entries.sortedBy { it.value }.take(MAX_WORDS / 10).forEach { words.remove(it.key) }
        if (pairs.size > MAX_WORDS) pairs.entries.sortedBy { it.value.values.sum() }.take(MAX_WORDS / 10).forEach { pairs.remove(it.key) }
        if (++unsaved >= 25) flush()
    }

    @Synchronized fun flush() {
        if (unsaved == 0) return
        unsaved = 0
        file.write(JSONObject().put("words", JSONObject(words as Map<*, *>)).put("pairs", JSONObject().also { o -> pairs.forEach { (a, m) -> o.put(a, JSONObject(m as Map<*, *>)) } }))
    }

    @Synchronized fun erase() { words.clear(); pairs.clear(); unsaved = 0; file.delete() }
    @Synchronized override fun count(word: String) = words[word] ?: 0
    @Synchronized override fun completions(prefix: String) =
        words.entries.filter { it.value >= Suggester.LEARNED_AFTER && it.key.startsWith(prefix) }.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    @Synchronized override fun after(word: String) = pairs[word]?.entries?.sortedByDescending { it.value }?.take(5)?.map { it.key to it.value }.orEmpty()

    private companion object { const val MAX_WORDS = 5000 }
}

/** The single set of data shared by the keyboard and the app screens. */
class Stores private constructor(context: Context) {
    private val io = Executors.newSingleThreadExecutor()
    private val dir = File(context.filesDir, "data").apply { mkdirs() }
    private fun file(name: String) = JsonFile(File(dir, "$name.json"), io)

    val settings = Settings(context)
    val clips = ClipStore(file("clips"))
    val notes = NoteStore(file("notes"))
    val shortcuts = ShortcutStore(file("shortcuts"))
    val rates = RateStore(file("rates"))
    val learned = LearnedStore(file("learned"))

    companion object {
        @Volatile private var instance: Stores? = null
        fun get(context: Context): Stores = instance ?: synchronized(this) { instance ?: Stores(context.applicationContext).also { instance = it } }
    }
}
