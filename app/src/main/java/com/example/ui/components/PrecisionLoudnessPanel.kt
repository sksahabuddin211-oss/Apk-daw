package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawMeterSnapshot
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily

/**
 * Broadcast-accurate ITU-R BS.1770-4 Loudness & 4x Oversampled True-Peak Meter readout.
 * Designed for compact Mastering rack bridges while showing exact M, S, I, LRA, TP & Peak-Hold.
 */
@Composable
fun PrecisionLoudnessPanel(
    meters: DawMeterSnapshot,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mLufs = meters.masterLufs
    val sLufs = meters.masterShortTermLufs
    val iLufs = meters.masterIntegratedLufs
    val lra = meters.masterLraLu
    val tp = meters.truePeakDbtp
    val hold = meters.truePeakHoldDbtp
    val isClip = hold >= -0.05f || meters.isClipping

    val tpColor = when {
        hold >= -0.05f -> LedRecordRed
        hold >= -1.0f -> LedAmberWarn
        else -> LedGreenSafe
    }
    val iColor = when {
        iLufs > -8.5f -> LedRecordRed
        iLufs > -12.0f -> LedAmberWarn
        iLufs > -60f -> Color(0xFF60A5FA)
        else -> Color(0xFF64748B)
    }

    fun fmtLufs(v: Float): String = if (v <= -60f) "--.-" else "%.1f".format(v)
    fun fmtTp(v: Float): String = if (v <= -60f) "--.--" else "${if (v >= 0f) "+" else ""}${"%.2f".format(v)}"

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0D12))
            .border(1.dp, if (isClip) LedRecordRed else Color(0xFF2D3748), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Header row: BS.1770 badge + Clip LED
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BS.1770-4",
                fontFamily = MonoFontFamily,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF64748B),
                letterSpacing = 0.5.sp
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isClip) LedRecordRed else Color(0xFF1E293B))
            )
        }

        // Primary Integrated LUFS readout
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "I-LUFS",
                fontFamily = MonoFontFamily,
                fontSize = 6.5.sp,
                color = Color(0xFF94A3B8)
            )
            Text(
                text = fmtLufs(iLufs),
                fontFamily = MonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = iColor,
                modifier = Modifier.testTag("meter_integrated_lufs")
            )
        }

        // Target Bar (-36 .. 0 LUFS) with -14 LUFS Streaming tick
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF131820))
                .border(0.6.dp, Color(0xFF2B3547), RoundedCornerShape(4.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val norm = ((mLufs + 36f) / 36f).coerceIn(0f, 1f)
                val fillW = norm * w
                if (fillW > 1f) {
                    val barColor = when {
                        mLufs > -9f -> LedRecordRed
                        mLufs > -13f -> LedAmberWarn
                        else -> CyanStudio
                    }
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(LedGreenSafe, barColor)),
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
                // -14 LUFS streaming reference tick
                val tickX = ((-14f + 36f) / 36f) * w
                drawLine(Color.White.copy(alpha = 0.85f), Offset(tickX, 0f), Offset(tickX, h), strokeWidth = 1.6f)
            }
        }

        // Momentary & Short-Term grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LoudnessMiniCell("M", fmtLufs(mLufs), Color(0xFFE2E8F0))
            LoudnessMiniCell("S", fmtLufs(sLufs), Color(0xFF93C5FD))
            LoudnessMiniCell("LRA", if (lra <= 0.05f) "--" else "%.1f".format(lra), Color(0xFFA7F3D0))
        }

        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(Color(0xFF1E2633))
        )

        // 4x Oversampled True Peak & Peak Hold
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("TRUE PK", fontFamily = MonoFontFamily, fontSize = 6.sp, color = Color(0xFF64748B))
                Text(
                    fmtTp(tp),
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (tp >= -0.05f) LedRecordRed else Color(0xFFE2E8F0)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("HOLD", fontFamily = MonoFontFamily, fontSize = 6.sp, color = Color(0xFF64748B))
                Text(
                    fmtTp(hold),
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColor,
                    modifier = Modifier.testTag("meter_true_peak_hold")
                )
            }
        }

        // Reset Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(22.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isClip) Color(0xFF7F1D1D) else Color(0xFF1E293B))
                .border(0.7.dp, if (isClip) LedRecordRed else Color(0xFF475569), RoundedCornerShape(4.dp))
                .clickable(onClick = onReset)
                .testTag("meter_loudness_reset_btn"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isClip) "CLIP • RESET" else "RESET",
                fontFamily = MonoFontFamily,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun LoudnessMiniCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 5.8.sp, color = Color(0xFF64748B))
        Text(value, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
