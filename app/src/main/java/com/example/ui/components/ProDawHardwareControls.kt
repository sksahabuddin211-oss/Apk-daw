package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Professional Hardware Vertical Console Fader with recessed slot, dB tick ruler,
 * metallic bevel fader cap with engraved white center hairline, and double-tap reset.
 */
@Composable
fun ProVerticalFader(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = -36f..6f,
    accentColor: Color = CyanStudio,
    defaultValue: Float = 0f,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(valueRange)
    val currentVal by rememberUpdatedState(value)

    val norm = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { currentOnChange(defaultValue) },
                    onTap = { offset ->
                        val padY = 18.dp.toPx()
                        val trackH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val t = (1f - (offset.y - padY) / trackH).coerceIn(0f, 1f)
                        currentOnChange(currentRange.start + t * (currentRange.endInclusive - currentRange.start))
                    }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val padY = 18.dp.toPx()
                    val trackH = (size.height - padY * 2f).coerceAtLeast(1f)
                    val span = currentRange.endInclusive - currentRange.start
                    val deltaVal = -(dragAmount / trackH) * span
                    currentOnChange((currentVal + deltaVal).coerceIn(currentRange.start, currentRange.endInclusive))
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val padY = 18.dp.toPx()
        val trackH = (h - padY * 2f).coerceAtLeast(1f)

        // Recessed channel well
        val slotW = 5.dp.toPx()
        drawRoundRect(
            color = Color(0xFF0A0C0F),
            topLeft = Offset(cx - slotW / 2f, padY),
            size = Size(slotW, trackH),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFF3A3F48),
            topLeft = Offset(cx - slotW / 2f, padY),
            size = Size(slotW, trackH),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 1f)
        )

        // Precision dB tick scale markings on both sides
        val ticks = listOf(1.0f, 0.857f, 0.714f, 0.571f, 0.428f, 0.285f, 0.14f, 0f)
        val zeroNorm = ((0f - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
        ticks.forEach { t ->
            val y = padY + (1f - t) * trackH
            val isZero = kotlin.math.abs(t - zeroNorm) < 0.05f
            val len = if (isZero) 13.dp.toPx() else 8.dp.toPx()
            val col = if (isZero) accentColor.copy(alpha = 0.9f) else Color(0xFF565D6A)
            drawLine(col, Offset(cx - slotW / 2f - len - 3.dp.toPx(), y), Offset(cx - slotW / 2f - 3.dp.toPx(), y), strokeWidth = if (isZero) 2f else 1.1f)
            drawLine(col, Offset(cx + slotW / 2f + 3.dp.toPx(), y), Offset(cx + slotW / 2f + len + 3.dp.toPx(), y), strokeWidth = if (isZero) 2f else 1.1f)
        }

        // Subtle glowing level indicator strip inside slot below cap
        val thumbY = padY + (1f - norm) * trackH
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(accentColor, accentColor.copy(alpha = 0.3f)), startY = thumbY, endY = padY + trackH),
            topLeft = Offset(cx - slotW / 2f + 1f, thumbY),
            size = Size((slotW - 2f).coerceAtLeast(1f), (padY + trackH - thumbY).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(2.dp.toPx())
        )

        // Brushed Aluminum Console Fader Cap
        val capW = (w * 0.72f).coerceIn(28.dp.toPx(), 42.dp.toPx())
        val capH = 26.dp.toPx()
        val capTop = thumbY - capH / 2f
        val capLeft = cx - capW / 2f

        // Drop shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset(capLeft + 1.dp.toPx(), capTop + 3.dp.toPx()),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        // Metallic multi-facet body
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFB5BDC8), Color(0xFF6B737E), Color(0xFF474E58), Color(0xFF9EA6B2)),
                startY = capTop,
                endY = capTop + capH
            ),
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        // Top bevel highlight border
        drawRoundRect(
            color = Color(0xFFDDE3EC).copy(alpha = 0.55f),
            topLeft = Offset(capLeft, capTop),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 1f)
        )
        // Dark grip groove + crisp glowing indicator line
        drawLine(Color(0xFF15181C), Offset(capLeft + 3.dp.toPx(), thumbY - 1.dp.toPx()), Offset(capLeft + capW - 3.dp.toPx(), thumbY - 1.dp.toPx()), strokeWidth = 2.dp.toPx())
        drawLine(accentColor, Offset(capLeft + 4.dp.toPx(), thumbY), Offset(capLeft + capW - 4.dp.toPx(), thumbY), strokeWidth = 1.6.dp.toPx())
    }
}

/**
 * Slim Precision Horizontal Metallic Slider (replaces chunky default Material 3 Slider in DAW toolbars/drawers).
 */
