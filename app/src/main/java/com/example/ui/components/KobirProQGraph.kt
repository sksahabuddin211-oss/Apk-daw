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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.audio.proQFreqToLogNorm
import com.example.audio.proQLogNormToFreq
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Interactive flagship Pro-Q dark-graphite EQ graph:
 * - Pre-EQ / Post-EQ high-res FFT spectrum + Peak Hold + Reference Spectrum overlay
 * - Individual colored band curves + bright combined master response curve
 * - Live Dynamic EQ gain deflection indicator
 * - Drag nodes (Freq/Gain), tap empty canvas to add band, pinch to zoom frequency span
 */
@Composable
fun KobirProQGraph(
    state: ProQState,
    minViewHz: Float,
    maxViewHz: Float,
    preSpectrum: FloatArray,
    postSpectrum: FloatArray,
    peakHoldSpectrum: FloatArray,
    refSpectrum: FloatArray?,
    dynDeltas: FloatArray,
    onSelectBand: (Int) -> Unit,
    onAddBand: (freqHz: Float, gainDb: Float) -> Unit,
    onMoveBand: (bandId: Int, freqHz: Float, gainDb: Float) -> Unit,
    onZoomRange: (zoomFactor: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = remember {
        TextStyle(color = Color(0xFF7B8196), fontFamily = MonoFontFamily, fontSize = 8.sp)
    }
    val badgeStyle = remember {
        TextStyle(color = Color(0xFF0A0B10), fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold)
    }
    val gridFreqs = remember { listOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f) }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1D1E26), Color(0xFF23212B), Color(0xFF191922))
                )
            )
            .border(0.8.dp, Color(0xFF3E4050), RoundedCornerShape(4.dp))
            .pointerInput(state.bands, state.displayRangeDb, minViewHz, maxViewHz) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val padL = 26.dp.toPx()
                    val padR = 26.dp.toPx()
                    val padT = 10.dp.toPx()
                    val padB = 18.dp.toPx()
                    val plotW = (w - padL - padR).coerceAtLeast(1f)
                    val plotH = (h - padT - padB).coerceAtLeast(1f)
                    val midY = padT + plotH * 0.5f

                    // Hit-test nearest EQ node
                    val hitRadius = 24.dp.toPx()
                    var hitBand: ProQBand? = null
                    var bestDist = hitRadius
                    for (b in state.bands) {
                        val bx = padL + proQFreqToLogNorm(b.freqHz, minViewHz, maxViewHz) * plotW
                        val by = midY - (b.gainDb / state.displayRangeDb) * (plotH * 0.48f)
                        val d = hypot(down.position.x - bx, down.position.y - by)
                        if (d < bestDist) {
                            bestDist = d
                            hitBand = b
                        }
                    }

                    if (hitBand != null) {
                        onSelectBand(hitBand.id)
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
                            if (hypot(cur.x - lastPos.x, cur.y - lastPos.y) > 1.5f) {
                                moved = true
                                lastPos = cur
                                val nx = ((cur.x - padL) / plotW).coerceIn(0f, 1f)
                                val freq = proQLogNormToFreq(nx, minViewHz, maxViewHz)
                                val rawGain = ((midY - cur.y) / (plotH * 0.48f)) * state.displayRangeDb
                                val gain = if (hitBand.type == ProQFilterType.HIGH_PASS || hitBand.type == ProQFilterType.LOW_PASS || hitBand.type == ProQFilterType.NOTCH || hitBand.type == ProQFilterType.ALL_PASS) {
                                    0f
                                } else {
                                    rawGain.coerceIn(-30f, 30f)
                                }
                                onMoveBand(hitBand.id, freq, gain)
                            }
                            pressed[0].consume()
                        }
                    } while (event.changes.any { it.pressed })

                    if (!moved && hitBand == null && state.bands.size < PROQ_MAX_BANDS) {
                        val nx = ((down.position.x - padL) / plotW).coerceIn(0f, 1f)
                        val freq = proQLogNormToFreq(nx, minViewHz, maxViewHz)
                        val gain = (((midY - down.position.y) / (plotH * 0.48f)) * state.displayRangeDb).coerceIn(-24f, 24f)
                        onAddBand(freq, gain)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val padL = 26.dp.toPx(); val padR = 26.dp.toPx()
            val padT = 10.dp.toPx(); val padB = 18.dp.toPx()
            val plotW = (w - padL - padR).coerceAtLeast(1f)
            val plotH = (h - padT - padB).coerceAtLeast(1f)
            val midY = padT + plotH * 0.5f
            val rangeDb = state.displayRangeDb.coerceAtLeast(3f)

            // 1. Horizontal dB grid + left/right ticks
            val dbSteps = listOf(-1f, -0.5f, 0f, 0.5f, 1f)
            for (frac in dbSteps) {
                val gy = midY - frac * (plotH * 0.46f)
                val isZero = frac == 0f
                drawLine(
                    color = if (isZero) Color(0xFF3E6C8F) else Color(0xFF343544),
                    start = Offset(padL, gy),
                    end = Offset(padL + plotW, gy),
                    strokeWidth = if (isZero) 1.4.dp.toPx() else 0.7.dp.toPx()
                )
                val dbVal = (frac * rangeDb).roundToInt()
                val txt = if (dbVal > 0) "+$dbVal" else "$dbVal"
                drawText(textMeasurer, txt, Offset(padL + plotW + 3.dp.toPx(), gy - 5.dp.toPx()), labelStyle)
                val specDb = (-9 - ((1f - frac) * 32f)).roundToInt()
                drawText(textMeasurer, "$specDb", Offset(3.dp.toPx(), gy - 5.dp.toPx()), labelStyle)
            }

            // 2. Logarithmic vertical frequency grid
            for (f in gridFreqs) {
                if (f < minViewHz * 0.95f || f > maxViewHz * 1.05f) continue
                val nx = proQFreqToLogNorm(f, minViewHz, maxViewHz)
                val gx = padL + nx * plotW
                drawLine(Color(0xFF333443), Offset(gx, padT), Offset(gx, padT + plotH), strokeWidth = 0.7.dp.toPx())
                val lbl = if (f >= 1000f) "${(f / 1000f).roundToInt()}k" else "${f.roundToInt()}"
                drawText(textMeasurer, lbl, Offset(gx - 8.dp.toPx(), padT + plotH + 3.dp.toPx()), labelStyle)
            }

            // 3. Real-time Pre-EQ / Post-EQ FFT Spectrum Analyzer + Peak Hold + Reference overlay
            if (state.analyzerMode != ProQAnalyzerMode.OFF) {
                fun drawSpectrumFill(data: FloatArray, fillColor: Color, lineColor: Color) {
                    if (data.isEmpty()) return
                    val path = Path()
                    val stroke = Path()
                    for (i in data.indices) {
                        val f = proQLogNormToFreq(i.toFloat() / (data.size - 1).coerceAtLeast(1), 10f, 30000f)
                        val nx = proQFreqToLogNorm(f, minViewHz, maxViewHz)
                        val x = padL + nx * plotW
                        val y = padT + plotH - (data[i].coerceIn(0f, 1f) * plotH * 0.95f)
                        if (i == 0) {
                            path.moveTo(x, padT + plotH)
                            path.lineTo(x, y)
                            stroke.moveTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            stroke.lineTo(x, y)
                        }
                    }
                    path.lineTo(padL + plotW, padT + plotH)
                    path.close()
                    drawPath(path, fillColor, style = Fill)
                    drawPath(stroke, lineColor, style = Stroke(width = 1.2.dp.toPx()))
                }
                if (state.analyzerMode == ProQAnalyzerMode.PRE_EQ || state.analyzerMode == ProQAnalyzerMode.PRE_POST) {
                    drawSpectrumFill(preSpectrum, Color(0x285B647F), Color(0x7094A3B8))
                }
                if (state.analyzerMode == ProQAnalyzerMode.POST_EQ || state.analyzerMode == ProQAnalyzerMode.PRE_POST) {
                    drawSpectrumFill(postSpectrum, Color(0x408F86A8), Color(0xAAD1CBE0))
                }
                if (state.peakHold && peakHoldSpectrum.isNotEmpty()) {
                    val ph = Path()
                    for (i in peakHoldSpectrum.indices) {
                        val f = proQLogNormToFreq(i.toFloat() / (peakHoldSpectrum.size - 1).coerceAtLeast(1), 10f, 30000f)
                        val x = padL + proQFreqToLogNorm(f, minViewHz, maxViewHz) * plotW
                        val y = padT + plotH - (peakHoldSpectrum[i].coerceIn(0f, 1f) * plotH * 0.95f)
                        if (i == 0) ph.moveTo(x, y) else ph.lineTo(x, y)
                    }
                    drawPath(ph, Color(0x88E2E8F0), style = Stroke(width = 1.dp.toPx(), pathEffect = dash))
                }
            }
            if (state.showRefSpectrum && refSpectrum != null && refSpectrum.isNotEmpty()) {
                val rp = Path()
                for (i in refSpectrum.indices) {
                    val f = proQLogNormToFreq(i.toFloat() / (refSpectrum.size - 1).coerceAtLeast(1), 10f, 30000f)
                    val x = padL + proQFreqToLogNorm(f, minViewHz, maxViewHz) * plotW
                    val y = padT + plotH - (refSpectrum[i].coerceIn(0f, 1f) * plotH * 0.95f)
                    if (i == 0) rp.moveTo(x, y) else rp.lineTo(x, y)
                }
                drawPath(rp, Color(0xCCFACC15), style = Stroke(width = 1.4.dp.toPx(), pathEffect = dash))
            }

            // 4. Individual colored band curves + Combined Master EQ Curve
            val samplePts = 140
            val totalDb = DoubleArray(samplePts + 1)
            val naturalPhase = state.processingMode == ProQProcessingMode.NATURAL_PHASE
            val sr = 48000.0

            for ((idx, b) in state.bands.withIndex()) {
                if (!b.enabled) continue
                val dynD = if (idx < dynDeltas.size) dynDeltas[idx].toDouble() else 0.0
                val isSel = b.id == state.selectedBandId
                val bp = Path()
                val fillP = Path()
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
                    drawPath(fillP, bColor.copy(alpha = 0.22f))
                }
                drawPath(bp, bColor.copy(alpha = if (isSel) 0.9f else 0.45f), style = Stroke(width = if (isSel) 1.9.dp.toPx() else 1.dp.toPx()))
            }

            // Combined master response curve (bright yellow/white/red glow like flagship Pro-Q)
            val masterCurve = Path()
            val masterFill = Path()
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
            val bypassDim = if (state.globalBypass) 0.35f else 1f
            drawPath(masterFill, Color(0x28F87171).copy(alpha = 0.16f * bypassDim))
            drawPath(masterCurve, Color(0x55F97316).copy(alpha = 0.55f * bypassDim), style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round))
            drawPath(masterCurve, Color(0xFFFFF5E1).copy(alpha = 0.95f * bypassDim), style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round))

            // 5. Draggable Colorful EQ Nodes
            for (b in state.bands) {
                val nx = proQFreqToLogNorm(b.freqHz, minViewHz, maxViewHz)
                val cx = padL + nx * plotW
                val cy = (midY - (b.gainDb / rangeDb) * (plotH * 0.46f)).coerceIn(padT + 8.dp.toPx(), padT + plotH - 8.dp.toPx())
                val isSel = b.id == state.selectedBandId
                val nodeColor = if (b.enabled) b.color() else Color(0xFF64748B)
                if (isSel) {
                    drawCircle(nodeColor.copy(alpha = 0.28f), radius = 15.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(Color.White, radius = 9.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
                }
                if (b.solo) {
                    drawCircle(Color(0xFFFACC15), radius = 11.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.5.dp.toPx()))
                }
                drawCircle(nodeColor, radius = 7.dp.toPx(), center = Offset(cx, cy))
                if (b.placement != ProQChannelPlacement.STEREO) {
                    val tag = b.placement.badge
                    drawCircle(Color(0xFFE2E8F0), radius = 5.5.dp.toPx(), center = Offset(cx - 10.dp.toPx(), cy))
                    drawText(textMeasurer, tag.take(1), Offset(cx - 12.2.dp.toPx(), cy - 4.2.dp.toPx()), badgeStyle)
                }
            }
        }
    }
}
