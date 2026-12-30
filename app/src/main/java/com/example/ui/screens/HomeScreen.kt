package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RecordingEntity
import com.example.data.StudioSettings
import com.example.ui.StudioRoute
import com.example.ui.components.KobirVinylLogo
import com.example.ui.components.StudioBadge
import com.example.ui.theme.LocalDawTheme

/**
 * Clean, distraction-free Home Screen featuring strictly:
 * 1. Brand Header (Logo + KOBIR STUDIO + Settings)
 * 2. AUDIO RECORDING Card (opens Recorder unchanged)
 * 3. KOBIR DAW Card (opens full-screen Landscape Multitrack DAW)
 */
@Composable
fun HomeScreen(
    settings: StudioSettings,
    @Suppress("UNUSED_PARAMETER") recentRecordings: List<RecordingEntity>,
    onNavigate: (StudioRoute) -> Unit,
    @Suppress("UNUSED_PARAMETER") onPlayRecent: (RecordingEntity) -> Unit,
    onOpenSettings: () -> Unit
) {
    val theme = LocalDawTheme.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal Top Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioBadge(text = "LOGIC PRO ENGINE", accent = theme.accent)
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("home_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = theme.textMid
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        KobirVinylLogo(size = 150.dp)
        Spacer(Modifier.height(16.dp))

        Text(
            text = "KOBIR STUDIO",
            style = MaterialTheme.typography.displaySmall,
            color = theme.textBright,
            letterSpacing = 3.2.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Professional Audio Workstation",
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textMid,
            letterSpacing = 0.8.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(34.dp))

        // 1. AUDIO RECORDING SECTION (opens Recorder screen unchanged)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(theme.panelLight, theme.panelMid, theme.panelDark)
                    )
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        listOf(theme.meterClip.copy(alpha = 0.85f), theme.border, theme.accent.copy(alpha = 0.45f))
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable { onNavigate(StudioRoute.RECORDER) }
                .testTag("home_audio_recording_card")
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_mic_studio),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.25f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                theme.bgVoid.copy(alpha = 0.92f),
                                theme.bgCharcoal.copy(alpha = 0.72f),
                                theme.bgVoid.copy(alpha = 0.45f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(theme.meterClip.copy(alpha = 0.35f), theme.bgVoid)
                            )
                        )
                        .border(1.6.dp, theme.meterClip.copy(alpha = 0.9f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Open Audio Recorder",
                        tint = theme.meterClip,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RECORD",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = theme.textBright,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Analog VU Meter • Live Waveform",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textMid
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioBadge("${settings.sampleRate / 1000} kHz", accent = theme.accent)
                        StudioBadge(settings.bitDepth.label, accent = theme.accentSoft)
                        StudioBadge(settings.channels.label, accent = theme.textMid)
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = theme.meterClip,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // 2. KOBIR DAW SECTION (opens full-screen Landscape Multitrack DAW)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1D2C3F), theme.panelDark, theme.bgVoid)
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(theme.accent, theme.accentSoft.copy(alpha = 0.65f), theme.border)
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable { onNavigate(StudioRoute.EDITOR) }
                .testTag("home_kobir_daw_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(theme.accent.copy(alpha = 0.36f), theme.bgVoid)
                            )
                        )
                        .border(1.6.dp, theme.accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Open Kobir DAW",
                        tint = theme.accentSoft,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "KOBIR DAW",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = theme.textBright,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Multitrack • 10-Slot FX • Mixer • Master",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textMid
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioBadge("LANDSCAPE", accent = theme.accent)
                        StudioBadge("1.3ms LOW", accent = theme.meterGood)
                        StudioBadge("PRO VOCAL", accent = theme.meterWarn)
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = theme.accentSoft,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
