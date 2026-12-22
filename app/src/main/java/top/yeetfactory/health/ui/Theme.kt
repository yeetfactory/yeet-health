package top.yeetfactory.health.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import top.yeetfactory.health.R
import top.yeetfactory.health.draw.Faces
import top.yeetfactory.health.draw.Inks

/** The same colours as [Inks], ready for Compose. */
@Immutable
class Palette(
    val inks: Inks,
    val isDark: Boolean,
) {
    val page = Color(inks.page)
    val card = Color(inks.card)
    val well = Color(inks.well)
    val ink = Color(inks.ink)
    val sub = Color(inks.sub)
    val line = Color(inks.line)
    val dim = Color(inks.dim)
    val sleep = Color(inks.sleep)
    val sleep2 = Color(inks.sleep2)
    val sleep3 = Color(inks.sleep3)
    val heart = Color(inks.heart)
    val move = Color(inks.move)
    val good = Color(inks.good)
}

val LocalPalette = compositionLocalOf { Palette(Inks.Light, false) }

private fun family(font: Int) =
    FontFamily(
        listOf(400, 500, 600, 700).map {
            Font(font, weight = FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
        },
    )

/** For small text. */
val Sans = family(R.font.bricolage)

/** For big numbers and headlines. */
val Serif = family(R.font.fraunces)

/** Text gets tighter as it gets bigger, which is what makes the large numbers feel solid. */
fun type(
    size: Int,
    weight: Int = 400,
) = TextStyle(
    fontFamily = if (size >= Faces.DISPLAY_FROM) Serif else Sans,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    letterSpacing =
        when {
            size >= 60 -> (-0.04).em
            size >= 28 -> (-0.03).em
            size >= 20 -> (-0.02).em
            size >= 17 -> (-0.01).em
            else -> 0.em
        },
    lineHeight =
        when {
            size >= 40 -> 1.0.em
            size >= 24 -> 1.12.em
            else -> 1.35.em
        },
)

private const val FADE_MS = 420

@Composable
fun HealthTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val share by animateFloatAsState(if (dark) 1f else 0f, tween(FADE_MS), label = "theme")
    val palette = remember(share, dark) { Palette(Inks.Light.mix(Inks.Dark, share), dark) }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme =
        base.copy(
            primary = palette.ink,
            onPrimary = palette.page,
            surface = palette.card,
            surfaceContainer = palette.card,
            surfaceContainerLow = palette.card,
            surfaceContainerHigh = palette.card,
            surfaceContainerHighest = palette.well,
            background = palette.page,
            onSurface = palette.ink,
            onSurfaceVariant = palette.sub,
            outline = palette.line,
            outlineVariant = palette.line,
        )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Whether the phone uses a 24 hour clock. Read again whenever the app comes back, since it can change in Settings. */
@Composable
fun rememberUse24h(): Boolean {
    val context = LocalContext.current
    var use24 by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { use24 = DateFormat.is24HourFormat(context) }
    return use24
}
