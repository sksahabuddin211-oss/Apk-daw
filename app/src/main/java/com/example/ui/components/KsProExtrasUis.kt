package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawFxPlugin
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Wide zero-scroll landscape hardware UIs for the 6 new research-backed studio plugins:
 * 1. KS MB-3 (3-Band Multiband Compressor)
 * 2. KS Trans-Shape (Dual-Envelope Transient Shaper)
 * 3. KS Soft-Clip (Diode/Tube Saturator with Live Transfer Curve)
 * 4. KS Doubler (Quadrature LFO Vocal Chorus / Doubler)
 * 5. KS Shimmer (Householder FDN + Octave Shimmer Reverb)
 * 6. KS Vox-Strip (SSL-style All-in-One Vocal Channel Strip)
 */

@Composable
internal fun KsMultibandWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF00E5FF)
    WavesRackUnitChassis(
        title = "KS MB-3 MULTIBAND",
        subtitle = "3-BAND LINKWITZ CROSSOVER • 250 Hz / 3.2 kHz",
        faceplateTop = Color(0xFF1E2633),
        faceplateMid = Color(0xFF141A24),
        faceplateBottom = Color(0xFF0D1118),
        bezelColor = Color(0xFF3A4B66),
        titleColor = Color(0xFFEAF6FF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: 3-Band Crossover Visualizer LCD
            WavesLcdBezel(
                bgColor = Color(0xFF070B12),
                borderAccent = accent,
                modifier = Modifier.weight(1.05f).fillMaxHeight()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val w = size.width
                        val h = size.height
                        val bandW = w / 3f
                        val bands = listOf(
                            Triple(Color(0xFFFF7A00), p.ksParamA, "LOW <250"),
                            Triple(Color(0xFF00E5FF), p.ksParamB, "MID 250-3.2k"),
                            Triple(Color(0xFFA855F7), p.ksParamC, "HIGH >3.2k")
                        )
                        bands.forEachIndexed { i, (col, amt, _) ->
                            val x0 = i * bandW + 4f
                            val bw = bandW - 8f
                            val threshY = h * (0.2f + amt * 0.62f)
                            val activeH = ((abs(grDb) / 18f) * amt).coerceIn(0.04f, 0.72f) * h
                            drawRect(
                                color = col.copy(alpha = 0.14f),
                                topLeft = Offset(x0, 0f),
                                size = Size(bw, h)
                            )
                            drawRect(
                                brush = Brush.verticalGradient(listOf(col.copy(alpha = 0.8f), col.copy(alpha = 0.18f))),
                                topLeft = Offset(x0 + 3f, threshY - activeH.coerceAtMost(threshY)),
                                size = Size(bw - 6f, activeH.coerceAtMost(threshY))
                            )
                            drawLine(col, Offset(x0, threshY), Offset(x0 + bw, threshY), strokeWidth = 2.dp.toPx())
                            if (i > 0) drawLine(Color(0xFF2B3548), Offset(i * bandW, 0f), Offset(i * bandW, h), strokeWidth = 1f)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("LOW", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF7A00))
                        Text("GR ${"%.1f".format(grDb)}dB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                        Text("HIGH", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA855F7))
                    }
                }
            }

            // Right: 4 Precision Band Knobs
            Box(modifier = Modifier.weight(1.15f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("LOW", p.ksParamA, "${(-6f - p.ksParamA * 30f).roundToInt()}dB", Color(0xFFFF7A00), 0.4f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("MID", p.ksParamB, "${(-6f - p.ksParamB * 30f).roundToInt()}dB", accent, 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("HIGH", p.ksParamC, "${(-8f - p.ksParamC * 28f).roundToInt()}dB", Color(0xFFA855F7), 0.5f) { v -> onUpdate { it.copy(ksParamC = v) } },
                        KsKnobSpec("MAKE", p.ksParamD, "${"%.1f".format((p.ksParamD - 0.35f) * 12f)}dB", Color(0xFF10B981), 0.4f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

@Composable
internal fun KsTransientWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF10B981)
    WavesRackUnitChassis(
        title = "KS TRANS-SHAPE",
        subtitle = "DUAL-ENVELOPE TRANSIENT DESIGNER • 1ms / 40ms",
        faceplateTop = Color(0xFF28343B),
        faceplateMid = Color(0xFF1B2429),
        faceplateBottom = Color(0xFF12181C),
        bezelColor = Color(0xFF425963),
        titleColor = Color(0xFFEAF7F3),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF07110E),
                borderAccent = accent,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        val w = size.width
                        val h = size.height
                        val baseY = h * 0.85f
                        val atk = (p.ksParamA - 0.5f) * 2f
                        val sus = (p.ksParamB - 0.5f) * 2f
                        drawLine(Color(0xFF1F3830), Offset(0f, baseY), Offset(w, baseY), strokeWidth = 1f)
                        val path = Path()
                        for (i in 0..80) {
                            val t = i / 80f
                            val env = when {
                                t < 0.14f -> (t / 0.14f) * (1f + atk * 0.55f)
                                t < 0.28f -> 1f + atk * 0.55f * (1f - (t - 0.14f) / 0.14f)
                                else -> ((1f - (t - 0.28f) / 0.72f) * (0.65f + sus * 0.4f)).coerceAtLeast(0.02f)
                            }
                            val x = t * w
                            val y = (baseY - env * h * 0.55f).coerceIn(4f, baseY)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, accent, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Text(
                        text = "DELTA ${"%.1f".format(grDb)} dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    )
                }
            }
            Box(modifier = Modifier.weight(1.1f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("ATTACK", p.ksParamA, "${((p.ksParamA - 0.5f) * 200f).roundToInt()}%", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("SUSTAIN", p.ksParamB, "${((p.ksParamB - 0.5f) * 200f).roundToInt()}%", LedAmberWarn, 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("OUT", p.ksParamD, "${"%.1f".format((p.ksParamD - 0.5f) * 10f)}dB", CyanStudio, 0.5f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

@Composable
internal fun KsSoftClipWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFF7A2E)
    WavesRackUnitChassis(
        title = "KS SOFT-CLIP",
        subtitle = "ANALOG DIODE & TUBE CLIPPER • 2-STAGE INTERPOLATED",
        faceplateTop = Color(0xFF4F3422),
        faceplateMid = Color(0xFF362216),
        faceplateBottom = Color(0xFF21150D),
        bezelColor = Color(0xFF7D5438),
        titleColor = Color(0xFFFFEBD6),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF120B07),
                borderAccent = accent,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val w = size.width; val h = size.height
                        drawLine(Color(0xFF382418), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                        drawLine(Color(0xFF382418), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1f)
                        val drv = 1f + p.ksParamA * 5.2f
                        val path = Path()
                        for (i in 0..72) {
                            val x = (i / 72f) * 2f - 1f
                            val y = tanh(x * drv) / tanh(drv)
                            val px = (i / 72f) * w
                            val py = h * 0.5f - y * h * 0.44f
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(path, accent, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Text(
                        text = "SAT ${"%.1f".format(grDb)} dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    )
                }
            }
            Box(modifier = Modifier.weight(1.1f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("DRIVE", p.ksParamA, "${(p.ksParamA * 100).roundToInt()}%", accent, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("CEIL", p.ksParamB, "${"%.1f".format(-8f + p.ksParamB * 7.8f)}dB", LedAmberWarn, 0.92f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("MIX", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", CyanStudio, 0.85f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

@Composable
internal fun KsDoublerWideFace(
    p: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFF6BA8)
    val inf = rememberInfiniteTransition(label = "doubler_lfo")
    val phase by inf.animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "ph")
    WavesRackUnitChassis(
        title = "KS VOCAL DOUBLER",
        subtitle = "QUADRATURE STEREO CHORUS & MICRO-DELAY",
        faceplateTop = Color(0xFF3E263D),
        faceplateMid = Color(0xFF291A2B),
        faceplateBottom = Color(0xFF1A101C),
        bezelColor = Color(0xFF70456E),
        titleColor = Color(0xFFFFEFF6),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF100912),
                borderAccent = accent,
                modifier = Modifier.weight(0.95f).fillMaxHeight()
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val w = size.width; val h = size.height; val cy = h * 0.5f
                    val amp = h * (0.14f + p.ksParamA * 0.28f)
                    val pathL = Path(); val pathR = Path()
                    for (i in 0..64) {
                        val t = i / 64f
                        val x = t * w
                        val yL = cy + sin(t * 2.5f * PI.toFloat() + phase) * amp
                        val yR = cy + cos(t * 2.5f * PI.toFloat() + phase) * amp
                        if (i == 0) { pathL.moveTo(x, yL); pathR.moveTo(x, yR) }
                        else { pathL.lineTo(x, yL); pathR.lineTo(x, yR) }
                    }
                    drawPath(pathL, accent, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(pathR, Color(0xFF64D2FF), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Box(modifier = Modifier.weight(1.2f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("DEPTH", p.ksParamA, "${(p.ksParamA * 100).roundToInt()}%", accent, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("RATE", p.ksParamB, "${"%.1f".format(0.25f + p.ksParamB * 3.8f)}Hz", CyanStudio, 0.3f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("DELAY", p.ksParamC, "${(12f + p.ksParamC * 18f).roundToInt()}ms", LedAmberWarn, 0.4f) { v -> onUpdate { it.copy(ksParamC = v) } },
                        KsKnobSpec("MIX", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", LedGreenSafe, 0.35f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

@Composable
internal fun KsShimmerWideFace(
    p: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFA855F7)
    WavesRackUnitChassis(
        title = "KS SHIMMER FDN",
        subtitle = "4-LINE HOUSEHOLDER FDN • +1 OCTAVE SHIMMER TAIL",
        faceplateTop = Color(0xFF281E45),
        faceplateMid = Color(0xFF1A1430),
        faceplateBottom = Color(0xFF100C20),
        bezelColor = Color(0xFF5D46A0),
        titleColor = Color(0xFFF3EEFF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesLcdBezel(
                bgColor = Color(0xFF0A0716),
                borderAccent = accent,
                modifier = Modifier.weight(0.95f).fillMaxHeight()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        val w = size.width; val h = size.height
                        val decay = 0.25f + p.ksParamB * 0.7f
                        val path = Path()
                        for (i in 0..72) {
                            val t = i / 72f
                            val env = kotlin.math.exp(-t * (4.2f - decay * 3.1f))
                            val x = t * w
                            val y = h - env * h * (0.6f + p.ksParamA * 0.35f) - 4f
                            if (i == 0) path.moveTo(x, h)
                            path.lineTo(x, y)
                        }
                        path.lineTo(w, h)
                        path.close()
                        drawPath(
                            path = path,
                            brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.65f), Color(0xFF00E5FF).copy(alpha = 0.08f)))
                        )
                    }
                    Text(
                        text = "+12st SHIMMER ${(p.ksParamA * 100).roundToInt()}%",
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    )
                }
            }
            Box(modifier = Modifier.weight(1.2f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("SHIM", p.ksParamA, "${(p.ksParamA * 100).roundToInt()}%", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("DECAY", p.ksParamB, "${(p.ksParamB * 100).roundToInt()}%", Color(0xFF00E5FF), 0.65f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("DAMP", p.ksParamC, "${(p.ksParamC * 100).roundToInt()}%", LedAmberWarn, 0.38f) { v -> onUpdate { it.copy(ksParamC = v) } },
                        KsKnobSpec("MIX", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", LedGreenSafe, 0.35f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

@Composable
internal fun KsVoxStripWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF63E6BE)
    WavesRackUnitChassis(
        title = "KS VOX-STRIP",
        subtitle = "ALL-IN-ONE VOCAL CHANNEL • HPF + COMP + AIR + WARMTH",
        faceplateTop = Color(0xFF3E4854),
        faceplateMid = Color(0xFF2B333C),
        faceplateBottom = Color(0xFF1C2128),
        bezelColor = Color(0xFF5D6B7D),
        titleColor = Color(0xFFECF3FA),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF11161C))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                La2aAnalogVuMeter(
                    valueDb = grDb,
                    showOutputMode = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(modifier = Modifier.weight(1.25f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("HPF", p.ksParamA, "${(30f + p.ksParamA * 180f).roundToInt()}Hz", LedAmberWarn, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("COMP", p.ksParamB, "${(p.ksParamB * 100).roundToInt()}%", accent, 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("AIR EQ", p.ksParamC, "${"%.1f".format((p.ksParamC - 0.35f) * 14f)}dB", CyanStudio, 0.55f) { v -> onUpdate { it.copy(ksParamC = v) } },
                        KsKnobSpec("WARM", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", Color(0xFFFF8C42), 0.28f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}
