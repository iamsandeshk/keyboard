package com.sandesh.glowkeys.core

import java.io.BufferedReader

/** Sorted word list with a 0..255 log-frequency rank for each word, and likely next words. */
class Dictionary(private val words: Array<String>, private val ranks: ByteArray, private val next: Map<String, String>) {
    /** Letters each word shares with the one before it, so a scan can reuse work and skip whole branches. */
    private val shared = ByteArray(words.size) { i ->
        if (i == 0) 0 else words[i].commonPrefixWith(words[i - 1]).length.coerceAtMost(127).toByte()
    }

    val size get() = words.size
    fun rank(word: String): Int = words.binarySearch(word).let { if (it >= 0) ranks[it].toInt() and 0xFF else 0 }
    operator fun contains(word: String) = words.binarySearch(word) >= 0
    fun nextWords(word: String): List<String> = next[word]?.split(' ').orEmpty()

    /** The most common words starting with [prefix], best first. */
    fun complete(prefix: String, limit: Int): List<Candidate> {
        var i = words.binarySearch(prefix).let { if (it >= 0) it else -it - 1 }
        val best = ArrayList<Candidate>()
        while (i < words.size && words[i].startsWith(prefix)) {
            val rank = ranks[i].toInt() and 0xFF
            if (best.size < limit || rank > best.last().rank) {
                best += Candidate(words[i], rank, 0)
                best.sortByDescending { it.rank }
                if (best.size > limit) best.removeAt(best.lastIndex)
            }
            i++
        }
        return best
    }

    /** Every word within [maxCost] of [typed], where slips to a neighbouring key are cheap. */
    fun near(typed: String, maxCost: Int): List<Candidate> {
        if (typed.isEmpty() || typed.length > MAX_WORD) return emptyList()
        val n = typed.length
        val rows = Array(MAX_WORD + 6) { IntArray(n + 1) }
        for (j in 1..n) rows[0][j] = rows[0][j - 1] + SKIP
        val found = ArrayList<Candidate>()
        var built = 0
        var dead = Int.MAX_VALUE
        for (w in words.indices) {
            val common = shared[w].toInt()
            if (common >= dead) continue
            dead = Int.MAX_VALUE
            built = minOf(built, common)
            val word = words[w]
            if (word.length > MAX_WORD + 4) continue
            var alive = true
            while (built < word.length) {
                val i = built + 1
                val c = word[built]
                val row = rows[i]
                val up = rows[i - 1]
                val insert = if (c == '\'') APOSTROPHE else if (built > 0 && word[built - 1] == c) DOUBLE else SKIP
                row[0] = up[0] + insert
                var least = row[0]
                for (j in 1..n) {
                    val t = typed[j - 1]
                    var cost = up[j - 1] + if (t == c) 0 else if (KeyNeighbours.touching(t, c)) NEAR_KEY else WRONG_KEY
                    cost = minOf(cost, up[j] + insert)
                    cost = minOf(cost, row[j - 1] + if (j > 1 && typed[j - 2] == t) DOUBLE else SKIP)
                    if (i > 1 && j > 1 && t == word[i - 2] && typed[j - 2] == c) cost = minOf(cost, rows[i - 2][j - 2] + SWAP)
                    row[j] = cost
                    if (cost < least) least = cost
                }
                built = i
                // A swap can still rescue the row above, so both must be out of reach.
                if (least > maxCost && up.min() > maxCost) { dead = i; alive = false; break }
            }
            if (alive && rows[word.length][n] <= maxCost) found += Candidate(word, ranks[w].toInt() and 0xFF, rows[word.length][n])
        }
        return found
    }

    data class Candidate(val word: String, val rank: Int, val cost: Int)

    companion object {
        const val MAX_WORD = 24
        const val NEAR_KEY = 8
        const val WRONG_KEY = 11
        const val SKIP = 9
        const val SWAP = 6
        const val DOUBLE = 3
        const val APOSTROPHE = 2

        fun read(words: BufferedReader, next: BufferedReader): Dictionary {
            val list = ArrayList<String>(90_000)
            val ranks = ArrayList<Byte>(90_000)
            words.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) { list += line.substring(0, tab); ranks += line.substring(tab + 1).toInt().toByte() }
            }
            val follow = HashMap<String, String>(24_000)
            next.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) follow[line.substring(0, tab)] = line.substring(tab + 1)
            }
            return Dictionary(list.toTypedArray(), ranks.toByteArray(), follow)
        }
    }
}

internal object KeyNeighbours {
    private val rows = listOf("qwertyuiop" to 0f, "asdfghjkl" to .5f, "zxcvbnm" to 1.5f)
    private val near = Array(26) { BooleanArray(26) }

    init {
        val at = rows.flatMapIndexed { r, (keys, shift) -> keys.mapIndexed { i, c -> Triple(c, i + shift, r) } }
        for ((a, ax, ay) in at) for ((b, bx, by) in at) near[a - 'a'][b - 'a'] = a != b && kotlin.math.abs(ay - by) <= 1 && kotlin.math.abs(ax - bx) <= 1f
    }

    fun touching(a: Char, b: Char) = a in 'a'..'z' && b in 'a'..'z' && near[a - 'a'][b - 'a']
}
