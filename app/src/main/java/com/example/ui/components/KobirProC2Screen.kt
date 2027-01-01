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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInProC2Presets
import com.example.audio.ProC2DisplayMode
import com.example.audio.ProC2Distortion
import com.example.audio.ProC2Store
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Kobir Pro-C 2 ⭐ Pro Compressor & Limiter Hardware Interface:
 * - Zero-scroll fillMaxSize layout with V2PluginTopBar (Undo/Redo, A/B, Presets, Bypass)
 * - Ultra-smooth zero-lag StudioKnob controls (THRESHOLD, RATIO, MAKE UP, LIMIT THR)
 * - Live interactive soft-knee transfer graph & precision GR/VU display
 */
@Composable
fun KobirProC2Face(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by ProC2Store.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by ProC2Store.isSlotBFlow(pluginId).collectAsStateWithLifecycle()
    var grVal by remember { mutableFloatStateOf(0f) }
    var inVal by remember { mutableFloatStateOf(-60f) }
    var outVal by remember { mutableFloatStateOf(-60f) }

    LaunchedEffect(pluginId) {
        while (true) {
            grVal = ProC2Store.meterGr(pluginId)
            inVal = ProC2Store.meterIn(pluginId)
            outVal = ProC2Store.meterOut(pluginId)
            delay(33L)
        }
    }

    val presetIdx = BuiltInProC2Presets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
    val accent = Color(0xFF00E676)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF14171D))
            .border(1.dp, Color(0xFF333844))
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "PRO-C 2 ⭐",
            accent = accent,
            bgTop = Color(0xFF232832),
            bgBottom = Color(0xFF15181F),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { ProC2Store.undo(pluginId) },
            onRedo = { ProC2Store.redo(pluginId) },
            onToggleAB = { ProC2Store.toggleAB(pluginId) },
            onCopyAB = { ProC2Store.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInProC2Presets[(presetIdx - 1 + BuiltInProC2Presets.size) % BuiltInProC2Presets.size]
                ProC2Store.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInProC2Presets[(presetIdx + 1) % BuiltInProC2Presets.size]
                ProC2Store.applyPreset(pluginId, p)
            },
            onToggleBypass = { ProC2Store.update(pluginId, recordUndo = true) { it.copy(bypass = !it.bypass) } }
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF20242C), Color(0xFF15181E), Color(0xFF0E1014)))
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val mainKnobSize = (maxHeight * 0.25f).coerceIn(48.dp, 64.dp)

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT / CENTER: Live Display + Main Compression Knobs
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Display Header + Meter/Graph Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF0B0D11))
                                .border(1.dp, Color(0xFF2E3440), RoundedCornerShape(6.dp))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ProC2DisplayMode.values().forEach { mode ->
                                val sel = state.displayMode == mode
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (sel) accent else Color.Transparent)
                                        .clickable { ProC2Store.update(pluginId, recordUndo = true) { it.copy(displayMode = mode) } }
                                        .testTag("proc2_mode_${mode.name.lowercase()}")
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (sel) Color.Black else Color(0xFF94A3B8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = "GR ${"%.1f".format(if (state.bypass) 0f else grVal)} dB  •  IN ${"%.1f".format(inVal)}  •  OUT ${"%.1f".format(outVal)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (grVal < -0.3f && !state.bypass) accent else Color(0xFF94A3B8)
                        )
                    }

                    // Live Meter / Interactive Transfer Curve Canvas
                    ProC2DisplayCanvas(
                        displayMode = state.displayMode,
                        thresholdDb = state.threshold,
                        ratio = state.ratio,
                        makeUpDb = state.makeUp,
                        limiterOn = state.limiterOn,
                        limiterThreshDb = state.limiterThreshold,
                        grDb = grVal,
                        inDb = inVal,
                        outDb = outVal,
                        bypassed = state.bypass,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 6.dp)
                    )

                    // Main Compressor Knobs Row (Ultra-smooth StudioKnob)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioKnob(
                            label = "THRESHOLD",
                            value = state.threshold,
                            valueRange = -50f..0f,
                            valueText = "${state.threshold.roundToInt()} dB",
                            onValueChange = { v -> ProC2Store.update(pluginId) { it.copy(threshold = v) } },
                            defaultValue = -20f,
                            accentColor = accent,
                            size = mainKnobSize,
                            style = StudioKnobStyle.PRO_Q_SILVER,
                            unitHint = "dB",
                            modifier = Modifier.testTag("proc2_thresh_knob")
                        )
                        StudioKnob(
                            label = "RATIO",
                            value = state.ratio,
                            valueRange = 1f..20f,
                            valueText = "${"%.1f".format(state.ratio)}:1",
                            onValueChange = { v -> ProC2Store.update(pluginId) { it.copy(ratio = v) } },
                            defaultValue = 4f,
                            accentColor = accent,
                            size = mainKnobSize,
                            style = StudioKnobStyle.PRO_Q_SILVER,
                            unitHint = ":1",
                            modifier = Modifier.testTag("proc2_ratio_knob")
                        )
                        StudioKnob(
                            label = "MAKE UP",
                            value = state.makeUp,
                            valueRange = -20f..40f,
                            valueText = "${if (state.makeUp > 0f) "+" else ""}${state.makeUp.roundToInt()} dB",
                            onValueChange = { v -> ProC2Store.update(pluginId) { it.copy(makeUp = v) } },
                            defaultValue = 0f,
                            accentColor = accent,
                            size = mainKnobSize,
                            bipolar = true,
                            style = StudioKnobStyle.PRO_Q_SILVER,
                            unitHint = "dB",
                            modifier = Modifier.testTag("proc2_makeup_knob")
                        )
                        StudioKnob(
                            label = "MIX",
                            value = state.dryWet * 100f,
                            valueRange = 0f..100f,
                            valueText = "${(state.dryWet * 100f).roundToInt()}%",
                            onValueChange = { v -> ProC2Store.update(pluginId) { it.copy(dryWet = v / 100f) } },
                            defaultValue = 100f,
                            accentColor = Color(0xFF38BDF8),
                            size = mainKnobSize,
                            style = StudioKnobStyle.PRO_Q_SILVER,
                            unitHint = "%",
                            modifier = Modifier.testTag("proc2_mix_knob")
                        )
                    }
                }

                // RIGHT SIDEBAR: Auto Gain, Brickwall Limiter & Harmonic Drive
                Column(
                    modifier = Modifier
                        .width(142.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF101318))
                        .border(1.dp, Color(0xFF2E3440), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Auto Gain toggle
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("AUTO GAIN", color = Color(0xFF94A3B8), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (state.autoGain) accent else Color(0xFF1E232B))
                                .border(1.dp, if (state.autoGain) Color.White.copy(alpha = 0.5f) else Color(0xFF3A414E), RoundedCornerShape(6.dp))
                                .clickable { ProC2Store.update(pluginId, recordUndo = true) { it.copy(autoGain = !it.autoGain) } }
                                .testTag("proc2_autogain_btn")
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.autoGain) "AUTO ON" else "MANUAL",
                                color = if (state.autoGain) Color.Black else Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Brickwall Limiter section
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("LIMITER", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (state.limiterOn) Color(0xFFF59E0B) else Color(0xFF262B35))
                                    .clickable { ProC2Store.update(pluginId, recordUndo = true) { it.copy(limiterOn = !it.limiterOn) } }
                                    .testTag("proc2_limiter_btn")
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (state.limiterOn) "ON" else "OFF",
                                    color = if (state.limiterOn) Color.Black else Color(0xFFCBD5E1),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        StudioKnob(
                            label = "LIMIT THR",
                            value = state.limiterThreshold,
                            valueRange = -10f..0f,
                            valueText = "${"%.1f".format(state.limiterThreshold)} dB",
                            onValueChange = { v -> ProC2Store.update(pluginId) { it.copy(limiterThreshold = v) } },
                            defaultValue = -2f,
                            enabled = state.limiterOn,
                            accentColor = Color(0xFFF59E0B),
                            size = 48.dp,
                            style = StudioKnobStyle.PRO_Q_SILVER,
                            unitHint = "dB",
                            modifier = Modifier.testTag("proc2_limit_thr_knob")
                        )
                    }

                    // Saturation / Distortion Mode
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("SATURATION", color = Color(0xFF94A3B8), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ProC2Distortion.values().forEach { dist ->
                                val sel = state.distortion == dist
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (sel) accent else Color(0xFF1E232B))
                                        .border(0.7.dp, if (sel) Color.White.copy(alpha = 0.45f) else Color(0xFF3A414E), RoundedCornerShape(4.dp))
                                        .clickable { ProC2Store.update(pluginId, recordUndo = true) { it.copy(distortion = dist) } }
                                        .testTag("proc2_dist_${dist.name.lowercase()}")
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dist.label,
                                        color = if (sel) Color.Black else Color(0xFFE2E8F0),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProC2DisplayCanvas(
    displayMode: ProC2DisplayMode,
    thresholdDb: Float = -20f,
    ratio: Float = 4f,
    makeUpDb: Float = 0f,
    limiterOn: Boolean = true,
    limiterThreshDb: Float = -2f,
    grDb: Float,
    inDb: Float,
    outDb: Float,
    bypassed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val animGr by animateFloatAsState(
        targetValue = if (bypassed) 0f else grDb.coerceIn(-40f, 0f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "proc2_gr_anim"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0D12))
            .border(1.5.dp, Color(0xFF2B313C), RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            val w = size.width
            val h = size.height

            if (displayMode == ProC2DisplayMode.METER) {
                // Split canvas: Calibrated Analog GR VU Meter (left 82%) + Precision IN/OUT LED Bar Meters (right 18%)
                val ledPanelW = (w * 0.16f).coerceIn(36.dp.toPx(), 56.dp.toPx())
                val meterGap = 6.dp.toPx()
                val vuW = (w - ledPanelW - meterGap).coerceAtLeast(80f)

                // 1. Warm backlit analog VU dial face inside recessed border
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFF6E9C7), Color(0xFFE6CF9A), Color(0xFFCBB074), Color(0xFFA68B50)),
                        center = Offset(vuW * 0.5f, h * 0.44f),
                        radius = maxOf(vuW, h) * 0.72f
                    ),
                    size = Size(vuW, h),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val cx = vuW * 0.5f
                val cy = h * 1.24f
                val radius = minOf(vuW * 0.54f, h * 0.90f)
                val startDeg = -132f
                val totalSweep = 84f // -132° (left, -20 dB GR) .. -48° (right, 0 dB rest)

                fun dbToVuFrac(db: Float): Float {
                    // Non-linear studio GR scale: -20 (0.0), -10 (0.24), -7 (0.38), -5 (0.50), -3 (0.64), -2 (0.74), -1 (0.86), 0 (1.0)
                    val c = db.coerceIn(-20f, 0f)
                    return when {
                        c <= -10f -> ((c + 20f) / 10f) * 0.24f
                        c <= -5f -> 0.24f + ((c + 10f) / 5f) * 0.26f
                        c <= -3f -> 0.50f + ((c + 5f) / 2f) * 0.14f
                        c <= -1f -> 0.64f + ((c + 3f) / 2f) * 0.22f
                        else -> 0.86f + (c + 1f) * 0.14f
                    }.coerceIn(0f, 1f)
                }

                fun pt(frac: Float, r: Float): Offset {
                    val rad = (startDeg + frac * totalSweep) * PI / 180.0
                    return Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat())
                }

                val inkDark = Color(0xFF1F1B15)
                val crimson = Color(0xFFC62828)
                val arcR = radius * 0.84f
                val tickMajLen = (h * 0.058f).coerceIn(4.dp.toPx(), 7.dp.toPx())
                val tickMinLen = tickMajLen * 0.58f
                val labelOff = (h * 0.120f).coerceIn(10.dp.toPx(), 16.dp.toPx())
                val arcTL = Offset(cx - arcR, cy - arcR)
                val arcSz = Size(arcR * 2f, arcR * 2f)

                // Red active compression arc (-20..-1) + dark 0 dB rest segment
                val splitFrac = dbToVuFrac(-1f)
                drawArc(
                    color = crimson.copy(alpha = 0.85f),
                    startAngle = startDeg,
                    sweepAngle = splitFrac * totalSweep,
                    useCenter = false,
                    topLeft = arcTL,
                    size = arcSz,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Butt)
                )
                drawArc(
                    color = inkDark,
                    startAngle = startDeg + splitFrac * totalSweep,
                    sweepAngle = (1f - splitFrac) * totalSweep,
                    useCenter = false,
                    topLeft = arcTL,
                    size = arcSz,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Butt)
                )

                val majorTicks = listOf(
                    -20f to "-20",
                    -10f to "-10",
                    -7f to "-7",
                    -5f to "-5",
                    -3f to "-3",
                    -2f to "-2",
                    -1f to "-1",
                    0f to "0"
                )
                val numPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (h * 0.125f).coerceIn(14f, 24f)
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.SANS_SERIF,
                        android.graphics.Typeface.BOLD
                    )
                }

                majorTicks.forEach { (db, text) ->
                    val f = dbToVuFrac(db)
                    val isRedZone = db <= -5f
                    drawLine(
                        color = if (isRedZone) crimson else inkDark,
                        start = pt(f, arcR),
                        end = pt(f, arcR + tickMajLen),
                        strokeWidth = if (db == 0f || isRedZone) 2.1.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val lp = pt(f, arcR + labelOff)
                    numPaint.color = if (isRedZone) android.graphics.Color.rgb(198, 40, 40) else android.graphics.Color.rgb(31, 27, 21)
                    drawContext.canvas.nativeCanvas.drawText(text, lp.x, lp.y + numPaint.textSize * 0.35f, numPaint)
                }

                listOf(-15f, -12f, -8.5f, -6f, -4f, -2.5f, -1.5f, -0.5f).forEach { db ->
                    val f = dbToVuFrac(db)
                    drawLine(
                        color = (if (db <= -5f) crimson else inkDark).copy(alpha = 0.72f),
                        start = pt(f, arcR),
                        end = pt(f, arcR + tickMinLen),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Dial stamp "GAIN REDUCTION dB"
                val stampPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (h * 0.115f).coerceIn(12f, 21f)
                    color = android.graphics.Color.argb(185, 42, 34, 24)
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.SERIF,
                        android.graphics.Typeface.BOLD
                    )
                }
                drawContext.canvas.nativeCanvas.drawText("GR • dB", cx, h * 0.77f, stampPaint)

                // Calibration screw
                val screwC = Offset(vuW - 12.dp.toPx(), 12.dp.toPx())
                drawCircle(Color(0xFF47433A), 3.6.dp.toPx(), screwC)
                drawCircle(Color(0xFF1F1C17), 2.8.dp.toPx(), screwC)
                drawLine(Color(0xFF8C8577), Offset(screwC.x - 1.8.dp.toPx(), screwC.y - 1.8.dp.toPx()), Offset(screwC.x + 1.8.dp.toPx(), screwC.y + 1.8.dp.toPx()), strokeWidth = 1.dp.toPx())

                // Physical crimson needle + drop shadow
                val normFrac = dbToVuFrac(animGr)
                val nTip = pt(normFrac, arcR + 9.dp.toPx())
                val nTail = pt(normFrac, radius * 0.18f)
                drawLine(
                    color = Color.Black.copy(alpha = 0.28f),
                    start = Offset(nTail.x + 3f, nTail.y + 3f),
                    end = Offset(nTip.x + 3f, nTip.y + 3f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFB71C1C),
                    start = nTail,
                    end = nTip,
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Machined bottom pivot dome cap
                drawCircle(Color(0xFF141311), 9.dp.toPx(), Offset(cx, h * 1.01f))

                // Subtle curved glass sheen inside VU window
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.20f),
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.14f)
                        )
                    ),
                    size = Size(vuW, h),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // 2. Right side precision IN / OUT LED bar meters
                val panelLeft = vuW + meterGap
                drawRoundRect(
                    color = Color(0xFF0A0D12),
                    topLeft = Offset(panelLeft, 0f),
                    size = Size(ledPanelW, h),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                val barW = ((ledPanelW - 14.dp.toPx()) * 0.5f).coerceAtLeast(6.dp.toPx())
                val barTop = 6.dp.toPx()
                val barBot = h - 16.dp.toPx()
                val barH = (barBot - barTop).coerceAtLeast(24f)
                val inBarX = panelLeft + 5.dp.toPx()
                val outBarX = inBarX + barW + 4.dp.toPx()
                val inNorm = ((inDb.coerceIn(-48f, 0f) + 48f) / 48f)
                val outNorm = ((outDb.coerceIn(-48f, 0f) + 48f) / 48f)

                val ledSegs = 12
                val segGap = 2.dp.toPx()
                val segH = ((barH - segGap * (ledSegs - 1)) / ledSegs).coerceAtLeast(2f)
                for (s in 0 until ledSegs) {
                    val segFrac = (s + 1f) / ledSegs
                    val segY = barBot - (s + 1) * segH - s * segGap
                    val segColor = when {
                        segFrac > 0.88f -> Color(0xFFEF4444)
                        segFrac > 0.70f -> Color(0xFFF59E0B)
                        else -> Color(0xFF10B981)
                    }
                    drawRoundRect(
                        color = if (inNorm >= segFrac - 0.04f) segColor else Color(0xFF1E2530),
                        topLeft = Offset(inBarX, segY),
                        size = Size(barW, segH),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                    drawRoundRect(
                        color = if (outNorm >= segFrac - 0.04f) segColor else Color(0xFF1E2530),
                        topLeft = Offset(outBarX, segY),
                        size = Size(barW, segH),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }

                val lblPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 8.5.sp.toPx()
                    color = android.graphics.Color.rgb(148, 163, 184)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                drawContext.canvas.nativeCanvas.drawText("IN", inBarX + barW * 0.5f, h - 4.dp.toPx(), lblPaint)
                drawContext.canvas.nativeCanvas.drawText("OUT", outBarX + barW * 0.5f, h - 4.dp.toPx(), lblPaint)
            } else {
                // Dark precision OLED transfer curve reactive to Threshold, Ratio, MakeUp & Limiter
                drawRoundRect(
                    color = Color(0xFF0A0E14),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // Grid lines every 12 dB
                for (g in 1..4) {
                    val x = w * (g / 5f)
                    val y = h * (g / 5f)
                    drawLine(Color(0xFF1B2330), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    drawLine(Color(0xFF1B2330), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }

                // 1:1 Unity reference diagonal
                drawLine(Color(0xFF334155), Offset(0f, h), Offset(w, 0f), strokeWidth = 1.2.dp.toPx())

                // Dynamic soft-knee transfer curve across -60..0 dB
                val path = Path()
                val steps = 48
                val kneeDb = 4f
                val halfKnee = kneeDb * 0.5f
                for (s in 0..steps) {
                    val frac = s / steps.toFloat()
                    val xDb = -60f + frac * 60f
                    val diff = xDb - thresholdDb
                    val over = when {
                        diff <= -halfKnee -> 0f
                        diff >= halfKnee -> diff
                        else -> {
                            val k = diff + halfKnee
                            (k * k) / (2f * kneeDb)
                        }
                    }
                    val gr = over * (1f - 1f / ratio.coerceAtLeast(1f))
                    var yDb = xDb - gr + makeUpDb
                    if (limiterOn) yDb = minOf(yDb, limiterThreshDb)
                    val px = frac * w
                    val py = h - ((yDb.coerceIn(-60f, 0f) + 60f) / 60f) * h
                    if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, color = Color(0xFF00E676), style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))

                // Threshold guide dot on curve
                val thFrac = ((thresholdDb + 60f) / 60f).coerceIn(0f, 1f)
                val thX = thFrac * w
                val thY = h - (((thresholdDb + makeUpDb).coerceIn(-60f, 0f) + 60f) / 60f) * h
                drawCircle(Color(0xFF00E676).copy(alpha = 0.28f), 8.dp.toPx(), Offset(thX, thY))
                drawCircle(Color(0xFF00E676), 3.8.dp.toPx(), Offset(thX, thY))

                // Live input operating ball on curve
                val inFrac = ((inDb + 60f) / 60f).coerceIn(0f, 1f)
                val inX = inFrac * w
                val outYDb = (inDb + animGr + makeUpDb).let { if (limiterOn) minOf(it, limiterThreshDb) else it }
                val outY = h - ((outYDb.coerceIn(-60f, 0f) + 60f) / 60f) * h
                drawCircle(Color(0xFFFBBF24), 4.dp.toPx(), Offset(inX, outY))
            }
        }
    }
}
