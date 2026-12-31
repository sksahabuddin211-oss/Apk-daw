package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared top studio toolbar for all Version 2 flagship plugins:
 * Brand • Undo/Redo • A/B + Copy • < Preset Name > • Global Bypass
 */
@Composable
fun V2PluginTopBar(
    brandPrefix: String,
    pluginTitle: String,
    accent: Color,
    bgTop: Color,
    bgBottom: Color,
    presetName: String,
    isSlotB: Boolean,
    bypassed: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleAB: () -> Unit,
    onCopyAB: () -> Unit,
    onPrevPreset: () -> Unit,
    onNextPreset: () -> Unit,
    onToggleBypass: () -> Unit,
    textColor: Color = Color(0xFFF1F5F9)
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .border(0.6.dp, Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(brandPrefix, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = textColor.copy(alpha = 0.85f))
            Text(pluginTitle, fontFamily = MonoFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent)
            Icon(Icons.AutoMirrored.Rounded.Undo, "Undo", tint = textColor.copy(alpha = 0.8f), modifier = Modifier.size(15.dp).clickable(onClick = onUndo))
            Icon(Icons.AutoMirrored.Rounded.Redo, "Redo", tint = textColor.copy(alpha = 0.8f), modifier = Modifier.size(15.dp).clickable(onClick = onRedo))
            HardwareSegBtn(if (isSlotB) "B" else "A", true, if (isSlotB) Color(0xFF38BDF8) else accent, onClick = onToggleAB)
            HardwareSegBtn("COPY", false, accent, onClick = onCopyAB)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prev", tint = textColor, modifier = Modifier.size(18.dp).clickable(onClick = onPrevPreset))
            Text(
                presetName,
                fontFamily = MonoFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(128.dp)
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next", tint = textColor, modifier = Modifier.size(18.dp).clickable(onClick = onNextPreset))
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (bypassed) LedRecordRed else Color(0xFF1A1E26))
                .border(0.8.dp, if (bypassed) LedRecordRed else LedGreenSafe, RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleBypass)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Icon(Icons.Rounded.PowerSettingsNew, "Bypass", tint = if (bypassed) Color.White else LedGreenSafe, modifier = Modifier.size(13.dp))
        }
    }
}

/**
 * Illuminated vintage amber analog VU meter with smooth ballistic needle
 * used in KOBIR TUBE-CL1B and KOBIR MASTER LEVEL.
 */
@Composable
fun VintageAmberVuPanel(
    label: String,
    normValue: Float, // 0..1 needle swing
    peakLit: Boolean = false,
    modifier: Modifier = Modifier
) {
    val n = normValue.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF3E2914), Color(0xFFE7C78C), Color(0xFFD5A96A), Color(0xFF53391E))
                )
            )
            .border(1.8.dp, Color(0xFF161310), RoundedCornerShape(6.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val pivot = Offset(w * 0.5f, h * 1.12f)
            val rad = minOf(w * 0.62f, h * 0.98f)

            // Scale arc (-42 deg to +42 deg)
            val leftRad = (-132.0) * PI / 180.0
            val rightRad = (-48.0) * PI / 180.0
            for (i in 0..14) {
                val frac = i / 14f
                val deg = -132f + frac * 84f
                val rd = deg * PI / 180.0
                val isRed = i >= 10
                val r1 = rad * (if (i % 2 == 0) 0.78f else 0.84f)
                val r2 = rad * 0.95f
                drawLine(
                    color = if (isRed) Color(0xFFB91C1C) else Color(0xFF291D12),
                    start = Offset(pivot.x + (cos(rd) * r1).toFloat(), pivot.y + (sin(rd) * r1).toFloat()),
                    end = Offset(pivot.x + (cos(rd) * r2).toFloat(), pivot.y + (sin(rd) * r2).toFloat()),
                    strokeWidth = if (i % 2 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // Red zone arc bar
            drawArc(
                color = Color(0xFFDC2626),
                startAngle = -72f,
                sweepAngle = 24f,
                useCenter = false,
                topLeft = Offset(pivot.x - rad * 0.90f, pivot.y - rad * 0.90f),
                size = androidx.compose.ui.geometry.Size(rad * 1.8f, rad * 1.8f),
                style = Stroke(width = 3.2.dp.toPx())
            )
            // Needle shadow + crisp dark needle
            val needleDeg = -132f + n * 84f
            val nRad = needleDeg * PI / 180.0
            val tip = Offset(pivot.x + (cos(nRad) * rad * 0.92f).toFloat(), pivot.y + (sin(nRad) * rad * 0.92f).toFloat())
            drawLine(Color.Black.copy(alpha = 0.25f), Offset(pivot.x + 2f, pivot.y), Offset(tip.x + 2f, tip.y), strokeWidth = 2.dp.toPx())
            drawLine(Color(0xFF1A1410), pivot, tip, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            // Pivot cap
            drawCircle(Color(0xFF1C1917), 9.dp.toPx(), Offset(w * 0.5f, h * 0.98f))
            // Keep unused vars referenced cleanly
            @Suppress("UNUSED_EXPRESSION") (leftRad + rightRad)
        }
        Text(
            text = "VU",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF291D12),
            modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
        )
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF291D12),
            modifier = Modifier.align(Alignment.BottomStart).padding(2.dp)
        )
        if (peakLit) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFEF4444))
            )
        }
    }
}
