package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DspChainParams
import com.example.audio.DspEngine
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.MetallicBevelHigh
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

// Logic Pro Channel EQ & Smart Controls accent palette
val EqColorHpf = Color(0xFFFF9F0A)      // Logic Warm Amber
val EqColorLow = Color(0xFF30D158)      // Logic Emerald Green
val EqColorMid = Color(0xFF0A84FF)      // Logic Electric Blue
val EqColorPres = Color(0xFFBF5AF2)     // Logic Violet
val EqColorAir = Color(0xFF64D2FF)      // Logic Sky Air
val SatAmber = Color(0xFFFF9F0A)        // Tube Warm Orange
val CompGold = Color(0xFFFFD60A)        // Vintage Opto Gold
val LimiterCoral = Color(0xFFFF453A)    // Logic Clip / Limiter Red
val TunePink = Color(0xFFFF375F)        // Logic Flex Pitch Rose
val DoublerTeal = Color(0xFF40C8E0)     // Logic Modulation Teal

enum class EqNodeId(val index: Int, val shortName: String, val color: Color) {
    HPF(1, "HPF", EqColorHpf),
    LOW(2, "LOW", EqColorLow),
    MID(3, "MID", EqColorMid),
    PRES(4, "PRES", EqColorPres),
    AIR(5, "AIR", EqColorAir)
}

/**
 * Waves SSL / CLA inspired brushed metallic rotary knob with glowing LED arc ring.
 * Supports smooth vertical dragging to adjust value and double-tap to reset to defaultValue.
 */
