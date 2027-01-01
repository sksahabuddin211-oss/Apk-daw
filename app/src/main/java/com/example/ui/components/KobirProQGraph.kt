package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.KobirProQEngine
import com.example.audio.PROQ_MAX_BANDS
import com.example.audio.ProQAnalyzerMode
import com.example.audio.ProQBand
import com.example.audio.ProQChannelPlacement
import com.example.audio.ProQFilterType
import com.example.audio.ProQProcessingMode
import com.example.audio.ProQState
import com.example.audio.formatProQFreq
import com.example.audio.proQFreqToLogNorm
import com.example.audio.proQLogNormToFreq
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt

private val NoteNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

private fun freqToNoteName(hz: Float): String {
    if (hz < 16f || hz > 18000f) return ""
    val midi = (69.0 + 12.0 * (ln(hz / 440.0) / ln(2.0))).roundToInt()
    val note = NoteNames[((midi % 12) + 12) % 12]
    val octave = (midi / 12) - 1
    return "$note$octave"
}

/**
 * Reusable zero-allocation drawing state for the Pro-Q 40 Hz real-time graph.
 */
private class ProQGraphScratch(maxCurvePts: Int = 144) {
    val totalDb = DoubleArray(maxCurvePts + 1)
    val staticTotalDb = DoubleArray(maxCurvePts + 1)
    val bandLine = Path()
    val bandFill = Path()
    val masterLine = Path()
    val masterFill = Path()
    val specPath = Path()
    val specStroke = Path()
    val peakPath = Path()
    val refPath = Path()
}

/**
 * Flagship real-time Kobir Pro-Q interactive graph:
 * - Velvety quadratic-Bezier Pre-EQ / Post-EQ FFT spectrum fills with luminous crest gradients
 * - Zero-allocation reusable Path buffers for silky 40 FPS redraws
 * - Glowing master EQ response curve with split boost (warm gold) & cut (cool cyan) shaded fill
 * - Live crosshair guidelines + floating precision HUD pill (Freq • Note • Gain • Q) while dragging
 * - Live Dynamic EQ deflection bar & pulsing ring directly on active dynamic band nodes
 * - Drag nodes (Freq/Gain), double-tap node to reset Gain to 0 dB, tap empty graph to add band, pinch to zoom
 */
