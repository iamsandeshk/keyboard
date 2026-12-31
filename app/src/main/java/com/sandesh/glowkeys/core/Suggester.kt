package com.sandesh.glowkeys.core

/** What the user has taught the keyboard. Implementations must hold nothing when learning is off. */
interface LearnedWords {
    fun count(word: String): Int
    fun completions(prefix: String): List<Pair<String, Int>>
    fun after(word: String): List<Pair<String, Int>>
}

object NothingLearned : LearnedWords {
    override fun count(word: String) = 0
    override fun completions(prefix: String) = emptyList<Pair<String, Int>>()
    override fun after(word: String) = emptyList<Pair<String, Int>>()
}

/** [words] in display order. [correction] is what a space will replace the typed word with, if anything. */
data class Suggestions(val words: List<String>, val correction: String? = null)

class Suggester(private val dictionary: Dictionary, var learned: LearnedWords = NothingLearned) {
    /** Suggestions for a half-typed [typed] word following [previous]. */
    fun forWord(typed: String, previous: String?, limit: Int = 3): Suggestions {
        val key = typed.lowercase()
        if (key.isEmpty()) return Suggestions(nextWords(previous, limit).map { it })
        if (key.any { !it.isLetter() && it != '\'' }) return Suggestions(listOf(typed))
        val follows = previous?.lowercase()?.let { p -> (learned.after(p).map { it.first } + dictionary.nextWords(p)) }.orEmpty()
        val scores = HashMap<String, Int>()
        fun offer(word: String, score: Int) {
            val context = if (word in follows) CONTEXT else 0
            val total = score + context
            if ((scores[word] ?: Int.MIN_VALUE) < total) scores[word] = total
        }
        dictionary.complete(key, 12).forEach { offer(it.word, it.rank - (it.word.length - key.length).coerceAtMost(6) * 3 - 12) }
        learned.completions(key).forEach { (w, n) -> offer(w, 150 + n.coerceAtMost(20) * 4) }
        val budget = when {
            key.length <= 2 -> Dictionary.APOSTROPHE
            key.length <= 4 -> 11
            else -> 18
        }
        val near = dictionary.near(key, budget)
        near.forEach { offer(it.word, it.rank - it.cost * COST) }

        val known = key in dictionary || learned.count(key) >= LEARNED_AFTER
        val correction = if (known) null else bestCorrection(key, near, follows)
        val ranked = scores.entries.filter { it.key != key && !Offensive.hides(it.key, key) }.sortedByDescending { it.value }.map { it.key }.toMutableList()
        correction?.let { ranked.remove(it) }
        // The typed word always stays reachable, on the left; the likely word sits in the middle.
        val out = if (correction != null) listOf(typed, matchCase(correction, typed)) + ranked.map { matchCase(it, typed) }
        else listOfNotNull(ranked.getOrNull(0)?.let { matchCase(it, typed) }, typed) + ranked.drop(1).map { matchCase(it, typed) }
        return Suggestions(out.distinct().take(limit), correction?.let { matchCase(it, typed) })
    }

    /** Only corrects when one candidate is clearly the right one. */
    private fun bestCorrection(key: String, near: List<Dictionary.Candidate>, follows: List<String>): String? {
        if (key == "i") return "I"
        val ranked = near.asSequence()
            .filter { it.word != key && !Offensive.hides(it.word, key) }
            .map { it to it.rank - it.cost * COST + if (it.word in follows) CONTEXT else 0 }
            .sortedByDescending { it.second }.take(2).toList()
        val (best, score) = ranked.firstOrNull() ?: return null
        if (key.length < 3 && best.cost > Dictionary.APOSTROPHE) return null
        if (score < 40) return null
        return best.word
    }

    fun nextWords(previous: String?, limit: Int = 3): List<String> {
        if (previous == null) return STARTERS.take(limit)
        val p = previous.lowercase()
        return (learned.after(p).filter { it.second >= 2 }.map { it.first } + dictionary.nextWords(p))
            .distinct().filter { !Offensive.hides(it, "") }.take(limit).map { proper(it) }
    }

    fun isKnown(word: String) = word.lowercase().let { it in dictionary || learned.count(it) >= LEARNED_AFTER }

    companion object {
        const val LEARNED_AFTER = 2
        private const val CONTEXT = 28
        private const val COST = 7
        private val STARTERS = listOf("I", "The", "Hello")

        private fun proper(w: String) = if (w == "i" || w.startsWith("i'")) "I" + w.drop(1) else w

        /** Gives [word] the capitals of [typed]: `HELO` becomes `HELLO`, `Helo` becomes `Hello`. */
        fun matchCase(word: String, typed: String): String {
            val letters = typed.filter { it.isLetter() }
            return when {
                letters.length > 1 && letters.all { it.isUpperCase() } -> word.uppercase()
                letters.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.uppercase() }
                else -> proper(word)
            }
        }
    }
}

/** Words the keyboard will not volunteer. Typing them yourself is never blocked or corrected. */
internal object Offensive {
    private val stems = listOf("fuck", "shit", "cunt", "nigg", "fagg", "whore", "slut", "rapist", "porn", "bitch", "asshole", "retard", "xxx")
    fun hides(word: String, typed: String) = word != typed && stems.any { word.startsWith(it) || word.contains(it) && it.length > 4 }
}
