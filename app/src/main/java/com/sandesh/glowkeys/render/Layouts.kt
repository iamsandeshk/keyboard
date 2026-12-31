package com.sandesh.glowkeys.render

import android.graphics.RectF

enum class Board { LETTERS, SYMBOLS, SYMBOLS_MORE, NUMBERS, PHONE, CALCULATOR }

/** Which characters sit beside the space bar. */
enum class FieldKind { TEXT, EMAIL, URL }

data class BoardSpec(
    val board: Board,
    val width: Int,
    val density: Float,
    val heightScale: Float = 1f,
    val landscape: Boolean = false,
    val numberRow: Boolean = false,
    val field: FieldKind = FieldKind.TEXT,
    val enter: KeyIcon = KeyIcon.ENTER,
    /** Off in password fields, where holding a key too long would slip in an accent nobody can see. */
    val accents: Boolean = true,
)

object Layouts {
    const val STRIP_DP = 46f
    private const val BOTTOM_DP = 6f

    private class Spec(
        val text: String,
        val weight: Float = 1f,
        val code: KeyCode = KeyCode.TEXT,
        val label: String? = text,
        val icon: KeyIcon? = null,
        val role: KeyRole = KeyRole.CHARACTER,
        val hint: String? = null,
        val alternates: List<String> = emptyList(),
        val description: String = NAMES[text] ?: text,
    )

    private val NAMES = mapOf(
        "," to "Comma", "." to "Full stop", "÷" to "Divide", "×" to "Multiply", "−" to "Minus", "+" to "Plus", "%" to "Percent", "=" to "Equals",
        "(" to "Open bracket", ")" to "Close bracket", "C" to "Clear", "*" to "Star", "#" to "Hash", "-" to "Hyphen", "@" to "At", "/" to "Slash",
        "?" to "Question mark", "!" to "Exclamation mark", "'" to "Apostrophe", "\"" to "Quote", ":" to "Colon", ";" to "Semicolon", "_" to "Underscore",
        "&" to "And", "₹" to "Rupee", "$" to "Dollar", "€" to "Euro", "£" to "Pound", "¥" to "Yen", "•" to "Bullet", "√" to "Square root", "|" to "Bar",
        "~" to "Tilde", "`" to "Backtick", "\\" to "Backslash", "°" to "Degree", "^" to "Caret", "✓" to "Tick",
    )

    private val ACCENTS = mapOf(
        'a' to "àáâäãåāæ", 'c' to "çćč", 'd' to "ḍð", 'e' to "èéêëēę", 'g' to "ğ", 'h' to "ḥ", 'i' to "ìíîïī", 'l' to "ḷł", 'n' to "ñńṇṅ", 'o' to "òóôöõøōœ",
        'r' to "ṛř", 's' to "ßśṣš", 't' to "ṭþ", 'u' to "ùúûüū", 'y' to "ýÿ", 'z' to "žźż", 'm' to "ṃ",
    )
    private val SYMBOL_ALTERNATES = mapOf(
        "₹" to "$€£¥", "-" to "_–—·", "(" to "[{<", ")" to "]}>", "'" to "‘’‹›", "\"" to "“”«»", "?" to "¿", "!" to "¡", "%" to "‰", "*" to "•★", "/" to "\\", "&" to "§",
        "." to ",?!'\"-:;@", "1" to "¹½⅓¼", "2" to "²⅔", "3" to "³¾", "0" to "°⁰", "+" to "±", "=" to "≠≈", ":" to ";", "," to "'\"",
    ).mapValues { (_, v) -> v.map(Char::toString) }

    private fun action(code: KeyCode, icon: KeyIcon?, label: String?, name: String, weight: Float = 1f) =
        Spec("", weight, code, label, icon, KeyRole.ACTION, description = name)

    private fun enter(icon: KeyIcon, weight: Float = 1f) = Spec(
        "", weight, KeyCode.ENTER, null, icon, KeyRole.ENTER,
        description = when (icon) {
            KeyIcon.SEARCH -> "Search"
            KeyIcon.SEND -> "Send"
            KeyIcon.DONE -> "Done"
            KeyIcon.NEXT -> "Next"
            else -> "Enter"
        },
    )

