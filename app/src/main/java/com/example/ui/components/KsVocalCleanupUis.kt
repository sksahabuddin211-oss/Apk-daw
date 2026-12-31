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
import androidx.compose.foundation.clickable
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
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Wide zero-scroll landscape hardware UIs for the 6 Pro Vocal Cleanup & Shaping plugins:
 * 1. KS De-Reverb (Room Tail Suppressor)
 * 2. KS De-Hum (6-Harmonic 50/60 Hz Notch Bank)
 * 3. KS De-Click & Pop (Spike Repair + Plosive Guard)
 * 4. KS Breath Control (Spectral Breath Attenuator)
 * 5. KS Vocal Rider (Auto Leveling Gain Rider)
 * 6. KS Formant & Harmony (Dual-Head Granular Shifter)
 */

@Composable
internal fun KsDeReverbWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF38BDF8)
    val inf = rememberInfiniteTransition(label = "dervb")
    val sweep by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "sw")
    WavesRackUnitChassis(
        title = "KS DE-REVERB ROOM",
        subtitle = "TRANSIENT-PROTECTED TAIL SUPPRESSOR • ZERO-SMEAR",
        faceplateTop = Color(0xFF1A2533),
        faceplateMid = Color(0xFF111924),
        faceplateBottom = Color(0xFF0A0F16),
        bezelColor = Color(0xFF36506E),
        titleColor = Color(0xFFE0F2FE),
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
            WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(1.15f).fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        val w = size.width; val h = size.height
                        val dryPath = Path()
                        val wetPath = Path()
                        val steps = 64
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val dryEnv = exp(-t * 2.2f)
                            val suppressed = exp(-t * (2.2f + p.ksParamA * 5.2f))
                            val osc = 0.65f + 0.35f * sin(t * 28f + sweep * 2f * PI.toFloat())
                            val x = t * w
                            val yd = h * (0.9f - dryEnv * osc * 0.72f)
                            val yw = h * (0.9f - suppressed * osc * 0.72f)
                            if (i == 0) {
                                dryPath.moveTo(x, yd)
                                wetPath.moveTo(x, yw)
                            } else {
                                dryPath.lineTo(x, yd)
                                wetPath.lineTo(x, yw)
                            }
                        }
                        drawPath(dryPath, color = LedRecordRed.copy(alpha = 0.45f), style = Stroke(width = 2.dp.toPx()))
                        drawPath(wetPath, color = accent, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("TAIL GR ${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
                        Text("DRY vs CLEAN", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF94A3B8))
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("REDUCT", p.ksParamA, 0f..1f, "${(p.ksParamA * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.55f, accentColor = accent, size = 62.dp, enabled = p.enabled)
                    RotaryKnob("SENS", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.50f, accentColor = CyanStudio, size = 62.dp, enabled = p.enabled)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RotaryKnob("SMOOTH", p.ksParamC, 0f..1f, "${(18f + p.ksParamC * 95f).roundToInt()}ms", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.45f, accentColor = LedGreenSafe, size = 56.dp, enabled = p.enabled)
                    RotaryKnob("MIX", p.ksParamD, 0f..1f, "${(p.ksParamD * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamD = v) } }, defaultValue = 0.85f, accentColor = LedAmberWarn, size = 56.dp, enabled = p.enabled)
                    WavesRockerSwitch("FULL", "HPF", p.ksFlag, accent) { hpf -> onUpdate { it.copy(ksFlag = hpf) } }
                }
            }
        }
    }
}