@Composable
fun RotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    defaultValue: Float = valueRange.start,
    accentColor: Color = CyanStudio,
    size: Dp = 64.dp,
    enabled: Boolean = true,
    bipolar: Boolean = false
) {
    val currentVal by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val density = LocalDensity.current.density
    val effectiveSensitivity = (108f * density).coerceIn(130f, 380f)

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    var isDragging by remember { mutableStateOf(false) }
    var dragNorm by remember { mutableFloatStateOf(((value - valueRange.start) / span).coerceIn(0f, 1f)) }
    var showTypeDialog by remember { mutableStateOf(false) }
    val animNorm = if (isDragging) dragNorm else ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .pointerInput(valueRange, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentEnabled) {
                                currentOnChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                            }
                        }
                    )
                }
                .pointerInput(valueRange, effectiveSensitivity) {
                    detectDragGestures(
                        onDragStart = {
                            if (currentEnabled) {
                                isDragging = true
                                dragNorm = ((currentVal - valueRange.start) / span).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    ) { change, dragAmount ->
                        if (!currentEnabled) return@detectDragGestures
                        change.consume()
                        val deltaNorm = (-dragAmount.y + dragAmount.x * 0.65f) / effectiveSensitivity
                        val nextNorm = (dragNorm + deltaNorm).coerceIn(0f, 1f)
                        if (abs(nextNorm - dragNorm) > 0.0001f) {
                            dragNorm = nextNorm
                            currentOnChange((valueRange.start + nextNorm * span).coerceIn(valueRange.start, valueRange.endInclusive))
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val center = Offset(w / 2f, h / 2f)
                val radiusBase = minOf(w, h) * 0.5f
                val outerR = radiusBase * 0.90f
                val startAngle = 135f
                val totalSweep = 270f
                val activeColor = if (enabled) accentColor else BrushedSilverDim.copy(alpha = 0.35f)

                // Outer tick ring (13 precision studio ticks)
                val majorTickLen = radiusBase * 0.12f
                val minorTickLen = radiusBase * 0.075f
                val majorTickW = (1.6f.dp.toPx()).coerceAtLeast(1.8f)
                val minorTickW = (1.0f.dp.toPx()).coerceAtLeast(1.1f)
                for (i in 0..12) {
                    val frac = i / 12f
                    val deg = startAngle + frac * totalSweep
                    val rad = deg * PI / 180.0
                    val innerTick = outerR - if (i % 3 == 0) majorTickLen * 0.55f else minorTickLen * 0.45f
                    val outerTick = outerR + if (i % 3 == 0) majorTickLen * 0.55f else minorTickLen * 0.35f
                    val lit = if (bipolar) {
                        (frac >= 0.5f && frac <= animNorm) || (frac <= 0.5f && frac >= animNorm)
                    } else {
                        frac <= animNorm + 0.01f
                    }
                    drawLine(
                        color = if (lit && enabled) activeColor.copy(alpha = 0.95f) else MetallicBorder.copy(alpha = 0.6f),
                        start = Offset(center.x + (cos(rad) * innerTick).toFloat(), center.y + (sin(rad) * innerTick).toFloat()),
                        end = Offset(center.x + (cos(rad) * outerTick).toFloat(), center.y + (sin(rad) * outerTick).toFloat()),
                        strokeWidth = if (i % 3 == 0) majorTickW else minorTickW,
                        cap = StrokeCap.Round
                    )
                }

                // LED track groove
                val arcR = radiusBase * 0.72f
                val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
                val arcSize = Size(arcR * 2f, arcR * 2f)
                val trackW = (3.4f.dp.toPx()).coerceAtLeast(3.5f)
                val ledW = (2.8f.dp.toPx()).coerceAtLeast(2.8f)
                val glowW = (6.5f.dp.toPx()).coerceAtLeast(6.5f)

                drawArc(
                    color = StudioVoid,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = trackW, cap = StrokeCap.Round)
                )

                // Active LED collar arc (supports bipolar center-zero for EQ gain)
                if (bipolar) {
                    val centerAngle = startAngle + totalSweep * 0.5f
                    val sweep = (animNorm - 0.5f) * totalSweep
                    if (abs(sweep) > 1f) {
                        drawArc(
                            color = activeColor.copy(alpha = if (isDragging) 0.42f else 0.24f),
                            startAngle = centerAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = glowW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = activeColor,
                            startAngle = centerAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = ledW, cap = StrokeCap.Round)
                        )
                    }
                } else {
                    val sweep = animNorm * totalSweep
                    if (sweep > 1f) {
                        drawArc(
                            color = activeColor.copy(alpha = if (isDragging) 0.42f else 0.24f),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = glowW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = activeColor,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = ledW, cap = StrokeCap.Round)
                        )
                    }
                }

                // Knurled metallic cap base shadow
                val capR = radiusBase * 0.57f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.7f),
                    radius = capR + 2.dp.toPx(),
                    center = Offset(center.x, center.y + 2.dp.toPx())
                )

                // Brushed anodized aluminum cap rim
                drawCircle(
                    brush = Brush.verticalGradient(
                        listOf(
                            if (isDragging) activeColor else MetallicBevelHigh,
                            Color(0xFF3A3C42),
                            Color(0xFF232428)
                        ),
                        startY = center.y - capR,
                        endY = center.y + capR
                    ),
                    radius = capR,
                    center = center
                )

                // Inner brushed aluminum knob face (Logic Pro Smart Control style)
                val faceR = capR * 0.80f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF5A5D66), Color(0xFF3A3C42), Color(0xFF23252A)),
                        center = Offset(center.x - faceR * 0.28f, center.y - faceR * 0.28f),
                        radius = faceR * 1.45f
                    ),
                    radius = faceR,
                    center = center
                )

                // Top specular sheen
                drawCircle(
                    color = Color.White.copy(alpha = if (enabled) 0.16f else 0.06f),
                    radius = faceR * 0.96f,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx())
                )

                // Crisp Waves-style indicator needle & tip dot
                val angleRad = (startAngle + animNorm * totalSweep) * PI / 180.0
                val p1 = Offset(
                    center.x + (cos(angleRad) * (faceR * 0.24f)).toFloat(),
                    center.y + (sin(angleRad) * (faceR * 0.24f)).toFloat()
                )
                val p2 = Offset(
                    center.x + (cos(angleRad) * (faceR * 0.86f)).toFloat(),
                    center.y + (sin(angleRad) * (faceR * 0.86f)).toFloat()
                )
                drawLine(
                    color = if (enabled) activeColor else BrushedSilverDim,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = if (enabled) BrushedSilverBright else BrushedSilverDim,
                    radius = 1.8.dp.toPx(),
                    center = p2
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) BrushedSilverBright else BrushedSilverDim.copy(alpha = 0.55f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(StudioRackWell)
                .border(
                    width = 0.8.dp,
                    color = if (isDragging) accentColor else MetallicBorder.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(5.dp)
                )
                .clickable(enabled = enabled) { showTypeDialog = true }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = valueText,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) accentColor else BrushedSilverDim.copy(alpha = 0.55f),
                maxLines = 1
            )
        }
    }
    if (showTypeDialog) {
        KnobValueInputDialog(
            label = label,
            currentValue = value,
            valueRange = valueRange,
            onConfirm = { v ->
                currentOnChange(v.coerceIn(valueRange.start, valueRange.endInclusive))
                showTypeDialog = false
            },
            onDismiss = { showTypeDialog = false }
        )
    }
}