@Composable
fun ProHorizontalSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color = CyanStudio,
    defaultValue: Float? = null,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(valueRange)
    val currentVal by rememberUpdatedState(value)
    val norm = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { if (defaultValue != null) currentOnChange(defaultValue) },
                    onTap = { offset ->
                        val pad = 8.dp.toPx()
                        val w = (size.width - pad * 2f).coerceAtLeast(1f)
                        val t = ((offset.x - pad) / w).coerceIn(0f, 1f)
                        currentOnChange(currentRange.start + t * (currentRange.endInclusive - currentRange.start))
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val pad = 8.dp.toPx()
                    val w = (size.width - pad * 2f).coerceAtLeast(1f)
                    val span = currentRange.endInclusive - currentRange.start
                    currentOnChange((currentVal + (dragAmount / w) * span).coerceIn(currentRange.start, currentRange.endInclusive))
                }
            }
    ) {
        val pad = 8.dp.toPx()
        val cy = size.height * 0.5f
        val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
        val trackH = 4.dp.toPx()

        // Recessed hairline track
        drawRoundRect(
            color = Color(0xFF0E1115),
            topLeft = Offset(pad, cy - trackH / 2f),
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        // Active fill bar
        val thumbX = pad + norm * trackW
        drawRoundRect(
            color = accentColor.copy(alpha = 0.85f),
            topLeft = Offset(pad, cy - trackH / 2f),
            size = Size((thumbX - pad).coerceAtLeast(0f), trackH),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        // Slim rectangular hardware thumb cap
        val tw = 11.dp.toPx()
        val th = 16.dp.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFC9D1DC), Color(0xFF6B727E))),
            topLeft = Offset(thumbX - tw / 2f, cy - th / 2f),
            size = Size(tw, th),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawLine(accentColor, Offset(thumbX, cy - th / 2f + 2.dp.toPx()), Offset(thumbX, cy + th / 2f - 2.dp.toPx()), strokeWidth = 1.6.dp.toPx())
    }
}

/**
 * Dual Stereo Segmented LED Ladder Meter (Green -> Amber -> Red) with smooth ballistics.
 */
@Composable
fun DualLedLadderMeter(
    peakDbL: Float,
    peakDbR: Float,
    stereo: Boolean = true,
    segments: Int = 18,
    modifier: Modifier = Modifier
) {
    val normL by animateFloatAsState(
        targetValue = ((peakDbL + 48f) / 51f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "vu_l"
    )
    val normR by animateFloatAsState(
        targetValue = ((peakDbR + 48f) / 51f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "vu_r"
    )

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0A0D10))
            .border(0.7.dp, Color(0xFF333842), RoundedCornerShape(4.dp))
    ) {
        val gap = 1.8.dp.toPx()
        val pad = 2.dp.toPx()
        val innerH = (size.height - pad * 2f).coerceAtLeast(1f)
        val segH = ((innerH - gap * (segments - 1)) / segments).coerceAtLeast(1.5f)
        val innerW = (size.width - pad * 2f).coerceAtLeast(1f)

        val colW = if (stereo) (innerW - 2.dp.toPx()) / 2f else innerW

        for (i in 0 until segments) {
            val frac = (i + 1).toFloat() / segments
            val y = size.height - pad - (i + 1) * segH - i * gap
            val baseCol = when {
                frac >= 0.90f -> LedRecordRed
                frac >= 0.72f -> LedAmberWarn
                else -> LedGreenSafe
            }
            val litL = normL >= frac - (0.5f / segments)
            drawRoundRect(
                color = if (litL) baseCol else baseCol.copy(alpha = 0.14f),
                topLeft = Offset(pad, y),
                size = Size(colW, segH),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
            if (stereo) {
                val litR = normR >= frac - (0.5f / segments)
                drawRoundRect(
                    color = if (litR) baseCol else baseCol.copy(alpha = 0.14f),
                    topLeft = Offset(pad + colW + 2.dp.toPx(), y),
                    size = Size(colW, segH),
                    cornerRadius = CornerRadius(1.dp.toPx())
                )
            }
        }
    }
}

/**
 * Vintage Warm-Amber Backlit Analog Needle VU Meter modeled directly after the Teletronix LA-2A!
 * Supports both Gain Reduction (GR: needle sweeps left from 0 dB) and Output Level (OUT) modes.
 */
