package com.sandesh.glowkeys.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.sandesh.glowkeys.core.TypingPrefs

enum class Hand { FULL, LEFT, RIGHT }

data class Prefs(
    val theme: String = "neon-dark",
    /** 0 means the theme's own colour. */
    val accent: Int = 0,
    val keyHeight: Float = 1f,
    val borders: Boolean = true,
    val hand: Hand = Hand.FULL,
    val numberRow: Boolean = false,
    val popups: Boolean = true,
    val autocorrect: Boolean = true,
    val suggestions: Boolean = true,
    val autoCapitals: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val shortcuts: Boolean = true,
    val haptics: Int = 35,
    val sound: Int = 0,
    val learn: Boolean = true,
    val clipboard: Boolean = true,
    val clipMinutes: Int = 60,
) {
    val typing get() = TypingPrefs(autocorrect, suggestions, autoCapitals, doubleSpacePeriod, shortcuts)
}

/** Settings are held in memory and observed by both the keyboard and the app. */
class Settings(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var value by mutableStateOf(load())
        private set

    private fun load(): Prefs {
        val d = Prefs()
        return with(store) {
            Prefs(
                getString("theme", d.theme)!!, getInt("accent", d.accent), getFloat("keyHeight", d.keyHeight), getBoolean("borders", d.borders),
                Hand.entries.getOrElse(getInt("hand", 0)) { Hand.FULL }, getBoolean("numberRow", d.numberRow), getBoolean("popups", d.popups),
                getBoolean("autocorrect", d.autocorrect), getBoolean("suggestions", d.suggestions), getBoolean("autoCapitals", d.autoCapitals),
                getBoolean("doubleSpacePeriod", d.doubleSpacePeriod), getBoolean("shortcuts", d.shortcuts), getInt("haptics", d.haptics),
                getInt("sound", d.sound), getBoolean("learn", d.learn), getBoolean("clipboard", d.clipboard), getInt("clipMinutes", d.clipMinutes),
            )
        }
    }

    fun update(change: Prefs.() -> Prefs) {
        val p = value.change()
        value = p
        store.edit {
            putString("theme", p.theme); putInt("accent", p.accent); putFloat("keyHeight", p.keyHeight); putBoolean("borders", p.borders)
            putInt("hand", p.hand.ordinal); putBoolean("numberRow", p.numberRow); putBoolean("popups", p.popups)
            putBoolean("autocorrect", p.autocorrect); putBoolean("suggestions", p.suggestions); putBoolean("autoCapitals", p.autoCapitals)
            putBoolean("doubleSpacePeriod", p.doubleSpacePeriod); putBoolean("shortcuts", p.shortcuts); putInt("haptics", p.haptics)
            putInt("sound", p.sound); putBoolean("learn", p.learn); putBoolean("clipboard", p.clipboard); putInt("clipMinutes", p.clipMinutes)
        }
    }
}
