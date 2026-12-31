package com.sandesh.glowkeys.preview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sandesh.glowkeys.render.NeonStyle
import com.sandesh.glowkeys.render.PreviewLayouts
import com.sandesh.glowkeys.render.Soft3dStyle

/** Shows every theme live, so press feedback can be judged on a phone before approval. */
class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val styles = remember { listOf(NeonStyle(dark = true), NeonStyle(dark = false), Soft3dStyle()) }
            LazyColumn(
                Modifier.fillMaxSize().background(Color(0xFFCBD8E8)).safeDrawingPadding(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(styles) { style ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BasicText(style.name, Modifier.padding(horizontal = 16.dp), TextStyle(color = Color(0xFF0B1B33), fontSize = 20.sp))
                        KeyboardSurface(style, layout = PreviewLayouts::letters)
                        KeyboardSurface(style, layout = PreviewLayouts::numberPad)
                    }
                }
            }
        }
    }
}
