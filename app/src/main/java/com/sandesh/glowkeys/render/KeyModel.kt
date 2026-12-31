package com.sandesh.glowkeys.render

import android.graphics.RectF

/** Colour family of a key. Each theme decides what a role looks like. */
enum class KeyRole { CHARACTER, ACTION, ENTER }

enum class KeyShape { ROUNDED, DISC }

enum class KeyCode { TEXT, SHIFT, BACKSPACE, ENTER, SPACE, LETTERS, SYMBOLS, SYMBOLS_MORE, NUMBERS, EMOJI }

enum class KeyIcon(val pathData: String) {
    SHIFT("M12 4 L4.5 12 H8.5 V19 H15.5 V12 H19.5 Z"),
    SHIFT_LOCK("M12 3 L4.5 10.5 H8.5 V16 H15.5 V10.5 H19.5 Z M8.5 20 H15.5"),
    BACKSPACE("M8.5 5.5 H19 A2 2 0 0 1 21 7.5 V16.5 A2 2 0 0 1 19 18.5 H8.5 L3 12 Z M11.5 9.5 L16.5 14.5 M16.5 9.5 L11.5 14.5"),
    ENTER("M19.5 5.5 V13 H5 M9.5 8.5 L5 13 L9.5 17.5"),
    SEARCH("M10.5 4 A6.5 6.5 0 1 1 10.49 4 Z M15.3 15.3 L20 20"),
    SEND("M4 5 L20.5 12 L4 19 L6.5 12 Z M6.5 12 H12"),
    DONE("M5 12.5 L10 17.5 L19.5 7"),
    NEXT("M5 12 H19 M13 6 L19 12 L13 18"),
    SPACE("M5 10 V14.5 H19 V10"),
    EMOJI("M12 3.5 A8.5 8.5 0 1 1 11.99 3.5 Z M9 9.5 V10 M15 9.5 V10 M8 14 C9.8 17 14.2 17 16 14"),
    CLIPBOARD("M9 5 H6.5 A1.5 1.5 0 0 0 5 6.5 V19 A1.5 1.5 0 0 0 6.5 20.5 H17.5 A1.5 1.5 0 0 0 19 19 V6.5 A1.5 1.5 0 0 0 17.5 5 H15 M9 3.5 H15 V7 H9 Z M8.5 11.5 H15.5 M8.5 15.5 H13"),
    SHORTCUT("M4 7 H20 M4 12 H12 M4 17 H9 M17 11 L14 16 H19 L16 21"),
    CALCULATOR("M6.5 3.5 H17.5 A1.5 1.5 0 0 1 19 5 V19 A1.5 1.5 0 0 1 17.5 20.5 H6.5 A1.5 1.5 0 0 1 5 19 V5 A1.5 1.5 0 0 1 6.5 3.5 Z M8.5 7.5 H15.5 M8.7 12 H8.8 M12 12 H12.1 M15.3 12 H15.4 M8.7 16 H8.8 M12 16 H12.1 M15.3 16 H15.4"),
    CONVERT("M4 8.5 H19 M15 4.5 L19 8.5 L15 12.5 M20 15.5 H5 M9 11.5 L5 15.5 L9 19.5"),
    NOTE("M6 3.5 H14.5 L19 8 V20.5 H6 Z M14.5 3.5 V8 H19 M9 12 H16 M9 16 H14"),
    GRID("M5 5 H10 V10 H5 Z M14 5 H19 V10 H14 Z M5 14 H10 V19 H5 Z M14 14 H19 V19 H14 Z"),
    CURSOR("M8 4 H16 M8 20 H16 M12 4 V20"),
    THEMES("M12 3.5 A8.5 8.5 0 1 0 12 20.5 C13.6 20.5 13.8 19 13.2 18 C12.4 16.6 13.2 15 15 15 H17.5 A3 3 0 0 0 20.5 12 A8.5 8.5 0 0 0 12 3.5 Z M8 9 V9.1 M12 7.3 V7.4 M16 9 V9.1 M7.5 13.3 V13.4"),
    HAND("M4 6 H20 V18 H4 Z M10 6 V18 M7.5 10 L6 12 L7.5 14"),
    SETTINGS("M4 7 H13 M17 7 H20 M15 5 V9 M4 12 H7 M11 12 H20 M9 10 V14 M4 17 H14 M18 17 H20 M16 15 V19"),
    BACK("M15 5 L8 12 L15 19"),
    FORWARD("M9 5 L16 12 L9 19"),
    UP("M5 15 L12 8 L19 15"),
    DOWN("M5 9 L12 16 L19 9"),
    EXPAND("M4 9 V4 H9 M20 9 V4 H15 M4 15 V20 H9 M20 15 V20 H15"),
    CLOSE("M6 6 L18 18 M18 6 L6 18"),
    PLUS("M12 5 V19 M5 12 H19"),
    PIN("M9 4 H15 L14.5 10 L18 13.5 H6 L9.5 10 Z M12 13.5 V20.5"),
    TRASH("M5 7 H19 M9.5 7 V4.5 H14.5 V7 M7 7 L8 20 H16 L17 7"),
    HOME("M4 11.5 L12 4.5 L20 11.5 M6.5 9.5 V19.5 H17.5 V9.5"),
    KEYBOARD("M3.5 6 H20.5 V18 H3.5 Z M7 10 H7.1 M10.3 10 H10.4 M13.6 10 H13.7 M17 10 H17.1 M8 14.2 H16"),
    LOCK("M6 11 H18 V20 H6 Z M8.5 11 V8 A3.5 3.5 0 0 1 15.5 8 V11"),
}

/** One key, positioned in pixels. [face] is what is drawn, [touch] is the gap-free hit area. */
class Key(
    val code: KeyCode,
    val text: String,
    val label: String?,
    val icon: KeyIcon?,
    val hint: String?,
    val alternates: List<String>,
    val description: String,
    val role: KeyRole,
    val shape: KeyShape,
    val face: RectF,
    val touch: RectF,
    /** 0..5 across the board, for themes that change hue from left to right. */
    val slot: Int,
)

class KeyboardLayout(val width: Int, val height: Int, val stripHeight: Float, val keys: List<Key>) {
    fun indexAt(x: Float, y: Float): Int {
        if (y < stripHeight) return -1
        val cy = y.coerceAtMost(keys.last().touch.bottom - 1)
        val cx = x.coerceIn(0f, width - 1f)
        return keys.indexOfFirst { it.touch.contains(cx, cy) }
    }
}
