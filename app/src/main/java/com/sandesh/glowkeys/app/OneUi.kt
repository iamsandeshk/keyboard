package com.sandesh.glowkeys.app

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sandesh.glowkeys.ime.GlowIcon
import com.sandesh.glowkeys.render.KeyIcon
import kotlin.math.roundToInt

// The building blocks of the app's look: big collapsing titles, grouped cards, glossy
// controls, a floating glass bar and dialogs that rise from the bottom of the screen.

internal val muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val accent @Composable get() = MaterialTheme.colorScheme.primary
internal val card @Composable get() = MaterialTheme.colorScheme.surfaceVariant
internal val isDark @Composable get() = MaterialTheme.colorScheme.background.luminance() < .5f

private val CARD = RoundedCornerShape(28.dp)
private val BAR_HEIGHT = 62.dp

/** Room to leave under scrolling content so that nothing ends up stuck behind the floating bar. */
@Composable
internal fun barClearance(): Dp = BAR_HEIGHT + 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

// Pages

@Composable
internal fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    CollapsingFrame(title, { scroll.value.toFloat() }) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 14.dp).padding(bottom = barClearance()), Arrangement.spacedBy(14.dp)) {
            BigTitle(title) { scroll.value.toFloat() }
            content()
        }
    }
}

@Composable
private fun bigTitleHeight(): Dp = (LocalConfiguration.current.screenHeightDp * .2f).dp.coerceIn(84.dp, 176.dp)