@Composable
fun La2aAnalogVuMeter(
    valueDb: Float,
    showOutputMode: Boolean,
    modifier: Modifier = Modifier
) {
    // Map dB into meter fraction 0f (leftmost) .. 1f (rightmost)
    val rawFrac = if (showOutputMode) {
        ((valueDb + 20f) / 23f).coerceIn(0f, 1f)
    } else {
        // GR mode: 0 dB rests near right-side 0 mark (~0.78), heavy GR swings left toward -20 dB
        (0.78f + (valueDb.coerceIn(-20f, 0f) / 20f) * 0.75f).coerceIn(0.02f, 0.95f)
    }

    val needleFrac by animateFloatAsState(
        targetValue = rawFrac,
        animationSpec = spring(stiffness = 180f, dampingRatio = 0.72f),
        label = "la2a_needle"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF141517))
            .border(2.dp, Color(0xFF47494E), RoundedCornerShape(10.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Warm vintage incandescent tungsten backlight gradient
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFE59E),
                        Color(0xFFE7B85E),
                        Color(0xFFB38136)
                    ),
                    center = Offset(w * 0.5f, h * 0.35f),
                    radius = w * 0.72f
                ),
                cornerRadius = CornerRadius(8.dp.toPx())
            )

            // Subtle inner dark vignette around glass bezel
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.42f))
                ),
                cornerRadius = CornerRadius(8.dp.toPx())
            )

            val pivot = Offset(w * 0.5f, h * 1.18f)
            val arcR = h * 0.94f
            val startDeg = -132f
            val sweepDeg = 84f

            // Curved black VU scale arc (0..78%) and bold red overload arc (78..100%)
            drawArc(
                color = Color(0xFF1D1A14),
                startAngle = startDeg,
                sweepAngle = sweepDeg * 0.76f,
                useCenter = false,
                topLeft = Offset(pivot.x - arcR, pivot.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawArc(
                color = Color(0xFFC4281C),
                startAngle = startDeg + sweepDeg * 0.76f,
                sweepAngle = sweepDeg * 0.24f,
                useCenter = false,
                topLeft = Offset(pivot.x - arcR, pivot.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = 4.dp.toPx())
            )

            // Scale tick labels
            val marks = if (showOutputMode) {
                listOf(0.05f to "-20", 0.25f to "-10", 0.44f to "-5", 0.60f to "-3", 0.76f to "0", 0.94f to "+3")
            } else {
                listOf(0.04f to "-20", 0.22f to "-10", 0.40f to "-7", 0.57f to "-5", 0.68f to "-3", 0.78f to "0", 0.94f to "+3")
            }
            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 9.sp.toPx()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textAlign = android.graphics.Paint.Align.CENTER
            }

            marks.forEach { (frac, txt) ->
                val deg = startDeg + sweepDeg * frac
                val rad = deg * (PI / 180.0)
                val pIn = Offset(pivot.x + (cos(rad) * (arcR - 8.dp.toPx())).toFloat(), pivot.y + (sin(rad) * (arcR - 8.dp.toPx())).toFloat())
                val pOut = Offset(pivot.x + (cos(rad) * (arcR + 4.dp.toPx())).toFloat(), pivot.y + (sin(rad) * (arcR + 4.dp.toPx())).toFloat())
                val isRed = frac >= 0.78f
                drawLine(if (isRed) Color(0xFFB52218) else Color(0xFF1F1A12), pIn, pOut, strokeWidth = 1.6.dp.toPx())

                val pLbl = Offset(pivot.x + (cos(rad) * (arcR + 15.dp.toPx())).toFloat(), pivot.y + (sin(rad) * (arcR + 15.dp.toPx())).toFloat())
                labelPaint.color = if (isRed) android.graphics.Color.rgb(180, 30, 22) else android.graphics.Color.rgb(34, 28, 18)
                drawContext.canvas.nativeCanvas.drawText(txt, pLbl.x, pLbl.y, labelPaint)
            }

            // Engraved center "VU" / mode subtitle
            val vuPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.rgb(36, 30, 20)
                textSize = 18.sp.toPx()
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
                textAlign = android.graphics.Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("VU", w * 0.5f, h * 0.68f, vuPaint)

            val subPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.rgb(74, 58, 32)
                textSize = 8.sp.toPx()
                typeface = android.graphics.Typeface.MONOSPACE
                textAlign = android.graphics.Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText(
                if (showOutputMode) "OUTPUT +4dBm" else "GAIN REDUCTION",
                w * 0.5f,
                h * 0.81f,
                subPaint
            )

            // Animated Black Mechanical Needle with soft drop shadow
            val nDeg = startDeg + sweepDeg * needleFrac
            val nRad = nDeg * (PI / 180.0)
            val tip = Offset(pivot.x + (cos(nRad) * (arcR + 3.dp.toPx())).toFloat(), pivot.y + (sin(nRad) * (arcR + 3.dp.toPx())).toFloat())
            drawLine(Color.Black.copy(alpha = 0.25f), Offset(pivot.x + 2.dp.toPx(), pivot.y), Offset(tip.x + 2.dp.toPx(), tip.y + 1.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color(0xFF15120D), pivot, tip, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)

            // Glass cover glare arc across top edge
            val glare = Path().apply {
                moveTo(w * 0.08f, h * 0.08f)
                quadraticTo(w * 0.5f, h * 0.28f, w * 0.92f, h * 0.08f)
                lineTo(w * 0.92f, h * 0.02f)
                lineTo(w * 0.08f, h * 0.02f)
                close()
            }
            drawPath(glare, Color.White.copy(alpha = 0.16f))

            // Bottom pivot cap housing
            drawCircle(Color(0xFF222428), 22.dp.toPx(), Offset(w * 0.5f, h * 1.01f))
            drawCircle(Color(0xFF5A5F68), 22.dp.toPx(), Offset(w * 0.5f, h * 1.01f), style = Stroke(1.5.dp.toPx()))
        }
    }
}
