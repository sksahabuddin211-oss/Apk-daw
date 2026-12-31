package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ExportFormat
import com.example.ui.MultitrackDawController
import com.example.ui.components.CompactPill
import com.example.ui.components.DualLedLadderMeter
import com.example.ui.components.La2aAnalogVuMeter
import com.example.ui.components.MasteringAnalyzerCard
import com.example.ui.components.RotaryKnob
import com.example.ui.components.WavesAmberLcdDigits
import com.example.ui.components.WavesLcdBezel
import com.example.ui.components.WavesRackUnitChassis
import com.example.ui.components.WavesRockerSwitch
import com.example.ui.components.WavesVerticalRackFader
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.DawThemeStore
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full-Screen Hardware Mastering Studio Console for Kobir Studio:
 * - Real-time LUFS Loudness vs Target Meter Bridge + True-Peak dBTP + Limiter GR + Dual Stereo LED Ladders
 * - One-tap Auto-Master Analyzer & Streaming Presets (Spotify -14, YouTube -14, Apple -16, Club -9, Podcast -16, Warm Tape)
 * - Instant A/B Bypass compare switch
 * - 6 Toggleable Hardware Rack Modules: HPF/EQ/Air, Soothe Harshness Tamer, Glue Comp, Tape Warmth, M/S Stereo Width, True-Peak Limiter
 * - Direct Export Master WAV & Share MP3 controls
 */