/**
 * FabFilter Pro-Q inspired interactive 5-node parametric EQ analyzer canvas.
 * Drag any colored node horizontally for frequency and vertically for gain in real time!
 */
@Composable
fun InteractiveFabFilterEq(
    params: DspChainParams,
    selectedNode: EqNodeId,
    sampleRate: Float = 48000f,
    onSelectNode: (EqNodeId) -> Unit,
    onUpdateParams: ((DspChainParams) -> DspChainParams) -> Unit,
    modifier: Modifier = Modifier,
    spectrumBins: List<Float> = emptyList()
) {
    val currentParams by rememberUpdatedState(params)
    val currentSelected by rememberUpdatedState(selectedNode)
    val currentOnSelect by rememberUpdatedState(onSelectNode)
    val currentOnUpdate by rememberUpdatedState(onUpdateParams)

    var activeDragNode by remember { mutableStateOf<EqNodeId?>(null) }

    val minLog = ln(20f)
    val maxLog = ln(20000f)

    fun freqToX(freq: Float, width: Float): Float {
        val f = freq.coerceIn(20f, 20000f)
        return ((ln(f) - minLog) / (maxLog - minLog)) * width
    }

    fun xToFreq(x: Float, width: Float): Float {
        val frac = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return exp(minLog + frac * (maxLog - minLog))
    }

    fun gainToY(gainDb: Float, height: Float): Float {
        val midY = height * 0.5f
        return midY - (gainDb.coerceIn(-12f, 12f) / 14f) * (height * 0.44f)
    }

    fun yToGain(y: Float, height: Float): Float {
        val midY = height * 0.5f
        return (((midY - y) / (height * 0.44f)) * 14f).coerceIn(-10f, 10f)
    }

    fun nodePosition(node: EqNodeId, p: DspChainParams, w: Float, h: Float): Offset = when (node) {
        EqNodeId.HPF -> Offset(freqToX(p.hpfCutoffHz, w), gainToY(-3f, h))
        EqNodeId.LOW -> Offset(freqToX(p.lowShelfFreqHz, w), gainToY(p.lowShelfGainDb, h))
        EqNodeId.MID -> Offset(freqToX(p.lowMidFreqHz, w), gainToY(p.lowMidGainDb, h))
        EqNodeId.PRES -> Offset(freqToX(p.presenceFreqHz, w), gainToY(p.presenceGainDb, h))
        EqNodeId.AIR -> Offset(freqToX(p.highShelfFreqHz, w), gainToY(p.highShelfGainDb, h))
    }

    val readOutText = when (selectedNode) {
        EqNodeId.HPF -> "HPF  ${params.hpfCutoffHz.toInt()} Hz"
        EqNodeId.LOW -> "LOW  ${params.lowShelfFreqHz.toInt()} Hz  ${signedDb(params.lowShelfGainDb)} dB"
        EqNodeId.MID -> "MID  ${params.lowMidFreqHz.toInt()} Hz  ${signedDb(params.lowMidGainDb)} dB"
        EqNodeId.PRES -> "PRES  ${formatFreqShort(params.presenceFreqHz)}  ${signedDb(params.presenceGainDb)} dB"
        EqNodeId.AIR -> "AIR  ${formatFreqShort(params.highShelfFreqHz)}  ${signedDb(params.highShelfGainDb)} dB"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF161A20), Color(0xFF101318))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(MetallicBorder, MetallicBorderSoft)
                ),
                shape = RoundedCornerShape(10.dp)
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val nearest = EqNodeId.entries.minByOrNull { node ->
                            val pos = nodePosition(node, currentParams, w, h)
                            hypot(offset.x - pos.x, offset.y - pos.y)
                        }
                        if (nearest != null) {
                            currentOnSelect(nearest)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val nearest = EqNodeId.entries.minByOrNull { node ->
                                val pos = nodePosition(node, currentParams, w, h)
                                hypot(startOffset.x - pos.x, startOffset.y - pos.y)
                            }
                            if (nearest != null) {
                                activeDragNode = nearest
                                currentOnSelect(nearest)
                            }
                        },
                        onDragEnd = { activeDragNode = null },
                        onDragCancel = { activeDragNode = null }
                    ) { change, _ ->
                        val node = activeDragNode ?: currentSelected
                        change.consume()
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val freq = xToFreq(change.position.x, w)
                        val gain = yToGain(change.position.y, h)
                        currentOnUpdate { p ->
                            when (node) {
                                EqNodeId.HPF -> p.copy(
                                    hpfEnabled = true,
                                    hpfCutoffHz = freq.coerceIn(20f, 250f)
                                )
                                EqNodeId.LOW -> p.copy(
                                    eqEnabled = true,
                                    lowShelfFreqHz = freq.coerceIn(50f, 420f),
                                    lowShelfGainDb = gain
                                )
                                EqNodeId.MID -> p.copy(
                                    eqEnabled = true,
                                    lowMidFreqHz = freq.coerceIn(150f, 1800f),
                                    lowMidGainDb = gain
                                )
                                EqNodeId.PRES -> p.copy(
                                    eqEnabled = true,
                                    presenceFreqHz = freq.coerceIn(1200f, 7500f),
                                    presenceGainDb = gain
                                )
                                EqNodeId.AIR -> p.copy(
                                    eqEnabled = true,
                                    highShelfFreqHz = freq.coerceIn(3800f, 16000f),
                                    highShelfGainDb = gain
                                )
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 9.sp.toPx()
                color = android.graphics.Color.argb(140, 148, 163, 184)
                typeface = android.graphics.Typeface.MONOSPACE
            }

            // Horizontal dB lines
            listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                val y = midY - (db / 14f) * (h * 0.44f)
                drawLine(
                    color = if (db == 0f) BrushedSilverDim.copy(alpha = 0.55f) else MetallicBorder.copy(alpha = 0.25f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (db == 0f) 1.dp.toPx() else 0.6.dp.toPx()
                )
            }

            // Vertical log frequency lines & labels
            val freqMarks = listOf(50f to "50", 100f to "100", 300f to "300", 1000f to "1k", 3000f to "3k", 10000f to "10k")
            freqMarks.forEach { (freq, lbl) ->
                val x = freqToX(freq, w)
                drawLine(
                    color = MetallicBorder.copy(alpha = 0.24f),
                    start = Offset(x, 0f),
                    end = Offset(x, h - 12.dp.toPx()),
                    strokeWidth = 0.6.dp.toPx()
                )
                drawContext.canvas.nativeCanvas.drawText(
                    lbl,
                    x.coerceIn(14.dp.toPx(), w - 14.dp.toPx()),
                    h - 1.dp.toPx(),
                    labelPaint
                )
            }

            // Live real-time FFT spectrum analyzer overlay (FabFilter Pro-Q style)
            if (spectrumBins.size >= 4) {
                val fftPath = Path()
                val fftFill = Path()
                val baseLine = h - 12.dp.toPx()
                val usableH = (h - 24.dp.toPx()).coerceAtLeast(16f)
                val nBins = spectrumBins.size
                for (i in 0 until nBins) {
                    val x = (i.toFloat() / (nBins - 1)) * w
                    val mag = spectrumBins[i].coerceIn(0f, 1f)
                    val y = baseLine - mag * usableH * 0.85f
                    if (i == 0) {
                        fftPath.moveTo(x, y)
                        fftFill.moveTo(x, baseLine)
                        fftFill.lineTo(x, y)
                    } else {
                        fftPath.lineTo(x, y)
                        fftFill.lineTo(x, y)
                    }
                }
                fftFill.lineTo(w, baseLine)
                fftFill.close()
                drawPath(
                    path = fftFill,
                    brush = Brush.verticalGradient(
                        listOf(CyanStudio.copy(alpha = 0.22f), CyanStudio.copy(alpha = 0.03f)),
                        startY = 0f,
                        endY = baseLine
                    )
                )
                drawPath(
                    path = fftPath,
                    color = CyanStudio.copy(alpha = 0.42f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Compute combined real RBJ biquad EQ response curve
            val points = 96
            val freqs = FloatArray(points) { i ->
                val frac = i.toFloat() / (points - 1)
                exp(minLog + frac * (maxLog - minLog))
            }
            val gains = DspEngine.computeEqCurveDb(params, sampleRate, freqs)

            val curvePath = Path()
            val fillPath = Path()
            for (i in 0 until points) {
                val x = (i.toFloat() / (points - 1)) * w
                val y = midY - (gains[i] / 14f) * (h * 0.44f)
                if (i == 0) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, midY)
                    fillPath.lineTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, midY)
            fillPath.close()

            // FabFilter-style glowing translucent fill under curve
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(
                        selectedNode.color.copy(alpha = if (params.eqEnabled) 0.30f else 0.08f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h
                )
            )

            // Outer soft neon aura around master curve
            drawPath(
                path = curvePath,
                color = (if (params.eqEnabled) CyanStudio else BrushedSilverDim).copy(alpha = 0.30f),
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            )
            // Razor crisp master response line
            drawPath(
                path = curvePath,
                color = if (params.eqEnabled) BrushedSilverBright else BrushedSilverDim,
                style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)
            )

            // Draw 5 interactive FabFilter floating numbered nodes
            val numPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 9.5.sp.toPx()
                color = android.graphics.Color.rgb(10, 12, 16)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            }
            val textBaselineOffset = (numPaint.descent() + numPaint.ascent()) * 0.5f

            EqNodeId.entries.forEach { node ->
                val pos = nodePosition(node, params, w, h)
                val isSel = node == selectedNode
                val isDrag = node == activeDragNode
                val dotR = when {
                    isDrag -> 11.dp.toPx()
                    isSel -> 9.5.dp.toPx()
                    else -> 7.dp.toPx()
                }

                // Vertical stem to 0 dB line for selected node
                if (isSel) {
                    drawLine(
                        color = node.color.copy(alpha = 0.45f),
                        start = Offset(pos.x, pos.y),
                        end = Offset(pos.x, midY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    // Outer glowing halo
                    drawCircle(
                        color = node.color.copy(alpha = if (isDrag) 0.44f else 0.26f),
                        radius = dotR + 5.dp.toPx(),
                        center = pos
                    )
                }

                drawCircle(
                    color = Color.Black.copy(alpha = 0.6f),
                    radius = dotR + 1.2.dp.toPx(),
                    center = pos
                )
                drawCircle(
                    color = node.color,
                    radius = dotR,
                    center = pos
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (isSel) 0.9f else 0.4f),
                    radius = dotR,
                    center = pos,
                    style = Stroke(width = if (isSel) 1.5.dp.toPx() else 0.8.dp.toPx())
                )
                drawContext.canvas.nativeCanvas.drawText(
                    node.index.toString(),
                    pos.x,
                    pos.y - textBaselineOffset,
                    numPaint
                )
            }
        }

        // Floating FabFilter style live readout badge inside top-left
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioVoid.copy(alpha = 0.84f))
                .border(1.dp, selectedNode.color.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = readOutText,
                fontFamily = MonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = selectedNode.color
            )
        }

        // Tiny gesture hint badge inside top-right
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioVoid.copy(alpha = 0.72f))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = "DRAG NODES",
                fontFamily = MonoFontFamily,
                fontSize = 8.5.sp,
                color = BrushedSilverDim,
                letterSpacing = 0.8.sp
            )
        }
    }
}

