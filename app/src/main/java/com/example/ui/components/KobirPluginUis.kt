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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.Biquad
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.audio.KobirReverbMode
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * KOBIR PRO COMPRESSOR — Authentic Waves Olive-Grey LA-2A / H-Comp Rack Unit!
 * Features corner slotted rack screws, huge backlit amber analog VU meter flanked by vertical
 * GR & OUT LED ladders, metallic COMP/LIMIT and GR/OUT rocker switches, glowing ruby pilot jewel,
 * and giant machined GAIN & PEAK REDUCTION dials.
 */
@Composable
fun KobirProCompressorFace(
    plugin: DawFxPlugin,
    grDb: Float,
    outDb: Float,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFFFFC95C)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {
        WavesRackUnitChassis(
            title = "KOBIR PRO COMP",
            subtitle = "OPTICAL LEVELING AMPLIFIER • T4B TUBE MODEL",
            faceplateTop = Color(0xFF5D5F53),
            faceplateMid = Color(0xFF47493F),
            faceplateBottom = Color(0xFF34362E),
            bezelColor = Color(0xFF1F211B),
            titleColor = Color(0xFFF3E8CF),
            accentColor = LedRecordRed,
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: VU Meter + Dual LED Ladders + Rocker Switches + Readout
                Column(modifier = Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1B1C18))
                            .border(1.2.dp, Color(0xFF6B6D60), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("GR", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
                            DualLedLadderMeter(
                                peakDbL = (-grDb * 2.2f - 48f).coerceIn(-48f, 3f),
                                peakDbR = (-grDb * 2.2f - 48f).coerceIn(-48f, 3f),
                                stereo = false,
                                segments = 14,
                                modifier = Modifier.width(14.dp).height(112.dp)
                            )
                        }
                        La2aAnalogVuMeter(
                            valueDb = if (plugin.compVuShowOutput) outDb else grDb,
                            showOutputMode = plugin.compVuShowOutput,
                            modifier = Modifier.weight(1f).height(124.dp)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("OUT", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = LedGreenSafe)
                            DualLedLadderMeter(
                                peakDbL = outDb,
                                peakDbR = outDb,
                                stereo = false,
                                segments = 14,
                                modifier = Modifier.width(14.dp).height(112.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF282A24))
                            .border(1.dp, Color(0xFF5D6052), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WavesRockerSwitch("COMP", "LIMIT", plugin.la2aLimitMode, accent) { isLim ->
                            onUpdate { it.copy(la2aLimitMode = isLim) }
                        }
                        Text(
                            "${"%.1f".format(grDb)} / ${"%.1f".format(outDb)} dB",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (grDb < -3f) LedAmberWarn else Color(0xFFF5E6C4)
                        )
                        WavesRockerSwitch("GR", "OUT", plugin.compVuShowOutput, LedGreenSafe) { showOut ->
                            onUpdate { it.copy(compVuShowOutput = showOut) }
                        }
                    }
                }

                // Right: Giant Twin Dials + Power Lamp + Preset Chips
                Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF252621))
                            .border(1.dp, Color(0xFF5E6054), RoundedCornerShape(8.dp))
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RotaryKnob("GAIN", plugin.la2aGain, 0f..100f, "${plugin.la2aGain.roundToInt()}", { v -> onUpdate { it.copy(la2aGain = v) } }, defaultValue = 54f, accentColor = accent, size = 86.dp, enabled = plugin.enabled)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            if (plugin.enabled) listOf(Color(0xFFFF8F85), LedRecordRed, Color(0xFF5E0D0A))
                                            else listOf(Color(0xFF472523), Color(0xFF24100E))
                                        )
                                    )
                                    .border(1.5.dp, Color(0xFF9EA296), CircleShape)
                                    .clickable { onUpdate { it.copy(enabled = !it.enabled) } }
                            )
                            Text("POWER", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD5CEBE))
                        }
                        RotaryKnob("PEAK RED", plugin.la2aPeakReduction, 0f..100f, "${plugin.la2aPeakReduction.roundToInt()}", { v -> onUpdate { it.copy(la2aPeakReduction = v) } }, defaultValue = 42f, accentColor = LedAmberWarn, size = 86.dp, enabled = plugin.enabled)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PluginPresetChip("Smooth Vocal", accent, Modifier.weight(1f)) {
                            onUpdate { it.copy(la2aPeakReduction = 46f, la2aGain = 56f, la2aLimitMode = false, enabled = true) }
                        }
                        PluginPresetChip("Podcast", LedGreenSafe, Modifier.weight(1f)) {
                            onUpdate { it.copy(la2aPeakReduction = 62f, la2aGain = 64f, la2aLimitMode = false, enabled = true) }
                        }
                        PluginPresetChip("Peak Catch", LedRecordRed, Modifier.weight(1f)) {
                            onUpdate { it.copy(la2aPeakReduction = 74f, la2aGain = 58f, la2aLimitMode = true, enabled = true) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * KOBIR PRO EQ — Authentic Waves Q10 / F6 Gunmetal Steel Parametric EQ Rack Unit!
 * Features corner rack screws, recessed dark navy CRT draggable 4-band curve graph,
 * 4 real vertical rack faders (HPF / LOW / MID / HIGH), band selector tabs, and fine Freq/Q dials.
 */
@Composable
fun KobirProEqFace(
    plugin: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    var selectedBand by remember { mutableIntStateOf(2) }
    val currentPlugin by rememberUpdatedState(plugin)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val bandColors = listOf(LedAmberWarn, LedGreenSafe, CyanStudio, Color(0xFFC47BFF))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {
        WavesRackUnitChassis(
            title = "KOBIR PRO EQ",
            subtitle = "PARAGRAPHIC 4-BAND MASTERING EQUALIZER • Q4",
            faceplateTop = Color(0xFF4D5461),
            faceplateMid = Color(0xFF393F4A),
            faceplateBottom = Color(0xFF282D36),
            bezelColor = Color(0xFF15181E),
            titleColor = Color(0xFFE7EEF7),
            accentColor = CyanStudio,
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            // Left: Recessed Dark Navy CRT Interactive Frequency Response Display + Presets
            Column(modifier = Modifier.weight(1.12f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WavesLcdBezel(
                bgColor = Color(0xFF07111F),
                borderAccent = CyanStudio,
                modifier = Modifier.fillMaxWidth().height(186.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val pts = listOf(
                                        freqToX(currentPlugin.hpfHz, w) to h * 0.5f,
                                        freqToX(currentPlugin.lowFreqHz, w) to dbToY(currentPlugin.lowDb, h),
                                        freqToX(currentPlugin.midFreqHz, w) to dbToY(currentPlugin.midDb, h),
                                        freqToX(currentPlugin.highFreqHz, w) to dbToY(currentPlugin.highDb, h)
                                    )
                                    var best = 0
                                    var bestDist = Float.MAX_VALUE
                                    pts.forEachIndexed { idx, (px, py) ->
                                        val d = (start.x - px) * (start.x - px) + (start.y - py) * (start.y - py)
                                        if (d < bestDist) { bestDist = d; best = idx }
                                    }
                                    selectedBand = best
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val f = xToFreq(change.position.x.coerceIn(0f, w), w)
                                    val g = yToDb(change.position.y.coerceIn(0f, h), h)
                                    currentOnUpdate { p ->
                                        when (selectedBand) {
                                            0 -> p.copy(hpfHz = f.coerceIn(20f, 450f))
                                            1 -> p.copy(lowFreqHz = f.coerceIn(50f, 500f), lowDb = g)
                                            2 -> p.copy(midFreqHz = f.coerceIn(250f, 6500f), midDb = g)
                                            else -> p.copy(highFreqHz = f.coerceIn(2500f, 16000f), highDb = g)
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val sr = 48000f

                    val gridFreqs = listOf(50f to "50", 100f to "100", 250f to "250", 500f to "500", 1000f to "1k", 2500f to "2.5k", 5000f to "5k", 10000f to "10k")
                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        color = android.graphics.Color.argb(155, 130, 175, 215)
                        textSize = 8.sp.toPx()
                        typeface = android.graphics.Typeface.MONOSPACE
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                    gridFreqs.forEach { (fq, lbl) ->
                        val x = freqToX(fq, w)
                        drawLine(Color(0xFF16283F), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                        drawContext.canvas.nativeCanvas.drawText(lbl, x, h - 5.dp.toPx(), paint)
                    }
                    listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                        val y = dbToY(db, h)
                        drawLine(if (db == 0f) Color(0xFF33557A) else Color(0xFF132236), Offset(0f, y), Offset(w, y), strokeWidth = if (db == 0f) 1.5f else 0.8f)
                    }

                    val filters = mutableListOf<Biquad>()
                    if (plugin.hpfHz > 28f) filters.add(Biquad.highPass(plugin.hpfHz, sr, 0.707f))
                    filters.add(Biquad.lowShelf(plugin.lowFreqHz, plugin.lowDb, sr))
                    filters.add(Biquad.peaking(plugin.midFreqHz, plugin.midDb, plugin.midQ, sr))
                    filters.add(Biquad.highShelf(plugin.highFreqHz, plugin.highDb, sr))

                    val linePath = Path()
                    val fillPath = Path()
                    val steps = 96
                    for (i in 0..steps) {
                        val x = (i.toFloat() / steps) * w
                        val fq = xToFreq(x, w)
                        var db = 0.0
                        for (flt in filters) db += flt.magnitudeDb(fq, sr)
                        val y = dbToY(db.toFloat().coerceIn(-16f, 16f), h)
                        if (i == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h * 0.5f)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h * 0.5f)
                    fillPath.close()

                    val curveAlpha = if (plugin.enabled) 1f else 0.3f
                    drawPath(fillPath, Brush.verticalGradient(listOf(CyanStudio.copy(alpha = 0.3f * curveAlpha), CyanStudio.copy(alpha = 0.04f))))
                    drawPath(linePath, CyanStudioSoft.copy(alpha = curveAlpha), style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))

                    val nodes = listOf(
                        Triple(freqToX(plugin.hpfHz, w), h * 0.5f, "HP"),
                        Triple(freqToX(plugin.lowFreqHz, w), dbToY(plugin.lowDb, h), "L"),
                        Triple(freqToX(plugin.midFreqHz, w), dbToY(plugin.midDb, h), "M"),
                        Triple(freqToX(plugin.highFreqHz, w), dbToY(plugin.highDb, h), "H")
                    )
                    nodes.forEachIndexed { idx, (nx, ny, tag) ->
                        val col = bandColors[idx]
                        val sel = idx == selectedBand
                        drawCircle(col.copy(alpha = if (sel) 0.42f else 0.16f), if (sel) 15.dp.toPx() else 10.dp.toPx(), Offset(nx, ny))
                        drawCircle(Color(0xFF07111F), 7.dp.toPx(), Offset(nx, ny))
                        drawCircle(col, 6.dp.toPx(), Offset(nx, ny), style = Stroke(if (sel) 2.5.dp.toPx() else 1.5.dp.toPx()))
                        val tp = android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 7.5.sp.toPx()
                            typeface = android.graphics.Typeface.DEFAULT_BOLD
                            textAlign = android.graphics.Paint.Align.CENTER
                        }
                        drawContext.canvas.nativeCanvas.drawText(tag, nx, ny + 2.5.dp.toPx(), tp)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                PluginPresetChip("Vocal Air", CyanStudio) { onUpdate { it.copy(hpfHz = 90f, lowDb = -1.5f, midFreqHz = 2800f, midDb = 2.5f, highFreqHz = 8500f, highDb = 3.5f, enabled = true) } }
                PluginPresetChip("Warm Radio", LedAmberWarn) { onUpdate { it.copy(hpfHz = 65f, lowFreqHz = 180f, lowDb = 3f, midFreqHz = 900f, midDb = 1.5f, highDb = -2f, enabled = true) } }
                PluginPresetChip("Lo-Cut Clean", LedGreenSafe) { onUpdate { it.copy(hpfHz = 120f, lowDb = 0f, midDb = 0f, highDb = 1f, enabled = true) } }
                PluginPresetChip("Flat", Color(0xFFB5BDC9)) { onUpdate { it.copy(hpfHz = 25f, lowDb = 0f, midDb = 0f, highDb = 0f) } }
            }
            } // end Left Column

            // Right: Band selector tabs + 4 Vertical Rack Faders + Fine Freq/Q knobs
            Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("HPF", "LOW", "MID", "HIGH").forEachIndexed { idx, lbl ->
                        val active = selectedBand == idx
                        val col = bandColors[idx]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) col else Color(0xFF1A1E26))
                                .border(1.dp, if (active) Color.White.copy(alpha = 0.7f) else Color(0xFF4A5260), RoundedCornerShape(4.dp))
                                .clickable { selectedBand = idx }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (active) Color(0xFF0A0D12) else col)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF20252E))
                        .border(1.dp, Color(0xFF535B6B), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    WavesVerticalRackFader("HPF", plugin.hpfHz, 20f..450f, "${plugin.hpfHz.roundToInt()}Hz", bandColors[0], 75f, { v -> selectedBand = 0; onUpdate { it.copy(hpfHz = v) } }, height = 88.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("LOW", plugin.lowDb, -14f..14f, "${"%.1f".format(plugin.lowDb)}dB", bandColors[1], 0f, { v -> selectedBand = 1; onUpdate { it.copy(lowDb = v) } }, height = 88.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("MID", plugin.midDb, -14f..14f, "${"%.1f".format(plugin.midDb)}dB", bandColors[2], 0f, { v -> selectedBand = 2; onUpdate { it.copy(midDb = v) } }, height = 88.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("HIGH", plugin.highDb, -14f..14f, "${"%.1f".format(plugin.highDb)}dB", bandColors[3], 0f, { v -> selectedBand = 3; onUpdate { it.copy(highDb = v) } }, height = 88.dp, enabled = plugin.enabled)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1B1F27))
                        .border(0.9.dp, Color(0xFF48515F), RoundedCornerShape(6.dp))
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    when (selectedBand) {
                        0 -> RotaryKnob("CUTOFF", plugin.hpfHz, 20f..450f, "${plugin.hpfHz.roundToInt()}Hz", { v -> onUpdate { it.copy(hpfHz = v) } }, defaultValue = 75f, accentColor = bandColors[0], size = 48.dp, enabled = plugin.enabled)
                        1 -> RotaryKnob("LOW FRQ", plugin.lowFreqHz, 50f..500f, "${plugin.lowFreqHz.roundToInt()}Hz", { v -> onUpdate { it.copy(lowFreqHz = v) } }, defaultValue = 160f, accentColor = bandColors[1], size = 48.dp, enabled = plugin.enabled)
                        2 -> {
                            RotaryKnob("MID FRQ", plugin.midFreqHz, 250f..6500f, "${plugin.midFreqHz.roundToInt()}Hz", { v -> onUpdate { it.copy(midFreqHz = v) } }, defaultValue = 1400f, accentColor = bandColors[2], size = 48.dp, enabled = plugin.enabled)
                            RotaryKnob("MID Q", plugin.midQ, 0.4f..6f, "${"%.2f".format(plugin.midQ)}", { v -> onUpdate { it.copy(midQ = v) } }, defaultValue = 1.0f, accentColor = LedAmberWarn, size = 48.dp, enabled = plugin.enabled)
                        }
                        else -> RotaryKnob("HIGH FRQ", plugin.highFreqHz, 2500f..16000f, "${"%.1f".format(plugin.highFreqHz / 1000f)}k", { v -> onUpdate { it.copy(highFreqHz = v) } }, defaultValue = 6500f, accentColor = bandColors[3], size = 48.dp, enabled = plugin.enabled)
                    }
                }
            } // end Right Column
            } // end Row
        }
    }
}

