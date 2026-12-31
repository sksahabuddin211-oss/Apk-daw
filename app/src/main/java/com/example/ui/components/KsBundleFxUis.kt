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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Hardware rack GUIs for the remaining 10 KS bandil plugins:
 * Smart-DSR, Twin-DSR, Brick-Lim, TruePeak-Lim, Soft-Clip,
 * Trans-Shape, Stereo-Wide, Tape-Sat, Vox-Strip, Sub-Bass.
 */
@Composable
internal fun KsBundleFxFace(
    plugin: DawFxPlugin,
    grDb: Float,
    outDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    when (plugin.type) {
        DawPluginType.KS_STEREO_WIDE -> KsStereoWideFace(plugin, onUpdate)
        DawPluginType.KS_TAPE_SAT -> KsTapeSatFace(plugin, onUpdate)
        DawPluginType.KS_MULTIBAND -> KsMultibandWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_TRANSIENT -> KsTransientWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_SOFT_CLIP -> KsSoftClipWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_DOUBLER -> KsDoublerWideFace(plugin, onUpdate)
        DawPluginType.KS_SHIMMER -> KsShimmerWideFace(plugin, onUpdate)
        DawPluginType.KS_VOX_STRIP -> KsVoxStripWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_DEREVERB -> KsDeReverbWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_DEHUM -> KsDeHumWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_DECLICK -> KsDeClickWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_BREATH -> KsBreathWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_VOCAL_RIDER -> KsVocalRiderWideFace(plugin, grDb, onUpdate)
        DawPluginType.KS_FORMANT -> KsFormantWideFace(plugin, onUpdate)
        else -> Unit
    }
}

/** 11. KS Smart-DSR — Adaptive Brushed Silver De-Esser Rack. */
@Composable
private fun KsSmartDsrFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFF9826)
    WavesRackUnitChassis(
        title = "KS SMART-DSR",
        subtitle = "ADAPTIVE VOCAL DE-ESSER • KS BANDIL",
        faceplateTop = Color(0xFFBDC3CC),
        faceplateMid = Color(0xFF969DA8),
        faceplateBottom = Color(0xFF767E8A),
        bezelColor = Color(0xFF3A404A),
        titleColor = Color(0xFF14181E),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1D2229)).border(1.dp, Color(0xFF535B68), RoundedCornerShape(8.dp)).padding(10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesVerticalRackFader("THRESH", p.ksParamB, 0f..1f, "${(-40f + p.ksParamB * 32f).roundToInt()}dB", LedAmberWarn, 0.45f, { v -> onUpdate { it.copy(ksParamB = v) } }, height = 122.dp, enabled = p.enabled)
            DualLedLadderMeter(peakDbL = (-grDb * 2.5f - 48f).coerceIn(-48f, 3f), peakDbR = (-grDb * 2.5f - 48f).coerceIn(-48f, 3f), stereo = false, segments = 16, modifier = Modifier.width(18.dp).height(122.dp))
            WavesVerticalRackFader("RANGE", p.ksParamC, 0f..1f, "-${(2f + p.ksParamC * 16f).roundToInt()}dB", accent, 0.5f, { v -> onUpdate { it.copy(ksParamC = v) } }, height = 122.dp, enabled = p.enabled)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RotaryKnob("FREQ", p.ksParamA, 0f..1f, "${"%.1f".format((3500f + p.ksParamA * 6500f) / 1000f)}k", { v -> onUpdate { it.copy(ksParamA = v) } }, defaultValue = 0.45f, accentColor = accent, size = 62.dp, enabled = p.enabled)
                WavesRockerSwitch("AUDIO", "LISTEN", p.ksFlag, accent) { l -> onUpdate { it.copy(ksFlag = l) } }
            }
        }
    }
}

