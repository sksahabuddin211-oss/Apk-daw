package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawMeterSnapshot
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs

/**
 * Pro Mastering Analyzer Bridge:
 * - Real-time 32-band logarithmic FFT Spectrum Analyzer
 * - Live Lissajous Stereo Goniometer (Vectorscope)
 * - Phase Correlation Bar (-1 cancel .. 0 wide .. +1 mono) + Mid/Side dB readout
 */
@Composable
fun MasteringAnalyzerCard(
    meters: DawMeterSnapshot,
    modifier: Modifier = Modifier
) {
    val phase = meters.masterPhaseCorr.coerceIn(-1f, 1f)
    val phaseColor = when {
        phase < -0.1f -> LedRecordRed
        phase < 0.25f -> LedAmberWarn
        else -> LedGreenSafe
    }
    val midText = if (meters.masterMidDb <= -58f) "--" else "${"%.1f".format(meters.masterMidDb)}"
    val sideText = if (meters.masterSideDb <= -58f) "--" else "${"%.1f".format(meters.masterSideDb)}"

    WavesRackUnitChassis(
        title = "FFT • GONIOMETER • PHASE",
        subtitle = "MID $midText dB  •  SIDE $sideText dB  •  CORR ${if (phase >= 0f) "+" else ""}${"%.2f".format(phase)}",
        faceplateTop = Color(0xFF1A1F29),
        faceplateMid = Color(0xFF12161E),
        faceplateBottom = Color(0xFF0B0E14),
        bezelColor = Color(0xFF3E4B63),
        titleColor = Color(0xFFE0F2FE),
        accentColor = CyanStudio,
        enabled = true,
        onToggleEnabled = {},
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 32-Band FFT Spectrum Analyzer
            Box(
                modifier = Modifier
                    .weight(1.5f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF080A0F))
                    .border(0.8.dp, Color(0xFF2B364A), RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    // Subtle dB grid lines
                    for (g in 1..3) {
                        val gy = h * (g / 4f)
                        drawLine(Color(0xFF1C2433), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                    }
                    val bins = meters.masterSpectrumBins
                    val count = 32
                    val gap = 2.dp.toPx()
                    val bw = ((w - gap * (count - 1)) / count).coerceAtLeast(1f)
                    for (i in 0 until count) {
                        val v = if (i < bins.size) bins[i].coerceIn(0f, 1f) else 0.02f
                        val bh = (v * h * 0.92f).coerceAtLeast(2f)
                        val x = i * (bw + gap)
                        val color = when {
                            v > 0.85f -> LedRecordRed
                            v > 0.65f -> LedAmberWarn
                            else -> CyanStudio
                        }
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(color, color.copy(alpha = 0.25f))),
                            topLeft = Offset(x, h - bh),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                }
                Text(
                    "32-BAND FFT  30Hz — 18kHz",
                    fontFamily = MonoFontFamily,
                    fontSize = 7.sp,
                    color = Color(0xFF64748B),
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

            // Live Lissajous Stereo Goniometer
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF080A0F))
                    .border(0.8.dp, Color(0xFF2B364A), RoundedCornerShape(8.dp))
                    .padding(4.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val cx = w * 0.5f; val cy = h * 0.5f
                    val rad = minOf(w, h) * 0.44f
                    drawCircle(Color(0xFF1E293B), radius = rad, center = Offset(cx, cy), style = Stroke(1f))
                    // L/R diagonal axes
                    drawLine(Color(0xFF1E293B), Offset(cx - rad, cy - rad), Offset(cx + rad, cy + rad), 1f)
                    drawLine(Color(0xFF1E293B), Offset(cx + rad, cy - rad), Offset(cx - rad, cy + rad), 1f)
                    drawLine(Color(0xFF263349), Offset(cx, cy - rad), Offset(cx, cy + rad), 1f)

                    val pts = meters.masterScopePoints
                    if (pts.size >= 4) {
                        val path = Path()
                        val pairs = pts.size / 2
                        for (i in 0 until pairs) {
                            val lv = pts[i * 2].coerceIn(-1f, 1f)
                            val rv = pts[i * 2 + 1].coerceIn(-1f, 1f)
                            // Classic 45-degree rotated vectorscope (Mid vertical, Side horizontal)
                            val x = cx + ((lv - rv) * 0.72f * rad)
                            val y = cy - ((lv + rv) * 0.72f * rad)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = phaseColor.copy(alpha = 0.85f), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
                    } else {
                        drawCircle(CyanStudio.copy(alpha = 0.35f), radius = 3.dp.toPx(), center = Offset(cx, cy))
                    }
                }
                Text("L   R", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF64748B), modifier = Modifier.align(Alignment.TopCenter))
                Text("SCOPE", fontFamily = MonoFontFamily, fontSize = 6.5.sp, color = Color(0xFF475569), modifier = Modifier.align(Alignment.BottomCenter))
            }
        }

        // Phase Correlation Bar (-1 .. 0 .. +1)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("-1 PHASE", fontFamily = MonoFontFamily, fontSize = 7.sp, color = if (phase < -0.1f) LedRecordRed else Color(0xFF64748B))
                Text(
                    when {
                        phase < -0.1f -> "PHASE ISSUE"
                        abs(phase) < 0.2f -> "ULTRA WIDE"
                        phase > 0.85f -> "MONO SAFE"
                        else -> "BALANCED STEREO"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = phaseColor
                )
                Text("+1 MONO", fontFamily = MonoFontFamily, fontSize = 7.sp, color = LedGreenSafe)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF0A0D12))
                    .border(0.7.dp, Color(0xFF2E384D), RoundedCornerShape(5.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val centerX = w * 0.5f
                    drawLine(Color(0xFF475569), Offset(centerX, 0f), Offset(centerX, h), 1.5f)
                    val endX = ((phase + 1f) * 0.5f).coerceIn(0f, 1f) * w
                    val left = minOf(centerX, endX)
                    val barW = abs(endX - centerX).coerceAtLeast(3f)
                    drawRoundRect(
                        color = phaseColor,
                        topLeft = Offset(left, 1.5.dp.toPx()),
                        size = Size(barW, h - 3.dp.toPx()),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }
    }
}
