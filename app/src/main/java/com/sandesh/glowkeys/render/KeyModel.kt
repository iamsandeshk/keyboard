package com.sandesh.glowkeys.render

import android.graphics.RectF

/** Colour family of a key. Each theme decides what a role looks like. */
enum class KeyRole { CHARACTER, ACTION, ENTER }

enum class KeyShape { ROUNDED, DISC }

enum class KeyIcon(val pathData: String) {
    SHIFT("M12 4 L4.5 12 H8.5 V19 H15.5 V12 H19.5 Z"),
    BACKSPACE("M8.5 5.5 H19 A2 2 0 0 1 21 7.5 V16.5 A2 2 0 0 1 19 18.5 H8.5 L3 12 Z M11.5 9.5 L16.5 14.5 M16.5 9.5 L11.5 14.5"),
    ENTER("M19.5 5.5 V13 H5 M9.5 8.5 L5 13 L9.5 17.5"),
    SPACE("M5 10 V14.5 H19 V10"),
    GLOBE("M12 3.5 A8.5 8.5 0 1 1 11.99 3.5 Z M3.5 12 H20.5 M12 3.5 C7.5 8.5 7.5 15.5 12 20.5 M12 3.5 C16.5 8.5 16.5 15.5 12 20.5"),
    MIC("M12 3.5 A2.8 2.8 0 0 1 14.8 6.3 V11.2 A2.8 2.8 0 0 1 9.2 11.2 V6.3 A2.8 2.8 0 0 1 12 3.5 Z M5.8 11 A6.2 6.2 0 0 0 18.2 11 M12 17.2 V20.5"),
    CLIPBOARD("M9 5 H6.5 A1.5 1.5 0 0 0 5 6.5 V19 A1.5 1.5 0 0 0 6.5 20.5 H17.5 A1.5 1.5 0 0 0 19 19 V6.5 A1.5 1.5 0 0 0 17.5 5 H15 M9 3.5 H15 V7 H9 Z M8.5 11.5 H15.5 M8.5 15.5 H13"),
    SHORTCUT("M4 7 H20 M4 12 H12 M4 17 H9 M17 11 L14 16 H19 L16 21"),
    CALCULATOR("M6.5 3.5 H17.5 A1.5 1.5 0 0 1 19 5 V19 A1.5 1.5 0 0 1 17.5 20.5 H6.5 A1.5 1.5 0 0 1 5 19 V5 A1.5 1.5 0 0 1 6.5 3.5 Z M8.5 7.5 H15.5 M8.7 12 H8.8 M12 12 H12.1 M15.3 12 H15.4 M8.7 16 H8.8 M12 16 H12.1 M15.3 16 H15.4"),
    CONVERT("M4 8.5 H19 M15 4.5 L19 8.5 L15 12.5 M20 15.5 H5 M9 11.5 L5 15.5 L9 19.5"),
    NOTE("M6 3.5 H14.5 L19 8 V20.5 H6 Z M14.5 3.5 V8 H19 M9 12 H16 M9 16 H14"),
    SPARKLE("M10.5 4.5 C11.2 9.5 12.5 10.8 17.5 11.5 C12.5 12.2 11.2 13.5 10.5 18.5 C9.8 13.5 8.5 12.2 3.5 11.5 C8.5 10.8 9.8 9.5 10.5 4.5 Z M18.5 15 V20 M16 17.5 H21"),
    GRID("M5 5 H10 V10 H5 Z M14 5 H19 V10 H14 Z M5 14 H10 V19 H5 Z M14 14 H19 V19 H14 Z"),
}

/** One key, positioned in pixels. [face] is what is drawn, [touch] is the gap-free hit area. */
class Key(
    val id: String,
    val label: String?,
    val icon: KeyIcon?,
    val hint: String?,
    val description: String,
    val role: KeyRole,
    val shape: KeyShape,
    val face: RectF,
    val touch: RectF,
)

class KeyboardLayout(val width: Int, val height: Int, val stripHeight: Float, val strip: Strip, val keys: List<Key>) {
    fun indexAt(x: Float, y: Float): Int = keys.indexOfFirst { it.touch.contains(x, y) }
}

sealed interface Strip {
    class Suggestions(val words: List<String>) : Strip
    class Tools(val icons: List<KeyIcon>) : Strip
}
