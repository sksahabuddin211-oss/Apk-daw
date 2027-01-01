package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun KobirCla2aFace(pluginId: Int) {
    val state = KobirCla2aStore.current(pluginId)
    var grVal by remember { mutableFloatStateOf(0f) }
    var inVal by remember { mutableFloatStateOf(-60f) }
    var outVal by remember { mutableFloatStateOf(-60f) }

    // Polling meters 30fps for silky smooth vintage needle movement
    LaunchedEffect(pluginId) {
        while (true) {
            grVal = KobirCla2aStore.meterGr(pluginId)
            inVal = KobirCla2aStore.meterIn(pluginId)
            outVal = KobirCla2aStore.meterOut(pluginId)
            delay(33)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFD8DCE2), Color(0xFF9AA0A8), Color(0xFF2C2F35)),
                    startY = 0f,
                    endY = 600f
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .border(2.dp, Color(0xFF5A5E65), RoundedCornerShape(16.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // --- Top Header / Branding & Bypass ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Red W logo mimicking hardware
                Box(
                    modifier = compositionalLogoModifier(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("W", color = Color(0xFFD32F2F), fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("KOBIR CLA-2A ⭐", color = Color(0xFF1E2024), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("OPTICAL TUBE LEVELER", color = Color(0xFF4A4E55), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            IconButton(
                onClick = { KobirCla2aStore.update(pluginId) { it.copy(bypass = !it.bypass) } },
                modifier = Modifier
                    .size(40.dp)
                    .background(if (state.bypass) Color(0xFFEF5350) else Color(0xFF4CAF50), CircleShape)
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = "Bypass", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- Main Faceplate (Knobs & Vintage VU Meter) ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Gain Knob & Compress/Limit Switch
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Cla2aKnob(
                    label = "GAIN",
                    value = state.gain,
                    range = 0f..100f,
                    onValueChange = { KobirCla2aStore.update(pluginId) { s -> s.copy(gain = it) } }
                )
                Spacer(modifier = Modifier.height(12.dp))
                // Compress / Limit Switch
                Row(
                    modifier = Modifier
                        .background(Color(0xFF2C2F35), RoundedCornerShape(8.dp))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "COMP",
                        color = if (!state.isLimitMode) Color(0xFF4CAF50) else Color.Gray,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { KobirCla2aStore.update(pluginId) { it.copy(isLimitMode = false) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        "LIMIT",
                        color = if (state.isLimitMode) Color(0xFFFF9800) else Color.Gray,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { KobirCla2aStore.update(pluginId) { it.copy(isLimitMode = true) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            // Center: Vintage Analog VU Meter + VU Display Selector
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VintageVuMeter(
                    vuMode = state.vuMode,
                    grDb = grVal,
                    inDb = inVal,
                    outDb = outVal
                )
                Spacer(modifier = Modifier.height(8.dp))
                // VU Display Selector (Input / GR / Output)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Cla2aVuMode.values().forEach { mode ->
                        val selected = state.vuMode == mode
                        Box(
                            modifier = Modifier
                                .background(if (selected) Color(0xFFD32F2F) else Color(0xFF3A3E45), RoundedCornerShape(4.dp))
                                .clickable { KobirCla2aStore.update(pluginId) { it.copy(vuMode = mode) } }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Right: Peak Reduction Knob
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Cla2aKnob(
                    label = "PEAK RED",
                    value = state.peakReduction,
                    range = 0f..100f,
                    onValueChange = { KobirCla2aStore.update(pluginId) { s -> s.copy(peakReduction = it) } }
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // --- Bottom Dark Bar (Analog Modeling & Hi-Freq Contour) ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E2024), RoundedCornerShape(10.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Analog section
            Column {
                Text("ANALOG", color = Color(0xFFA0A5B0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Cla2aAnalogMode.values().forEach { mode ->
                        val sel = state.analogMode == mode
                        Box(
                            modifier = Modifier
                                .background(if (sel) Color(0xFFFFB300) else Color(0xFF2C2F35), RoundedCornerShape(4.dp))
                                .clickable { KobirCla2aStore.update(pluginId) { it.copy(analogMode = mode) } }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(mode.label, color = if (sel) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Hi-Freq Contour
            Column(horizontalAlignment = Alignment.End) {
                Text("HI FREQ CONTOUR", color = Color(0xFFA0A5B0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.hiFreq.toInt()}%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = state.hiFreq,
                        onValueChange = { KobirCla2aStore.update(pluginId) { s -> s.copy(hiFreq = it) } },
                        valueRange = 0f..100f,
                        modifier = Modifier.width(130.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFFFB300), activeTrackColor = Color(0xFFFFB300))
                    )
                }
            }
        }
    }
}

@Composable
fun compositionalLogoModifier(): Modifier {
    return Modifier
        .size(28.dp)
        .background(Color(0xFFEFEFEF), RoundedCornerShape(4.dp))
        .border(1.dp, Color(0xFFB0B0B0), RoundedCornerShape(4.dp))
}

@Composable
fun VintageVuMeter(vuMode: Cla2aVuMode, grDb: Float, inDb: Float, outDb: Float) {
    Box(
        modifier = Modifier
            .width(180.dp)
            .height(95.dp)
            .background(Color(0xFF15171A), RoundedCornerShape(8.dp))
            .border(3.dp, Color(0xFF333842), RoundedCornerShape(8.dp))
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Warm vintage amber dial background gradient
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFE8D3A0), Color(0xFFC8A968), Color(0xFFB39250))
                )
            )

            // Draw VU scale arcs & ticks
            val centerX = w * 0.5f
            val centerY = h * 1.15f
            val radius = h * 0.85f

            // Needle angle calculation based on vuMode
            val targetVal = when (vuMode) {
                Cla2aVuMode.GR -> grDb.coerceIn(-20f, 0f) / 20f // -20dB to 0dB
                Cla2aVuMode.INPUT -> (inDb.coerceIn(-40f, 3f) + 40f) / 43f
                Cla2aVuMode.OUTPUT -> (outDb.coerceIn(-40f, 3f) + 40f) / 43f
            }

            // Needle rotation angle (-50 degrees to +50 degrees)
            val angleDeg = targetVal * 50f
            val angleRad = (angleDeg - 90f) * (PI / 180.0)

            val tipX = centerX + (radius * cos(angleRad)).toFloat()
            val tipY = centerY + (radius * sin(angleRad)).toFloat()

            // Draw dark scale arcs
            drawCircle(color = Color(0x33000000), radius = radius, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))

            // Draw needle pointer
            drawLine(
                color = Color(0xFFB71C1C),
                start = Offset(centerX, centerY),
                end = Offset(tipX, tipY),
                strokeWidth = 2.5f
            )

            // Draw center pivot cap
            drawCircle(color = Color(0xFF2C2F35), radius = 6.dp.toPx(), center = Offset(centerX, centerY))
            drawCircle(color = Color(0xFF111215), radius = 3.dp.toPx(), center = Offset(centerX, centerY))
        }

        // Meter Label text
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = when (vuMode) {
                    Cla2aVuMode.GR -> "VU  ${String.format("%.1f", grDb)} dB"
                    Cla2aVuMode.INPUT -> "IN  ${String.format("%.1f", inDb)} dB"
                    Cla2aVuMode.OUTPUT -> "OUT ${String.format("%.1f", outDb)} dB"
                },
                color = Color(0xFF2C2F35),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun Cla2aKnob(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFF2C2F35), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFFEFEFEF), Color(0xFF888C94), Color(0xFF33373D))
                    ),
                    CircleShape
                )
                .border(2.dp, Color(0xFF202227), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Knob indicator notch
            val frac = (value - range.start) / (range.endInclusive - range.start)
            val angle = -135f + frac * 270f
            Canvas(modifier = Modifier.fillMaxSize()) {
                rotate(angle) {
                    drawLine(
                        color = Color(0xFFD32F2F),
                        start = Offset(size.width / 2f, size.height / 2f),
                        end = Offset(size.width / 2f, 8.dp.toPx()),
                        strokeWidth = 3f
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${value.toInt()}",
            color = Color(0xFF1E2024),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable {
                // Quick tap increments or resets
                onValueChange(if (value >= range.endInclusive) range.start else value + 10f)
            }
        )
    }
}
