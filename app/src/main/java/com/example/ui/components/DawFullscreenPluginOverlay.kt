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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawFxPlugin
import com.example.audio.DawPluginType
import com.example.audio.KobirV2Store
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.flow.StateFlow

/**
 * Zero-scroll full-screen plugin editor overlay displayed over the mounted DAW timeline.
 * Works uniformly for Track FX slots, Custom Bus FX slots, Master Bus FX slots, and AUX Verb/Delay.
 */
@Composable
fun DawFullscreenPluginOverlay(
    backLabel: String,
    ownerLabel: String,
    slotIndex: Int?,
    plugin: DawFxPlugin?,
    auxType: DawPluginType? = null,
    canPrevNext: Boolean,
    isPlaying: Boolean,
    positionMs: Long = 0L,
    positionMsFlow: StateFlow<Long>? = null,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleEnabled: () -> Unit,
    onChangePlugin: () -> Unit,
    onRemovePlugin: () -> Unit,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit
) {
    val activeType = auxType ?: plugin?.type ?: return
    val activePluginId = when (auxType) {
        DawPluginType.KOBIR_VINTAGE_VERB -> KobirV2Store.AUX_REVERB_PLUGIN_ID
        DawPluginType.KOBIR_H_DELAY -> KobirV2Store.AUX_DELAY_PLUGIN_ID
        else -> plugin?.id ?: return
    }
    val accent = slideUpPluginAccent(activeType)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0D))
    ) {
        // Slim brushed-silver metallic top strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFC0C7D2))))
                .border(0.8.dp, Color(0xFF5D6572))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF3A3F48), Color(0xFF20242A))))
                    .border(0.9.dp, Color(0xFF14181F), RoundedCornerShape(4.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("fs_plugin_back_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(13.dp))
                Text(backLabel, fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF181C22))
                    .border(1.dp, accent, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val badge = if (slotIndex != null && auxType == null) {
                    "${ownerLabel.take(10)} S${slotIndex + 1} • ${activeType.shortCode.uppercase()}"
                } else {
                    "$ownerLabel • ${activeType.shortCode.uppercase()}"
                }
                Text(badge, fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = accent)
            }

            if (auxType == null && plugin != null) {
                if (canPrevNext) {
                    OverlayIconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prev", Color.White, onPrev)
                    OverlayIconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next", Color.White, onNext)
                }
                OverlayTextBtn(
                    icon = if (plugin.enabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    label = if (plugin.enabled) "ON" else "BYP",
                    tint = if (plugin.enabled) Color(0xFF4ADE80) else Color(0xFFFF5252),
                    onClick = onToggleEnabled
                )
                OverlayTextBtn(Icons.Rounded.SwapHoriz, "SWAP", Color(0xFF4DD2FF), onChangePlugin)
                OverlayTextBtn(Icons.Rounded.Close, "DEL", Color(0xFFFCA5A5), onRemovePlugin)
            }

            Spacer(Modifier.width(4.dp))

            OverlayIconBtn(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                desc = "Play/Pause",
                tint = Color(0xFF39E65C),
                onClick = onTogglePlay
            )
            OverlayIconBtn(Icons.Rounded.Stop, "Stop", Color(0xFFFFC107), onStop)

            OverlayClockText(positionMs = positionMs, positionMsFlow = positionMsFlow)
        }

        // Full-screen plugin face body (zero scroll)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            when (activeType) {
                DawPluginType.KOBIR_PRO_Q -> KobirProQFace(pluginId = activePluginId)
                DawPluginType.KOBIR_PRO_DS -> KobirProDsFace(pluginId = activePluginId)
                DawPluginType.KOBIR_CLARITY_AI -> KobirClarityAiFace(pluginId = activePluginId)
                DawPluginType.KOBIR_FRESH_AIR -> KobirFreshAirFace(pluginId = activePluginId)
                DawPluginType.KOBIR_VINTAGE_VERB -> KobirVintageVerbFace(pluginId = activePluginId)
                DawPluginType.KOBIR_H_DELAY -> KobirHDelayFace(pluginId = activePluginId)
                DawPluginType.KOBIR_CLA_2A -> KobirCla2aFace(pluginId = activePluginId)
                DawPluginType.KOBIR_PRO_C2 -> KobirProC2Face(pluginId = activePluginId)
                DawPluginType.KOBIR_MASTER_LEVEL -> KobirMasterLevelFace(pluginId = activePluginId)
                else -> KobirProRackFace(pluginId = activePluginId, pluginType = activeType)
            }
        }
    }
}

@Composable
private fun OverlayIconBtn(icon: ImageVector, desc: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF232830))
            .border(0.8.dp, Color(0xFF4B5563), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun OverlayClockText(positionMs: Long, positionMsFlow: StateFlow<Long>?) {
    val livePos = if (positionMsFlow != null) {
        val v by positionMsFlow.collectAsStateWithLifecycle()
        v
    } else {
        positionMs
    }
    Text(
        text = formatAemClock(livePos),
        fontFamily = MonoFontFamily,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF4DD2FF),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0E1218))
            .border(0.9.dp, Color(0xFF4B5563), RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun OverlayTextBtn(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF232830))
            .border(0.8.dp, Color(0xFF4B5563), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(12.dp))
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}
