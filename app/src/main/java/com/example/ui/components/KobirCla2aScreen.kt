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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInCla2aPresets
import com.example.audio.Cla2aAnalogMode
import com.example.audio.Cla2aVuMode
import com.example.audio.KobirCla2aStore
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Photorealistic Waves CLA-2A Optical Tube Leveler faceplate:
 * - V2PluginTopBar (Undo/Redo, A/B Compare, VO Presets, Bypass)
 * - Brushed silver-aluminum upper faceplate with 4 corner rack screws
 * - Left: Crimson KW AUDIO badge + 3D metallic COMPRESS / LIMIT bat toggle switch
 * - Left-Center & Right-Center: Printed 0..100 dial rings with ultra-smooth StudioKnob (GAIN & PEAK REDUCTION)
 * - Center: Photorealistic warm backlit vintage VU meter (-20..+3 VU) + bold CLA-2A nameplate
 * - Right: 3-position rotary VU DISPLAY pointer switch (INPUT / GR / OUTPUT)
 * - Bottom dark anodized chassis bar: ANALOG (50Hz / 60Hz / OFF) push buttons + HIFREQ trim pot [FLAT]
 */
@Composable
fun KobirCla2aFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val state by KobirCla2aStore.flow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirCla2aStore.isSlotBFlow(pluginId).collectAsStateWithLifecycle()

    var grDb by remember { mutableFloatStateOf(0f) }
    var vuInDb by remember { mutableFloatStateOf(-20f) }
    var vuOutDb by remember { mutableFloatStateOf(-20f) }

    LaunchedEffect(pluginId) {
        while (true) {
            grDb = KobirCla2aStore.meterGr(pluginId)
            vuInDb = KobirCla2aStore.meterVuIn(pluginId)
            vuOutDb = KobirCla2aStore.meterVuOut(pluginId)
            delay(33L)
        }
    }

    val presetIdx = BuiltInCla2aPresets.indexOfFirst { it.presetName == state.presetName }.coerceAtLeast(0)
    val crimsonRed = Color(0xFFB91C1C)
    val darkInk = Color(0xFF1E2024)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF181A1F))
            .border(1.dp, Color(0xFF3B3F47))
    ) {
        V2PluginTopBar(
            brandPrefix = "KOBIR",
            pluginTitle = "CLA-2A ⭐",
            accent = Color(0xFFF59E0B),
            bgTop = Color(0xFF282B32),
            bgBottom = Color(0xFF181A1F),
            presetName = state.presetName,
            isSlotB = isSlotB,
            bypassed = state.bypass,
            onUndo = { KobirCla2aStore.undo(pluginId) },
            onRedo = { KobirCla2aStore.redo(pluginId) },
            onToggleAB = { KobirCla2aStore.toggleAB(pluginId) },
            onCopyAB = { KobirCla2aStore.copyToOtherSlot(pluginId) },
            onPrevPreset = {
                val p = BuiltInCla2aPresets[(presetIdx - 1 + BuiltInCla2aPresets.size) % BuiltInCla2aPresets.size]
                KobirCla2aStore.applyPreset(pluginId, p)
            },
            onNextPreset = {
                val p = BuiltInCla2aPresets[(presetIdx + 1) % BuiltInCla2aPresets.size]
                KobirCla2aStore.applyPreset(pluginId, p)
            },
            onToggleBypass = { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(bypass = !it.bypass) } }
        )

        // === UPPER BRUSHED SILVER ALUMINUM HARDWARE PANEL ===
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFD9DCE0), Color(0xFFC4C8CE), Color(0xFFB5B9C0), Color(0xFFA7ACB4))
                    )
                )
        ) {
            val availH = maxHeight
            val bigKnobSize = (availH * 0.42f).coerceIn(58.dp, 82.dp)
            val dialRingSize = bigKnobSize + 30.dp

            // Subtle brushed metal horizontal grain + top highlight line
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height
                val w = size.width
                drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, 1.5f), Offset(w, 1.5f), strokeWidth = 2f)
                drawLine(Color.Black.copy(alpha = 0.25f), Offset(0f, h - 1.5f), Offset(w, h - 1.5f), strokeWidth = 2.5f)
                var y = 6f
                while (y < h) {
                    drawLine(
                        color = if (((y / 6f).toInt() % 2) == 0) Color.White.copy(alpha = 0.035f) else Color.Black.copy(alpha = 0.025f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2f
                    )
                    y += 5f
                }
            }

            // Corner rack screws
            Cla2aRackScrew(Modifier.align(Alignment.TopStart).padding(6.dp))
            Cla2aRackScrew(Modifier.align(Alignment.TopEnd).padding(6.dp))
            Cla2aRackScrew(Modifier.align(Alignment.BottomStart).padding(6.dp))
            Cla2aRackScrew(Modifier.align(Alignment.BottomEnd).padding(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. LEFT: Brand Emblem + Hardware COMPRESS / LIMIT Toggle Switch
                Column(
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(crimsonRed)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("KW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = 1.sp)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("KOBIR AUDIO", color = crimsonRed, fontSize = 7.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                    }

                    // Metallic bat-handle COMPRESS / LIMIT toggle switch
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(isLimitMode = !it.isLimitMode) } }
                            .testTag("cla2a_comp_limit_toggle")
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "COMPRESS",
                            color = if (!state.isLimitMode) crimsonRed else darkInk.copy(alpha = 0.45f),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                        Spacer(Modifier.height(3.dp))
                        HardwareToggleSwitch(isDown = state.isLimitMode, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "LIMIT",
                            color = if (state.isLimitMode) crimsonRed else darkInk,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                // 2. LEFT-CENTER: GAIN Hardware Dial + Ultra-Smooth Knob
                Box(
                    modifier = Modifier.weight(1.35f),
                    contentAlignment = Alignment.Center
                ) {
                    Cla2aPrintedDialKnob(
                        label = "GAIN",
                        value = state.gain,
                        redMarkerValue = 40f,
                        defaultValue = 40f,
                        knobSize = bigKnobSize,
                        dialSize = dialRingSize,
                        testTag = "cla2a_gain_knob",
                        onValueChange = { v -> KobirCla2aStore.update(pluginId) { it.copy(gain = v) } }
                    )
                }

                // 3. CENTER: Photorealistic Vintage Backlit VU Meter + Bold CLA-2A Nameplate
                Column(
                    modifier = Modifier
                        .weight(2.2f)
                        .fillMaxHeight()
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Cla2aHardwareVuMeter(
                        vuMode = state.vuMode,
                        grDb = grDb,
                        vuInDb = vuInDb,
                        vuOutDb = vuOutDb,
                        bypassed = state.bypass,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 2.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "CLA-2A",
                        color = darkInk,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                }

                // 4. RIGHT-CENTER: PEAK REDUCTION Hardware Dial + Ultra-Smooth Knob
                Box(
                    modifier = Modifier.weight(1.35f),
                    contentAlignment = Alignment.Center
                ) {
                    Cla2aPrintedDialKnob(
                        label = "PEAK REDUCTION",
                        value = state.peakReduction,
                        redMarkerValue = 50f,
                        defaultValue = 50f,
                        knobSize = bigKnobSize,
                        dialSize = dialRingSize,
                        testTag = "cla2a_peak_red_knob",
                        onValueChange = { v -> KobirCla2aStore.update(pluginId) { it.copy(peakReduction = v) } }
                    )
                }

                // 5. RIGHT: VU DISPLAY Rotary Pointer Selector (INPUT | GR | OUTPUT)
                Column(
                    modifier = Modifier
                        .weight(1.0f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "VU DISPLAY",
                        color = darkInk,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "GR",
                        color = if (state.vuMode == Cla2aVuMode.GR) crimsonRed else darkInk.copy(alpha = 0.65f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(vuMode = Cla2aVuMode.GR) } }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "IN",
                            color = if (state.vuMode == Cla2aVuMode.INPUT) crimsonRed else darkInk,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(vuMode = Cla2aVuMode.INPUT) } }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                        Cla2aVuSelectorKnob(
                            mode = state.vuMode,
                            onCycle = {
                                val next = when (state.vuMode) {
                                    Cla2aVuMode.INPUT -> Cla2aVuMode.GR
                                    Cla2aVuMode.GR -> Cla2aVuMode.OUTPUT
                                    Cla2aVuMode.OUTPUT -> Cla2aVuMode.INPUT
                                }
                                KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(vuMode = next) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cla2a_vu_selector")
                        )
                        Text(
                            "OUT",
                            color = if (state.vuMode == Cla2aVuMode.OUTPUT) crimsonRed else darkInk,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(vuMode = Cla2aVuMode.OUTPUT) } }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // === LOWER DARK ANODIZED CHASSIS BAR (ANALOG 50Hz/60Hz/OFF + HIFREQ [FLAT]) ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF141619), Color(0xFF23262B), Color(0xFF191B1F))
                    )
                )
                .border(0.8.dp, Color(0xFF3A3E46))
                .padding(horizontal = 16.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ANALOG selector push buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "ANALOG",
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF0C0D10))
                        .border(1.dp, Color(0xFF3E424A), RoundedCornerShape(4.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Cla2aAnalogMode.values().forEach { mode ->
                        val active = state.analogMode == mode
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (active) Brush.verticalGradient(listOf(Color(0xFFF6E9C8), Color(0xFFD6C296)))
                                    else Brush.verticalGradient(listOf(Color(0xFF8C877A), Color(0xFF676359)))
                                )
                                .border(0.7.dp, if (active) Color(0xFFFFF8E1) else Color(0xFF27292E), RoundedCornerShape(3.dp))
                                .clickable { KobirCla2aStore.update(pluginId, recordUndo = true) { it.copy(analogMode = mode) } }
                                .testTag("cla2a_analog_${mode.name.lowercase()}")
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) Color(0xFF141210) else Color(0xFF1E1F22),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            // HIFREQ R37 sidechain contour trim knob
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "HIFREQ",
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                StudioKnob(
                    label = "",
                    value = state.hiFreq,
                    valueRange = 0f..100f,
                    valueText = "${state.hiFreq.roundToInt()}%",
                    onValueChange = { v -> KobirCla2aStore.update(pluginId) { it.copy(hiFreq = v) } },
                    defaultValue = 0f,
                    accentColor = Color(0xFFF59E0B),
                    size = 42.dp,
                    style = StudioKnobStyle.CLA2A_HARDWARE,
                    unitHint = "%",
                    showValueBelow = false,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("cla2a_hifreq_knob")
                )
                Text(
                    text = if (state.hiFreq < 1f) "[ FLAT ]" else "[ +${state.hiFreq.roundToInt()}% HF ]",
                    fontFamily = MonoFontFamily,
                    color = if (state.hiFreq < 1f) Color(0xFF94A3B8) else Color(0xFFFBBF24),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Hardware printed 0..100 circular dial plate + ultra-smooth StudioKnob centered inside + label & readout pill.
 */
@Composable
private fun Cla2aPrintedDialKnob(
    label: String,
    value: Float,
    redMarkerValue: Float,
    defaultValue: Float,
    knobSize: Dp,
    dialSize: Dp,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    var showTypeDialog by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(dialSize),
            contentAlignment = Alignment.Center
        ) {
            // Printed hardware radial ticks + 0..100 numerals (with 40 / 50 highlighted in red)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val r = minOf(w, h) * 0.5f
                val tickIn = r * 0.67f
                val tickOut = r * 0.78f
                val numR = r * 0.89f

                val numPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (r * 0.145f).coerceIn(13f, 22f)
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.SANS_SERIF,
                        android.graphics.Typeface.BOLD
                    )
                }

                // 21 ticks (every 5 units from 0 to 100 across 135..405 deg)
                for (step in 0..20) {
                    val v = step * 5f
                    val frac = v / 100f
                    val deg = 135f + frac * 270f
                    val rad = deg * PI / 180.0
                    val isMajor = step % 2 == 0
                    val isRed = isMajor && kotlin.math.abs(v - redMarkerValue) < 0.5f
                    val c = if (isRed) android.graphics.Color.rgb(185, 28, 28) else android.graphics.Color.rgb(28, 30, 34)

                    val p1 = Offset(cx + (cos(rad) * tickIn).toFloat(), cy + (sin(rad) * tickIn).toFloat())
                    val p2 = Offset(cx + (cos(rad) * (if (isMajor) tickOut else tickIn + (tickOut - tickIn) * 0.6f)).toFloat(), cy + (sin(rad) * (if (isMajor) tickOut else tickIn + (tickOut - tickIn) * 0.6f)).toFloat())
                    drawLine(
                        color = Color(c),
                        start = p1,
                        end = p2,
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    if (isMajor) {
                        val nx = cx + (cos(rad) * numR).toFloat()
                        val ny = cy + (sin(rad) * numR).toFloat() + numPaint.textSize * 0.34f
                        numPaint.color = c
                        drawContext.canvas.nativeCanvas.drawText("${v.toInt()}", nx, ny, numPaint)
                    }
                }
            }

            // Ultra-smooth hardware knob centered inside the printed ring
            StudioKnob(
                label = "",
                value = value,
                valueRange = 0f..100f,
                valueText = "${value.roundToInt()}",
                onValueChange = onValueChange,
                defaultValue = defaultValue,
                accentColor = Color(0xFFB91C1C),
                size = knobSize,
                style = StudioKnobStyle.CLA2A_HARDWARE,
                showValueBelow = false,
                modifier = Modifier.testTag(testTag)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                color = Color(0xFF1E2024),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF181A1F))
                    .border(0.7.dp, Color(0xFF4B5563), RoundedCornerShape(4.dp))
                    .clickable { showTypeDialog = true }
                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = "${value.roundToInt()}",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF5E6C4)
                )
            }
        }
    }

    if (showTypeDialog) {
        KnobValueInputDialog(
            label = label,
            currentValue = value,
            valueRange = 0f..100f,
            unitHint = "",
            onConfirm = { v ->
                onValueChange(v.coerceIn(0f, 100f))
                showTypeDialog = false
            },
            onDismiss = { showTypeDialog = false }
        )
    }
}

