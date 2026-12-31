package com.sandesh.glowkeys.render

import android.graphics.RectF

/** The two boards shown for theme approval: letters and the disc number pad. */
object PreviewLayouts {
    private class Spec(
        val id: String,
        val weight: Float = 1f,
        val label: String? = id,
        val icon: KeyIcon? = null,
        val role: KeyRole = KeyRole.CHARACTER,
        val hint: String? = null,
        val description: String = id,
    )

    private const val STRIP_DP = 46f
    private const val BOTTOM_DP = 10f

    fun letters(width: Int, density: Float): KeyboardLayout {
        val hints = "1234567890"
        val rows = listOf(
            "qwertyuiop".mapIndexed { i, c -> Spec(c.toString(), hint = hints[i].toString()) },
            "asdfghjkl".map { Spec(it.toString()) },
            listOf(Spec("shift", 1.5f, null, KeyIcon.SHIFT, KeyRole.ACTION, description = "Shift")) +
                "zxcvbnm".map { Spec(it.toString()) } +
                Spec("backspace", 1.5f, null, KeyIcon.BACKSPACE, KeyRole.ACTION, description = "Delete"),
            listOf(
                Spec("symbols", 1.5f, "?123", role = KeyRole.ACTION, description = "Numbers and symbols"),
                Spec(",", description = "Comma"),
                Spec("language", 1f, null, KeyIcon.GLOBE, KeyRole.ACTION, description = "Switch language"),
                Spec("space", 4f, "English", description = "Space"),
                Spec(".", description = "Full stop"),
                Spec("enter", 1.5f, null, KeyIcon.ENTER, KeyRole.ENTER, description = "Enter"),
            ),
        )
        return build(width, density, rows, 54f, 10f, KeyShape.ROUNDED, Strip.Suggestions(listOf("the", "hello", "help")))
    }

    fun numberPad(width: Int, density: Float): KeyboardLayout {
        fun op(c: String, name: String) = Spec(c, role = KeyRole.ACTION, description = name)
        val rows = listOf(
            listOf(Spec("7"), Spec("8"), Spec("9"), op("÷", "Divide"), Spec("backspace", 1f, null, KeyIcon.BACKSPACE, KeyRole.ACTION, description = "Delete")),
            listOf(Spec("4"), Spec("5"), Spec("6"), op("×", "Multiply"), Spec("%", hint = "( )", description = "Percent")),
            listOf(Spec("1"), Spec("2"), Spec("3"), op("−", "Minus"), Spec("space", 1f, null, KeyIcon.SPACE, description = "Space")),
            listOf(Spec("letters", 1f, "abc", role = KeyRole.ACTION, description = "Letters"), Spec("0"), Spec(".", description = "Point"), op("+", "Plus"), Spec("enter", 1f, null, KeyIcon.ENTER, KeyRole.ENTER, description = "Enter")),
        )
        return build(
            width, density, rows, 66f, 5f, KeyShape.DISC,
            Strip.Tools(listOf(KeyIcon.GRID, KeyIcon.CLIPBOARD, KeyIcon.SHORTCUT, KeyIcon.CALCULATOR, KeyIcon.CONVERT, KeyIcon.NOTE, KeyIcon.SPARKLE, KeyIcon.MIC)),
        )
    }

    private fun build(
        width: Int, density: Float, rows: List<List<Spec>>, rowDp: Float, columns: Float, shape: KeyShape, strip: Strip,
    ): KeyboardLayout {
        val side = 4f * density
        val unit = (width - 2 * side) / columns
        val rowHeight = rowDp * density
        val top = STRIP_DP * density
        val keys = ArrayList<Key>()
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat() * unit
            var x = (width - total) / 2f
            val y = top + r * rowHeight
            row.forEachIndexed { i, s ->
                val w = s.weight * unit
                val cell = RectF(x, y, x + w, y + rowHeight)
                val face = if (shape == KeyShape.DISC) {
                    val d = minOf(w, rowHeight) - 7f * density
                    RectF(cell.centerX() - d / 2, cell.centerY() - d / 2, cell.centerX() + d / 2, cell.centerY() + d / 2)
                } else {
                    RectF(cell).apply { inset(2f * density, 4f * density) }
                }
                // Edge keys own the space beside them, so there are no dead zones.
                val touch = RectF(if (i == 0) 0f else cell.left, cell.top, if (i == row.lastIndex) width.toFloat() else cell.right, cell.bottom)
                keys += Key(s.id, s.label, s.icon, s.hint, s.description, s.role, shape, face, touch)
                x += w
            }
        }
        return KeyboardLayout(width, (top + rows.size * rowHeight + BOTTOM_DP * density).toInt(), top, strip, keys)
    }
}
