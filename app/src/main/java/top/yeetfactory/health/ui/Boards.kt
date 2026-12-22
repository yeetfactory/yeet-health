package top.yeetfactory.health.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.core.graphics.withScale
import top.yeetfactory.health.draw.Board
import top.yeetfactory.health.draw.Faces
import kotlin.math.roundToInt

private fun DrawScope.board(
    palette: Palette,
    faces: Faces,
    block: Board.() -> Unit,
) = drawIntoCanvas { canvas ->
    // Named here because a Canvas has a density of its own, which means something else.
    val scale = density
    val (wide, tall) = size.width / scale to size.height / scale
    canvas.nativeCanvas.withScale(scale, scale) { Board(this, wide, tall, palette.inks, faces, fontScale.coerceIn(0.9f, 1.3f)).block() }
}

@Composable
private fun rememberFaces(): Faces {
    val context = LocalContext.current
    return remember { Faces.load(context) }
}

/** A drawing nobody touches. Without a [label] it's decoration that repeats what the text beside it says. */
@Composable
fun Drawing(
    modifier: Modifier = Modifier,
    label: String? = null,
    draw: Board.() -> Unit,
) {
    val palette = LocalPalette.current
    val faces = rememberFaces()
    val spoken = if (label == null) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = label }
    Canvas(modifier.then(spoken)) { board(palette, faces, draw) }
}

/**
 * A chart that's read by sliding a finger along it. Sliding up or down still scrolls the page. For a screen reader it
 * acts like a slider, with [reading] as its value.
 */
@Composable
fun Scrub(
    label: String,
    reading: String,
    at: Int,
    last: Int,
    placeAt: (x: Float, width: Float) -> Int,
    onScrub: (Int) -> Unit,
    modifier: Modifier = Modifier,
    draw: Board.() -> Unit,
) {
    val palette = LocalPalette.current
    val faces = rememberFaces()
    val haptics = LocalHapticFeedback.current
    val place by rememberUpdatedState(placeAt)
    val scrub by rememberUpdatedState(onScrub)
    val current by rememberUpdatedState(at)
    Box(
        modifier
            .semantics {
                contentDescription = label
                stateDescription = reading
                progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..maxOf(1, last).toFloat())
                setProgress {
                    scrub(it.roundToInt())
                    true
                }
            }.pointerInput(Unit) {
                fun read(x: Float) {
                    val next = place(x / density, size.width / density)
                    if (next != current) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    scrub(next)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (start != null) {
                        read(start.position.x)
                        horizontalDrag(start.id) {
                            read(it.position.x)
                            it.consume()
                        }
                    } else if (!currentEvent.changes.any { it.isConsumed } && !currentEvent.changes.any { it.pressed }) {
                        read(down.position.x)
                    } else {
                        waitForUpOrCancellation()
                    }
                }
            },
    ) { Canvas(Modifier.matchParentSize()) { board(palette, faces, draw) } }
}

/** Moves a line smoothly from one day's shape to another's. */
@Composable
fun rememberMorph(target: FloatArray): FloatArray {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val share = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target.contentEquals(to)) return@LaunchedEffect
        from = to
        to = target
        share.snapTo(0f)
        share.animateTo(1f, tween(320))
    }
    if (share.value == 1f || from.size != to.size) return to
    return FloatArray(to.size) { i ->
        val (a, b) = from[i] to to[i]
        if (a.isNaN() || b.isNaN()) b else a + (b - a) * share.value
    }
}
