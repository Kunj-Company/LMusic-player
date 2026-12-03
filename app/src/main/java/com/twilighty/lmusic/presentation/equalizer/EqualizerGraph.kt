package com.twilighty.lmusic.presentation.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.data.dsp.EqFilterType
import com.twilighty.lmusic.data.dsp.EqLayouts
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqMode
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

/** A draggable dot on the graph: one graphic band or one parametric band. */
internal class GraphHandle(
    val freqHz: Float,
    /** Where the dot sits. 0 for filter types that have no gain. */
    val gainDb: Float,
    val enabled: Boolean,
    val hasGain: Boolean,
)

/** Peak and shelf filters have a gain; pass and notch filters only a frequency and Q. */
internal fun EqFilterType.hasGain(): Boolean = when (this) {
    EqFilterType.PEAK, EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF -> true
    EqFilterType.LOW_PASS, EqFilterType.HIGH_PASS, EqFilterType.NOTCH -> false
}

/** SIMPLE mode shows only the curve, so the screen stays calm. */
internal fun graphHandles(profile: EqProfile): List<GraphHandle> = when (profile.mode) {
    EqMode.SIMPLE -> emptyList()
    EqMode.GRAPHIC -> {
        val frequencies = EqLayouts.frequencies(profile.graphicLayout)
        List(frequencies.size) { i ->
            GraphHandle(frequencies[i], profile.graphicGains.getOrElse(i) { 0f }, enabled = true, hasGain = true)
        }
    }
    EqMode.PARAMETRIC -> profile.parametricBands.map { band ->
        val hasGain = band.type.hasGain()
        GraphHandle(band.freqHz, if (hasGain) band.gainDb else 0f, band.enabled, hasGain)
    }
}

private val MAJOR_FREQUENCIES = floatArrayOf(100f, 1_000f, 10_000f)
private val MINOR_FREQUENCIES = floatArrayOf(
    20f, 30f, 40f, 50f, 60f, 70f, 80f, 90f,
    200f, 300f, 400f, 500f, 600f, 700f, 800f, 900f,
    2_000f, 3_000f, 4_000f, 5_000f, 6_000f, 7_000f, 8_000f, 9_000f,
    20_000f,
)

/** Axis labels, measured once. */
private class GraphLabels(measurer: TextMeasurer, style: TextStyle) {
    val frequencies: List<Pair<Float, TextLayoutResult>> = listOf(
        100f to measurer.measure("100", style),
        1_000f to measurer.measure("1k", style),
        10_000f to measurer.measure("10k", style),
    )
    val zero: TextLayoutResult = measurer.measure("0 dB", style)
    private val positive = mapOf(
        12 to measurer.measure("+12", style),
        20 to measurer.measure("+20", style),
    )
    private val negative = mapOf(
        12 to measurer.measure("−12", style),
        20 to measurer.measure("−20", style),
    )

    fun top(rangeDb: Float): TextLayoutResult? = positive[rangeDb.roundToInt()]
    fun bottom(rangeDb: Float): TextLayoutResult? = negative[rangeDb.roundToInt()]
}

/**
 * The frequency response graph: 20 Hz to 20 kHz on a log axis, ±12 dB (±20 when needed), the
 * summed curve, a dashed copy of it after the preamp, and a dot per band.
 *
 * Everything that changes while dragging is read through the lambdas inside the draw and pointer
 * code, so a drag redraws the canvas without recomposing anything.
 *
 * In GRAPHIC mode dots drag up and down; in PARAMETRIC mode they drag both ways and touching one
 * selects it.
 */
