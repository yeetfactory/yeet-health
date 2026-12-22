package top.yeetfactory.health.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import top.yeetfactory.health.draw.Glyph

val CardShape = RoundedCornerShape(26.dp)

@Composable
fun Words(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 14,
    weight: Int = 400,
    color: Color = LocalPalette.current.sub,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
) = Text(text, modifier, color, style = type(size, weight), textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Title(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 16,
    color: Color = LocalPalette.current.ink,
) = Words(text, modifier, size, 600, color)

/** A sentence with a coloured start, such as "Resting, about usual for this time". */
@Composable
fun Sentence(
    lead: String,
    rest: String,
    modifier: Modifier = Modifier,
    tone: Color = LocalPalette.current.ink,
) {
    val palette = LocalPalette.current
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = tone, fontWeight = FontWeight(600))) { append(lead) }
            if (rest.isNotEmpty()) withStyle(SpanStyle(color = palette.sub)) { append(" $rest") }
        },
        modifier,
        style = type(16, 500),
    )
}

/** Large figures with small units: pairs of a number and what it counts. */
@Composable
fun Figure(
    parts: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    size: Int = 32,
    color: Color = LocalPalette.current.ink,
) {
    val palette = LocalPalette.current
    Text(
        buildAnnotatedString {
            parts.forEachIndexed { i, (value, unit) ->
                if (i > 0) withStyle(SpanStyle(fontSize = (size * 0.6).sp)) { append(" ") }
                append(value)
                if (unit.isNotEmpty()) {
                    val small = (size * 0.44).coerceIn(13.0, 28.0)
                    withStyle(
                        SpanStyle(
                            fontSize = small.sp,
                            fontFamily = Sans,
                            fontWeight = FontWeight(500),
                            color = palette.sub,
                            letterSpacing = 0.em,
                        ),
                    ) {
                        append((if (unit.length > 1 && unit != "°C") "\u2009" else "") + unit)
                    }
                }
            }
        },
        modifier,
        color,
        style = type(size, 600),
        maxLines = 1,
        softWrap = false,
    )
}

fun spanParts(minutes: Int): List<Pair<String, String>> =
    if (minutes < 60) listOf("$minutes" to "min") else listOf("${minutes / 60}" to "h", (minutes % 60).toString().padStart(2, '0') to "m")

/** Turns a [Glyph] into something Compose can draw. */
private fun vector(
    glyph: Glyph,
    filled: Boolean,
): ImageVector =
    ImageVector
        .Builder(glyph.name, 24.dp, 24.dp, 24f, 24f)
        .apply {
            val black = SolidColor(Color.Black)
            addPath(
                PathParser().parsePathString(glyph.path).toNodes(),
                fill = if (filled) black else null,
                stroke = black,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            glyph.solid?.let { addPath(PathParser().parsePathString(it).toNodes(), fill = black) }
        }.build()

@Composable
fun Mark(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    label: String? = null,
    color: Color = LocalPalette.current.ink,
    size: Dp = 22.dp,
    filled: Boolean = false,
) = Icon(remember(glyph, filled) { vector(glyph, filled) }, label, modifier.size(size), color)

@Composable
fun RoundButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(palette.card)
            .edge(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Mark(glyph, label = label) }
}

/** The hairline that lifts a card off the page. */
@Composable
fun Modifier.edge(shape: androidx.compose.ui.graphics.Shape = CardShape): Modifier =
    border(1.dp, LocalPalette.current.let { if (it.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.045f) }, shape)

@Composable
fun Tile(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.clip(CardShape).background(LocalPalette.current.card).edge()
    Column((if (onClick != null) base.clickable(onClick = onClick) else base).padding(padding), content = content)
}

/** Two cards side by side, always equally tall. */
@Composable
fun Duo(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
    Arrangement.spacedBy(10.dp),
    content = content,
)

@Composable
fun Between(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically, content)

