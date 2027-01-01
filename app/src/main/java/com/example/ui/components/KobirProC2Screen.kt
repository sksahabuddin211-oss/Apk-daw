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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun KobirProC2Face(pluginId: Int) {
    val state = ProC2Store.current(pluginId)
    var grVal by remember { mutableFloatStateOf(0f) }
    var inVal by remember { mutableFloatStateOf(-60f) }
    var outVal by remember { mutableFloatStateOf(-60f) }

    LaunchedEffect(pluginId) {
        while (true) {
            grVal = ProC2Store.meterGr(pluginId)
            inVal = ProC2Store.meterIn(pluginId)
            outVal = ProC2Store.meterOut(pluginId)
            delay(33)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF222429), Color(0xFF16181C), Color(0xFF0D0E11)),
                    startY = 0f,
                    endY = 600f
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .border(2.dp, Color(0xFF3A3E46), RoundedCornerShape(16.dp))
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
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(Color(0xFF00E676), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("C2", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("KOBIR PRO-C 2 ⭐", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("PRO COMPRESSOR & LIMITER", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            IconButton(
                onClick = { ProC2Store.update(pluginId) { it.copy(bypass = !it.bypass) } },
                modifier = Modifier
                    .size(38.dp)
                    .background(if (state.bypass) Color(0xFFEF5350) else Color(0xFF00E676), CircleShape)
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = "Bypass", tint = Color.Black)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- Center Display (Meter vs Graph Toggle) & Right Limiter Section ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left/Center: Display & Main Controls
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Meter / Graph Toggle Tab
                Row(
                    modifier = Modifier
                        .background(Color(0xFF111215), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFF333842), RoundedCornerShape(6.dp))
                        .padding(2.dp)
                ) {
                    ProC2DisplayMode.values().forEach { mode ->
                        val sel = state.displayMode == mode
                        Box(
                            modifier = Modifier
                                .background(if (sel) Color(0xFF00E676) else Color.Transparent, RoundedCornerShape(4.dp))
                                .clickable { ProC2Store.update(pluginId) { it.copy(displayMode = mode) } }
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = if (sel) Color.Black else Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Golden VU / Graph Display Box
                ProC2DisplayCanvas(displayMode = state.displayMode, grDb = grVal, inDb = inVal, outDb = outVal)

                Spacer(modifier = Modifier.height(14.dp))

                // Main Knobs Row: Threshold, Ratio, Make Up, Auto Gain
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProC2SmoothKnob(
                        label = "THRESHOLD",
                        value = state.threshold,
                        range = -50f..0f,
                        unit = "dB",
                        onValueChange = { ProC2Store.update(pluginId) { s -> s.copy(threshold = it) } }
                    )
                    ProC2SmoothKnob(
                        label = "RATIO",
                        value = state.ratio,
                        range = 1f..20f,
                        unit = ":1",
                        onValueChange = { ProC2Store.update(pluginId) { s -> s.copy(ratio = it) } }
                    )
                    ProC2SmoothKnob(
                        label = "MAKE UP",
                        value = state.makeUp,
                        range = -20f..40f,
                        unit = "dB",
                        onValueChange = { ProC2Store.update(pluginId) { s -> s.copy(makeUp = it) } }
                    )

                    // Auto Gain Button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("AUTO GAIN", color = Color(0xFFA0A5B0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(if (state.autoGain) Color(0xFF00E676) else Color(0xFF2C2F35), RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFF4A4E55), RoundedCornerShape(8.dp))
                                .clickable { ProC2Store.update(pluginId) { it.copy(autoGain = !it.autoGain) } },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (state.autoGain) "ON" else "OFF", color = if (state.autoGain) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Right Column: Brickwall Limiter & Distortion
            Column(
                modifier = Modifier
                    .width(140.dp)
                    .background(Color(0xFF15171C), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF333842), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Limiter Header & ON Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LIMITER", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .background(if (state.limiterOn) Color(0xFFFF9800) else Color(0xFF2C2F35), RoundedCornerShape(4.dp))
                            .clickable { ProC2Store.update(pluginId) { it.copy(limiterOn = !it.limiterOn) } }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(if (state.limiterOn) "ON" else "OFF", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                ProC2SmoothKnob(
                    label = "LIMIT THR",
                    value = state.limiterThreshold,
                    range = -10f..0f,
                    unit = "dB",
                    onValueChange = { ProC2Store.update(pluginId) { s -> s.copy(limiterThreshold = it) } }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Distortion Section
                Text("DISTORTION", color = Color(0xFFA0A5B0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProC2Distortion.values().forEach { dist ->
                        val sel = state.distortion == dist
                        Box(
                            modifier = Modifier
                                .background(if (sel) Color(0xFF00E676) else Color(0xFF2C2F35), RoundedCornerShape(4.dp))
                                .clickable { ProC2Store.update(pluginId) { it.copy(distortion = dist) } }
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            Text(dist.label, color = if (sel) Color.Black else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProC2DisplayCanvas(displayMode: ProC2DisplayMode, grDb: Float, inDb: Float, outDb: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(Color(0xFF101215), RoundedCornerShape(8.dp))
            .border(2.dp, Color(0xFF2C3038), RoundedCornerShape(8.dp))
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Amber backlight gradient
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFFE2C98A), Color(0xFFB8974B), Color(0xFF947230))
                )
            )

            if (displayMode == ProC2DisplayMode.METER) {
                // Analog VU Meter Needle
                val centerX = w * 0.5f
                val centerY = h * 1.25f
                val radius = h * 0.9f

                val normGr = (grDb.coerceIn(-40f, 0f) / 40f) * 60f // -40dB to 0dB angle
                val angleRad = (-90f + normGr) * (PI / 180.0)

                val tipX = centerX + (radius * cos(angleRad)).toFloat()
                val tipY = centerY + (radius * sin(angleRad)).toFloat()

                drawCircle(color = Color(0x33000000), radius = radius, center = Offset(centerX, centerY), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))

                drawLine(
                    color = Color(0xFFB71C1C),
                    start = Offset(centerX, centerY),
                    end = Offset(tipX, tipY),
                    strokeWidth = 2.5f
                )

                drawCircle(color = Color(0xFF1F2228), radius = 5.dp.toPx(), center = Offset(centerX, centerY))
            } else {
                // Real-time transfer curve graph simulation
                val startX = 20f
                val endX = w - 20f
                val startY = h - 20f
                val endY = 20f

                // Diagonal unity line
                drawLine(Color(0x55000000), Offset(startX, startY), Offset(endX, endY), strokeWidth = 1.5f)
                // Compression curve bend
                val kneeX = w * 0.6f
                val kneeY = h * 0.4f
                drawLine(Color(0xFF00E676), Offset(startX, startY), Offset(kneeX, kneeY), strokeWidth = 3f)
                drawLine(Color(0xFF00E676), Offset(kneeX, kneeY), Offset(endX, endY - 10f), strokeWidth = 3f)
            }
        }

        // Telemetry text overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GR: ${String.format("%.1f", grDb)} dB   |   IN: ${String.format("%.1f", inDb)} dB",
                color = Color(0xFF1C1E22),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ProC2SmoothKnob(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFFA0A5B0), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(46.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFFEFEFEF), Color(0xFF7A7E86), Color(0xFF26292E))
                    ),
                    CircleShape
                )
                .border(2.dp, Color(0xFF15171A), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val frac = (value - range.start) / (range.endInclusive - range.start)
            val angle = -135f + frac * 270f
            Canvas(modifier = Modifier.fillMaxSize()) {
                rotate(angle) {
                    drawLine(
                        color = Color(0xFF00E676),
                        start = Offset(size.width / 2f, size.height / 2f),
                        end = Offset(size.width / 2f, 6.dp.toPx()),
                        strokeWidth = 2.5f
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${String.format("%.1f", value)}$unit",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable {
                val next = value + 5f
                onValueChange(if (next > range.endInclusive) range.start else next)
            }
        )
    }
}
