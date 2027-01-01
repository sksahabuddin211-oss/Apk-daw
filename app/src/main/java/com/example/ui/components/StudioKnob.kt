package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/**
 * Distinct hardware knob styles matching every flagship Version 2 reference plugin UI.
 */
enum class StudioKnobStyle {
    PRO_Q_SILVER,       // Dark-graphite matte-silver anodized ring (Kobir Pro-Q)
    PRO_DS_YELLOW,      // Large glossy scalloped yellow cap (Kobir Pro-DS)
    CLARITY_NEURAL,     // Giant glowing deep-purple neural ring (Kobir Clarity AI)
    CL1B_BLACK,         // Vintage black scalloped hardware bakelite knob (Kobir Tube-CL1B)
    CLA2A_HARDWARE,     // Classic Waves CLA-2A scalloped black skirt + brushed silver aluminum cap
    FRESH_AIR_WHITE,    // Large matte white circular knob w/ cyan/teal halo (Kobir Fresh Air)
    VINTAGE_FLAT,       // Flat bold amber/orange/red Valhalla-style knob (Kobir VintageVerb)
    HDELAY_SILVER_RING, // Black knurled cap w/ bright silver outer skirt (Kobir H-Delay)
    MASTER_METAL        // Dark metallic machined studio knob (Kobir MasterLevel)
}

/**
 * Ultra-smooth, ZERO-LAG real-time studio rotary knob with:
 * - Immediate 1:1 pointer tracking (NO spring animation fighting your finger!)
 * - Density-calibrated horizontal + vertical drag (buttery smooth on every phone DPI)
 * - Logarithmic mapping support for frequencies (10 Hz - 30 kHz) and times
 * - Double-tap knob to reset to defaultValue
 * - Tap the numeric readout badge directly BELOW the knob to TYPE an exact value (supports "2.5k", "-3.2", etc.)
 */