/**
 * Brushed metal Waves-style rack module header with LED status light, plugin tag, and bypass switch.
 */
@Composable
fun PluginRackCard(
    title: String,
    modelBadge: String,
    enabled: Boolean,
    accentColor: Color,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val borderBrush = Brush.verticalGradient(
        if (enabled) {
            listOf(MetallicBevelHigh.copy(alpha = 0.85f), MetallicBorder.copy(alpha = 0.8f))
        } else {
            listOf(MetallicBorder.copy(alpha = 0.65f), MetallicBorderSoft.copy(alpha = 0.85f))
        }
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        StudioPanelLight.copy(alpha = 0.96f),
                        StudioPanelDark.copy(alpha = 0.98f),
                        Color(0xFF242428)
                    )
                )
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (enabled) accentColor else Color(0xFF474A52))
                        .border(0.8.dp, BrushedSilverDim.copy(alpha = 0.55f), CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (enabled) BrushedSilverBright else BrushedSilverDim,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = modelBadge,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        color = if (enabled) accentColor else BrushedSilverDim.copy(alpha = 0.6f),
                        letterSpacing = 1.1.sp
                    )
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioVoid,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = BrushedSilverDim,
                    uncheckedTrackColor = StudioRackWell
                )
            )
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

fun signedDb(v: Float): String = if (v > 0f) "+${"%.1f".format(v)}" else "${"%.1f".format(v)}"

fun formatFreqShort(hz: Float): String =
    if (hz >= 1000f) "${"%.1f".format(hz / 1000f)} kHz" else "${hz.toInt()} Hz"
