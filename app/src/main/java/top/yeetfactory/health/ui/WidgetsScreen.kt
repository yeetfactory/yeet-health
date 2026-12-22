package top.yeetfactory.health.ui

import android.util.SizeF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yeetfactory.health.core.Format
import top.yeetfactory.health.core.Health
import top.yeetfactory.health.widget.WidgetKind
import top.yeetfactory.health.widget.WidgetStyle
import top.yeetfactory.health.widget.Widgets

/** Every widget as it will really look, with your own numbers. Tapping one adds it. */
@Composable
fun WidgetsScreen(
    health: Health,
    format: Format,
    onAdd: (WidgetKind, WidgetStyle) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var style by rememberSaveable { mutableStateOf(Widgets.nextStyle(context)) }
    Page("Widgets", modifier, onBack) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Choice(WidgetStyle.entries, style, { it.label }, {
                style = it
                Widgets.chooseStyle(context, it)
            }, ground = LocalPalette.current.card)
            Words("Tap one to add it to your home screen. They fit the lock screen too.", Modifier.padding(start = 8.dp, top = 12.dp))
        }
        for ((group, kinds) in WidgetKind.entries.groupBy { it.group }) {
            Title(group, Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp), 18)
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
                for (row in rows(kinds)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (kind in row) {
                            WidgetPicture(
                                kind,
                                style,
                                health,
                                format,
                                { onAdd(kind, style) },
                                Modifier.weight(kind.columns.toFloat()),
                            )
                        }
                        // Keeps a lone small widget from stretching across the row.
                        val empty = 4 - row.sumOf { it.columns }
                        if (empty > 0) Box(Modifier.weight(empty.toFloat()))
                    }
                }
            }
        }
    }
}

/** Fills rows four cells wide, keeping widgets of the same height together. */
private fun rows(kinds: List<WidgetKind>): List<List<WidgetKind>> {
    val out = mutableListOf<MutableList<WidgetKind>>()
    for (kind in kinds) {
        val row = out.firstOrNull { row -> row.sumOf { it.columns } + kind.columns <= 4 && row.all { it.rows == kind.rows } }
        if (row != null) row += kind else out += mutableListOf(kind)
    }
    return out
}

@Composable
private fun WidgetPicture(
    kind: WidgetKind,
    style: WidgetStyle,
    health: Health,
    format: Format,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val palette = LocalPalette.current
    val inks = remember(style, palette.isDark) { Widgets.inks(context, style).let { if (palette.isDark) it.second else it.first } }
    val size = SizeF(kind.columns * 92f - if (kind.columns == 4) 0f else 5f, kind.rows * 96f - 8)
    val picture by produceState<ImageBitmap?>(null, kind, inks, health, format) {
        value = withContext(Dispatchers.Default) { Widgets.paint(context, kind, health, format, inks, size, density).asImageBitmap() }
    }
    val ground = if (style == WidgetStyle.CLEAR) Color(0xFF5B62B3) else Color.Transparent
    Box(
        modifier
            .aspectRatio(size.width / size.height)
            .clip(RoundedCornerShape(26.dp))
            .background(ground)
            .background(Color(inks.card))
            .edge()
            .tap(onClick)
            .semantics { contentDescription = "Add ${kind.title}" },
    ) { picture?.let { Image(it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } }
}
