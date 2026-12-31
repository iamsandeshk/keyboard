package com.sandesh.glowkeys.ime

import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.KeyboardPainter
import com.sandesh.glowkeys.render.Layouts
import com.sandesh.glowkeys.render.Themes

/** Keeps recently used boards ready to draw. Safe to fill from a background thread. */
class PainterCache {
    private data class Id(val spec: BoardSpec, val theme: String, val accent: Int, val borders: Boolean)

    private val painters = object : LinkedHashMap<Id, KeyboardPainter>(8, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Id, KeyboardPainter>) = size > 5
    }

    @Synchronized fun get(spec: BoardSpec, theme: String, accent: Int, borders: Boolean): KeyboardPainter =
        painters.getOrPut(Id(spec, theme, accent, borders)) { KeyboardPainter(Layouts.build(spec), Themes.byId(theme).style(accent), spec.density, borders) }

    @Synchronized fun clear() = painters.clear()
}