@Composable
internal fun KsDeHumWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFF59E0B)
    val baseHz = if (p.ksMode == 1) 60 else 50
    WavesRackUnitChassis(
        title = "KS DE-HUM $baseHz HZ",
        subtitle = "6-HARMONIC PRECISION MAINS NOTCH BANK",
        faceplateTop = Color(0xFF2B241A),
        faceplateMid = Color(0xFF1D1812),
        faceplateBottom = Color(0xFF120F0B),
        bezelColor = Color(0xFF6B532B),
        titleColor = Color(0xFFFEF3C7),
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
            WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(1.15f).fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        val w = size.width; val h = size.height
                        val curve = Path()
                        val steps = 120
                        val qFactor = 6f + p.ksParamA * 24f
                        val depth = p.ksParamB
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val freq = 30f + t * 390f
                            var dip = 0f
                            for (k in 1..6) {
                                val dist = abs(freq - baseHz * k) / (18f - qFactor * 0.4f).coerceAtLeast(3f)
                                dip = maxOf(dip, exp(-dist * dist * 1.6f) * depth)
                            }
                            if (p.ksFlag && freq < 62f) {
                                dip = maxOf(dip, ((62f - freq) / 36f).coerceIn(0f, 1f))
                            }
                            val x = t * w
                            val y = h * (0.24f + dip * 0.64f)
                            if (i == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
                        }
                        drawLine(Color(0xFF334155), Offset(0f, h * 0.24f), Offset(w, h * 0.24f), strokeWidth = 1.dp.toPx())
                        drawPath(curve, color = accent, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Text(
                        "${baseHz}Hz..${baseHz * 6}Hz  •  HUM ${"%.1f".format(grDb)}dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactPill("50 Hz", true, if (p.ksMode == 0) accent else Color(0xFF64748B)) { onUpdate { it.copy(ksMode = 0) } }
                    CompactPill("60 Hz", true, if (p.ksMode == 1) accent else Color(0xFF64748B)) { onUpdate { it.copy(ksMode = 1) } }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RotaryKnob("TIGHT Q", p.ksParamA, 0f..1f, "Q${(6f + p.ksParamA * 24f).roundToInt()}", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.5f, accentColor = accent, size = 62.dp, enabled = p.enabled)
                    RotaryKnob("DEPTH", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.85f, accentColor = LedGreenSafe, size = 62.dp, enabled = p.enabled)
                    WavesRockerSwitch("FLAT", "HPF", p.ksFlag, CyanStudio) { h -> onUpdate { it.copy(ksFlag = h) } }
                }
            }
        }
    }
}

