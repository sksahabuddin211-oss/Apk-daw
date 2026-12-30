package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.MeterTelemetry
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedClipRed
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.MetallicBevelHigh
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.VuCyanBottom
import com.example.ui.theme.VuCyanTop
import com.example.ui.theme.VuInkDark
import com.example.ui.theme.VuIvoryBottom
import com.example.ui.theme.VuIvoryTop
import com.example.ui.theme.VuNeedleTip
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Photorealistic Analog Needle VU Meter driven strictly by real AudioRecord / AudioTrack telemetry.
 * Calibrated from -20 VU to +3 VU with green/amber/red zones, peak indicator, and clipping latch.
 */
@Composable
fun AnalogVuMeter(
    telemetry: MeterTelemetry,
    modifier: Modifier = Modifier,
    cyanBacklight: Boolean = false,
    onResetClip: () -> Unit = {}
) {
    val targetNeedleNorm = vuDbToFraction(telemetry.vuDb)
    val animatedNeedle by animateFloatAsState(
        targetValue = targetNeedleNorm,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "vu_needle"
    )

    val peakActive = telemetry.peakHoldDb > -6f
    val clipActive = telemetry.isClipping

    val chassisShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(chassisShape)
            .background(
                Brush.verticalGradient(
                    listOf(StudioPanelLight, StudioPanelDark, Color(0xFF232428))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(MetallicBevelHigh, MetallicBorder)),
                shape = chassisShape
            )
            .padding(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top hardware header with Peak & Clip LEDs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ANALOG VU",
                        style = MaterialTheme.typography.labelLarge,
                        color = BrushedSilverBright,
                        fontSize = 11.sp,
                        letterSpacing = 1.6.sp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "0 VU = -18 dBFS",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrushedSilverDim,
                        fontSize = 9.5.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedIndicator(label = "PEAK", active = peakActive, activeColor = LedAmberWarn)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onResetClip)
                            .testTag("vu_clip_reset")
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (clipActive) LedClipRed else Color(0xFF452426)
                                )
                                .border(0.8.dp, BrushedSilverDim.copy(alpha = 0.5f), CircleShape)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (clipActive) "CLIP!" else "CLIP",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clipActive) LedClipRed else BrushedSilverDim,
                            fontWeight = if (clipActive) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 9.5.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Dial window with bezel shadow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF15181C))
                    .border(1.5.dp, MetallicBorder, RoundedCornerShape(8.dp))
                    .padding(3.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(9.dp))
                ) {
                    val w = size.width
                    val h = size.height

                    // Backlit dial face
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = if (cyanBacklight) {
                                listOf(VuCyanTop, VuCyanBottom)
                            } else {
                                listOf(VuIvoryTop, VuIvoryBottom)
                            },
                            center = Offset(w * 0.5f, h * 0.35f),
                            radius = w * 0.72f
                        ),
                        cornerRadius = CornerRadius(14f, 14f)
                    )

                    val pivotX = w * 0.5f
                    val pivotY = h * 1.18f
                    val radius = h * 0.94f
                    val startAngleDeg = -132f
                    val sweepTotalDeg = 84f // -132° to -48°

                    fun vuToAngleDeg(frac: Float): Float = startAngleDeg + frac * sweepTotalDeg
                    fun pointAt(frac: Float, r: Float): Offset {
                        val rad = vuToAngleDeg(frac) * PI / 180.0
                        return Offset(
                            x = pivotX + (cos(rad) * r).toFloat(),
                            y = pivotY + (sin(rad) * r).toFloat()
                        )
                    }

                    val inkColor = if (cyanBacklight) BrushedSilverBright else VuInkDark
                    val greenZone = LedGreenSafe
                    val amberZone = LedAmberWarn
                    val redZone = LedClipRed

                    // Colored zone arcs: -20..0 green, 0..+1 amber, +1..+3 red
                    val zeroFrac = vuDbToFraction(0f)
                    val plusOneFrac = vuDbToFraction(1f)
                    val arcSize = Size(radius * 2f, radius * 2f)
                    val arcTopLeft = Offset(pivotX - radius, pivotY - radius)

                    drawArc(
                        color = greenZone,
                        startAngle = startAngleDeg,
                        sweepAngle = zeroFrac * sweepTotalDeg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 11f, cap = StrokeCap.Butt)
                    )
                    drawArc(
                        color = amberZone,
                        startAngle = vuToAngleDeg(zeroFrac),
                        sweepAngle = (plusOneFrac - zeroFrac) * sweepTotalDeg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 11f, cap = StrokeCap.Butt)
                    )
                    drawArc(
                        color = redZone,
                        startAngle = vuToAngleDeg(plusOneFrac),
                        sweepAngle = (1f - plusOneFrac) * sweepTotalDeg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 14f, cap = StrokeCap.Butt)
                    )

                    // Subtle inner guide arc
                    val innerR = radius * 0.90f
                    drawArc(
                        color = inkColor.copy(alpha = 0.5f),
                        startAngle = startAngleDeg,
                        sweepAngle = sweepTotalDeg,
                        useCenter = false,
                        topLeft = Offset(pivotX - innerR, pivotY - innerR),
                        size = Size(innerR * 2f, innerR * 2f),
                        style = Stroke(width = 1.6f)
                    )

                    // Calibrated ticks & numeric labels
                    val majorTicks = listOf(
                        -20f to "-20",
                        -10f to "-10",
                        -7f to "-7",
                        -5f to "-5",
                        -3f to "-3",
                        -1f to "-1",
                        0f to "0",
                        1f to "+1",
                        2f to "+2",
                        3f to "+3"
                    )
                    val labelPaint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = (h * 0.115f).coerceIn(18f, 28f)
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.MONOSPACE,
                            android.graphics.Typeface.BOLD
                        )
                    }
                    majorTicks.forEach { (db, text) ->
                        val f = vuDbToFraction(db)
                        val isOver = db > 0f
                        val pOuter = pointAt(f, radius + 4f)
                        val pInner = pointAt(f, radius - 22f)
                        drawLine(
                            color = if (isOver) redZone else inkColor,
                            start = pOuter,
                            end = pInner,
                            strokeWidth = if (db == 0f || isOver) 4f else 2.6f,
                            cap = StrokeCap.Round
                        )
                        val pLabel = pointAt(f, radius - 44f)
                        labelPaint.color = if (isOver) {
                            android.graphics.Color.rgb(220, 48, 48)
                        } else if (cyanBacklight) {
                            android.graphics.Color.rgb(225, 235, 245)
                        } else {
                            android.graphics.Color.rgb(28, 32, 36)
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            text,
                            pLabel.x,
                            pLabel.y + 8f,
                            labelPaint
                        )
                    }

                    // Minor ticks
                    listOf(-15f, -12f, -8f, -6f, -4f, -2f, -0.5f, 0.5f, 1.5f, 2.5f).forEach { db ->
                        val f = vuDbToFraction(db)
                        drawLine(
                            color = (if (db > 0f) redZone else inkColor).copy(alpha = 0.65f),
                            start = pointAt(f, radius + 2f),
                            end = pointAt(f, radius - 12f),
                            strokeWidth = 1.6f
                        )
                    }

                    // Dial center stamp
                    val stampPaint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = (h * 0.24f).coerceIn(28f, 44f)
                        color = if (cyanBacklight) {
                            android.graphics.Color.argb(145, 56, 225, 255)
                        } else {
                            android.graphics.Color.argb(190, 30, 34, 38)
                        }
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.SANS_SERIF,
                            android.graphics.Typeface.BOLD
                        )
                    }
                    drawContext.canvas.nativeCanvas.drawText("VU", pivotX, h * 0.72f, stampPaint)

                    val subStampPaint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = (h * 0.085f).coerceIn(13f, 20f)
                        color = if (cyanBacklight) {
                            android.graphics.Color.argb(135, 181, 191, 201)
                        } else {
                            android.graphics.Color.argb(140, 48, 52, 58)
                        }
                        letterSpacing = 0.18f
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        "KOBIR STUDIO",
                        pivotX,
                        h * 0.84f,
                        subStampPaint
                    )

                    // Physical needle shadow
                    val needleTip = pointAt(animatedNeedle, radius + 12f)
                    val needleTail = pointAt(animatedNeedle, radius * 0.16f)
                    drawLine(
                        color = Color.Black.copy(alpha = 0.28f),
                        start = Offset(needleTail.x + 5f, needleTail.y + 4f),
                        end = Offset(needleTip.x + 5f, needleTip.y + 4f),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )

                    // Physical moving needle
                    val needleColor = if (animatedNeedle >= plusOneFrac) VuNeedleTip else if (cyanBacklight) CyanStudio else Color(0xFF141619)
                    drawLine(
                        color = needleColor,
                        start = needleTail,
                        end = needleTip,
                        strokeWidth = 4.6f,
                        cap = StrokeCap.Round
                    )
                    // Crimson tip highlight
                    val tipBase = pointAt(animatedNeedle, radius - 22f)
                    drawLine(
                        color = VuNeedleTip,
                        start = tipBase,
                        end = needleTip,
                        strokeWidth = 4.2f,
                        cap = StrokeCap.Round
                    )

                    // Pivot cap
                    drawCircle(
                        color = Color(0xFF1E2228),
                        radius = 22f,
                        center = Offset(pivotX, h * 1.03f)
                    )
                    drawCircle(
                        color = BrushedSilverDim,
                        radius = 12f,
                        center = Offset(pivotX, h * 1.03f)
                    )

                    // Recessed glass sheen reflection
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (cyanBacklight) 0.10f else 0.22f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.12f)
                            )
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Digital precision readout strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioRackWell)
                    .border(1.dp, MetallicBorder.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DbReadoutCell("RMS", "${"%.1f".format(telemetry.rmsDb)} dB", BrushedSilverBright)
                DbReadoutCell("VU", "${if (telemetry.vuDb >= 0f) "+" else ""}${"%.1f".format(telemetry.vuDb)} VU", if (telemetry.vuDb > 0f) LedAmberWarn else CyanStudio)
                DbReadoutCell("PEAK", "${"%.1f".format(telemetry.peakHoldDb)} dB", if (clipActive) LedClipRed else BrushedSilverBright)
            }
        }
    }
}

@Composable
private fun LedIndicator(label: String, active: Boolean, activeColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else activeColor.copy(alpha = 0.18f))
                .border(0.7.dp, BrushedSilverDim.copy(alpha = 0.45f), CircleShape)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) activeColor else BrushedSilverDim,
            fontSize = 9.5.sp
        )
    }
}

@Composable
private fun DbReadoutCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = BrushedSilverDim,
            fontSize = 9.sp
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun vuDbToFraction(vuDb: Float): Float {
    // Non-linear studio VU mapping so -3..+3 occupies generous visual arc space
    val clamped = vuDb.coerceIn(-20f, 3f)
    return when {
        clamped <= -10f -> ((clamped + 20f) / 10f) * 0.24f
        clamped <= -3f -> 0.24f + ((clamped + 10f) / 7f) * 0.30f
        clamped <= 0f -> 0.54f + ((clamped + 3f) / 3f) * 0.18f
        else -> 0.72f + (clamped / 3f) * 0.28f
    }.coerceIn(0f, 1f)
}