/**
 * Photorealistic Waves CLA-2A backlit warm cream-parchment VU meter:
 * - Authentic calibrated scale (-20, -10, -7, -5, -3, -2, -1, 0 in ink; 1, 2, 3 in crimson)
 * - Correct physical direction: GR rests at 0 on right & deflects LEFT; IN/OUT rest at -20 & sweep RIGHT
 * - Zero screw, bevel bezel, curved glass sheen, needle drop shadow, smooth ballistic spring
 */
@Composable
fun Cla2aHardwareVuMeter(
    vuMode: Cla2aVuMode,
    grDb: Float,
    vuInDb: Float,
    vuOutDb: Float,
    bypassed: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Convert GR (-20..0) or VU (-20..+3) onto the CLA-2A dial fraction [0..1]
    val targetFrac = when (vuMode) {
        Cla2aVuMode.GR -> {
            // 0 dB sits at 0 mark (0.72f); -5 dB at -5; -20 dB at far left (0f)
            if (bypassed) cla2aVuDbToFraction(0f) else cla2aVuDbToFraction(grDb.coerceIn(-20f, 0f))
        }
        Cla2aVuMode.INPUT -> cla2aVuDbToFraction(vuInDb.coerceIn(-20f, 3f))
        Cla2aVuMode.OUTPUT -> cla2aVuDbToFraction(if (bypassed) vuInDb.coerceIn(-20f, 3f) else vuOutDb.coerceIn(-20f, 3f))
    }

    val animFrac by animateFloatAsState(
        targetValue = targetFrac,
        animationSpec = spring(
            dampingRatio = 0.70f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cla2a_vu_needle"
    )

    // Outer recessed dark bakelite meter frame
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF34373D), Color(0xFF1A1C20), Color(0xFF101114))
                )
            )
            .border(1.5.dp, Color(0xFF0A0B0D), RoundedCornerShape(6.dp))
            .padding(6.dp)
    ) {
        // Inner warm illuminated vintage dial glass
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF1D1810))
                .border(1.dp, Color(0xFF090806), RoundedCornerShape(3.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                val w = size.width
                val h = size.height

                // Warm backlit parchment face with subtle vignette
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFF6E9C7), Color(0xFFE7D09B), Color(0xFFCBB074), Color(0xFFA88E54)),
                        center = Offset(w * 0.5f, h * 0.42f),
                        radius = maxOf(w, h) * 0.72f
                    ),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val pivotX = w * 0.5f
                val pivotY = h * 1.24f
                val radius = minOf(w * 0.54f, h * 0.90f)
                val startDeg = -132f
                val totalSweep = 84f // -132° .. -48°

                fun angleFor(frac: Float): Float = startDeg + frac * totalSweep
                fun pt(frac: Float, r: Float): Offset {
                    val rad = angleFor(frac) * PI / 180.0
                    return Offset(pivotX + (cos(rad) * r).toFloat(), pivotY + (sin(rad) * r).toFloat())
                }

                val inkDark = Color(0xFF1F1B15)
                val crimson = Color(0xFFC62828)
                val zeroFrac = cla2aVuDbToFraction(0f)

                val arcR = radius * 0.84f
                val tickMajLen = (h * 0.055f).coerceIn(4.dp.toPx(), 7.dp.toPx())
                val tickMinLen = tickMajLen * 0.58f
                val labelOff = (h * 0.115f).coerceIn(10.dp.toPx(), 15.dp.toPx())
                val arcTL = Offset(pivotX - arcR, pivotY - arcR)
                val arcSz = Size(arcR * 2f, arcR * 2f)

                // Dark ink scale arc (-20..0) + Crimson overload arc (0..+3)
                drawArc(
                    color = inkDark,
                    startAngle = startDeg,
                    sweepAngle = zeroFrac * totalSweep,
                    useCenter = false,
                    topLeft = arcTL,
                    size = arcSz,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Butt)
                )
                drawArc(
                    color = crimson,
                    startAngle = angleFor(zeroFrac),
                    sweepAngle = (1f - zeroFrac) * totalSweep,
                    useCenter = false,
                    topLeft = arcTL,
                    size = arcSz,
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Butt)
                )

                // Major ticks & numeric scale labels matching CLA-2A reference photo
                val majorScale = listOf(
                    -20f to "-20",
                    -10f to "-10",
                    -7f to "-7",
                    -5f to "-5",
                    -3f to "-3",
                    -2f to "-2",
                    -1f to "-1",
                    0f to "0",
                    1f to "1",
                    2f to "2",
                    3f to "3"
                )
                val numPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (h * 0.125f).coerceIn(14f, 25f)
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.SANS_SERIF,
                        android.graphics.Typeface.BOLD
                    )
                }

                majorScale.forEach { (db, text) ->
                    val f = cla2aVuDbToFraction(db)
                    val isRed = db > 0f
                    drawLine(
                        color = if (isRed) crimson else inkDark,
                        start = pt(f, arcR),
                        end = pt(f, arcR + tickMajLen),
                        strokeWidth = if (db == 0f || isRed) 2.2.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val lp = pt(f, arcR + labelOff)
                    numPaint.color = if (isRed) android.graphics.Color.rgb(198, 40, 40) else android.graphics.Color.rgb(31, 27, 21)
                    drawContext.canvas.nativeCanvas.drawText(text, lp.x, lp.y + numPaint.textSize * 0.35f, numPaint)
                }

                // Fine minor ticks between major marks
                listOf(-15f, -12f, -8.5f, -6f, -4f, -2.5f, -1.5f, -0.5f, 0.5f, 1.5f, 2.5f).forEach { db ->
                    val f = cla2aVuDbToFraction(db)
                    drawLine(
                        color = (if (db > 0f) crimson else inkDark).copy(alpha = 0.72f),
                        start = pt(f, arcR),
                        end = pt(f, arcR + tickMinLen),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Vintage KW / VU dial crest stamp
                val crestPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (h * 0.145f).coerceIn(16f, 28f)
                    color = android.graphics.Color.argb(175, 42, 34, 24)
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.SERIF,
                        android.graphics.Typeface.BOLD
                    )
                }
                drawContext.canvas.nativeCanvas.drawText("VU", pivotX, h * 0.77f, crestPaint)

                // Top-right calibration trim screw
                val screwC = Offset(w - 12.dp.toPx(), 12.dp.toPx())
                drawCircle(Color(0xFF47433A), 4.dp.toPx(), screwC)
                drawCircle(Color(0xFF1F1C17), 3.2.dp.toPx(), screwC)
                drawLine(Color(0xFF8C8577), Offset(screwC.x - 2.dp.toPx(), screwC.y - 2.dp.toPx()), Offset(screwC.x + 2.dp.toPx(), screwC.y + 2.dp.toPx()), strokeWidth = 1.dp.toPx())

                // Physical crimson needle + realistic drop shadow
                val nTip = pt(animFrac, arcR + 10.dp.toPx())
                val nTail = pt(animFrac, radius * 0.18f)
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
                    strokeWidth = 2.1.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Bottom pivot dome shadow & cap
                drawCircle(Color(0xFF141311), 10.dp.toPx(), Offset(pivotX, h * 1.01f))

                // Subtle inner recessed bezel shadow & glass sheen
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.16f)
                        )
                    )
                )
            }

            // Compact live numerical readout pill in bottom-right corner
            Text(
                text = when (vuMode) {
                    Cla2aVuMode.GR -> "GR ${"%.1f".format(if (bypassed) 0f else grDb)}dB"
                    Cla2aVuMode.INPUT -> "IN ${if (vuInDb >= 0f) "+" else ""}${"%.1f".format(vuInDb)}"
                    Cla2aVuMode.OUTPUT -> "OUT ${if (vuOutDb >= 0f) "+" else ""}${"%.1f".format(vuOutDb)}"
                },
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF5E6C4),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            )
        }
    }
}