/** 12. KS Twin-DSR — Dual-Band 4kHz Harshness & 7.8kHz Sibilance Suppressor. */
@Composable
private fun KsTwinDsrFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFF6D42)
    WavesRackUnitChassis(
        title = "KS TWIN-DSR",
        subtitle = "DUAL-BAND HARSHNESS & SIBILANCE TAMER",
        faceplateTop = Color(0xFF4F555E),
        faceplateMid = Color(0xFF393E47),
        faceplateBottom = Color(0xFF282C33),
        bezelColor = Color(0xFF171A1F),
        titleColor = Color(0xFFF0F4FA),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        WavesLcdBezel(bgColor = Color(0xFF0A1018), borderAccent = accent, modifier = Modifier.height(78.dp)) {
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("BAND 1: 3.9 kHz", fontFamily = MonoFontFamily, fontSize = 8.sp, color = LedAmberWarn, fontWeight = FontWeight.Bold); Text("HARSHNESS CUT", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF8C9BB0)) }
                WavesAmberLcdDigits("${"%.1f".format(grDb)}", "dB GR", if (grDb < -2f) LedRecordRed else accent)
                Column(horizontalAlignment = Alignment.End) { Text("BAND 2: 7.5 kHz", fontFamily = MonoFontFamily, fontSize = 8.sp, color = accent, fontWeight = FontWeight.Bold); Text("SIBILANCE CUT", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF8C9BB0)) }
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("HARSH", p.ksParamA, "-${(p.ksParamA * 14f).roundToInt()}dB", LedAmberWarn, 0.45f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("SIBIL", p.ksParamB, "-${(p.ksParamB * 16f).roundToInt()}dB", accent, 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("THRESH", p.ksParamC, "${(-38f + p.ksParamC * 28f).roundToInt()}dB", CyanStudio, 0.45f) { v -> onUpdate { it.copy(ksParamC = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 13 & 14. KS Brick-Lim & KS TruePeak — Cream-Gold L2/Pro-L Mastering Limiter Rack. */
@Composable
private fun KsBrickLimFace(p: DawFxPlugin, grDb: Float, outDb: Float, isTruePeak: Boolean, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = if (isTruePeak) Color(0xFFFFD54F) else LedRecordRed
    val ceilDb = -12f + p.ksParamB * 11.9f
    WavesRackUnitChassis(
        title = if (isTruePeak) "KS TRUEPEAK" else "KS BRICK-LIM",
        subtitle = if (isTruePeak) "TRUE-PEAK MASTERING MAXIMIZER • KS BANDIL" else "ZERO-OVERSHOOT BRICKWALL LIMITER",
        faceplateTop = Color(0xFFDBD5C3),
        faceplateMid = Color(0xFFC2BBA7),
        faceplateBottom = Color(0xFFA39C89),
        bezelColor = Color(0xFF47433A),
        titleColor = Color(0xFF1F1C16),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1B1916)).border(1.2.dp, Color(0xFF6B6556), RoundedCornerShape(8.dp)).padding(12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WavesVerticalRackFader("DRIVE", p.ksParamA, 0f..1f, "+${(p.ksParamA * (if (isTruePeak) 18f else 14f)).roundToInt()}dB", LedAmberWarn, 0.25f, { v -> onUpdate { it.copy(ksParamA = v) } }, height = 140.dp, enabled = p.enabled)
            WavesVerticalRackFader("CEIL", p.ksParamB, 0f..1f, "${"%.1f".format(ceilDb)}dB", accent, 0.96f, { v -> onUpdate { it.copy(ksParamB = v) } }, height = 140.dp, enabled = p.enabled)
            DualLedLadderMeter(peakDbL = outDb, peakDbR = (-grDb * 2.5f - 48f).coerceIn(-48f, 3f), stereo = true, segments = 20, modifier = Modifier.width(34.dp).height(140.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WavesAmberLcdDigits("${"%.1f".format(grDb)}", "dB ATT", if (grDb < -3f) LedRecordRed else LedAmberWarn)
                if (isTruePeak) {
                    WavesRockerSwitch("CLEAN", "PUNCH", p.ksMode == 1, accent) { punch -> onUpdate { it.copy(ksMode = if (punch) 1 else 0) } }
                }
            }
        }
    }
}

/** 15. KS Soft-Clip — Analog Diode/Tape Clipper with Live Transfer Curve Scope. */
@Composable
private fun KsSoftClipFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFF7A2E)
    WavesRackUnitChassis(
        title = "KS SOFT-CLIP",
        subtitle = "ANALOG DIODE & TAPE CLIPPER • KS BANDIL",
        faceplateTop = Color(0xFF6B4830),
        faceplateMid = Color(0xFF4F3422),
        faceplateBottom = Color(0xFF332116),
        bezelColor = Color(0xFF1F140D),
        titleColor = Color(0xFFFFEBD6),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        WavesLcdBezel(bgColor = Color(0xFF120B07), borderAccent = accent, modifier = Modifier.height(100.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                drawLine(Color(0xFF332218), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                drawLine(Color(0xFF332218), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1f)
                val drv = 1f + p.ksParamA * 5.5f
                val path = Path()
                for (i in 0..64) {
                    val x = (i / 64f) * 2f - 1f
                    val y = tanh(x * drv) / tanh(drv)
                    val px = (i / 64f) * w
                    val py = h * 0.5f - y * h * 0.42f
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, accent, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("DRIVE", p.ksParamA, "${(p.ksParamA * 100).roundToInt()}%", accent, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("CEILING", p.ksParamB, "${"%.1f".format(-8f + p.ksParamB * 7.9f)}dB", LedAmberWarn, 0.92f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("MIX", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", CyanStudio, 1f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
        Text("CLIP SATURATION: ${"%.1f".format(grDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.sp, color = accent, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** 16. KS Trans-Shape — Attack Punch & Sustain Tail Shaper. */
@Composable
private fun KsTransShapeFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF42F5C5)
    WavesRackUnitChassis(
        title = "KS TRANS-SHAPE",
        subtitle = "ENVELOPE TRANSIENT DESIGNER • KS BANDIL",
        faceplateTop = Color(0xFF3E4B52),
        faceplateMid = Color(0xFF2B353B),
        faceplateBottom = Color(0xFF1D2429),
        bezelColor = Color(0xFF101417),
        titleColor = Color(0xFFEAF7F3),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        KsKnobRow(
            listOf(
                KsKnobSpec("ATTACK", p.ksParamA, "${((p.ksParamA - 0.5f) * 200f).roundToInt()}%", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("SUSTAIN", p.ksParamB, "${((p.ksParamB - 0.5f) * 200f).roundToInt()}%", LedAmberWarn, 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("OUTPUT", p.ksParamD, "${"%.1f".format((p.ksParamD - 0.5f) * 10f)}dB", CyanStudio, 0.5f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 17. KS Stereo-Wide — Wide Landscape M/S Imager & Vectorscope (Zero Scroll). */
@Composable
private fun KsStereoWideFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF56CCF2)
    val inf = rememberInfiniteTransition(label = "stereo_scope")
    val ang by inf.animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "ang")
    WavesRackUnitChassis(
        title = "KS STEREO-WIDE",
        subtitle = "M/S IMAGER & HAAS SPATIALIZER • KS PRO",
        faceplateTop = Color(0xFF28465C),
        faceplateMid = Color(0xFF1C3242),
        faceplateBottom = Color(0xFF11202B),
        bezelColor = Color(0xFF476A85),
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
            WavesLcdBezel(
                bgColor = Color(0xFF061018),
                borderAccent = accent,
                modifier = Modifier.weight(1f).height(206.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val r = size.minDimension * 0.44f
                    drawCircle(Color(0xFF1C3D54), r, c, style = Stroke(1.2f))
                    drawLine(Color(0xFF173042), Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1f)
                    drawLine(Color(0xFF173042), Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1f)
                    val spread = (0.25f + p.ksParamA * 0.7f).coerceIn(0.15f, 0.98f)
                    for (i in 0..24) {
                        val t = i / 24f * (2f * PI).toFloat() + ang
                        val px = c.x + cos(t) * r * spread * (0.65f + 0.35f * sin(t * 2f))
                        val py = c.y + sin(t) * r * 0.65f
                        drawCircle(accent.copy(alpha = 0.72f), 2.3.dp.toPx(), Offset(px, py))
                    }
                }
            }
            Box(modifier = Modifier.weight(1.1f), contentAlignment = Alignment.Center) {
                KsKnobRow(
                    listOf(
                        KsKnobSpec("WIDTH", p.ksParamA, "${(p.ksParamA * 220f).roundToInt()}%", accent, 0.5f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("HAAS", p.ksParamB, "${(p.ksParamB * 100).roundToInt()}%", LedAmberWarn, 0.15f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("DELAY", p.ksParamC, "${(4f + p.ksParamC * 16f).roundToInt()}ms", LedGreenSafe, 0.4f) { v -> onUpdate { it.copy(ksParamC = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

/** 18. KS Tape-Sat — Wide Landscape Reel-to-Reel Tape Saturator (Zero Scroll). */
@Composable
private fun KsTapeSatFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFFB24D)
    val inf = rememberInfiniteTransition(label = "tape_reel")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(if (p.ksMode == 0) 4200 else 2400, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    WavesRackUnitChassis(
        title = "KS TAPE-SAT",
        subtitle = "MASTER REEL-TO-REEL TAPE • ${if (p.ksMode == 0) "15 IPS" else "30 IPS"}",
        faceplateTop = Color(0xFF7D634A),
        faceplateMid = Color(0xFF5E4936),
        faceplateBottom = Color(0xFF423224),
        bezelColor = Color(0xFF211912),
        titleColor = Color(0xFFF6EADB),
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
                bgColor = Color(0xFF14110E),
                borderAccent = accent,
                modifier = Modifier.weight(1.05f).height(206.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height * 0.5f; val r = size.height * 0.36f
                    listOf(size.width * 0.3f, size.width * 0.7f).forEach { cx ->
                        drawCircle(Color(0xFF2E2A26), r, Offset(cx, cy))
                        drawCircle(Color(0xFFD5DCE4), r * 0.75f, Offset(cx, cy), style = Stroke(2.2.dp.toPx()))
                        for (k in 0..2) {
                            val a = (spin + k * 120f) * PI / 180.0
                            val ox = cx + (cos(a) * r * 0.5f).toFloat()
                            val oy = cy + (sin(a) * r * 0.5f).toFloat()
                            drawLine(Color(0xFF14110E), Offset(cx, cy), Offset(ox, oy), strokeWidth = 4.dp.toPx())
                        }
                        drawCircle(accent, 5.dp.toPx(), Offset(cx, cy))
                    }
                    drawLine(Color(0xFF8C6239), Offset(size.width * 0.3f, cy + r * 0.85f), Offset(size.width * 0.7f, cy + r * 0.85f), strokeWidth = 2.dp.toPx())
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WavesRockerSwitch("15 IPS", "30 IPS", p.ksMode == 1, accent) { fast -> onUpdate { it.copy(ksMode = if (fast) 1 else 0) } }
                KsKnobRow(
                    listOf(
                        KsKnobSpec("DRIVE", p.ksParamA, "${(p.ksParamA * 100).roundToInt()}%", accent, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                        KsKnobSpec("BIAS", p.ksParamB, "${((p.ksParamB - 0.5f) * 100).roundToInt()}%", LedAmberWarn, 0.5f) { v -> onUpdate { it.copy(ksParamB = v) } },
                        KsKnobSpec("OUTPUT", p.ksParamD, "${"%.1f".format((p.ksParamD - 0.5f) * 12f)}dB", LedGreenSafe, 0.5f) { v -> onUpdate { it.copy(ksParamD = v) } }
                    ),
                    enabled = p.enabled
                )
            }
        }
    }
}

/** 19. KS Vox-Strip — All-in-One SSL Vocal Channel Strip Rack. */
@Composable
private fun KsVoxStripFace(p: DawFxPlugin, grDb: Float, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFF63E6BE)
    WavesRackUnitChassis(
        title = "KS VOX-STRIP",
        subtitle = "ALL-IN-ONE VOCAL CHANNEL STRIP • KS BANDIL",
        faceplateTop = Color(0xFF535D69),
        faceplateMid = Color(0xFF3E4650),
        faceplateBottom = Color(0xFF2B3138),
        bezelColor = Color(0xFF171B20),
        titleColor = Color(0xFFECF3FA),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        La2aAnalogVuMeter(valueDb = grDb, showOutputMode = false, modifier = Modifier.fillMaxWidth().height(106.dp))
        KsKnobRow(
            listOf(
                KsKnobSpec("HPF", p.ksParamA, "${(30f + p.ksParamA * 180f).roundToInt()}Hz", LedAmberWarn, 0.35f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("COMP", p.ksParamB, "${(p.ksParamB * 100).roundToInt()}%", accent, 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("AIR EQ", p.ksParamC, "${"%.1f".format((p.ksParamC - 0.35f) * 14f)}dB", CyanStudio, 0.55f) { v -> onUpdate { it.copy(ksParamC = v) } },
                KsKnobSpec("WARMTH", p.ksParamD, "${(p.ksParamD * 100).roundToInt()}%", Color(0xFFFF8C42), 0.3f) { v -> onUpdate { it.copy(ksParamD = v) } }
            ),
            enabled = p.enabled
        )
    }
}

/** 20. KS Sub-Bass — MaxxBass Sub-Harmonic Generator Rack. */
@Composable
private fun KsSubBassFace(p: DawFxPlugin, onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit) {
    val accent = Color(0xFFFF5983)
    WavesRackUnitChassis(
        title = "KS SUB-BASS",
        subtitle = "SUB-OCTAVE & HARMONIC BASS ENHANCER",
        faceplateTop = Color(0xFF32303D),
        faceplateMid = Color(0xFF23212B),
        faceplateBottom = Color(0xFF17161C),
        bezelColor = Color(0xFF4F4A61),
        titleColor = Color(0xFFF5F2FF),
        accentColor = accent,
        enabled = p.enabled,
        onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } }
    ) {
        WavesLcdBezel(bgColor = Color(0xFF0E0B14), borderAccent = accent, modifier = Modifier.height(70.dp)) {
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(if (p.enabled) accent else Color.DarkGray))
                Text("LOW CROSSOVER ${(60f + p.ksParamA * 120f).roundToInt()} Hz", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent)
                Text("MONO SUM", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF9F96B8))
            }
        }
        KsKnobRow(
            listOf(
                KsKnobSpec("FREQ", p.ksParamA, "${(60f + p.ksParamA * 120f).roundToInt()}Hz", accent, 0.4f) { v -> onUpdate { it.copy(ksParamA = v) } },
                KsKnobSpec("SUB OCT", p.ksParamB, "${(p.ksParamB * 100).roundToInt()}%", Color(0xFF9E7BFF), 0.45f) { v -> onUpdate { it.copy(ksParamB = v) } },
                KsKnobSpec("HARM", p.ksParamC, "${(p.ksParamC * 100).roundToInt()}%", LedAmberWarn, 0.35f) { v -> onUpdate { it.copy(ksParamC = v) } }
            ),
            enabled = p.enabled
        )
    }
}
