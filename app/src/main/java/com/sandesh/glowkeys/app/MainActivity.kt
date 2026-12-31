package com.sandesh.glowkeys.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.sandesh.glowkeys.data.Stores
import com.sandesh.glowkeys.ime.GlowIcon
import com.sandesh.glowkeys.ime.LocalPanel
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.Themes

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
            val prefs = stores.settings.value
            val theme = Themes.byId(prefs.theme)
            LaunchedEffect(theme.dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (theme.dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, android.graphics.Color.argb(90, 0, 0, 0))
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(stores) { App(stores, screen) { screen = it } }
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

/** The app wears the chosen keyboard theme, so a change is visible everywhere at once. */
@Composable
private fun AppTheme(stores: Stores, content: @Composable () -> Unit) {
    val prefs = stores.settings.value
    val theme = Themes.byId(prefs.theme)
    val p = remember(prefs.theme, prefs.accent) { theme.style(prefs.accent).panel }
    val base = if (theme.dark || theme.id == "retro") darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = Color(p.accent), onPrimary = Color(p.onAccent), secondary = Color(p.accent), onSecondary = Color(p.onAccent),
        primaryContainer = Color(p.accent), onPrimaryContainer = Color(p.onAccent),
        secondaryContainer = Color(p.accent).copy(alpha = .22f), onSecondaryContainer = Color(p.text),
        background = Color(p.surface), onBackground = Color(p.text), surface = Color(p.surface), onSurface = Color(p.text),
        surfaceVariant = Color(p.card), onSurfaceVariant = Color(p.muted), surfaceContainer = Color(p.card), surfaceContainerHigh = Color(p.card),
        surfaceContainerHighest = Color(p.card), surfaceContainerLow = Color(p.card), outline = Color(p.muted), outlineVariant = Color(p.muted).copy(alpha = .4f),
    )
    MaterialTheme(scheme) { CompositionLocalProvider(LocalPanel provides p, content = content) }
}

@Composable
private fun App(stores: Stores, screen: Screen, go: (Screen) -> Unit) {
    BackHandler(screen != Screen.HOME) { go(Screen.HOME) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Screen.entries.forEach { s ->
                    NavigationBarItem(
                        selected = s == screen, onClick = { go(s) }, label = { Text(s.title) },
                        icon = { GlowIcon(s.icon, if (s == screen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            when (screen) {
                Screen.HOME -> HomeScreen(stores, go)
                Screen.THEMES -> ThemesScreen(stores)
                Screen.TYPING -> TypingScreen(stores)
                Screen.TOOLS -> ToolsScreen(stores)
            }
        }
    }
}