@Composable
fun KobirProQGraph(
    state: ProQState,
    displayRangeDb: Float,
    minViewHz: Float,
    maxViewHz: Float,
    specTick: Int,
    preSpectrum: FloatArray,
    postSpectrum: FloatArray,
    peakHoldSpectrum: FloatArray,
    validSpecBins: Int,
    refSpectrum: FloatArray?,
    dynDeltas: FloatArray,
    liveInputDb: Float,
    liveOutputDb: Float,
    onSelectBand: (Int) -> Unit,
    onAddBand: (freqHz: Float, gainDb: Float) -> Unit,
    onMoveBand: (bandId: Int, freqHz: Float, gainDb: Float) -> Unit,
    onZoomRange: (zoomFactor: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val scratch = remember { ProQGraphScratch(144) }

    var draggingBandId by remember { mutableStateOf<Int?>(null) }
    var lastTapBandId by remember { mutableStateOf<Int?>(null) }
    var lastTapTimeMs by remember { mutableStateOf(0L) }

    val labelStyle = remember {
        TextStyle(color = Color(0xFF7D88A3), fontFamily = MonoFontFamily, fontSize = 7.5.sp)
    }
    val hudStyle = remember {
        TextStyle(color = Color(0xFFF8FAFC), fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
    }
    val hudSubStyle = remember {
        TextStyle(color = Color(0xFF94A3B8), fontFamily = MonoFontFamily, fontSize = 7.2.sp)
    }
    val badgeStyle = remember {
        TextStyle(color = Color(0xFF0A0B10), fontFamily = MonoFontFamily, fontSize = 6.8.sp, fontWeight = FontWeight.Bold)
    }
    val gridFreqs = remember { listOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f) }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val fineDash = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 4f), 0f) }
    val bgBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFF14161F), Color(0xFF191C27), Color(0xFF101219)))
    }
    val postFillBrush = remember {
        Brush.verticalGradient(listOf(Color(0x66A78BFA), Color(0x287C3AED), Color(0x060F172A)))
    }
    val preFillBrush = remember {
        Brush.verticalGradient(listOf(Color(0x4038BDF8), Color(0x160284C7), Color(0x040F172A)))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgBrush)
            .border(0.9.dp, Color(0xFF33394D), RoundedCornerShape(6.dp))
            .pointerInput(state.bands, displayRangeDb, minViewHz, maxViewHz) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val padL = 26.dp.toPx()
                    val padR = 32.dp.toPx()
                    val padT = 12.dp.toPx()
                    val padB = 18.dp.toPx()
                    val plotW = (w - padL - padR).coerceAtLeast(1f)
                    val plotH = (h - padT - padB).coerceAtLeast(1f)
                    val midY = padT + plotH * 0.5f

                    // Generous 30.dp hit-test radius for effortless finger dragging on phones
                    val hitRadius = 30.dp.toPx()
                    var hitBand: ProQBand? = null
                    var bestDist = hitRadius
                    for (b in state.bands) {
                        val bx = padL + proQFreqToLogNorm(b.freqHz, minViewHz, maxViewHz) * plotW
                        val by = (midY - (b.gainDb / displayRangeDb) * (plotH * 0.46f))
                            .coerceIn(padT + 8.dp.toPx(), padT + plotH - 8.dp.toPx())
                        val d = hypot(down.position.x - bx, down.position.y - by)
                        if (d < bestDist) {
                            bestDist = d
                            hitBand = b
                        }
                    }

                    if (hitBand != null) {
                        onSelectBand(hitBand.id)
                        draggingBandId = hitBand.id
                    }

                    var moved = false
                    var lastPos = down.position
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val z = event.calculateZoom()
                            if (abs(z - 1f) > 0.015f) {
                                onZoomRange(z)
                                moved = true
                            }
                            pressed.forEach { it.consume() }
                        } else if (pressed.size == 1 && hitBand != null) {
                            val cur = pressed[0].position
                            if (hypot(cur.x - lastPos.x, cur.y - lastPos.y) > 1.2f) {
                                moved = true
                                lastPos = cur
                                val nx = ((cur.x - padL) / plotW).coerceIn(0f, 1f)
                                val freq = proQLogNormToFreq(nx, minViewHz, maxViewHz)
                                val rawGain = ((midY - cur.y) / (plotH * 0.46f)) * displayRangeDb
                                val gain = if (
                                    hitBand.type == ProQFilterType.HIGH_PASS ||
                                    hitBand.type == ProQFilterType.LOW_PASS ||
                                    hitBand.type == ProQFilterType.NOTCH ||
                                    hitBand.type == ProQFilterType.ALL_PASS
                                ) {
                                    0f
                                } else {
                                    rawGain.coerceIn(-30f, 30f)
                                }
                                onMoveBand(hitBand.id, freq, gain)
                            }
                            pressed[0].consume()
                        }
                    } while (event.changes.any { it.pressed })

                    draggingBandId = null

                    if (!moved) {
                        val now = System.currentTimeMillis()
                        if (hitBand != null) {
                            // Double-tap a band node to cleanly reset its gain to 0.0 dB
                            if (lastTapBandId == hitBand.id && (now - lastTapTimeMs) < 320L) {
                                onMoveBand(hitBand.id, hitBand.freqHz, 0f)
                                lastTapBandId = null
                            } else {
                                lastTapBandId = hitBand.id
                                lastTapTimeMs = now
                            }
                        } else if (state.bands.size < PROQ_MAX_BANDS) {
                            val nx = ((down.position.x - padL) / plotW).coerceIn(0f, 1f)
                            val freq = proQLogNormToFreq(nx, minViewHz, maxViewHz)
                            val gain = (((midY - down.position.y) / (plotH * 0.46f)) * displayRangeDb).coerceIn(-24f, 24f)
                            onAddBand(freq, gain)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Observe specTick inside DrawScope so 40 Hz FFT updates ONLY redraw this Canvas (zero parent recomposition!)
            @Suppress("UNUSED_EXPRESSION")
            specTick

            val w = size.width
            val h = size.height
            val padL = 26.dp.toPx()
            val padR = 32.dp.toPx()
            val padT = 12.dp.toPx()
            val padB = 18.dp.toPx()
            val plotW = (w - padL - padR).coerceAtLeast(1f)
            val plotH = (h - padT - padB).coerceAtLeast(1f)
            val midY = padT + plotH * 0.5f
            val rangeDb = displayRangeDb.coerceAtLeast(3f)

            // Subtle spotlight glow behind the selected band
            val selBand = state.bands.firstOrNull { it.id == state.selectedBandId }
            if (selBand != null) {
                val sx = padL + proQFreqToLogNorm(selBand.freqHz, minViewHz, maxViewHz) * plotW
                val sy = (midY - (selBand.gainDb / rangeDb) * (plotH * 0.46f)).coerceIn(padT, padT + plotH)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(selBand.color().copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = plotH * 0.58f
                    ),
                    radius = plotH * 0.58f,
                    center = Offset(sx, sy)
                )
            }

            // 1. Horizontal dB grid + left/right ticks
            val dbSteps = listOf(-1f, -0.5f, 0f, 0.5f, 1f)
            for (frac in dbSteps) {
                val gy = midY - frac * (plotH * 0.46f)
                val isZero = frac == 0f
                drawLine(
                    color = if (isZero) Color(0xFF3E78A3) else Color(0xFF282D3E),
                    start = Offset(padL, gy),
                    end = Offset(padL + plotW, gy),
                    strokeWidth = if (isZero) 1.3.dp.toPx() else 0.7.dp.toPx()
                )
                val dbVal = (frac * rangeDb).roundToInt()
                val txt = if (dbVal > 0) "+$dbVal" else "$dbVal"
                drawText(textMeasurer, txt, Offset(padL + plotW + 3.dp.toPx(), gy - 5.dp.toPx()), labelStyle)
                val specDb = (-6 - ((1f - frac) * 36f)).roundToInt()
                drawText(textMeasurer, "$specDb", Offset(3.dp.toPx(), gy - 5.dp.toPx()), labelStyle)
            }

            // 2. Logarithmic vertical frequency grid
            for (f in gridFreqs) {
                if (f < minViewHz * 0.95f || f > maxViewHz * 1.05f) continue
                val nx = proQFreqToLogNorm(f, minViewHz, maxViewHz)
                val gx = padL + nx * plotW
                drawLine(Color(0xFF262B3B), Offset(gx, padT), Offset(gx, padT + plotH), strokeWidth = 0.7.dp.toPx())
                val lbl = if (f >= 1000f) "${(f / 1000f).roundToInt()}k" else "${f.roundToInt()}"
                drawText(textMeasurer, lbl, Offset(gx - 8.dp.toPx(), padT + plotH + 3.dp.toPx()), labelStyle)
            }

            // 3. Smooth Quadratic-Bezier Real-Time FFT Spectrum Analyzer
            fun drawSmoothSpectrum(data: FloatArray, bins: Int, fillBrush: Brush, strokeColor: Color) {
                val n = minOf(bins, data.size)
                if (n < 3) return
                val fill = scratch.specPath; fill.reset()
                val stroke = scratch.specStroke; stroke.reset()
                val bottomY = padT + plotH
                var prevX = 0f
                var prevY = 0f
                val denom = (n - 1).coerceAtLeast(1).toFloat()
                for (i in 0 until n) {
                    val f = proQLogNormToFreq(i / denom, 10f, 30000f)
                    val x = padL + proQFreqToLogNorm(f, minViewHz, maxViewHz) * plotW
                    val y = bottomY - (data[i].coerceIn(0f, 1f) * plotH * 0.94f)
                    if (i == 0) {
                        fill.moveTo(x, bottomY)
                        fill.lineTo(x, y)
                        stroke.moveTo(x, y)
                    } else {
                        val mx = 0.5f * (prevX + x)
                        val my = 0.5f * (prevY + y)
                        fill.quadraticTo(prevX, prevY, mx, my)
                        stroke.quadraticTo(prevX, prevY, mx, my)
                    }
                    prevX = x
                    prevY = y
                }
                fill.lineTo(prevX, prevY)
                fill.lineTo(prevX, bottomY)
                fill.close()
                stroke.lineTo(prevX, prevY)
                drawPath(fill, fillBrush, style = Fill)
                drawPath(stroke, strokeColor, style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round))
            }

            if (state.analyzerMode != ProQAnalyzerMode.OFF) {
                if (state.analyzerMode == ProQAnalyzerMode.PRE_EQ || state.analyzerMode == ProQAnalyzerMode.PRE_POST) {
                    drawSmoothSpectrum(preSpectrum, validSpecBins, preFillBrush, Color(0x887DD3FC))
                }
                if (state.analyzerMode == ProQAnalyzerMode.POST_EQ || state.analyzerMode == ProQAnalyzerMode.PRE_POST) {
                    drawSmoothSpectrum(postSpectrum, validSpecBins, postFillBrush, Color(0xCCE9D5FF))
                }
                if (state.peakHold && validSpecBins >= 3 && peakHoldSpectrum.isNotEmpty()) {
                    val ph = scratch.peakPath; ph.reset()
                    val n = minOf(validSpecBins, peakHoldSpectrum.size)
                    val denom = (n - 1).coerceAtLeast(1).toFloat()
                    var prevX = 0f; var prevY = 0f
                    for (i in 0 until n) {
                        val f = proQLogNormToFreq(i / denom, 10f, 30000f)
                        val x = padL + proQFreqToLogNorm(f, minViewHz, maxViewHz) * plotW
                        val y = padT + plotH - (peakHoldSpectrum[i].coerceIn(0f, 1f) * plotH * 0.94f)
                        if (i == 0) ph.moveTo(x, y) else ph.quadraticTo(prevX, prevY, 0.5f * (prevX + x), 0.5f * (prevY + y))
                        prevX = x; prevY = y
                    }
                    ph.lineTo(prevX, prevY)
                    drawPath(ph, Color(0x88CBD5E1), style = Stroke(width = 1.dp.toPx(), pathEffect = dash))
                }
            }
            if (state.showRefSpectrum && refSpectrum != null && refSpectrum.isNotEmpty()) {
                val rp = scratch.refPath; rp.reset()
                val n = refSpectrum.size
                val denom = (n - 1).coerceAtLeast(1).toFloat()
                for (i in 0 until n) {
                    val f = proQLogNormToFreq(i / denom, 10f, 30000f)
                    val x = padL + proQFreqToLogNorm(f, minViewHz, maxViewHz) * plotW
                    val y = padT + plotH - (refSpectrum[i].coerceIn(0f, 1f) * plotH * 0.94f)
                    if (i == 0) rp.moveTo(x, y) else rp.lineTo(x, y)
                }
                drawPath(rp, Color(0xCCFACC15), style = Stroke(width = 1.4.dp.toPx(), pathEffect = dash))
            }

            // 4. Individual Colored Band Curves + Combined Master EQ Curve (zero Path alloc!)
            val samplePts = 144
            val totalDb = scratch.totalDb
            for (i in 0..samplePts) totalDb[i] = 0.0
            val naturalPhase = state.processingMode == ProQProcessingMode.NATURAL_PHASE
            val sr = 48000.0

            for ((idx, b) in state.bands.withIndex()) {
                if (!b.enabled) continue
                val dynD = if (idx < dynDeltas.size) dynDeltas[idx].toDouble() else 0.0
                val isSel = b.id == state.selectedBandId
                val bp = scratch.bandLine; bp.reset()
                val fillP = scratch.bandFill; fillP.reset()
                val bColor = b.color()
                for (i in 0..samplePts) {
                    val nx = i.toFloat() / samplePts
                    val freq = proQLogNormToFreq(nx, minViewHz, maxViewHz).toDouble()
                    val mag = KobirProQEngine.evaluateBandMagnitudeDb(b, freq, sr, naturalPhase, dynD)
                    totalDb[i] += mag
                    val x = padL + nx * plotW
                    val y = (midY - (mag.toFloat() / rangeDb) * (plotH * 0.46f)).coerceIn(padT, padT + plotH)
                    if (i == 0) {
                        bp.moveTo(x, y)
                        fillP.moveTo(x, midY)
                        fillP.lineTo(x, y)
                    } else {
                        bp.lineTo(x, y)
                        fillP.lineTo(x, y)
                    }
                }
                fillP.lineTo(padL + plotW, midY)
                fillP.close()
                if (isSel) {
                    drawPath(
                        fillP,
                        Brush.verticalGradient(listOf(bColor.copy(alpha = 0.30f), bColor.copy(alpha = 0.06f), bColor.copy(alpha = 0.24f)))
                    )
                }
                drawPath(
                    bp,
                    bColor.copy(alpha = if (isSel) 0.95f else 0.46f),
                    style = Stroke(width = if (isSel) 2.0.dp.toPx() else 1.0.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Combined Master EQ Response Curve with luminous glow
            val masterCurve = scratch.masterLine; masterCurve.reset()
            val masterFill = scratch.masterFill; masterFill.reset()
            for (i in 0..samplePts) {
                val nx = i.toFloat() / samplePts
                val x = padL + nx * plotW
                val y = (midY - (totalDb[i].toFloat() / rangeDb) * (plotH * 0.46f)).coerceIn(padT, padT + plotH)
                if (i == 0) {
                    masterCurve.moveTo(x, y)
                    masterFill.moveTo(x, midY)
                    masterFill.lineTo(x, y)
                } else {
                    masterCurve.lineTo(x, y)
                    masterFill.lineTo(x, y)
                }
            }
            masterFill.lineTo(padL + plotW, midY)
            masterFill.close()
            val bypassDim = if (state.globalBypass) 0.30f else 1f
            drawPath(
                masterFill,
                Brush.verticalGradient(
                    listOf(Color(0x36F5B638).copy(alpha = 0.22f * bypassDim), Color.Transparent, Color(0x3038BDF8).copy(alpha = 0.16f * bypassDim))
                )
            )
            drawPath(masterCurve, Color(0xFFF5B638).copy(alpha = 0.32f * bypassDim), style = Stroke(width = 6.2.dp.toPx(), cap = StrokeCap.Round))
            drawPath(masterCurve, Color(0xFFFFF8E7).copy(alpha = 0.96f * bypassDim), style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))

            // 5. Crosshair Guide Lines while actively dragging a node
            val draggedBand = draggingBandId?.let { id -> state.bands.firstOrNull { it.id == id } }
            if (draggedBand != null) {
                val dx = padL + proQFreqToLogNorm(draggedBand.freqHz, minViewHz, maxViewHz) * plotW
                val dy = (midY - (draggedBand.gainDb / rangeDb) * (plotH * 0.46f)).coerceIn(padT, padT + plotH)
                drawLine(draggedBand.color().copy(alpha = 0.45f), Offset(dx, padT), Offset(dx, padT + plotH), strokeWidth = 0.9.dp.toPx(), pathEffect = fineDash)
                drawLine(draggedBand.color().copy(alpha = 0.45f), Offset(padL, dy), Offset(padL + plotW, dy), strokeWidth = 0.9.dp.toPx(), pathEffect = fineDash)
            }

            // 6. Draggable Colorful EQ Nodes + Live Dynamic EQ Deflection Indicators
            for ((idx, b) in state.bands.withIndex()) {
                val nx = proQFreqToLogNorm(b.freqHz, minViewHz, maxViewHz)
                val cx = padL + nx * plotW
                val cy = (midY - (b.gainDb / rangeDb) * (plotH * 0.46f)).coerceIn(padT + 8.dp.toPx(), padT + plotH - 8.dp.toPx())
                val isSel = b.id == state.selectedBandId
                val isDrag = b.id == draggingBandId
                val nodeColor = if (b.enabled) b.color() else Color(0xFF64748B)
                val dynD = if (idx < dynDeltas.size) dynDeltas[idx] else 0f

                // Live Dynamic EQ deflection bar extending vertically from node!
                if (b.enabled && b.dynEnabled && abs(dynD) > 0.15f) {
                    val dynY = (midY - ((b.gainDb + dynD) / rangeDb) * (plotH * 0.46f)).coerceIn(padT + 4.dp.toPx(), padT + plotH - 4.dp.toPx())
                    drawLine(
                        color = if (dynD < 0f) Color(0xFF38BDF8) else Color(0xFFF5B638),
                        start = Offset(cx, cy),
                        end = Offset(cx, dynY),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(Color.White.copy(alpha = 0.9f), radius = 3.2.dp.toPx(), center = Offset(cx, dynY))
                }

                if (isSel || isDrag) {
                    val haloR = if (isDrag) 20.dp.toPx() else 15.dp.toPx()
                    drawCircle(nodeColor.copy(alpha = if (isDrag) 0.36f else 0.25f), radius = haloR, center = Offset(cx, cy))
                    drawCircle(Color.White, radius = if (isDrag) 11.dp.toPx() else 9.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
                }
                if (b.solo) {
                    drawCircle(Color(0xFFFACC15), radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
                }
                if (b.dynEnabled) {
                    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.7f), radius = 11.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx(), pathEffect = fineDash))
                }
                drawCircle(nodeColor, radius = if (isDrag) 8.dp.toPx() else 6.8.dp.toPx(), center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.8f), radius = 2.1.dp.toPx(), center = Offset(cx, cy))

                if (b.placement != ProQChannelPlacement.STEREO) {
                    val tag = b.placement.badge
                    drawCircle(Color(0xFFE2E8F0), radius = 5.4.dp.toPx(), center = Offset(cx - 10.dp.toPx(), cy))
                    drawText(textMeasurer, tag.take(1), Offset(cx - 12.1.dp.toPx(), cy - 4.1.dp.toPx()), badgeStyle)
                }
            }

            // 7. Floating Precision HUD Pill right next to the dragged node (Freq • Pitch • Gain • Q)
            if (draggedBand != null) {
                val dx = padL + proQFreqToLogNorm(draggedBand.freqHz, minViewHz, maxViewHz) * plotW
                val dy = (midY - (draggedBand.gainDb / rangeDb) * (plotH * 0.46f)).coerceIn(padT, padT + plotH)
                val hudW = 108.dp.toPx()
                val hudH = 30.dp.toPx()
                val hx = if (dx + hudW + 14.dp.toPx() < padL + plotW) dx + 14.dp.toPx() else dx - hudW - 14.dp.toPx()
                val hy = (dy - hudH * 0.5f).coerceIn(padT + 2.dp.toPx(), padT + plotH - hudH - 2.dp.toPx())
                drawRoundRect(
                    color = Color(0xE80F172A),
                    topLeft = Offset(hx, hy),
                    size = Size(hudW, hudH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawRoundRect(
                    color = draggedBand.color().copy(alpha = 0.9f),
                    topLeft = Offset(hx, hy),
                    size = Size(hudW, hudH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                val note = freqToNoteName(draggedBand.freqHz)
                val sign = if (draggedBand.gainDb >= 0f) "+" else ""
                val topLine = "${formatProQFreq(draggedBand.freqHz)}  ${sign}${"%.1f".format(draggedBand.gainDb)}dB"
                val botLine = "Q ${"%.2f".format(draggedBand.q)}  ${if (note.isNotEmpty()) "• $note" else ""}"
                drawText(textMeasurer, topLine, Offset(hx + 6.dp.toPx(), hy + 3.dp.toPx()), hudStyle)
                drawText(textMeasurer, botLine, Offset(hx + 6.dp.toPx(), hy + 16.dp.toPx()), hudSubStyle)
            }

            // 8. Slim Integrated Right-Edge Live IN / OUT Level Meter Bars
            val meterX = w - 8.dp.toPx()
            val meterW = 2.6.dp.toPx()
            val meterTop = padT + 2.dp.toPx()
            val meterH = plotH - 4.dp.toPx()
            val inNorm = ((liveInputDb + 60f) / 60f).coerceIn(0f, 1f)
            val outNorm = ((liveOutputDb + 60f) / 60f).coerceIn(0f, 1f)
            drawRoundRect(Color(0xFF1F2433), Offset(meterX - 4.dp.toPx(), meterTop), Size(meterW, meterH), CornerRadius(2f, 2f))
            drawRoundRect(Color(0xFF1F2433), Offset(meterX, meterTop), Size(meterW, meterH), CornerRadius(2f, 2f))
            val inH = meterH * inNorm
            val outH = meterH * outNorm
            drawRoundRect(
                color = if (liveInputDb > -1f) Color(0xFFFF5252) else Color(0xFF38BDF8),
                topLeft = Offset(meterX - 4.dp.toPx(), meterTop + meterH - inH),
                size = Size(meterW, inH),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = if (liveOutputDb > -1f) Color(0xFFFF5252) else Color(0xFF4ADE80),
                topLeft = Offset(meterX, meterTop + meterH - outH),
                size = Size(meterW, outH),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}