@Composable
fun StudioKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    defaultValue: Float = valueRange.start,
    accentColor: Color = Color(0xFFF5B638),
    size: Dp = 54.dp,
    style: StudioKnobStyle = StudioKnobStyle.PRO_Q_SILVER,
    enabled: Boolean = true,
    bipolar: Boolean = false,
    logarithmic: Boolean = false,
    unitHint: String = "",
    labelColor: Color = Color(0xFFE2E8F0),
    valueBgColor: Color = Color(0xFF0E1016),
    valueTextColor: Color = accentColor,
    sensitivityPx: Float = -1f,
    showValueBelow: Boolean = true
) {
    val curVal by rememberUpdatedState(value)
    val curOnChange by rememberUpdatedState(onValueChange)
    val curEnabled by rememberUpdatedState(enabled)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val effectiveSensitivity = if (sensitivityPx > 0f) sensitivityPx else (108f * density).coerceIn(130f, 380f)

    val lo = valueRange.start
    val hi = valueRange.endInclusive
    val useLog = logarithmic && lo > 0f && hi > lo

    fun valToNorm(v: Float): Float {
        val cv = v.coerceIn(lo, hi)
        return if (useLog) {
            ((ln(cv) - ln(lo)) / (ln(hi) - ln(lo))).coerceIn(0f, 1f)
        } else {
            ((cv - lo) / (hi - lo).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
        }
    }

    fun normToVal(n: Float): Float {
        val cn = n.coerceIn(0f, 1f)
        return if (useLog) {
            exp(ln(lo) + cn * (ln(hi) - ln(lo))).coerceIn(lo, hi)
        } else {
            (lo + cn * (hi - lo)).coerceIn(lo, hi)
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragNorm by remember { mutableFloatStateOf(valToNorm(value)) }
    var showTypeDialog by remember { mutableStateOf(false) }

    val displayNorm = if (isDragging) dragNorm else valToNorm(value)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .pointerInput(lo, hi, useLog, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (curEnabled) {
                                curOnChange(defaultValue.coerceIn(lo, hi))
                            }
                        }
                    )
                }
                .pointerInput(lo, hi, useLog, effectiveSensitivity) {
                    detectDragGestures(
                        onDragStart = {
                            if (curEnabled) {
                                isDragging = true
                                dragNorm = valToNorm(curVal)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    ) { change, dragAmount ->
                        if (!curEnabled) return@detectDragGestures
                        change.consume()
                        val delta = (-dragAmount.y + dragAmount.x * 0.65f) / effectiveSensitivity
                        val nextNorm = (dragNorm + delta).coerceIn(0f, 1f)
                        if (abs(nextNorm - dragNorm) > 0.0001f) {
                            dragNorm = nextNorm
                            curOnChange(normToVal(nextNorm))
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val c = Offset(w * 0.5f, h * 0.5f)
                val r = minOf(w, h) * 0.5f
                val startDeg = 135f
                val sweepDeg = 270f
                val angleRad = (startDeg + displayNorm * sweepDeg) * PI / 180.0
                val act = if (enabled) accentColor else Color(0xFF64748B)

                when (style) {
                    StudioKnobStyle.VINTAGE_FLAT -> {
                        // Valhalla flat circular knob with bold dark notch
                        drawCircle(color = Color.Black.copy(alpha = 0.25f), radius = r * 0.92f, center = Offset(c.x, c.y + 1.5.dp.toPx()))
                        drawCircle(color = act, radius = r * 0.90f, center = c)
                        val p1 = Offset(c.x + (cos(angleRad) * r * 0.25f).toFloat(), c.y + (sin(angleRad) * r * 0.25f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * r * 0.88f).toFloat(), c.y + (sin(angleRad) * r * 0.88f).toFloat())
                        drawLine(Color(0xFF1A080A), p1, p2, strokeWidth = (r * 0.14f).coerceAtLeast(2.2.dp.toPx()), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.FRESH_AIR_WHITE -> {
                        // Matte white dial with luminous turquoise/cyan arc
                        val arcR = r * 0.88f
                        val tl = Offset(c.x - arcR, c.y - arcR)
                        val arcSz = Size(arcR * 2f, arcR * 2f)
                        drawArc(Color(0xFFCBD5E1).copy(alpha = 0.45f), startDeg, sweepDeg, false, tl, arcSz, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        if (displayNorm > 0.01f) {
                            drawArc(act.copy(alpha = 0.35f), startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                            drawArc(act, startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
                        }
                        val faceR = r * 0.78f
                        drawCircle(Color.Black.copy(alpha = 0.18f), faceR + 2.dp.toPx(), Offset(c.x, c.y + 2.dp.toPx()))
                        drawCircle(
                            brush = Brush.verticalGradient(listOf(Color(0xFFFCFEFF), Color(0xFFE6EDF2))),
                            radius = faceR,
                            center = c
                        )
                        drawCircle(Color(0xFFB4C0CC), faceR, c, style = Stroke(1.dp.toPx()))
                        // Pointer wedge line
                        val p1 = Offset(c.x + (cos(angleRad) * faceR * 0.65f).toFloat(), c.y + (sin(angleRad) * faceR * 0.65f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * faceR * 0.98f).toFloat(), c.y + (sin(angleRad) * faceR * 0.98f).toFloat())
                        drawLine(Color(0xFF64748B), p1, p2, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.PRO_DS_YELLOW -> {
                        val arcR = r * 0.88f
                        val tl = Offset(c.x - arcR, c.y - arcR)
                        val arcSz = Size(arcR * 2f, arcR * 2f)
                        drawArc(Color(0xFF101318), startDeg, sweepDeg, false, tl, arcSz, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
                        if (displayNorm > 0.005f) {
                            drawArc(Color(0xFF84CC16).copy(alpha = 0.9f), startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                        }
                        val capR = r * 0.73f
                        drawCircle(Color.Black.copy(alpha = 0.6f), capR + 2.dp.toPx(), Offset(c.x, c.y + 2.dp.toPx()))
                        // Yellow scalloped body
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFFFDE047), Color(0xFFEAB308), Color(0xFFA16207)),
                                center = Offset(c.x - capR * 0.25f, c.y - capR * 0.25f),
                                radius = capR * 1.4f
                            ),
                            radius = capR,
                            center = c
                        )
                        // White top pointer wedge
                        val p1 = Offset(c.x + (cos(angleRad) * capR * 0.18f).toFloat(), c.y + (sin(angleRad) * capR * 0.18f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * capR * 0.92f).toFloat(), c.y + (sin(angleRad) * capR * 0.92f).toFloat())
                        drawLine(Color(0xFFF8FAFC), p1, p2, strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.HDELAY_SILVER_RING, StudioKnobStyle.CL1B_BLACK -> {
                        val isSilver = style == StudioKnobStyle.HDELAY_SILVER_RING
                        // Outer skirt ticks
                        val tickR1 = r * 0.85f
                        val tickR2 = r * 0.97f
                        for (i in 0..10) {
                            val d = startDeg + (i / 10f) * sweepDeg
                            val rd = d * PI / 180.0
                            drawLine(
                                color = if (isSilver) Color(0xFF1F160E).copy(alpha = 0.75f) else Color.White.copy(alpha = 0.65f),
                                start = Offset(c.x + (cos(rd) * tickR1).toFloat(), c.y + (sin(rd) * tickR1).toFloat()),
                                end = Offset(c.x + (cos(rd) * tickR2).toFloat(), c.y + (sin(rd) * tickR2).toFloat()),
                                strokeWidth = if (i % 5 == 0) 1.6.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        val skirtR = r * 0.78f
                        drawCircle(Color.Black.copy(alpha = 0.65f), skirtR + 2.dp.toPx(), Offset(c.x, c.y + 2.dp.toPx()))
                        drawCircle(
                            brush = Brush.verticalGradient(
                                if (isSilver) listOf(Color(0xFFF1E8D2), Color(0xFFA79C85), Color(0xFF5D5346))
                                else listOf(Color(0xFF3E3F45), Color(0xFF18191D), Color(0xFF0A0A0D))
                            ),
                            radius = skirtR,
                            center = c
                        )
                        val capR = if (isSilver) skirtR * 0.76f else skirtR * 0.86f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFF474952), Color(0xFF1C1D21), Color(0xFF09090B)),
                                center = Offset(c.x - capR * 0.3f, c.y - capR * 0.3f),
                                radius = capR * 1.4f
                            ),
                            radius = capR,
                            center = c
                        )
                        // Pointer line
                        val p1 = Offset(c.x + (cos(angleRad) * capR * 0.25f).toFloat(), c.y + (sin(angleRad) * capR * 0.25f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * skirtR * 0.94f).toFloat(), c.y + (sin(angleRad) * skirtR * 0.94f).toFloat())
                        drawLine(Color(0xFFF8FAFC), p1, p2, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.CLA2A_HARDWARE -> {
                        val skirtR = r * 0.93f
                        // Realistic cast hardware drop shadow
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.52f),
                            radius = skirtR + 2.dp.toPx(),
                            center = Offset(c.x + 1.dp.toPx(), c.y + 3.dp.toPx())
                        )
                        // Outer glossy dark bakelite ring
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFF33363C), Color(0xFF17191D), Color(0xFF0A0B0D)),
                                center = Offset(c.x - skirtR * 0.25f, c.y - skirtR * 0.25f),
                                radius = skirtR * 1.45f
                            ),
                            radius = skirtR,
                            center = c
                        )
                        // Subtle rotating knurl flutes on the bakelite skirt
                        for (i in 0 until 12) {
                            val fa = angleRad + i * (2.0 * PI / 12.0)
                            val f1 = Offset(c.x + (cos(fa) * skirtR * 0.68f).toFloat(), c.y + (sin(fa) * skirtR * 0.68f).toFloat())
                            val f2 = Offset(c.x + (cos(fa) * skirtR * 0.96f).toFloat(), c.y + (sin(fa) * skirtR * 0.96f).toFloat())
                            drawLine(Color.White.copy(alpha = 0.08f), f1, f2, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        }
                        // Inner beveled collar
                        val collarR = skirtR * 0.64f
                        drawCircle(Color(0xFF0B0C0E), collarR, c)
                        drawCircle(Color.White.copy(alpha = 0.16f), collarR, c, style = Stroke(0.9.dp.toPx()))
                        // Brushed machined silver center insert
                        val capR = skirtR * 0.49f
                        drawCircle(
                            brush = Brush.linearGradient(
                                listOf(Color(0xFFF3F4F6), Color(0xFFBDC2C9), Color(0xFF7B8189), Color(0xFFE5E7EB)),
                                start = Offset(c.x - capR, c.y - capR),
                                end = Offset(c.x + capR, c.y + capR)
                            ),
                            radius = capR,
                            center = c
                        )
                        drawCircle(Color(0xFF1F2329).copy(alpha = 0.45f), capR, c, style = Stroke(1.dp.toPx()))
                        // Crisp cream-ivory pointer line on the black skirt
                        val p1 = Offset(c.x + (cos(angleRad) * (capR + 1.5.dp.toPx())).toFloat(), c.y + (sin(angleRad) * (capR + 1.5.dp.toPx())).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * (skirtR * 0.93f)).toFloat(), c.y + (sin(angleRad) * (skirtR * 0.93f)).toFloat())
                        drawLine(Color(0xFFFDF6E3), p1, p2, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.CLARITY_NEURAL -> {
                        val arcR = r * 0.90f
                        val tl = Offset(c.x - arcR, c.y - arcR)
                        val arcSz = Size(arcR * 2f, arcR * 2f)
                        drawArc(Color(0xFF13222A), startDeg, sweepDeg, false, tl, arcSz, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
                        if (displayNorm > 0.005f) {
                            drawArc(Color(0xFFE879F9).copy(alpha = 0.4f), startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
                            drawArc(
                                brush = Brush.sweepGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFF22D3EE))),
                                startAngle = startDeg,
                                sweepAngle = displayNorm * sweepDeg,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSz,
                                style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        val faceR = r * 0.78f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFFC026D3).copy(alpha = 0.55f + displayNorm * 0.35f), Color(0xFF3B0764), Color(0xFF0B0A16)),
                                center = c,
                                radius = faceR * 1.1f
                            ),
                            radius = faceR,
                            center = c
                        )
                        // Geometric neural web lines inside knob
                        val nodes = 8
                        for (i in 0 until nodes) {
                            val a1 = (i * 2.0 * PI / nodes) + displayNorm * 1.6
                            val a2 = (((i + 3) % nodes) * 2.0 * PI / nodes) + displayNorm * 1.6
                            val rr = faceR * (0.42f + (i % 2) * 0.24f)
                            val pA = Offset(c.x + (cos(a1) * rr).toFloat(), c.y + (sin(a1) * rr).toFloat())
                            val pB = Offset(c.x + (cos(a2) * faceR * 0.58f).toFloat(), c.y + (sin(a2) * faceR * 0.58f).toFloat())
                            drawLine(Color(0xFFF5D0FE).copy(alpha = 0.5f), pA, pB, strokeWidth = 1.dp.toPx())
                            drawCircle(Color(0xFFFDF4FF), 2.dp.toPx(), pA)
                        }
                        // Outer pointer tab
                        val p1 = Offset(c.x + (cos(angleRad) * faceR * 0.78f).toFloat(), c.y + (sin(angleRad) * faceR * 0.78f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * r * 0.96f).toFloat(), c.y + (sin(angleRad) * r * 0.96f).toFloat())
                        drawLine(Color(0xFFF0ABFC), p1, p2, strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    }

                    StudioKnobStyle.PRO_Q_SILVER, StudioKnobStyle.MASTER_METAL -> {
                        val arcR = r * 0.80f
                        val tl = Offset(c.x - arcR, c.y - arcR)
                        val arcSz = Size(arcR * 2f, arcR * 2f)
                        drawArc(Color(0xFF0A0B0F), startDeg, sweepDeg, false, tl, arcSz, style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round))
                        if (bipolar) {
                            val midDeg = startDeg + sweepDeg * 0.5f
                            val sw = (displayNorm - 0.5f) * sweepDeg
                            if (abs(sw) > 1f) {
                                drawArc(act.copy(alpha = if (isDragging) 0.45f else 0.25f), midDeg, sw, false, tl, arcSz, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                                drawArc(act, midDeg, sw, false, tl, arcSz, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))
                            }
                        } else if (displayNorm > 0.005f) {
                            drawArc(act.copy(alpha = if (isDragging) 0.45f else 0.25f), startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                            drawArc(act, startDeg, displayNorm * sweepDeg, false, tl, arcSz, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        val capR = r * 0.64f
                        drawCircle(Color.Black.copy(alpha = 0.6f), capR + 1.5.dp.toPx(), Offset(c.x, c.y + 1.5.dp.toPx()))
                        drawCircle(
                            brush = Brush.verticalGradient(
                                if (style == StudioKnobStyle.MASTER_METAL)
                                    listOf(Color(0xFF475569), Color(0xFF1F2937), Color(0xFF0F172A))
                                else listOf(Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF23262E))
                            ),
                            radius = capR,
                            center = c
                        )
                        val faceR = capR * 0.80f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFF64748B), Color(0xFF2E313B), Color(0xFF1A1C23)),
                                center = Offset(c.x - faceR * 0.25f, c.y - faceR * 0.25f),
                                radius = faceR * 1.4f
                            ),
                            radius = faceR,
                            center = c
                        )
                        val p1 = Offset(c.x + (cos(angleRad) * faceR * 0.22f).toFloat(), c.y + (sin(angleRad) * faceR * 0.22f).toFloat())
                        val p2 = Offset(c.x + (cos(angleRad) * faceR * 0.90f).toFloat(), c.y + (sin(angleRad) * faceR * 0.90f).toFloat())
                        drawLine(if (enabled) act else Color(0xFF64748B), p1, p2, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
        }

        if (label.isNotEmpty()) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = label.uppercase(),
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) labelColor else labelColor.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        if (showValueBelow) {
            Spacer(Modifier.height(1.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(valueBgColor)
                    .border(
                        width = 0.8.dp,
                        color = if (isDragging) accentColor else accentColor.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(4.dp)
                    )
                    .clickable(enabled = enabled) { showTypeDialog = true }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = valueText,
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) valueTextColor else valueTextColor.copy(alpha = 0.45f),
                    maxLines = 1
                )
            }
        }
    }

    if (showTypeDialog) {
        KnobValueInputDialog(
            label = label.ifEmpty { "Parameter" },
            currentValue = value,
            valueRange = valueRange,
            unitHint = unitHint,
            onConfirm = { v ->
                onValueChange(v.coerceIn(lo, hi))
                showTypeDialog = false
            },
            onDismiss = { showTypeDialog = false }
        )
    }
}

/**
 * Crisp inline dialog for typing exact numeric values under any knob (e.g. "2.5k", "120", "-3.5", "0.707").
 */
@Composable
fun KnobValueInputDialog(
    label: String,
    currentValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unitHint: String = "",
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val lo = valueRange.start
    val hi = valueRange.endInclusive
    val initialText = remember(currentValue) {
        when {
            abs(currentValue) >= 100f -> "%.0f".format(currentValue)
            abs(currentValue) >= 10f -> "%.1f".format(currentValue)
            else -> "%.2f".format(currentValue)
        }
    }
    var text by remember { mutableStateOf(initialText) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun submit() {
        parseKnobTypedValue(text, lo, hi)?.let(onConfirm) ?: onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Set $label ${if (unitHint.isNotEmpty()) "($unitHint)" else ""}".trim(),
                fontFamily = MonoFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Range: ${"%.2f".format(lo).trimEnd('0').trimEnd('.')} to ${"%.2f".format(hi).trimEnd('0').trimEnd('.')} (tip: supports 2.5k for 2500)",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    color = Color(0xFF94A3B8)
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.focusRequester(focusRequester)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }) { Text("APPLY") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        }
    )
}

/**
 * Parses typed values like "2.4k", "120Hz", "-3.5dB", "0.5s", "42%".
 */
fun parseKnobTypedValue(raw: String, min: Float, max: Float): Float? {
    val clean = raw.trim().lowercase()
        .replace("hz", "")
        .replace("dbtp", "")
        .replace("dbfs", "")
        .replace("db", "")
        .replace("lufs", "")
        .replace("ms", "")
        .replace("sec", "")
        .replace("%", "")
        .replace(":1", "")
        .replace("x", "")
        .replace("s", "")
        .trim()
    val isKilo = clean.endsWith("k")
    val numStr = if (isKilo) clean.dropLast(1).trim() else clean
    val parsed = numStr.toFloatOrNull() ?: return null
    val scaled = if (isKilo) parsed * 1000f else parsed
    return scaled.coerceIn(min, max)
}

/**
 * Small reusable helper for hardware-style segmented selector buttons with active glow.
 */
@Composable
fun HardwareSegBtn(
    text: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    inactiveBg: Color = Color(0xFF1D1F27),
    activeTextColor: Color = Color(0xFF0B0D12),
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else inactiveBg)
            .border(0.8.dp, if (active) Color.White.copy(alpha = 0.55f) else Color(0xFF474A57), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeTextColor else Color(0xFFCBD5E1),
            maxLines = 1
        )
    }
}
