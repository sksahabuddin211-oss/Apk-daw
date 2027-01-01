package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.ExportFormat
import com.example.audio.ExportSettings
import com.example.audio.LoudnessTarget
import com.example.ui.theme.MonoFontFamily

/**
 * Dedicated Brushed-Silver & Charcoal Export / Render Window for Kobir Studio DAW.
 */
@Composable
fun DawExportDialog(
    defaultTitle: String,
    trackCount: Int,
    durationMs: Long,
    isExporting: Boolean,
    exportProgress: Float,
    onExportMaster: (title: String, settings: ExportSettings, shareAfter: Boolean) -> Unit,
    onExportStems: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(defaultTitle) { mutableStateOf(defaultTitle.ifBlank { "Kobir DAW Master" }) }
    var format by remember { mutableStateOf(ExportFormat.WAV) }
    var sampleRate by remember { mutableIntStateOf(48000) }
    var bitDepth by remember { mutableStateOf(BitDepth.PCM_24) }
    var channels by remember { mutableStateOf(ChannelMode.STEREO) }
    var mp3Bitrate by remember { mutableIntStateOf(320) }
    var normalize by remember { mutableStateOf(false) }
    var loudnessTarget by remember { mutableStateOf(LoudnessTarget.STREAMING_14) }
    var dither by remember { mutableStateOf(true) }

    val durSec = (durationMs / 1000L).coerceAtLeast(0L)
    val durText = "%02d:%02d".format(durSec / 60L, durSec % 60L)

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 580.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFDDE1E7), Color(0xFFB5BCC6))))
                .border(1.5.dp, Color(0xFF5D6572), RoundedCornerShape(12.dp))
        ) {
            // Brushed silver title header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFC2C8D1))))
                    .border(0.8.dp, Color(0xFF7B8391))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = Color(0xFF0A74DA), modifier = Modifier.size(18.dp))
                    Column {
                        Text("EXPORT & RENDER MIXDOWN", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F))
                        Text("$trackCount track(s) • Length $durText • Custom Master FX Active", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF47505E))
                    }
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF232830))
                        .clickable(enabled = !isExporting, onClick = onDismiss)
                        .testTag("export_dialog_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, "Close Export", tint = Color(0xFFE4E8EE), modifier = Modifier.size(16.dp))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // File Name Input
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("FILE NAME", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832), modifier = Modifier.width(86.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF181C22))
                            .border(1.dp, Color(0xFF566070), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it.take(40) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color(0xFFF2F5F9), fontWeight = FontWeight.Bold),
                            cursorBrush = SolidColor(Color(0xFF38BDF8)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Format + Channels Row
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("FORMAT", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832), modifier = Modifier.width(62.dp))
                        ExportFormat.entries.forEach { f ->
                            SilverOptionPill(f.label, format == f) { format = f }
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("CH", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832))
                        ChannelMode.entries.forEach { ch ->
                            SilverOptionPill(ch.label.uppercase(), channels == ch) { channels = ch }
                        }
                    }
                }

                // Sample Rate + Bit Depth / Bitrate
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("RATE", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832), modifier = Modifier.width(62.dp))
                        listOf(44100, 48000, 96000).forEach { sr ->
                            SilverOptionPill("${sr / 1000}${if (sr == 44100) ".1" else ""}k", sampleRate == sr) { sampleRate = sr }
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (format == ExportFormat.WAV) {
                            Text("DEPTH", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832))
                            BitDepth.entries.forEach { bd ->
                                SilverOptionPill(bd.label.replace(" bit", "b"), bitDepth == bd) { bitDepth = bd }
                            }
                        } else {
                            Text("KBPS", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832))
                            listOf(128, 192, 256, 320).forEach { br ->
                                SilverOptionPill("$br", mp3Bitrate == br) { mp3Bitrate = br }
                            }
                        }
                    }
                }

                // Loudness Target (BS.1770-4) & TPDF Dither
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("LOUDNESS", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832), modifier = Modifier.width(62.dp))
                    LoudnessTarget.entries.forEach { target ->
                        SilverOptionPill(
                            label = target.label,
                            selected = loudnessTarget == target,
                            activeColor = Color(0xFF0A74DA)
                        ) {
                            loudnessTarget = target
                            if (target != LoudnessTarget.OFF) normalize = false
                        }
                    }
                }

                // Peak Normalize + TPDF Dither row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("PEAK NORM", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF222832))
                        SilverOptionPill(if (normalize) "-1 dBTP" else "OFF", normalize, activeColor = Color(0xFF16A34A)) {
                            normalize = !normalize
                            if (normalize) loudnessTarget = LoudnessTarget.OFF
                        }
                        if (format == ExportFormat.WAV) {
                            SilverOptionPill(if (dither) "TPDF ON" else "DITHER OFF", dither, activeColor = Color(0xFF7C3AED)) {
                                dither = !dither
                            }
                        }
                    }
                    if (isExporting) {
                        Text("RENDERING ${(exportProgress * 100).toInt()}%", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0A74DA))
                    } else {
                        Text("4x TP SAFE • 2ms FADE", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                    }
                }

                if (isExporting) {
                    LinearProgressIndicator(
                        progress = { exportProgress.coerceIn(0.05f, 1f) },
                        color = Color(0xFF0A74DA),
                        trackColor = Color(0xFF232830),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                }

                Spacer(Modifier.height(2.dp))

                // Action Buttons Row
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportActionBtn(
                        label = "EXPORT ${format.label}",
                        icon = Icons.Rounded.Download,
                        bg = Brush.verticalGradient(listOf(Color(0xFF2490FF), Color(0xFF0460C4))),
                        border = Color(0xFF66B8FF),
                        enabled = !isExporting,
                        modifier = Modifier.weight(1.3f).testTag("export_confirm_master")
                    ) {
                        onExportMaster(
                            title,
                            ExportSettings(
                                format = format,
                                sampleRate = sampleRate,
                                bitDepth = bitDepth,
                                channels = channels,
                                mp3BitrateKbps = mp3Bitrate,
                                normalize = normalize,
                                loudnessTarget = loudnessTarget,
                                truePeakGuard = true,
                                dither = dither
                            ),
                            false
                        )
                    }
                    ExportActionBtn(
                        label = "STEMS WAV",
                        icon = Icons.Rounded.GraphicEq,
                        bg = Brush.verticalGradient(listOf(Color(0xFF3E4654), Color(0xFF222730))),
                        border = Color(0xFF6C7686),
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f).testTag("export_stems_btn")
                    ) { onExportStems() }
                    ExportActionBtn(
                        label = "SHARE",
                        icon = Icons.Rounded.Share,
                        bg = Brush.verticalGradient(listOf(Color(0xFF2AD156), Color(0xFF159138))),
                        border = Color(0xFF6EEB8F),
                        enabled = !isExporting,
                        modifier = Modifier.weight(0.95f).testTag("export_share_btn")
                    ) {
                        onExportMaster(
                            title,
                            ExportSettings(
                                format = format,
                                sampleRate = sampleRate,
                                bitDepth = bitDepth,
                                channels = channels,
                                mp3BitrateKbps = mp3Bitrate,
                                normalize = normalize,
                                loudnessTarget = loudnessTarget,
                                truePeakGuard = true,
                                dither = dither
                            ),
                            true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SilverOptionPill(
    label: String,
    selected: Boolean,
    activeColor: Color = Color(0xFF0A74DA),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (selected) activeColor else Color(0xFF262B34)
            )
            .border(
                width = 1.dp,
                color = if (selected) Color.White.copy(alpha = 0.7f) else Color(0xFF555E6C),
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun ExportActionBtn(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Brush,
    border: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(42.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) bg else SolidColor(Color(0xFF6B7380)))
            .border(1.dp, if (enabled) border else Color(0xFF8C94A1), RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}
