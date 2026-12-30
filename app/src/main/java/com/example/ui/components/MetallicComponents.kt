package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.DspChainParams
import com.example.audio.DspEngine
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.MetallicBevelHigh
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioPanelMid
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.ln
import kotlin.math.exp

@Composable
fun MetallicCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    highlightCyan: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (highlightCyan) {
        Brush.verticalGradient(listOf(CyanStudio.copy(alpha = 0.85f), MetallicBorder.copy(alpha = 0.85f)))
    } else {
        Brush.verticalGradient(listOf(MetallicBevelHigh.copy(alpha = 0.62f), MetallicBorderSoft.copy(alpha = 0.9f)))
    }
    val surfaceBrush = Brush.verticalGradient(
        listOf(
            StudioPanelLight.copy(alpha = 0.95f),
            StudioPanelMid.copy(alpha = 0.96f),
            StudioPanelDark.copy(alpha = 0.98f)
        )
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(surfaceBrush)
            .border(width = if (highlightCyan) 1.2.dp else 1.dp, brush = borderBrush, shape = shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        content = content
    )
}

@Composable
fun RecessedWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13171D), StudioRackWell)
                )
            )
            .border(1.dp, MetallicBorderSoft.copy(alpha = 0.95f), shape),
        content = content
    )
}

@Composable
fun StudioBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = CyanStudio
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.48f), RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun KobirVinylLogo(
    size: Dp = 148.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(CyanStudio.copy(alpha = 0.25f), StudioVoid)
                )
            )
            .border(
                width = 2.dp,
                brush = Brush.sweepGradient(
                    listOf(BrushedSilverBright, MetallicBorder, CyanStudio, MetallicBorder, BrushedSilverBright)
                ),
                shape = CircleShape
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_kobir_vinyl_logo),
            contentDescription = "Kobir Studio logo",
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun StudioFader(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) BrushedSilverMid else BrushedSilverDim.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) CyanStudio else BrushedSilverDim.copy(alpha = 0.6f)
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = if (enabled) BrushedSilverBright else BrushedSilverDim,
                activeTrackColor = CyanStudio,
                inactiveTrackColor = StudioRackWell,
                disabledActiveTrackColor = CyanStudioDim,
                disabledInactiveTrackColor = StudioRackWell
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        )
    }
}

@Composable
fun EqResponseCurve(
    params: DspChainParams,
    sampleRate: Float = 48000f,
    modifier: Modifier = Modifier
) {
    RecessedWell(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // Horizontal dB grid lines (-12, -6, 0, +6, +12)
            listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                val y = midY - (db / 18f) * (h * 0.45f)
                drawLine(
                    color = if (db == 0f) BrushedSilverDim.copy(alpha = 0.45f) else MetallicBorder.copy(alpha = 0.35f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (db == 0f) 1.5f else 1f
                )
            }

            // Log frequency grid lines
            val minLog = ln(20f)
            val maxLog = ln(20000f)
            listOf(100f, 300f, 1000f, 3000f, 10000f).forEach { freq ->
                val frac = (ln(freq) - minLog) / (maxLog - minLog)
                val x = frac * w
                drawLine(
                    color = MetallicBorder.copy(alpha = 0.35f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
            }

            val points = 80
            val freqs = FloatArray(points) { i ->
                val frac = i.toFloat() / (points - 1)
                exp(minLog + frac * (maxLog - minLog))
            }
            val gains = DspEngine.computeEqCurveDb(params, sampleRate, freqs)

            val strokePath = Path()
            val fillPath = Path()
            for (i in 0 until points) {
                val x = (i.toFloat() / (points - 1)) * w
                val y = midY - (gains[i] / 18f) * (h * 0.45f)
                if (i == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, midY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(CyanStudio.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = strokePath,
                color = CyanStudio,
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = ((ms % 1000L) / 100L).coerceAtLeast(0L)
    return "%02d:%02d.%d".format(mins, secs, tenths)
}

fun formatShortDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}

@Composable
fun StudioSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.headlineSmall,
                color = BrushedSilverBright,
                letterSpacing = 1.6.sp
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = BrushedSilverDim
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