/** The large title, which fades as it scrolls away. */
@Composable
internal fun BigTitle(title: String, offset: () -> Float) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxWidth().padding(top = top).height(bigTitleHeight()).graphicsLayer { alpha = 1f - (offset() / (size.height * .55f)).coerceIn(0f, 1f) }, Alignment.Center) {
        Text(title, Modifier.semantics { heading() }, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

/** Fades the content out under the status bar and shows a small title once the large one is gone. */
@Composable
internal fun CollapsingFrame(title: String, offset: () -> Float, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
    val back = MaterialTheme.colorScheme.background
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val big = bigTitleHeight()
    content()
    Box(
        Modifier.fillMaxWidth().height(top + 60.dp)
            .graphicsLayer { alpha = ((offset() - big.toPx() * .5f) / (big.toPx() * .3f)).coerceIn(0f, 1f) }
            .background(Brush.verticalGradient(0f to back, .74f to back, 1f to back.copy(alpha = 0f))).padding(top = top),
        Alignment.CenterStart,
    ) { Text(title, Modifier.padding(start = 26.dp, bottom = 8.dp).clearAndSetSemantics { }, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
}

// Cards and rows

/** A small heading over a rounded card. Rows are split by hairlines. */
@Composable
internal fun Group(title: String? = null, vararg rows: @Composable () -> Unit) = Column {
    if (title != null) GroupTitle(title)
    Column(Modifier.fillMaxWidth().clip(CARD).background(card)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(1.dp).background(muted.copy(alpha = .16f)))
            row()
        }
    }
}

@Composable
internal fun GroupTitle(title: String) = Text(title, Modifier.padding(start = 22.dp, top = 6.dp, bottom = 8.dp).semantics { heading() }, color = muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

@Composable
internal fun Padded(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(22.dp, 16.dp), content = content)

@Composable
internal fun Note(text: String) = Text(text, Modifier.padding(horizontal = 22.dp), color = muted, fontSize = 14.sp, lineHeight = 19.sp)

/** A white glyph on a coloured rounded tile, as at the start of a settings row. */
@Composable
internal fun Badge(icon: KeyIcon, color: Color) = Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(color).background(GLOSS), Alignment.Center) { GlowIcon(icon, Color.White, size = 21.dp) }

@Composable
internal fun Entry(title: String, about: String? = null, icon: KeyIcon? = null, tint: Color = accent, open: (() -> Unit)? = null, end: @Composable () -> Unit = {}) =
    Row(
        (if (open != null) Modifier.clickable(role = Role.Button, onClick = open) else Modifier).fillMaxWidth().heightIn(min = 64.dp).padding(22.dp, 13.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Badge(icon, tint)
        Column(Modifier.weight(1f)) { TitleAndAbout(title, about) }
        end()
    }

@Composable
private fun TitleAndAbout(title: String, about: String?) {
    Text(title, fontSize = 17.sp, lineHeight = 22.sp)
    if (about != null) Text(about, color = muted, fontSize = 14.sp, lineHeight = 19.sp)
}

@Composable
internal fun Toggle(title: String, about: String?, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 64.dp).padding(22.dp, 13.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { TitleAndAbout(title, about) }
        SwitchArt(on)
    }

/** Light from above: brightens the top edge of glossy parts. */
private val GLOSS = Brush.verticalGradient(0f to Color.White.copy(alpha = .22f), .55f to Color.Transparent)

@Composable
private fun SwitchArt(on: Boolean) {
    val track by animateColorAsState(if (on) accent else muted.copy(alpha = .42f), label = "track")
    val x by animateDpAsState(if (on) 21.dp else 3.dp, label = "thumb")
    Box(Modifier.size(48.dp, 27.dp).clip(CircleShape).background(track)) {
        Box(Modifier.offset(x, 3.dp).shadow(2.dp, CircleShape).size(24.dp, 21.dp).background(Color.White, CircleShape))
    }
}

@Composable
internal fun Level(title: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    var live by remember(value) { mutableIntStateOf(value) }
    val said = if (live == 0) "Off" else "$live$unit"
    Column(Modifier.fillMaxWidth().padding(22.dp, 14.dp)) {
        Row { Text(title, Modifier.weight(1f), fontSize = 17.sp); Text(said, color = muted) }
        GlassSlider(title, said, live.toFloat(), range.first.toFloat()..range.last.toFloat(), { change(live) }) { live = it.roundToInt() }
    }
}

/** A thick bar that fills up, with a light rim and a soft highlight. */
@Composable
internal fun GlassSlider(name: String, said: String, value: Float, range: ClosedFloatingPointRange<Float>, done: () -> Unit = {}, fill: Brush? = null, move: (Float) -> Unit) {
    val color = accent
    val rim = Color.White.copy(alpha = if (isDark) .22f else .7f)
    val empty = muted.copy(alpha = .2f)
    val moved by rememberUpdatedState(move)
    val finished by rememberUpdatedState(done)
    fun at(x: Float, width: Int) = range.start + (x / width).coerceIn(0f, 1f) * (range.endInclusive - range.start)
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = name
                stateDescription = said
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress { moved(it.coerceIn(range)); finished(); true }
            }
            .pointerInput(range) { detectTapGestures { moved(at(it.x, size.width)); finished() } }
            .pointerInput(range) { detectHorizontalDragGestures({ moved(at(it.x, size.width)) }, { finished() }, { finished() }) { change, _ -> change.consume(); moved(at(change.position.x, size.width)) } }
            .drawBehind {
                val h = 22.dp.toPx()
                val top = Offset(0f, (size.height - h) / 2)
                val round = CornerRadius(h / 2)
                val end = h + (size.width - h) * ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                if (fill != null) drawRoundRect(fill, top, Size(size.width, h), round) else {
                    drawRoundRect(empty, top, Size(size.width, h), round)
                    drawRoundRect(color, top, Size(end, h), round)
                    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .3f), Color.Transparent), top.y, top.y + h * .6f), top, Size(end, h), round)
                }
                drawRoundRect(rim, top, Size(size.width, h), round, Stroke(1.dp.toPx()))
                val knob = Offset(end - h / 2, size.height / 2)
                drawCircle(Color.Black.copy(alpha = .16f), h * .43f, knob + Offset(0f, 1.dp.toPx()))
                drawCircle(Color.White, h * .38f, knob)
            },
    )
}