/**
 * KOBIR REVERB — Authentic Waves H-Reverb / RVerb Brushed Slate-Silver Hardware Rack!
 * Features corner rack screws, glowing recessed impulse-response decay CRT display,
 * space mode buttons, and 4 real vertical rack faders (PRE-DLY, DECAY, DAMP, MIX).
 */
@Composable
fun KobirReverbFace(
    plugin: DawFxPlugin,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val accent = Color(0xFF5CE1FF)
    val inf = rememberInfiniteTransition(label = "kobir_reverb_shimmer")
    val shimmer by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {
        WavesRackUnitChassis(
            title = "KOBIR REVERB",
            subtitle = "HYBRID CONVOLUTION & ALGORITHMIC SPACE • ${plugin.reverbMode.label.uppercase()}",
            faceplateTop = Color(0xFF5E6B7A),
            faceplateMid = Color(0xFF424D59),
            faceplateBottom = Color(0xFF2D353E),
            bezelColor = Color(0xFF1A2026),
            titleColor = Color(0xFFEAF3FC),
            accentColor = accent,
            enabled = plugin.enabled,
            onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
            fillHeight = true
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: CRT Impulse Tail + Mode Selector + Presets
                Column(modifier = Modifier.weight(1.08f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    WavesLcdBezel(
                        bgColor = Color(0xFF060E18),
                        borderAccent = accent,
                        modifier = Modifier.fillMaxWidth().height(152.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width; val h = size.height
                            for (gx in 1..7) {
                                val x = (gx / 8f) * w
                                drawLine(Color(0xFF12263C), Offset(x, 0f), Offset(x, h), strokeWidth = 0.8f)
                            }
                            val preX = (plugin.reverbPreDelayMs / 150f) * w * 0.22f
                            val decayRate = 1.6f + (1f - plugin.reverbDecay.coerceIn(0.05f, 0.98f)) * 4.5f
                            val dampMod = 1f - plugin.reverbDamping.coerceIn(0f, 0.85f) * 0.55f
                            val alphaMul = if (plugin.enabled) (0.38f + plugin.mix * 0.62f) else 0.16f
                            val tail = Path()
                            val steps = 80
                            for (i in 0..steps) {
                                val x = preX + (i.toFloat() / steps) * (w - preX)
                                val t = i.toFloat() / steps
                                val env = exp(-t * decayRate)
                                val ripple = 0.72f + 0.28f * sin(t * 22f * dampMod - shimmer).toFloat()
                                val amp = env * ripple * h * 0.39f
                                if (i == 0) tail.moveTo(x, h * 0.5f - amp) else tail.lineTo(x, h * 0.5f - amp)
                            }
                            for (i in steps downTo 0) {
                                val x = preX + (i.toFloat() / steps) * (w - preX)
                                val t = i.toFloat() / steps
                                val env = exp(-t * decayRate)
                                val ripple = 0.72f + 0.28f * sin(t * 22f * dampMod - shimmer + 1.2f).toFloat()
                                val amp = env * ripple * h * 0.39f
                                tail.lineTo(x, h * 0.5f + amp)
                            }
                            tail.close()
                            if (preX > 2f) drawLine(LedAmberWarn.copy(alpha = 0.7f), Offset(preX, 8f), Offset(preX, h - 8f), strokeWidth = 1.6f)
                            drawPath(tail, Brush.horizontalGradient(listOf(accent.copy(alpha = 0.6f * alphaMul), Color(0xFF4F46E5).copy(alpha = 0.35f * alphaMul), Color(0xFF060E18).copy(alpha = 0.05f))))
                            drawPath(tail, Color(0xFF8BEBFF).copy(alpha = 0.8f * alphaMul), style = Stroke(1.4.dp.toPx()))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        KobirReverbMode.entries.forEach { mode ->
                            val active = plugin.reverbMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) accent else Color(0xFF1A222B))
                                    .border(1.dp, if (active) Color.White.copy(alpha = 0.75f) else Color(0xFF4D5E70), RoundedCornerShape(4.dp))
                                    .clickable { onUpdate { it.copy(reverbMode = mode) } }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(mode.label.uppercase(), fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = if (active) Color(0xFF081018) else Color(0xFFA7BCD4))
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        PluginPresetChip("Intimate", accent) { onUpdate { it.copy(reverbMode = KobirReverbMode.CHAMBER, reverbDecay = 0.36f, reverbPreDelayMs = 12f, reverbDamping = 0.48f, mix = 0.22f, enabled = true) } }
                        PluginPresetChip("Vocal Hall", Color(0xFF8C9EFF)) { onUpdate { it.copy(reverbMode = KobirReverbMode.VOCAL_AIR, reverbDecay = 0.68f, reverbPreDelayMs = 28f, reverbDamping = 0.28f, mix = 0.36f, enabled = true) } }
                        PluginPresetChip("Dream Plate", Color(0xFFC77DFF)) { onUpdate { it.copy(reverbMode = KobirReverbMode.PLATE, reverbDecay = 0.85f, reverbPreDelayMs = 35f, reverbDamping = 0.22f, mix = 0.50f, enabled = true) } }
                        PluginPresetChip("Spring", LedAmberWarn) { onUpdate { it.copy(reverbMode = KobirReverbMode.SPRING, reverbDecay = 0.55f, reverbPreDelayMs = 8f, reverbDamping = 0.55f, mix = 0.30f, enabled = true) } }
                    }
                }

                // Right: 4 Tall Vertical Waves Rack Faders
                Row(
                    modifier = Modifier
                        .weight(0.95f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1B222B))
                        .border(1.dp, Color(0xFF536375), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    WavesVerticalRackFader("PRE-DLY", plugin.reverbPreDelayMs, 0f..150f, "${plugin.reverbPreDelayMs.roundToInt()}ms", LedAmberWarn, 22f, { v -> onUpdate { it.copy(reverbPreDelayMs = v) } }, height = 148.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("DECAY", plugin.reverbDecay, 0.08f..0.98f, "${"%.1f".format(0.4f + plugin.reverbDecay * 5.6f)}s", Color(0xFF8393FF), 0.62f, { v -> onUpdate { it.copy(reverbDecay = v) } }, height = 148.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("DAMP", plugin.reverbDamping, 0f..0.85f, "${(plugin.reverbDamping * 100).roundToInt()}%", Color(0xFFC77DFF), 0.36f, { v -> onUpdate { it.copy(reverbDamping = v) } }, height = 148.dp, enabled = plugin.enabled)
                    WavesVerticalRackFader("MIX", plugin.mix, 0f..1f, "${(plugin.mix * 100).roundToInt()}%", accent, 0.35f, { v -> onUpdate { it.copy(mix = v) } }, height = 148.dp, enabled = plugin.enabled)
                }
            }
        }
    }
}

/**
 * Distinct authentic Waves-style metallic hardware rack faceplates for the other 7 plugins:
 * - DELAY (H-Delay Vintage Amber-Orange Rack + Glowing 7-Segment Amber LCD)
 * - LIMITER (L2 Ultramaximizer Cream-Silver Rack + Vertical Ceiling Fader & Tall LED Ladder)
 * - DISTORTION (PuigTec Warm Bronze/Copper Drive Rack + Glowing Filament Bar)
 * - GATE (RGate Gunmetal Rack + Open/Closed Status Lamp + Vertical Faders)
 * - CHORUS / FLANGER / PHASER (MetaFlanger Brushed Steel Rack + Animated LFO Phase Window)
 */
@Composable
fun GenericPluginHardwareFace(
    plugin: DawFxPlugin,
    grDb: Float,
    accent: Color,
    onUpdate: ((DawFxPlugin) -> DawFxPlugin) -> Unit
) {
    val inf = rememberInfiniteTransition(label = "fx_lfo")
    val lfoPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "lfo"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {
        when (plugin.type) {
            DawPluginType.DELAY -> {
                WavesRackUnitChassis(
                    title = "KOBIR H-DELAY",
                    subtitle = "HYBRID ANALOG TAPE & PING-PONG ECHO UNIT",
                    faceplateTop = Color(0xFFD6781E),
                    faceplateMid = Color(0xFFB35B10),
                    faceplateBottom = Color(0xFF833D06),
                    bezelColor = Color(0xFF3E1E04),
                    titleColor = Color(0xFF1A0D02),
                    accentColor = Color(0xFFFFE56E),
                    enabled = plugin.enabled,
                    onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
                    fillHeight = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(0.95f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            WavesAmberLcdDigits(
                                valueText = if (plugin.delayTempoSync) "1/8" else "${plugin.delayTimeMs.roundToInt()}",
                                unitLabel = if (plugin.delayTempoSync) "HOST SYNC" else "MILLISECONDS",
                                glowColor = Color(0xFFFFB020),
                                modifier = Modifier.fillMaxWidth()
                            )
                            WavesRockerSwitch("FREE", "SYNC", plugin.delayTempoSync, LedGreenSafe) { sync ->
                                onUpdate { it.copy(delayTempoSync = sync) }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1.1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1F160E))
                                .border(1.dp, Color(0xFF6B4726), RoundedCornerShape(8.dp))
                                .padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            RotaryKnob("DELAY", plugin.delayTimeMs, 50f..950f, if (plugin.delayTempoSync) "1/8" else "${plugin.delayTimeMs.roundToInt()}ms", { v -> onUpdate { it.copy(delayTimeMs = v, delayTempoSync = false) } }, defaultValue = 280f, accentColor = Color(0xFFFFB020), size = 76.dp, enabled = plugin.enabled)
                            RotaryKnob("FEEDBACK", plugin.delayFeedback, 0f..0.78f, "${(plugin.delayFeedback * 100).roundToInt()}%", { v -> onUpdate { it.copy(delayFeedback = v) } }, defaultValue = 0.35f, accentColor = LedAmberWarn, size = 76.dp, enabled = plugin.enabled)
                            RotaryKnob("DRY/WET", plugin.mix, 0f..0.9f, "${(plugin.mix * 100).roundToInt()}%", { v -> onUpdate { it.copy(mix = v) } }, defaultValue = 0.30f, accentColor = CyanStudio, size = 76.dp, enabled = plugin.enabled)
                        }
                    }
                }
            }

            DawPluginType.LIMITER -> {
                WavesRackUnitChassis(
                    title = "KOBIR L2 LIMITER",
                    subtitle = "TRUE-PEAK ULTRAMAXIMIZER • BRICKWALL",
                    faceplateTop = Color(0xFFD9D6CA),
                    faceplateMid = Color(0xFFBFBCB0),
                    faceplateBottom = Color(0xFFA09C8E),
                    bezelColor = Color(0xFF47453D),
                    titleColor = Color(0xFF1E1D1A),
                    accentColor = LedRecordRed,
                    enabled = plugin.enabled,
                    onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
                    fillHeight = true
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1C1C1A))
                            .border(1.2.dp, Color(0xFF6B6960), RoundedCornerShape(8.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WavesVerticalRackFader(
                            label = "OUT CEIL",
                            value = plugin.limiterCeilingDb,
                            valueRange = -12f..-0.1f,
                            valueText = "${"%.1f".format(plugin.limiterCeilingDb)}dB",
                            accentColor = LedRecordRed,
                            defaultValue = -0.8f,
                            onValueChange = { v -> onUpdate { it.copy(limiterCeilingDb = v) } },
                            height = 152.dp,
                            enabled = plugin.enabled
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("ATTEN", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
                            DualLedLadderMeter(
                                peakDbL = (-grDb * 2.5f - 48f).coerceIn(-48f, 3f),
                                peakDbR = (-grDb * 2.5f - 48f).coerceIn(-48f, 3f),
                                stereo = true,
                                segments = 20,
                                modifier = Modifier.width(38.dp).height(152.dp)
                            )
                            Text("${"%.1f".format(grDb)}dB", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = if (grDb < -0.5f) LedRecordRed else LedGreenSafe)
                        }
                        WavesAmberLcdDigits(
                            valueText = "${"%.1f".format(plugin.limiterCeilingDb)}",
                            unitLabel = "CEILING dBFS",
                            glowColor = if (grDb < -2f) LedRecordRed else LedAmberWarn
                        )
                    }
                }
            }

            DawPluginType.GATE -> {
                WavesRackUnitChassis(
                    title = "KOBIR GATE",
                    subtitle = "LOW-LATENCY HYSTERESIS VOCAL NOISE GATE",
                    faceplateTop = Color(0xFF4F5661),
                    faceplateMid = Color(0xFF393F48),
                    faceplateBottom = Color(0xFF262B32),
                    bezelColor = Color(0xFF14171C),
                    titleColor = Color(0xFFE6ECF5),
                    accentColor = LedAmberWarn,
                    enabled = plugin.enabled,
                    onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
                    fillHeight = true
                ) {
                    val isOpen = grDb > -2f
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WavesLcdBezel(
                            bgColor = Color(0xFF0A121C),
                            borderAccent = if (isOpen) LedGreenSafe else LedRecordRed,
                            modifier = Modifier.weight(0.95f).height(176.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(14.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(if (isOpen) LedGreenSafe else LedRecordRed))
                                Text(
                                    if (isOpen) "GATE OPEN" else "REDUCING NOISE",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOpen) LedGreenSafe else LedAmberWarn,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                                Text(
                                    "GR ${"%.1f".format(grDb)} dB",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LedAmberWarn,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1.05f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1D2229))
                                .border(1.dp, Color(0xFF4B5360), RoundedCornerShape(8.dp))
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            WavesVerticalRackFader("THRESH", plugin.gateThresholdDb, -70f..-12f, "${plugin.gateThresholdDb.roundToInt()}dB", LedAmberWarn, -42f, { v -> onUpdate { it.copy(gateThresholdDb = v) } }, height = 148.dp, enabled = plugin.enabled)
                            WavesVerticalRackFader("RELEASE", plugin.gateReleaseMs, 20f..500f, "${plugin.gateReleaseMs.roundToInt()}ms", CyanStudio, 120f, { v -> onUpdate { it.copy(gateReleaseMs = v) } }, height = 148.dp, enabled = plugin.enabled)
                        }
                    }
                }
            }

            else -> {
                WavesRackUnitChassis(
                    title = "KOBIR ${plugin.type.displayName.uppercase()}",
                    subtitle = "${plugin.type.category.uppercase()} • STEREO LFO MODULATOR",
                    faceplateTop = Color(0xFF6B798E),
                    faceplateMid = Color(0xFF4F5C6E),
                    faceplateBottom = Color(0xFF394352),
                    bezelColor = Color(0xFF1F2630),
                    titleColor = Color(0xFFEAF1FA),
                    accentColor = accent,
                    enabled = plugin.enabled,
                    onToggleEnabled = { onUpdate { it.copy(enabled = !it.enabled) } },
                    fillHeight = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WavesLcdBezel(
                            bgColor = Color(0xFF07101C),
                            borderAccent = accent,
                            modifier = Modifier.weight(1f).height(186.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width; val h = size.height
                                for (gx in 1..7) drawLine(Color(0xFF15273D), Offset((gx / 8f) * w, 0f), Offset((gx / 8f) * w, h), strokeWidth = 0.8f)
                                drawLine(Color(0xFF1F3857), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                                val p = Path(); val p2 = Path()
                                val amp = h * 0.36f * plugin.modDepth.coerceIn(0.1f, 1f)
                                val freq = 1.5f + plugin.modRateHz * 0.7f
                                for (i in 0..80) {
                                    val t = i / 80f; val x = t * w
                                    val y1 = h * 0.5f + sin(t * freq * 2f * PI + lfoPhase).toFloat() * amp
                                    val y2 = h * 0.5f + sin(t * freq * 2f * PI + lfoPhase + 1.3f).toFloat() * amp
                                    if (i == 0) { p.moveTo(x, y1); p2.moveTo(x, y2) } else { p.lineTo(x, y1); p2.lineTo(x, y2) }
                                }
                                drawPath(p, accent, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                                drawPath(p2, CyanStudio.copy(alpha = 0.55f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1.05f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1E242E))
                                .border(1.dp, Color(0xFF4F5C6E), RoundedCornerShape(8.dp))
                                .padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            RotaryKnob("RATE", plugin.modRateHz, 0.1f..4.5f, "${"%.1f".format(plugin.modRateHz)}Hz", { v -> onUpdate { it.copy(modRateHz = v) } }, defaultValue = 1.2f, accentColor = accent, size = 72.dp, enabled = plugin.enabled)
                            RotaryKnob("DEPTH", plugin.modDepth, 0.05f..1f, "${(plugin.modDepth * 100).roundToInt()}%", { v -> onUpdate { it.copy(modDepth = v) } }, defaultValue = 0.45f, accentColor = LedAmberWarn, size = 72.dp, enabled = plugin.enabled)
                            RotaryKnob("MIX", plugin.mix, 0f..1f, "${(plugin.mix * 100).roundToInt()}%", { v -> onUpdate { it.copy(mix = v) } }, defaultValue = 0.35f, accentColor = CyanStudio, size = 72.dp, enabled = plugin.enabled)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginPresetChip(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF191C22))
            .border(0.9.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
    }
}

private fun freqToX(freqHz: Float, width: Float): Float {
    val logMin = ln(20.0)
    val logMax = ln(20000.0)
    val f = freqHz.coerceIn(20f, 20000f).toDouble()
    return (((ln(f) - logMin) / (logMax - logMin)).toFloat()) * width
}

private fun xToFreq(x: Float, width: Float): Float {
    val logMin = ln(20.0)
    val logMax = ln(20000.0)
    val norm = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return Math.exp(logMin + norm * (logMax - logMin)).toFloat()
}

private fun dbToY(db: Float, height: Float): Float {
    return ((16f - db.coerceIn(-16f, 16f)) / 32f) * height
}

private fun yToDb(y: Float, height: Float): Float {
    return (16f - (y / height.coerceAtLeast(1f)) * 32f).coerceIn(-14f, 14f)
}