    private fun plain(s: String) = Spec(s, alternates = SYMBOL_ALTERNATES[s].orEmpty())
    private fun op(s: String) = Spec(s, role = KeyRole.ACTION)
    private val backspace = action(KeyCode.BACKSPACE, KeyIcon.BACKSPACE, null, "Delete", 1.5f)

    private fun letters(s: BoardSpec): List<List<Spec>> {
        fun letter(c: Char, number: Char?) = Spec(
            c.toString(), hint = number?.toString(),
            alternates = listOfNotNull(number?.toString()) + (if (s.accents) ACCENTS[c].orEmpty().map(Char::toString) else emptyList()),
        )
        val beside = when (s.field) {
            FieldKind.TEXT -> plain(",")
            FieldKind.EMAIL -> Spec("@")
            FieldKind.URL -> Spec("/", alternates = listOf(":", "-", "_", "?"))
        }
        return listOfNotNull(
            if (s.numberRow) "1234567890".map { plain(it.toString()) } else null,
            "qwertyuiop".mapIndexed { i, c -> letter(c, if (s.numberRow) null else "1234567890"[i]) },
            "asdfghjkl".map { letter(it, null) },
            listOf(action(KeyCode.SHIFT, KeyIcon.SHIFT, null, "Shift", 1.5f)) + "zxcvbnm".map { letter(it, null) } + backspace,
            bottom(action(KeyCode.SYMBOLS, null, "?123", "Numbers and symbols", 1.5f), beside, action(KeyCode.EMOJI, KeyIcon.EMOJI, null, "Emoji"), s),
        )
    }

    private fun bottom(first: Spec, beside: Spec, second: Spec, s: BoardSpec) = listOf(
        first, beside, second, Spec(" ", 4f, KeyCode.SPACE, "English", description = "Space"), plain("."), enter(s.enter, 1.5f),
    )

    private fun rows(s: BoardSpec): List<List<Spec>> = when (s.board) {
        Board.LETTERS -> letters(s)
        Board.SYMBOLS -> listOf(
            "1234567890".map { plain(it.toString()) },
            "@#₹=&-+()/".map { plain(it.toString()) },
            listOf(action(KeyCode.SYMBOLS_MORE, null, "=\\<", "More symbols", 1.5f)) + "*\"':;!?".map { plain(it.toString()) } + backspace,
            bottom(action(KeyCode.LETTERS, null, "abc", "Letters", 1.5f), plain(","), action(KeyCode.NUMBERS, null, "123", "Number pad"), s),
        )
        Board.SYMBOLS_MORE -> listOf(
            "~`|•√π÷×¶∆".map { plain(it.toString()) },
            "£$€¥^°_{}\\".map { plain(it.toString()) },
            listOf(action(KeyCode.SYMBOLS, null, "?123", "Numbers and symbols", 1.5f)) + "%©®™✓[]".map { plain(it.toString()) } + backspace,
            bottom(action(KeyCode.LETTERS, null, "abc", "Letters", 1.5f), plain("<"), Spec(">"), s),
        )
        Board.NUMBERS -> pad(
            s, "÷", "×", "−", "+",
            Spec("%", hint = "( ) =", alternates = listOf("(", ")", "="), description = "Percent"),
        )
        Board.PHONE -> pad(s, "*", "#", "-", "+", Spec(",", hint = "( ) ;", alternates = listOf("(", ")", ";"), description = "Pause"))
        Board.CALCULATOR -> if (s.landscape) listOf(
            listOf(plainKey("7"), plainKey("8"), plainKey("9"), op("÷"), plainKey("("), plainKey(")"), plainKey("C")),
            listOf(plainKey("4"), plainKey("5"), plainKey("6"), op("×"), percent(), op("−"), Spec("⌫", label = null, icon = KeyIcon.BACKSPACE, role = KeyRole.ACTION, description = "Delete")),
            listOf(plainKey("1"), plainKey("2"), plainKey("3"), plainKey("0"), plainKey("."), op("+"), Spec("=", role = KeyRole.ENTER)),
        ) else listOf(
            listOf(plainKey("("), plainKey(")"), percent(), op("÷")),
            listOf(plainKey("7"), plainKey("8"), plainKey("9"), op("×")),
            listOf(plainKey("4"), plainKey("5"), plainKey("6"), op("−")),
            listOf(plainKey("1"), plainKey("2"), plainKey("3"), op("+")),
            listOf(plainKey("0"), plainKey("."), plainKey("C"), Spec("=", role = KeyRole.ENTER)),
        )
    }