@Composable
internal fun KsDeClickWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFB7185)
    WavesRackUnitChassis(
        title = "KS DE-CLICK & POP",
        subtitle = "MOUTH CLICK INTERPOLATION + PLOSIVE P/B GUARD",
        faceplateTop = Color(0xFF2D1B22),
        faceplateMid = Color(0xFF1F1318),
        faceplateBottom = Color(0xFF140C10),
        bezelColor = Color(0xFF70374A),
        titleColor = Color(0xFFFFE4E6),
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
            WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(1.05f).fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        val w = size.width; val h = size.height; val mid = h * 0.55f
                        drawLine(Color(0xFF334155), Offset(0f, mid), Offset(w, mid), strokeWidth = 1.dp.toPx())
                        val raw = Path(); val clean = Path()
                        for (i in 0..80) {
                            val t = i.toFloat() / 80f
                            val x = t * w
                            val base = sin(t * 24f) * h * 0.14f
                            val spike = if (i in listOf(22, 54)) -h * 0.38f else 0f
                            val yRaw = mid + base + spike
                            val yClean = mid + base + spike * (1f - p.ksParamA * 0.92f)
                            if (i == 0) { raw.moveTo(x, yRaw); clean.moveTo(x, yClean) } else { raw.lineTo(x, yRaw); clean.lineTo(x, yClean) }
                        }
                        drawPath(raw, color = LedRecordRed.copy(alpha = 0.45f), style = Stroke(2.dp.toPx()))
                        drawPath(clean, color = LedGreenSafe, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Text(
                        "POP / CLICK GR ${"%.1f".format(grDb)} dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.weight(1.1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RotaryKnob("CLICKS", p.ksParamA, 0f..1f, "${(p.ksParamA * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.55f, accentColor = accent, size = 66.dp, enabled = p.enabled)
                RotaryKnob("PLOSIVE", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.6f, accentColor = LedAmberWarn, size = 66.dp, enabled = p.enabled)
                RotaryKnob("MIX", p.ksParamC, 0f..1f, "${(p.ksParamC * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 1.0f, accentColor = LedGreenSafe, size = 60.dp, enabled = p.enabled)
            }
        }
    }
}

@Composable
internal fun KsBreathWideFace(
    p: DawFxPlugin,
    grDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF2DD4BF)
    WavesRackUnitChassis(
        title = "KS BREATH CONTROL",
        subtitle = "SPECTRAL AIR-VS-VOICED BREATH ATTENUATOR",
        faceplateTop = Color(0xFF162A29),
        faceplateMid = Color(0xFF0F1D1D),
        faceplateBottom = Color(0xFF091313),
        bezelColor = Color(0xFF2F6461),
        titleColor = Color(0xFFCCFBF1),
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
            WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(0.9f).fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DualLedLadderMeter(
                            peakDbL = (-grDb * 2.2f - 48f).coerceIn(-48f, 3f),
                            peakDbR = (-grDb * 2.2f - 48f).coerceIn(-48f, 3f),
                            stereo = false,
                            segments = 16,
                            modifier = Modifier.width(24.dp).height(110.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("BREATH CUT", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF94A3B8))
                            Text("${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = accent)
                            Text(if (p.ksFlag) "AUDITIONING BREATHS" else "VOCALS PROTECTED", fontFamily = MonoFontFamily, fontSize = 8.sp, color = if (p.ksFlag) LedAmberWarn else LedGreenSafe)
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1.1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RotaryKnob("DEPTH", p.ksParamA, 0f..1f, "-${(3f + p.ksParamA * 21f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.5f, accentColor = accent, size = 64.dp, enabled = p.enabled)
                    RotaryKnob("SENS", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.5f, accentColor = CyanStudio, size = 64.dp, enabled = p.enabled)
                    RotaryKnob("SMOOTH", p.ksParamC, 0f..1f, "${(55f + p.ksParamC * 180f).roundToInt()}ms", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.4f, accentColor = LedGreenSafe, size = 56.dp, enabled = p.enabled)
                }
                WavesRockerSwitch("CLEAN", "LISTEN", p.ksFlag, LedAmberWarn) { listen -> onUpdate { it.copy(ksFlag = listen) } }
            }
        }
    }
}