@Composable
fun DawMasteringScreen(daw: MultitrackDawController) {
    val masterFx by daw.masterFx.collectAsStateWithLifecycle()
    val meters by daw.engine.meters.collectAsStateWithLifecycle()
    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val isExporting by daw.isExporting.collectAsStateWithLifecycle()
    val isAutoMastering by daw.isAutoMastering.collectAsStateWithLifecycle()
    val theme = LocalDawTheme.current

    BackHandler { daw.closeOverlay() }

    val peakMax = max(meters.masterPeakL, meters.masterPeakR)
    val lufsText = if (meters.masterLufs <= -58f) "--.-" else "${"%.1f".format(meters.masterLufs)}"
    val peakText = if (peakMax <= -58f) "--.-" else "${"%.1f".format(peakMax)}"
    val grText = "${"%.1f".format(meters.masterGrDb)}"
    val targetGold = Color(0xFFFFD066)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgVoid)
    ) {
        // Header Bar with Back, A/B Bypass, Theme Switcher, and Play
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(theme.headerTop, theme.headerBottom)))
                .border(0.8.dp, theme.border)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(theme.rackWell)
                    .border(0.8.dp, theme.borderSoft, RoundedCornerShape(6.dp))
                    .clickable { daw.closeOverlay() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = theme.textBright, modifier = Modifier.size(16.dp))
                Text("DAW", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = theme.textBright)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MASTERING STUDIO", fontFamily = MonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = targetGold, letterSpacing = 1.sp)
                Text(masterFx.masterPresetName.uppercase(), fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = theme.textDim)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactPill(
                    label = if (masterFx.masterBypass) "RAW (A)" else "MASTER (B)",
                    enabled = true,
                    color = if (masterFx.masterBypass) LedAmberWarn else LedGreenSafe
                ) {
                    daw.setMasterFx { it.copy(masterBypass = !it.masterBypass) }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(theme.accentDim)
                        .border(0.8.dp, theme.accent, RoundedCornerShape(5.dp))
                        .clickable { DawThemeStore.cycleTheme() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(theme.mode.shortBadge, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = theme.accentSoft)
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPlaying) LedGreenSafe else theme.rackWell)
                        .border(0.8.dp, theme.borderSoft, RoundedCornerShape(6.dp))
                        .clickable { daw.engine.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Audition Master",
                        tint = if (isPlaying) theme.bgVoid else LedGreenSafe,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // === 1. Master Loudness Meter Bridge (LUFS / dBTP / Limiter GR) ===
            WavesRackUnitChassis(
                title = "LOUDNESS METER BRIDGE",
                subtitle = "TARGET ${"%.0f".format(masterFx.targetLufs)} LUFS • TRUE PEAK LIMITING",
                faceplateTop = Color(0xFF282B33),
                faceplateMid = Color(0xFF1A1D23),
                faceplateBottom = Color(0xFF111318),
                bezelColor = Color(0xFF565E6B),
                titleColor = targetGold,
                accentColor = if (meters.isClipping) LedRecordRed else LedGreenSafe,
                enabled = !masterFx.masterBypass,
                onToggleEnabled = { daw.setMasterFx { it.copy(masterBypass = !it.masterBypass) } }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WavesAmberLcdDigits(lufsText, "LUFS INT", if (meters.masterLufs > masterFx.targetLufs + 1.5f) LedRecordRed else targetGold, Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    WavesAmberLcdDigits(peakText, "PEAK dB", if (peakMax >= -0.3f) LedRecordRed else LedGreenSafe, Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    WavesAmberLcdDigits(grText, "LIM GR", if (meters.masterGrDb < -5f) LedAmberWarn else CyanStudio, Modifier.weight(1f))
                }

                // Visual Stereo Bar + Target Match Status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0C0F14))
                        .border(0.8.dp, Color(0xFF3E4652), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    La2aAnalogVuMeter(
                        valueDb = if (meters.masterGrDb < -0.2f) meters.masterGrDb else peakMax,
                        showOutputMode = meters.masterGrDb >= -0.2f,
                        modifier = Modifier.weight(1f).height(88.dp)
                    )
                    DualLedLadderMeter(
                        peakDbL = meters.masterPeakL,
                        peakDbR = meters.masterPeakR,
                        stereo = true,
                        segments = 16,
                        modifier = Modifier.width(30.dp).height(88.dp)
                    )
                }

                // One-Tap Auto Master Analyzer Button + Streaming Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFD99A1E), Color(0xFFF5C84C))))
                            .clickable(enabled = !isAutoMastering) { daw.runAutoMaster(masterFx.targetLufs) }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isAutoMastering) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF14110A))
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, "Auto Master", tint = Color(0xFF14110A), modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isAutoMastering) "ANALYZING..." else "AUTO MASTER (${"%.0f".format(masterFx.targetLufs)} LUFS)",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF14110A)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf("Spotify -14", "YouTube -14", "Apple -16", "Club -9", "Podcast -16", "Warm Tape").forEach { preset ->
                        CompactPill(preset.uppercase(), true, if (masterFx.masterPresetName == preset) targetGold else theme.textDim) {
                            daw.applyMasterPreset(preset)
                        }
                    }
                }
            }

            // === 1B. Real-Time 32-Band FFT, Lissajous Goniometer & Phase Correlation ===
            MasteringAnalyzerCard(meters = meters)

            // === 2. Master EQ & Air Shelf ===
            WavesRackUnitChassis(
                title = "MASTER EQ & AIR",
                subtitle = "LINEAR-FEEL TONAL BALANCE & HPF",
                faceplateTop = Color(0xFF3E4856),
                faceplateMid = Color(0xFF2B333E),
                faceplateBottom = Color(0xFF1D232B),
                bezelColor = Color(0xFF13171D),
                titleColor = Color(0xFFEAF3FC),
                accentColor = CyanStudio,
                enabled = masterFx.eqEnabled && !masterFx.masterBypass,
                onToggleEnabled = { daw.setMasterFx { it.copy(eqEnabled = !it.eqEnabled) } }
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("HPF", masterFx.hpfHz, 20f..140f, "${masterFx.hpfHz.roundToInt()}Hz", { v -> daw.setMasterFx { it.copy(hpfHz = v, eqEnabled = true) } }, defaultValue = 30f, accentColor = LedAmberWarn, size = 56.dp, enabled = masterFx.eqEnabled)
                    RotaryKnob("LOW", masterFx.lowDb, -9f..9f, "${"%.1f".format(masterFx.lowDb)}dB", { v -> daw.setMasterFx { it.copy(lowDb = v, eqEnabled = true) } }, defaultValue = 0f, accentColor = LedGreenSafe, size = 56.dp, bipolar = true, enabled = masterFx.eqEnabled)
                    RotaryKnob("MID", masterFx.midDb, -9f..9f, "${"%.1f".format(masterFx.midDb)}dB", { v -> daw.setMasterFx { it.copy(midDb = v, eqEnabled = true) } }, defaultValue = 0f, accentColor = CyanStudio, size = 56.dp, bipolar = true, enabled = masterFx.eqEnabled)
                    RotaryKnob("HIGH", masterFx.highDb, -9f..9f, "${"%.1f".format(masterFx.highDb)}dB", { v -> daw.setMasterFx { it.copy(highDb = v, eqEnabled = true) } }, defaultValue = 0f, accentColor = Color(0xFFC47BFF), size = 56.dp, bipolar = true, enabled = masterFx.eqEnabled)
                    RotaryKnob("AIR", masterFx.airDb, -6f..8f, "${"%.1f".format(masterFx.airDb)}dB", { v -> daw.setMasterFx { it.copy(airDb = v, eqEnabled = true) } }, defaultValue = 0f, accentColor = targetGold, size = 56.dp, bipolar = true, enabled = masterFx.eqEnabled)
                }
            }

            // === 3. Dynamics, Soothe Tamer, Tape Warmth & Stereo Width ===
            WavesRackUnitChassis(
                title = "GLUE • SOOTHE • TAPE • WIDTH",
                subtitle = "MASTER BUS CHARACTER & SPATIAL STAGE",
                faceplateTop = Color(0xFF4D473D),
                faceplateMid = Color(0xFF363129),
                faceplateBottom = Color(0xFF231F1A),
                bezelColor = Color(0xFF14110E),
                titleColor = Color(0xFFF6E8CE),
                accentColor = targetGold,
                enabled = !masterFx.masterBypass,
                onToggleEnabled = { daw.setMasterFx { it.copy(masterBypass = !it.masterBypass) } }
            ) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactPill(if (masterFx.compEnabled) "GLUE ON" else "GLUE OFF", true, if (masterFx.compEnabled) LedGreenSafe else theme.textDim) { daw.setMasterFx { it.copy(compEnabled = !it.compEnabled) } }
                    CompactPill(if (masterFx.sootheEnabled) "SOOTHE ON" else "SOOTHE OFF", true, if (masterFx.sootheEnabled) Color(0xFF42F0FF) else theme.textDim) { daw.setMasterFx { it.copy(sootheEnabled = !it.sootheEnabled) } }
                    CompactPill(if (masterFx.tapeEnabled) "TAPE ON" else "TAPE OFF", true, if (masterFx.tapeEnabled) LedAmberWarn else theme.textDim) { daw.setMasterFx { it.copy(tapeEnabled = !it.tapeEnabled) } }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RotaryKnob("COMP TH", masterFx.compThresholdDb, -30f..-2f, "${masterFx.compThresholdDb.roundToInt()}dB", { v -> daw.setMasterFx { it.copy(compThresholdDb = v, compEnabled = true) } }, defaultValue = -14f, accentColor = LedGreenSafe, size = 60.dp, enabled = masterFx.compEnabled)
                    RotaryKnob("SOOTHE", masterFx.sootheDepth, 0f..1f, "${(masterFx.sootheDepth * 100).roundToInt()}%", { v -> daw.setMasterFx { it.copy(sootheDepth = v, sootheEnabled = true) } }, defaultValue = 0.35f, accentColor = Color(0xFF42F0FF), size = 60.dp, enabled = masterFx.sootheEnabled)
                    RotaryKnob("TAPE", masterFx.tapeDrive, 0f..1f, "${(masterFx.tapeDrive * 100).roundToInt()}%", { v -> daw.setMasterFx { it.copy(tapeDrive = v, tapeEnabled = true) } }, defaultValue = 0.25f, accentColor = LedAmberWarn, size = 60.dp, enabled = masterFx.tapeEnabled)
                    RotaryKnob("WIDTH", masterFx.stereoWidth, 0f..2f, "${(masterFx.stereoWidth * 100).roundToInt()}%", { v -> daw.setMasterFx { it.copy(stereoWidth = v) } }, defaultValue = 1.0f, accentColor = Color(0xFFC47BFF), size = 60.dp)
                }
            }

            // === 4. True-Peak Loudness Maximizer & Brickwall Limiter ===
            WavesRackUnitChassis(
                title = "TRUE-PEAK MAXIMIZER",
                subtitle = "LOUDNESS DRIVE & BRICKWALL CEILING",
                faceplateTop = Color(0xFFD6D0BE),
                faceplateMid = Color(0xFFBAB4A2),
                faceplateBottom = Color(0xFF9C9684),
                bezelColor = Color(0xFF474338),
                titleColor = Color(0xFF1A1812),
                accentColor = LedRecordRed,
                enabled = true,
                onToggleEnabled = { daw.setMasterFx { it.copy(masterBypass = !it.masterBypass) } }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181613))
                        .border(1.dp, Color(0xFF666052), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WavesVerticalRackFader("DRIVE", masterFx.limiterDriveDb, 0f..14f, "+${"%.1f".format(masterFx.limiterDriveDb)}dB", LedAmberWarn, 0f, { v -> daw.setMasterFx { it.copy(limiterDriveDb = v) } }, height = 122.dp)
                    WavesVerticalRackFader("CEILING", masterFx.limiterCeilingDb, -6f..-0.1f, "${"%.1f".format(masterFx.limiterCeilingDb)}dB", LedRecordRed, -1.0f, { v -> daw.setMasterFx { it.copy(limiterCeilingDb = v) } }, height = 122.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("LIMIT GR", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = LedAmberWarn)
                        DualLedLadderMeter(peakDbL = (-meters.masterGrDb * 2.5f - 48f).coerceIn(-48f, 3f), peakDbR = (-meters.masterGrDb * 2.5f - 48f).coerceIn(-48f, 3f), stereo = false, segments = 16, modifier = Modifier.width(22.dp).height(122.dp))
                    }
                    WavesRockerSwitch("-1.0", "-0.3", masterFx.limiterCeilingDb >= -0.5f, LedRecordRed) { hot ->
                        daw.setMasterFx { it.copy(limiterCeilingDb = if (hot) -0.3f else -1.0f) }
                    }
                }
            }
        }

        // Bottom Master Export Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.navBarBg)
                .border(0.8.dp, theme.border)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(theme.accent)
                    .clickable(enabled = !isExporting) { daw.bounceMixdown(ExportFormat.WAV, shareAfter = false) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isExporting) "RENDERING..." else "MASTER WAV", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = theme.bgVoid)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF334155))
                    .border(0.8.dp, CyanStudio.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                    .clickable(enabled = !isExporting) { daw.exportStems() }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("STEMS WAV", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CyanStudio)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LedGreenSafe)
                    .clickable(enabled = !isExporting) { daw.bounceMixdown(ExportFormat.MP3, shareAfter = true) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("SHARE MP3", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0A140C))
            }
        }
    }
}