    private fun plainKey(s: String) = Spec(s)
    private fun percent() = Spec("%", hint = "^ √", alternates = listOf("^", "√"))

    private fun pad(s: BoardSpec, a: String, b: String, c: String, d: String, extra: Spec) = listOf(
        listOf(plainKey("7"), plainKey("8"), plainKey("9"), op(a), action(KeyCode.BACKSPACE, KeyIcon.BACKSPACE, null, "Delete")),
        listOf(plainKey("4"), plainKey("5"), plainKey("6"), op(b), extra),
        listOf(plainKey("1"), plainKey("2"), plainKey("3"), op(c), Spec(" ", 1f, KeyCode.SPACE, null, KeyIcon.SPACE, description = "Space")),
        listOf(action(KeyCode.LETTERS, null, "abc", "Letters"), plainKey("0"), plainKey("."), op(d), enter(s.enter)),
    )

    /** Every board of one keyboard is the same height, so switching never makes the app jump. */
    fun keysHeightDp(s: BoardSpec): Float = 4 * rowDp(s) + if (s.numberRow) rowDp(s) * .8f else 0f

    private fun rowDp(s: BoardSpec) = (if (s.landscape) 39f else 54f) * s.heightScale

    fun build(s: BoardSpec): KeyboardLayout {
        val rows = rows(s)
        val d = s.density
        val calculator = s.board == Board.CALCULATOR
        val disc = calculator || s.board == Board.NUMBERS || s.board == Board.PHONE
        val columns = when {
            calculator -> rows[0].size.toFloat()
            disc -> 5f
            else -> 10f
        }
        val side = 4f * d
        val unit = (s.width - 2 * side) / columns
        val top = if (calculator) 0f else STRIP_DP * d
        val rowHeight = if (calculator) (if (s.landscape) 46f else 52f) * d * s.heightScale.coerceAtMost(1.1f) else keysHeightDp(s) / rows.size * d
        val keys = ArrayList<Key>()
        rows.forEachIndexed { r, row ->
            var x = (s.width - row.sumOf { it.weight.toDouble() }.toFloat() * unit) / 2f
            val y = top + r * rowHeight
            row.forEachIndexed { i, k ->
                val w = k.weight * unit
                val cell = RectF(x, y, x + w, y + rowHeight)
                val face = if (disc) {
                    val size = minOf(w, rowHeight) - 6f * d
                    // On short rows a disc would be tiny, so it stretches into a pill.
                    val wide = maxOf(size, minOf(w - 10f * d, size * 1.5f)).let { if (s.landscape) it else size }
                    RectF(cell.centerX() - wide / 2, cell.centerY() - size / 2, cell.centerX() + wide / 2, cell.centerY() + size / 2)
                } else {
                    RectF(cell).apply { inset(2f * d, (if (s.landscape) 2.5f else 4f) * d) }
                }
                // Edge keys own the space beside them, so there are no dead zones.
                val touch = RectF(if (i == 0) 0f else cell.left, cell.top, if (i == row.lastIndex) s.width.toFloat() else cell.right, cell.bottom)
                val slot = (cell.centerX() / s.width * 6).toInt().coerceIn(0, 5)
                keys += Key(k.code, k.text, k.label, k.icon, k.hint, k.alternates, k.description, k.role, if (disc) KeyShape.DISC else KeyShape.ROUNDED, face, touch, slot)
                x += w
            }
        }
        return KeyboardLayout(s.width, (top + rows.size * rowHeight + BOTTOM_DP * d).toInt(), top, keys)
    }
}