@Composable
internal fun EqualizerGraph(
    state: () -> EqualizerUiState,
    /** True while the unprocessed sound is playing (compare held): the curve is greyed. */
    muted: () -> Boolean,
    selectedBand: () -> Int,
    onSelectBand: (Int) -> Unit,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    description: () -> String,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLMusicHaptics.current
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val labels = remember(textMeasurer, labelStyle) { GraphLabels(textMeasurer, labelStyle) }

    val curvePath = remember { Path() }
    val fillPath = remember { Path() }
    val dash = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) }
    }

    // The dB range is frozen while a dot is held, so the scale cannot jump under the finger.
    var lockedRange by remember { mutableStateOf<Float?>(null) }
    var draggedBand by remember { mutableIntStateOf(-1) }

    val currentState by rememberUpdatedState(state)
    val currentOnSelectBand by rememberUpdatedState(onSelectBand)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentOnCommit by rememberUpdatedState(onCommit)

    val sideInset = with(density) { 14.dp.toPx() }
    val topInset = with(density) { 10.dp.toPx() }
    val bottomInset = with(density) { 22.dp.toPx() }

    fun mapper(width: Float, height: Float, rangeDb: Float) = GraphMapper(
        left = sideInset,
        top = topInset,
        width = (width - 2f * sideInset).coerceAtLeast(1f),
        height = (height - topInset - bottomInset).coerceAtLeast(1f),
        rangeDb = rangeDb,
    )

    Canvas(
        modifier = modifier
            .semantics { contentDescription = description() }
            .pointerInput(Unit) {
                val hitRadius = 28.dp.toPx()
                val startDistance = viewConfiguration.touchSlop / 2f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val ui = currentState()
                    val mode = ui.profile.mode
                    val handles = if (ui.loaded) graphHandles(ui.profile) else emptyList()
                    if (handles.isEmpty()) return@awaitEachGesture

                    val range = EqGraphRange.forValues(ui.curve.gainsDb, handles.map { it.gainDb })
                    val map = mapper(size.width.toFloat(), size.height.toFloat(), range)
                    val xs = FloatArray(handles.size) { map.xOf(handles[it].freqHz) }
                    val ys = FloatArray(handles.size) { map.yOf(handles[it].gainDb).coerceIn(map.top, map.bottom) }
                    val index = nearestPointIndex(xs, ys, down.position.x, down.position.y, hitRadius)
                    // Not on a dot: leave the touch alone so the page can scroll.
                    if (index < 0) return@awaitEachGesture

                    down.consume()
                    val start = handles[index]
                    lockedRange = range
                    draggedBand = index
                    if (mode == EqMode.PARAMETRIC) currentOnSelectBand(index)

                    var moved = false
                    var lastFreq = start.freqHz
                    var lastGain = start.gainDb
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            // A plain tap only selects; it must not nudge the band.
                            if (!moved && abs(dx) < startDistance && abs(dy) < startDistance) continue
                            moved = true

                            if (mode == EqMode.GRAPHIC) {
                                val gain = snapTo(map.dragGain(start.gainDb, dy, EqLimits.GRAPHIC_GAIN_DB), 0.5f)
                                if (gain != lastGain) {
                                    if (crossedDetent(lastGain, gain)) haptics.seekTick()
                                    lastGain = gain
                                    currentOnUpdate { profile ->
                                        if (profile.mode != EqMode.GRAPHIC) {
                                            profile
                                        } else {
                                            profile.copy(
                                                graphicGains = gainsWith(
                                                    profile.graphicGains,
                                                    profile.graphicLayout.bandCount,
                                                    index,
                                                    gain,
                                                ),
                                                presetId = null,
                                            )
                                        }
                                    }
                                }
                            } else {
                                val freq = roundFrequency(map.dragFrequency(start.freqHz, dx))
                                val gain = if (start.hasGain) {
                                    snapTo(map.dragGain(start.gainDb, dy, EqLimits.PARAMETRIC_GAIN_DB), 0.1f)
                                } else {
                                    lastGain
                                }
                                if (freq != lastFreq || gain != lastGain) {
                                    if (crossedDetent(lastGain, gain)) haptics.seekTick()
                                    lastFreq = freq
                                    lastGain = gain
                                    currentOnUpdate { profile ->
                                        val band = profile.parametricBands.getOrNull(index)
                                        if (band == null) {
                                            profile
                                        } else {
                                            val bands = profile.parametricBands.toMutableList()
                                            bands[index] = band.copy(
                                                freqHz = freq,
                                                gainDb = if (start.hasGain) gain else band.gainDb,
                                            )
                                            profile.copy(parametricBands = bands, presetId = null)
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        lockedRange = null
                        draggedBand = -1
                        if (moved) currentOnCommit()
                    }
                }
            },
    ) {
        val ui = state()
        val handles = if (ui.loaded) graphHandles(ui.profile) else emptyList()
        val range = lockedRange ?: EqGraphRange.forValues(ui.curve.gainsDb, handles.map { it.gainDb })
        val map = mapper(size.width, size.height, range)
        val isMuted = muted() || !ui.enabled
        val curveColor = if (isMuted) colors.onSurfaceVariant.copy(alpha = 0.7f) else colors.primary

        drawGrid(map, colors.outlineVariant)

        val frequencies = ui.curve.frequencies
        val gains = ui.curve.gainsDb
        if (ui.loaded && frequencies.isNotEmpty() && gains.size == frequencies.size) {
            val zeroY = map.yOf(0f)
            traceCurve(curvePath, fillPath, map, frequencies, gains)

            clipRect(left = map.left, top = map.top, right = map.right, bottom = map.bottom) {
                drawPath(fillPath, curveColor.copy(alpha = if (isMuted) 0.08f else 0.2f))
                if (!isMuted && abs(ui.effectivePreampDb) > 0.05f) {
                    translate(top = map.yOf(ui.effectivePreampDb) - zeroY) {
                        drawPath(
                            path = curvePath,
                            color = colors.onSurfaceVariant,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash),
                        )
                    }
                }
                drawPath(
                    path = curvePath,
                    color = curveColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        val selected = if (ui.profile.mode == EqMode.PARAMETRIC) selectedBand() else -1
        val baseRadius = (if (handles.size > 20) 3.5.dp else 5.dp).toPx()
        for (i in handles.indices) {
            val handle = handles[i]
            val center = Offset(
                map.xOf(handle.freqHz),
                map.yOf(handle.gainDb).coerceIn(map.top, map.bottom),
            )
            val emphasised = i == selected || i == draggedBand
            val radius = if (emphasised) 8.dp.toPx() else baseRadius
            if (emphasised) {
                drawCircle(curveColor.copy(alpha = 0.25f), radius = radius + 6.dp.toPx(), center = center)
            }
            // A surface-coloured rim keeps the dot readable on top of the curve.
            drawCircle(colors.surfaceContainer, radius = radius + 2.dp.toPx(), center = center)
            if (handle.enabled) {
                drawCircle(curveColor, radius = radius, center = center)
            } else {
                // Switched-off bands are hollow, so they differ by shape and not only by colour.
                drawCircle(curveColor, radius = radius, center = center, style = Stroke(width = 1.5.dp.toPx()))
            }
        }

        drawLabels(map, labels, colors.onSurfaceVariant)
    }
}

/**
 * The graph card's collapsed view: the same curve on the same scale, with only the 0 dB line.
 * It takes no touches.
 */
@Composable
internal fun EqualizerSparkline(
    state: () -> EqualizerUiState,
    /** True while the unprocessed sound is playing (compare held): the curve is greyed. */
    muted: () -> Boolean,
    description: () -> String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val curvePath = remember { Path() }
    val fillPath = remember { Path() }

    Canvas(modifier = modifier.semantics { contentDescription = description() }) {
        val ui = state()
        val inset = 4.dp.toPx()
        val map = GraphMapper(
            left = 0f,
            top = inset,
            width = size.width.coerceAtLeast(1f),
            height = (size.height - 2f * inset).coerceAtLeast(1f),
            rangeDb = EqGraphRange.forValues(ui.curve.gainsDb, emptyList()),
        )
        val isMuted = muted() || !ui.enabled
        val curveColor = if (isMuted) colors.onSurfaceVariant.copy(alpha = 0.7f) else colors.primary

        val zeroY = map.yOf(0f)
        drawLine(colors.outlineVariant, Offset(map.left, zeroY), Offset(map.right, zeroY), 1.dp.toPx())

        val frequencies = ui.curve.frequencies
        val gains = ui.curve.gainsDb
        if (ui.loaded && frequencies.isNotEmpty() && gains.size == frequencies.size) {
            traceCurve(curvePath, fillPath, map, frequencies, gains)
            clipRect(left = map.left, top = map.top, right = map.right, bottom = map.bottom) {
                drawPath(fillPath, curveColor.copy(alpha = if (isMuted) 0.08f else 0.2f))
                drawPath(
                    path = curvePath,
                    color = curveColor,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

/** Rebuilds [curve] as the response line and [fill] as the area between it and 0 dB. */
private fun traceCurve(curve: Path, fill: Path, map: GraphMapper, frequencies: FloatArray, gains: FloatArray) {
    // Far beyond the plot is enough; it keeps steep filters from producing huge coordinates.
    val limit = map.rangeDb * 4f
    curve.reset()
    for (i in frequencies.indices) {
        val gain = gains[i].let { if (it.isNaN()) 0f else it.coerceIn(-limit, limit) }
        val x = map.xOf(frequencies[i])
        val y = map.yOf(gain)
        if (i == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
    }
    val zeroY = map.yOf(0f)
    fill.reset()
    fill.addPath(curve)
    fill.lineTo(map.xOf(frequencies[frequencies.size - 1]), zeroY)
    fill.lineTo(map.xOf(frequencies[0]), zeroY)
    fill.close()
}

private fun DrawScope.drawGrid(map: GraphMapper, color: Color) {
    val thin = 1.dp.toPx()
    for (freq in MINOR_FREQUENCIES) {
        val x = map.xOf(freq)
        drawLine(color.copy(alpha = 0.35f), Offset(x, map.top), Offset(x, map.bottom), thin)
    }
    for (freq in MAJOR_FREQUENCIES) {
        val x = map.xOf(freq)
        drawLine(color, Offset(x, map.top), Offset(x, map.bottom), thin)
    }
    val half = map.rangeDb / 2f
    for (db in floatArrayOf(-map.rangeDb, -half, half, map.rangeDb)) {
        val y = map.yOf(db)
        drawLine(color.copy(alpha = 0.5f), Offset(map.left, y), Offset(map.right, y), thin)
    }
    val zeroY = map.yOf(0f)
    drawLine(color, Offset(map.left, zeroY), Offset(map.right, zeroY), 1.5.dp.toPx())
}

private fun DrawScope.drawLabels(map: GraphMapper, labels: GraphLabels, color: Color) {
    val gap = 4.dp.toPx()
    for ((freq, text) in labels.frequencies) {
        drawText(
            textLayoutResult = text,
            color = color,
            topLeft = Offset(map.xOf(freq) - text.size.width / 2f, map.bottom + gap),
        )
    }
    labels.top(map.rangeDb)?.let { text ->
        drawText(text, color = color, topLeft = Offset(map.left + gap, map.top + gap / 2f))
    }
    drawText(
        textLayoutResult = labels.zero,
        color = color,
        topLeft = Offset(map.left + gap, map.yOf(0f) - labels.zero.size.height - gap / 2f),
    )
    labels.bottom(map.rangeDb)?.let { text ->
        drawText(text, color = color, topLeft = Offset(map.left + gap, map.bottom - text.size.height - gap / 2f))
    }
}
