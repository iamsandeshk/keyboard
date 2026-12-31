package com.sandesh.glowkeys.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.ColorUtils
import com.sandesh.glowkeys.data.Stores
import com.sandesh.glowkeys.ime.LocalPanel
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.PanelColors
import com.sandesh.glowkeys.render.Themes
import com.sandesh.glowkeys.render.mix

enum class Screen(val id: String, val title: String, val icon: KeyIcon) {
    HOME("home", "Home", KeyIcon.HOME),
    THEMES("themes", "Themes", KeyIcon.THEMES),
    TYPING("typing", "Typing", KeyIcon.KEYBOARD),
    TOOLS("tools", "Tools", KeyIcon.GRID),
}

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf(Screen.HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = savedInstanceState?.getString(SCREEN)?.let(::named) ?: requested(intent) ?: Screen.HOME
        val stores = Stores.get(this)
        setContent {
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, android.graphics.Color.argb(90, 0, 0, 0))
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(stores, dark) { App(stores, screen) { screen = it } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested(intent)?.let { screen = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SCREEN, screen.id)
    }

    private fun requested(intent: Intent) = intent.getStringExtra(SCREEN)?.let(::named)
    private fun named(id: String) = Screen.entries.find { it.id == id }

    companion object { const val SCREEN = "screen" }
}

/** Neutral backgrounds that follow the phone's light or dark setting, with the keyboard theme's colour as the accent. */
@Composable
private fun AppTheme(stores: Stores, dark: Boolean, content: @Composable () -> Unit) {
    val prefs = stores.settings.value
    val p = remember(prefs.theme, prefs.accent, dark) { appColors(if (prefs.accent != 0) prefs.accent else Themes.byId(prefs.theme).defaultAccent, dark) }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = Color(p.accent), onPrimary = Color(p.onAccent), secondary = Color(p.accent), onSecondary = Color(p.onAccent),
        background = Color(p.surface), onBackground = Color(p.text), surface = Color(p.surface), onSurface = Color(p.text),
        surfaceVariant = Color(p.card), onSurfaceVariant = Color(p.muted), outline = Color(p.muted),
    )
    MaterialTheme(scheme) {
        CompositionLocalProvider(LocalPanel provides p, LocalContentColor provides Color(p.text), content = content)
    }
}

/** [accent] is nudged lighter or darker until text in it reads clearly on the cards. */
internal fun appColors(accent: Int, dark: Boolean): PanelColors {
    val surface = if (dark) 0xFF000000.toInt() else 0xFFF1F2F6.toInt()
    val card = if (dark) 0xFF1B1C20.toInt() else 0xFFFEFEFF.toInt()
    val towards = if (dark) android.graphics.Color.WHITE else android.graphics.Color.BLACK
    var step = 0f
    var ink = accent
    while (step < 1f && minOf(ColorUtils.calculateContrast(ink, card), ColorUtils.calculateContrast(ink, surface)) < 4.5) {
        step += .05f
        ink = mix(accent, towards, step)
    }
    val onInk = if (ColorUtils.calculateContrast(android.graphics.Color.WHITE, ink) >= 4.5) android.graphics.Color.WHITE else 0xFF0B0C10.toInt()
    return PanelColors(surface, card, if (dark) 0xFFF5F5F7.toInt() else 0xFF0D0E12.toInt(), if (dark) 0xFFA3A5AD.toInt() else 0xFF62646C.toInt(), ink, onInk)
}

@Composable
private fun App(stores: Stores, screen: Screen, go: (Screen) -> Unit) {
    BackHandler(screen != Screen.HOME) { go(Screen.HOME) }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    GlassBarFrame(!typing, screen, go) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding()) {
            when (screen) {
                Screen.HOME -> HomeScreen(stores, go)
                Screen.THEMES -> ThemesScreen(stores)
                Screen.TYPING -> TypingScreen(stores)
                Screen.TOOLS -> ToolsScreen(stores)
            }
        }
    }
}