@Composable
fun WideButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    main: Boolean = true,
    enabled: Boolean = true,
    glyph: Glyph? = null,
    color: Color? = null,
) {
    val palette = LocalPalette.current
    val ink = color ?: if (main) palette.page else palette.ink
    Row(
        modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(CircleShape)
            .background(
                if (!main) {
                    palette.card
                } else if (enabled) {
                    palette.ink
                } else {
                    palette.dim
                },
            ).then(if (main) Modifier else Modifier.edge(CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Mark(glyph, color = ink, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Words(text, size = 17, weight = 600, color = ink, align = TextAlign.Center)
    }
}

@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    main: Boolean = false,
    color: Color? = null,
) {
    val palette = LocalPalette.current
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(if (main) palette.ink else palette.well)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Words(text, size = 15, weight = 600, color = color ?: if (main) palette.page else palette.ink, align = TextAlign.Center) }
}

@Composable
fun PlainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(
    modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick),
    Alignment.Center,
) { Words(text, size = 16, weight = 500) }

/** The switch itself. The whole row it sits in is what's tapped, so this part says nothing to a screen reader. */
@Composable
fun Switch(
    on: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val track by animateColorAsState(if (on) palette.good else palette.dim, label = "track")
    val place by animateDpAsState(if (on) 23.dp else 3.dp, label = "thumb")
    Box(modifier.size(50.dp, 30.dp).clip(CircleShape).background(track)) {
        Box(
            Modifier
                .offset { IntOffset(place.roundToPx(), 3.dp.roundToPx()) }
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun Chip(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.ink,
) = Box(modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(LocalPalette.current.well), Alignment.Center) {
    Mark(glyph, color = color)
}

/** An icon, a title with a line under it, and something at the end. */
@Composable
fun Item(
    title: String,
    about: String,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    color: Color = LocalPalette.current.ink,
    end: @Composable () -> Unit = {},
) = Row(modifier.fillMaxWidth().padding(vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    if (glyph != null) Chip(glyph, color = color)
    Column(Modifier.weight(1f)) {
        Title(title)
        if (about.isNotEmpty()) Words(about)
    }
    end()
}

@Composable
fun SwitchItem(
    title: String,
    about: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    color: Color = LocalPalette.current.ink,
) = Item(title, about, modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), glyph, color) { Switch(on) }

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.line))

@Composable
fun <T> Choice(
    options: List<T>,
    chosen: T,
    label: (T) -> String,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    ground: Color = LocalPalette.current.well,
) {
    val palette = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ground)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        for (option in options) {
            val on = option == chosen
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(if (on) palette.ink else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(option) },
                Alignment.Center,
            ) { Words(label(option), size = 15, weight = 600, color = if (on) palette.page else palette.sub, lines = 1) }
        }
    }
}

/** A whole screen: a header that stays, and content that scrolls. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxSize().background(LocalPalette.current.page).statusBarsPadding()) {
    if (onBack == null) {
        Between(Modifier.padding(start = 20.dp, end = 16.dp).height(64.dp)) {
            Title(title, Modifier.semantics { heading() }, 28)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    } else {
        Between(Modifier.padding(horizontal = 16.dp).height(64.dp)) {
            RoundButton(Glyph.BACK, "Back", onBack)
            val place = Modifier.weight(1f).semantics { heading() }.padding(horizontal = 8.dp)
            Words(title, place, 18, 600, LocalPalette.current.ink, TextAlign.Center, 1)
            Row(Modifier.defaultMinSize(minWidth = 48.dp), Arrangement.End, content = actions)
        }
    }
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
            .then(if (onBack != null && footer == null) Modifier.navigationBarsPadding() else Modifier),
        content = content,
    )
    if (footer !=
        null
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = 8.dp), content = footer)
    }
}

/** Cards stacked with even space between them. */
@Composable
fun Stack(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), content = content)

fun Modifier.tap(onClick: () -> Unit): Modifier = clickable(role = Role.Button, onClick = onClick)
