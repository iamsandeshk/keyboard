package com.sandesh.glowkeys.ime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sandesh.glowkeys.render.KeyIcon
import com.sandesh.glowkeys.render.PanelColors

val LocalPanel = staticCompositionLocalOf<PanelColors> { error("No theme") }
val PanelColors.textColor get() = Color(text)
val PanelColors.mutedColor get() = Color(muted)
val PanelColors.cardColor get() = Color(card)
val PanelColors.accentColor get() = Color(accent)
val PanelColors.onAccentColor get() = Color(onAccent)

@Composable
fun GlowIcon(icon: KeyIcon, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val path = remember(icon) { PathParser().parsePathString(icon.pathData).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, Offset.Zero) {
            drawPath(path, color, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, color: Color = LocalPanel.current.textColor, bold: Boolean = false, lines: Int = 1) =
    BasicText(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal), overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable
fun IconButton(icon: KeyIcon, name: String, color: Color = LocalPanel.current.textColor, click: () -> Unit) =
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = click).semantics { contentDescription = name }, Alignment.Center) {
        GlowIcon(icon, color)
    }

@Composable
fun Pill(text: String, selected: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) {
    val c = LocalPanel.current
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (selected) c.accentColor else c.cardColor).clickable(role = Role.Button, onClick = click)
            .defaultMinSize(minWidth = 44.dp, minHeight = 38.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Label(text, size = 14.sp, color = if (selected) c.onAccentColor else c.textColor, bold = selected) }
}

@Composable
fun PillRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), content = content)

/** The bar across the top of every panel. */
@Composable
fun PanelBar(title: String, back: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(KeyIcon.BACK, "Back", click = back)
        Label(title, Modifier.weight(1f).padding(start = 4.dp), 17.sp, bold = true)
        actions()
    }