/**
 * 3D metallic bat-handle hardware toggle switch (COMPRESS up / LIMIT down).
 */
@Composable
private fun HardwareToggleSwitch(isDown: Boolean, modifier: Modifier = Modifier) {
    val leverOffset by animateFloatAsState(
        targetValue = if (isDown) 1f else -1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "cla2a_toggle_lever"
    )
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseR = minOf(size.width, size.height) * 0.42f

        // Hex mounting nut & dark threaded bushing
        drawCircle(Color.Black.copy(alpha = 0.45f), baseR * 1.08f, Offset(cx + 1.dp.toPx(), cy + 2.dp.toPx()))
        drawCircle(
            brush = Brush.verticalGradient(listOf(Color(0xFFD6DADF), Color(0xFF838890), Color(0xFF474B52))),
            radius = baseR,
            center = Offset(cx, cy)
        )
        drawCircle(Color(0xFF1F2227), baseR * 0.62f, Offset(cx, cy))
        drawCircle(Color(0xFF0A0B0D), baseR * 0.42f, Offset(cx, cy))

        // Chrome bat handle lever
        val tipY = cy + leverOffset * baseR * 1.12f
        val tipX = cx + 1.dp.toPx()
        // Shadow
        drawLine(Color.Black.copy(alpha = 0.42f), Offset(cx + 2.dp.toPx(), cy + 2.dp.toPx()), Offset(tipX + 2.dp.toPx(), tipY + 2.dp.toPx()), strokeWidth = 5.5.dp.toPx(), cap = StrokeCap.Round)
        // Metallic shaft
        drawLine(
            brush = Brush.horizontalGradient(listOf(Color(0xFF9EA4AD), Color(0xFFF3F4F6), Color(0xFF6B7280))),
            start = Offset(cx, cy),
            end = Offset(tipX, tipY),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
        // Polished tip dome
        drawCircle(Color(0xFFE5E7EB), 3.4.dp.toPx(), Offset(tipX, tipY))
    }
}