@Composable
internal fun KsVocalRiderWideFace(
    p: DawFxPlugin,
    deltaDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF4ADE80)
    val riding = deltaDb.coerceIn(-12f, 12f)
    WavesRackUnitChassis(
        title = "KS VOCAL RIDER",
        subtitle = "NOISE-GATED AUTOMATIC FADER LEVELER",
        faceplateTop = Color(0xFF1A2820),
        faceplateMid = Color(0xFF121C16),
        faceplateBottom = Color(0xFF0C120E),
        bezelColor = Color(0xFF39694A),
        titleColor = Color(0xFFDCFCE7),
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
            WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(0.95f).fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width; val h = size.height; val midY = h * 0.5f
                        drawLine(Color(0xFF334155), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())
                        val barY = midY - (riding / 12f) * (h * 0.42f)
                        drawLine(
                            Brush.horizontalGradient(listOf(accent.copy(alpha = 0.25f), accent)),
                            Offset(0f, midY),
                            Offset(w, barY),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(accent, radius = 7.dp.toPx(), center = Offset(w - 10.dp.toPx(), barY))
                    }
                    Text(
                        "RIDE ${if (riding >= 0f) "+" else ""}${"%.1f".format(riding)} dB",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (riding >= 0f) accent else LedAmberWarn,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
            }
            Row(
                modifier = Modifier.weight(1.2f).fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RotaryKnob("TARGET", p.ksParamA, 0f..1f, "${(-30f + p.ksParamA * 24f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.5f, accentColor = accent, size = 60.dp, enabled = p.enabled)
                RotaryKnob("RANGE", p.ksParamB, 0f..1f, "±${(2f + p.ksParamB * 10f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.6f, accentColor = CyanStudio, size = 60.dp, enabled = p.enabled)
                RotaryKnob("SPEED", p.ksParamC, 0f..1f, "${(p.ksParamC * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.5f, accentColor = LedAmberWarn, size = 56.dp, enabled = p.enabled)
                RotaryKnob("HOLD", p.ksParamD, 0f..1f, "${(-60f + p.ksParamD * 28f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamD = v) } }, defaultValue = 0.4f, accentColor = Color(0xFF94A3B8), size = 56.dp, enabled = p.enabled)
            }
        }
    }
}

@Composable
internal fun KsFormantWideFace(
    p: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFC084FC)
    val modes = listOf("DEEP", "BRITE", "-12st", "+3rd", "+5th", "+12st")
    val inf = rememberInfiniteTransition(label = "frmnt")
    val phase by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "fp")
    WavesRackUnitChassis(
        title = "KS FORMANT & HARMONY",
        subtitle = "VOCAL TIMBRE SHIFTER & NATURAL BACKING HARMONY",
        faceplateTop = Color(0xFF231932),
        faceplateMid = Color(0xFF171122),
        faceplateBottom = Color(0xFF0E0A16),
        bezelColor = Color(0xFF5C3D85),
        titleColor = Color(0xFFF3E8FF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
        fillHeight = true
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                modes.forEachIndexed { idx, lbl ->
                    CompactPill(lbl, true, if (p.ksMode == idx) accent else Color(0xFF64748B)) {
                        onUpdate { it.copy(ksMode = idx) }
                    }
                }
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WavesLcdBezel(borderAccent = accent, modifier = Modifier.weight(0.95f).fillMaxHeight()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            val w = size.width; val h = size.height; val mid = h * 0.5f
                            val dry = Path(); val harm = Path()
                            for (i in 0..64) {
                                val t = i.toFloat() / 64f
                                val x = t * w
                                val yd = mid + sin(t * 16f + phase * 2f * PI.toFloat()) * h * 0.2f
                                val mult = if (p.ksMode in listOf(0, 2)) 0.65f else 1.45f
                                val yh = mid + sin(t * 16f * mult + phase * 2f * PI.toFloat()) * h * 0.22f * p.ksParamB
                                if (i == 0) { dry.moveTo(x, yd); harm.moveTo(x, yh) } else { dry.lineTo(x, yd); harm.lineTo(x, yh) }
                            }
                            drawPath(dry, color = CyanStudio.copy(alpha = 0.45f), style = Stroke(2.dp.toPx()))
                            drawPath(harm, color = accent, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Text(modes.getOrElse(p.ksMode) { "DEEP" }, fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                }
                Row(
                    modifier = Modifier.weight(1.2f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RotaryKnob("TIMBRE", p.ksParamA, 0f..1f, "${((p.ksParamA - 0.5f) * 10f).roundToInt()}dB", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.5f, accentColor = accent, size = 58.dp, bipolar = true, enabled = p.enabled)
                    RotaryKnob("MIX", p.ksParamB, 0f..1f, "${(p.ksParamB * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamB = v) } }, defaultValue = 0.42f, accentColor = LedGreenSafe, size = 58.dp, enabled = p.enabled)
                    RotaryKnob("DETUNE", p.ksParamC, 0f..1f, "${((p.ksParamC - 0.5f) * 200f).roundToInt()}c", { v -> onUpdate { it.copy(ksParamC = v) } }, defaultValue = 0.5f, accentColor = CyanStudio, size = 56.dp, bipolar = true, enabled = p.enabled)
                    RotaryKnob("SPREAD", p.ksParamD, 0f..1f, "${(p.ksParamD * 100).roundToInt()}%", { v -> onUpdate { it.copy(ksParamD = v) } }, defaultValue = 0.5f, accentColor = LedAmberWarn, size = 56.dp, enabled = p.enabled)
                }
            }
        }
    }
}