/** A row of options where the chosen one sits on a raised pill. */
@Composable
internal fun Choices(names: List<String>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) =
    Row(modifier.fillMaxWidth().clip(CircleShape).background(muted.copy(alpha = .16f)).padding(4.dp).selectableGroup()) {
        names.forEachIndexed { i, name ->
            val on = i == selected
            val back by animateColorAsState(if (on) accent else Color.Transparent, label = "choice")
            Box(Modifier.weight(1f).clip(CircleShape).background(back).selectable(on, role = Role.RadioButton) { pick(i) }.heightIn(min = 44.dp), Alignment.Center) {
                Text(name, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }

@Composable
internal fun PillButton(text: String, modifier: Modifier = Modifier, strong: Boolean = true, enabled: Boolean = true, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }.clip(CircleShape).background(if (strong) scheme.primary else card)
            .clickable(enabled, role = Role.Button, onClick = click).heightIn(min = 48.dp).padding(horizontal = 24.dp),
        Alignment.Center,
    ) { Text(text, color = if (strong) scheme.onPrimary else scheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun Field(
    value: String, change: (String) -> Unit, label: String, modifier: Modifier = Modifier, options: KeyboardOptions = KeyboardOptions.Default,
    single: Boolean = false, min: Int = 1, max: Int = if (single) 1 else 10, error: String? = null, back: Color = muted.copy(alpha = .12f),
) = TextField(
    value, change, modifier.fillMaxWidth(), label = { Text(label) }, keyboardOptions = options, singleLine = single, minLines = min, maxLines = max, isError = error != null,
    supportingText = error?.let { { Text(it) } }, shape = RoundedCornerShape(24.dp),
    colors = TextFieldDefaults.colors(
        focusedContainerColor = back, unfocusedContainerColor = back, errorContainerColor = back,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
    ),
)

/** A dialog that sits at the bottom, within reach of the thumb, with its buttons side by side. */
@Composable
internal fun BottomDialog(title: String, action: String, close: () -> Unit, ready: Boolean = true, act: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = close).navigationBarsPadding().imePadding().padding(12.dp), Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(32.dp)).background(if (isDark) card else Color.White, RoundedCornerShape(32.dp))
                    .pointerInput(Unit) { detectTapGestures { } }.padding(22.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                Text(title, Modifier.semantics { heading() }, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)
                Row {
                    TextAction("Cancel", MaterialTheme.colorScheme.onSurface, true, Modifier.weight(1f), close)
                    TextAction(action, accent, ready, Modifier.weight(1f), act)
                }
            }
        }
    }

@Composable
private fun TextAction(text: String, color: Color, enabled: Boolean, modifier: Modifier, click: () -> Unit) =
    Box(modifier.clip(CircleShape).clickable(enabled, role = Role.Button, onClick = click).heightIn(min = 48.dp), Alignment.Center) {
        Text(text, color = if (enabled) color else muted.copy(alpha = .5f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }

// The floating bar

/** Shows [content] with a pill-shaped glass bar floating over it. The glass blurs what is behind it on Android 12 and later. */
@Composable
internal fun GlassBarFrame(showBar: Boolean, current: Screen, go: (Screen) -> Unit, content: @Composable () -> Unit) {
    val behind = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        val back = MaterialTheme.colorScheme.background
        Box(Modifier.fillMaxSize().recordInto(behind, back)) { content() }
        if (showBar) GlassBar(behind, current, go, Modifier.align(Alignment.BottomCenter))
    }
}

private fun Modifier.recordInto(layer: GraphicsLayer, back: Color) = drawWithContent {
    layer.record {
        drawRect(back)
        this@drawWithContent.drawContent()
    }
    drawLayer(layer)
}

@Composable
private fun GlassBar(behind: GraphicsLayer, current: Screen, go: (Screen) -> Unit, modifier: Modifier) {
    val dark = isDark
    val blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val glass = rememberGraphicsLayer()
    var spot by remember { mutableStateOf(Offset.Zero) }
    val sheet = if (dark) Color(0xFF2A2B30) else Color.White
    val tint = Brush.verticalGradient(listOf(sheet.copy(alpha = if (blurs) .62f else .95f), sheet.copy(alpha = if (blurs) .78f else .97f)))
    val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .38f else 1f), Color.White.copy(alpha = if (dark) .08f else .5f)))
    Row(
        modifier.navigationBarsPadding().padding(20.dp, 12.dp).widthIn(max = 460.dp).fillMaxWidth().height(BAR_HEIGHT)
            .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = .35f), spotColor = Color.Black.copy(alpha = .35f))
            .onGloballyPositioned { spot = it.positionInRoot() }
            .clip(CircleShape)
            .drawBehind {
                if (blurs) {
                    val r = 22.dp.toPx()
                    glass.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    glass.record { translate(-spot.x, -spot.y) { drawLayer(behind) } }
                    drawLayer(glass)
                }
                drawRect(tint)
            }
            .border(1.dp, rim, CircleShape).padding(5.dp).selectableGroup(),
    ) {
        Screen.entries.forEach { s ->
            val on = s == current
            val pill by animateColorAsState(if (on) MaterialTheme.colorScheme.onSurface.copy(alpha = .1f) else Color.Transparent, label = "tab")
            val ink = if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = .78f)
            Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(pill).selectable(on, role = Role.Tab) { go(s) }, Arrangement.Center, Alignment.CenterHorizontally) {
                GlowIcon(s.icon, ink, size = 22.dp)
                Spacer(Modifier.height(2.dp))
                Text(s.title, color = ink, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}