/**
 * 3-position molded rotary selector knob for VU DISPLAY (INPUT / GR / OUTPUT).
 */
@Composable
private fun Cla2aVuSelectorKnob(
    mode: Cla2aVuMode,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetDeg = when (mode) {
        Cla2aVuMode.INPUT -> -50f
        Cla2aVuMode.GR -> 0f
        Cla2aVuMode.OUTPUT -> 50f
    }
    val animDeg by animateFloatAsState(
        targetValue = targetDeg,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "cla2a_vu_mode_rot"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onCycle),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = minOf(size.width, size.height) * 0.42f

            // Drop shadow
            drawCircle(Color.Black.copy(alpha = 0.48f), r + 1.5.dp.toPx(), Offset(cx + 1.5.dp.toPx(), cy + 2.5.dp.toPx()))
            // Dark molded body
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF3A3D44), Color(0xFF1A1C20), Color(0xFF0A0B0D)),
                    center = Offset(cx - r * 0.25f, cy - r * 0.25f),
                    radius = r * 1.4f
                ),
                radius = r,
                center = Offset(cx, cy)
            )
            // Molded bar ridge & bright pointer bar
            val rad = (animDeg - 90f) * PI / 180.0
            val p1 = Offset(cx - (cos(rad) * r * 0.68f).toFloat(), cy - (sin(rad) * r * 0.68f).toFloat())
            val p2 = Offset(cx + (cos(rad) * r * 0.90f).toFloat(), cy + (sin(rad) * r * 0.90f).toFloat())
            drawLine(Color(0xFF282B30), p1, p2, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
            val pTip1 = Offset(cx + (cos(rad) * r * 0.25f).toFloat(), cy + (sin(rad) * r * 0.25f).toFloat())
            drawLine(Color(0xFFF5E6C4), pTip1, p2, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

private fun cla2aVuDbToFraction(db: Float): Float {
    val clamped = db.coerceIn(-20f, 3f)
    return when {
        clamped <= -10f -> ((clamped + 20f) / 10f) * 0.18f
        clamped <= -3f -> 0.18f + ((clamped + 10f) / 7f) * 0.30f
        clamped <= 0f -> 0.48f + ((clamped + 3f) / 3f) * 0.24f
        else -> 0.72f + (clamped / 3f) * 0.28f
    }.coerceIn(0f, 1f)
}

@Composable
private fun Cla2aRackScrew(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(11.dp)) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.48f
        drawCircle(Color(0xFF1A1C21), r, c)
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFFE5E9F0), Color(0xFF6B7280)), Offset.Zero, Offset(size.width, size.height)),
            radius = r * 0.84f,
            center = c
        )
        drawLine(Color(0xFF22252C), Offset(c.x - r * 0.52f, c.y + r * 0.40f), Offset(c.x + r * 0.52f, c.y - r * 0.40f), strokeWidth = 1.5f)
    }
}

