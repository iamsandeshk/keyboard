package com.sandesh.glowkeys.core

enum class ActionKind(val label: String) { LINK("Open"), EMAIL("Email"), PHONE("Call"), ADDRESS("Map") }

class TextAction(val kind: ActionKind, val value: String)

/** Finds things in copied text that a chip can act on. */
object TextActions {
    private val email = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9\-]+(?:\.[A-Za-z0-9\-]+)*\.[A-Za-z]{2,}""")
    private val link = Regex("""(?i)\bhttps?://[^\s<>"]+|\bwww\.[^\s<>"]+\.[^\s<>"]+""")
    private val phone = Regex("""(?<![\w.])\+?\(?\d[\d\s().\-]{6,17}\d(?!\w)""")
    private val street = Regex("""(?i)\b(?:street|st|road|rd|avenue|ave|lane|ln|cross|main|nagar|layout|colony|marg|drive|dr|boulevard|blvd|block|sector|circle|salai|palya|halli)\b""")
    private val pin = Regex("""\b\d{3}\s?\d{3}\b|\b\d{5}(?:-\d{4})?\b""")

    fun find(text: String): List<TextAction> {
        if (text.length > 2000) return emptyList()
        val found = ArrayList<TextAction>()
        email.find(text)?.let { found += TextAction(ActionKind.EMAIL, it.value) }
        link.find(text)?.let { m ->
            val url = m.value.trimEnd('.', ',', ')', ';', '!', '?')
            found += TextAction(ActionKind.LINK, if (url.startsWith("http", true)) url else "https://$url")
        }
        phone.findAll(text).map { it.value }.firstOrNull { v ->
            val digits = v.count { it.isDigit() }
            digits in 8..15 && !Regex("""\d{4}-\d{1,2}-\d{1,2}.*|\d{1,2}[.\-]\d{1,2}[.\-]\d{4}.*""").matches(v)
        }?.let { found += TextAction(ActionKind.PHONE, it.filter { c -> c.isDigit() || c == '+' }) }
        // An address needs a street word and either a house number or a postcode.
        if (text.length in 10..250 && street.containsMatchIn(text) && (pin.containsMatchIn(text) || Regex("""\d+[,\s/]""").containsMatchIn(text)) && found.none { it.kind == ActionKind.LINK })
            found += TextAction(ActionKind.ADDRESS, text.replace(Regex("""\s+"""), " ").trim())
        return found
    }
}

/** Decides what must never reach the clipboard shelf, even when an app forgot to mark it. */
object Sensitive {
    fun looksSecret(text: String): Boolean {
        val t = text.trim()
        val compact = t.filter { it != ' ' && it != '-' }
        if (compact.isNotEmpty() && compact.all { it.isDigit() }) {
            if (compact.length in 4..8) return true
            if (compact.length in 13..19 && luhn(compact)) return true
        }
        return Regex("""(?i)\b(?:otp|one[- ]time|verification code|passcode|cvv)\b""").containsMatchIn(t) && Regex("""\b\d{3,8}\b""").containsMatchIn(t)
    }

    private fun luhn(digits: String): Boolean {
        val sum = digits.reversed().mapIndexed { i, c ->
            val d = c - '0'
            if (i % 2 == 0) d else (d * 2).let { if (it > 9) it - 9 else it }
        }.sum()
        return sum % 10 == 0
    }
}
