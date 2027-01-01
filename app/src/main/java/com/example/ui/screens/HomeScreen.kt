package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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

/**
 * Minimal frosted brushed-silver Home Screen matching the exact user mockup:
 * - Centered metallic KOBIR DAW disc icon
 * - Wide-tracked uppercase "KOBIR DAW" wordmark
 * - Strictly two frosted-silver pill buttons side by side:
 *   1. Red Mic  | RECORD   (opens Portrait Recorder)
 *   2. Blue EQ  | KOBIR DAW (opens Landscape Multitrack DAW)
 */
@Composable
fun HomeScreen(
    @Suppress("UNUSED_PARAMETER") settings: StudioSettings,
    @Suppress("UNUSED_PARAMETER") recentRecordings: List<RecordingEntity>,
    onNavigate: (StudioRoute) -> Unit,
    @Suppress("UNUSED_PARAMETER") onPlayRecent: (RecordingEntity) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenSettings: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val isCompactHeight = maxHeight < 420.dp
        val iconSize = if (isCompactHeight) 142.dp else 174.dp
        val pillHeight = if (isCompactHeight) 56.dp else 64.dp
        val pillWidth = if (isCompactHeight) 202.dp else 224.dp

        // Brushed frosted silver-blue metallic radial background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.44f)
            val radius = maxOf(size.width, size.height) * 0.72f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFEDF1F6),
                        Color(0xFFD5DCE6),
                        Color(0xFFB5BFC9),
                        Color(0xFF8C97A6)
                    ),
                    center = center,
                    radius = radius
                )
            )
            // Subtle horizontal brushed-metal grain
            val step = 6f
            var y = 0f
            while (y < size.height) {
                val alpha = if (((y / step).toInt() % 3) == 0) 0.045f else 0.02f
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(iconSize)
                    .shadow(
                        elevation = 22.dp,
                        shape = RoundedCornerShape(iconSize * 0.24f),
                        ambientColor = Color(0x661C2430),
                        spotColor = Color(0x881C2430)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_kobir_vinyl_logo),
                    contentDescription = "Kobir DAW",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(if (isCompactHeight) 14.dp else 20.dp))

            Text(
                text = "KOBIR DAW",
                color = Color(0xFF1F2630),
                fontSize = if (isCompactHeight) 22.sp else 26.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(if (isCompactHeight) 24.dp else 32.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostedHomePillButton(
                    label = "RECORD",
                    icon = Icons.Outlined.Mic,
                    iconTint = Color(0xFFF03E3E),
                    width = pillWidth,
                    height = pillHeight,
                    testTag = "home_audio_recording_card",
                    onClick = { onNavigate(StudioRoute.RECORDER) }
                )
                FrostedHomePillButton(
                    label = "KOBIR DAW",
                    icon = Icons.Rounded.Tune,
                    iconTint = Color(0xFF0A84FF),
                    width = pillWidth,
                    height = pillHeight,
                    testTag = "home_kobir_daw_card",
                    onClick = { onNavigate(StudioRoute.EDITOR) }
                )
            }
        }
    }
}

@Composable
private fun FrostedHomePillButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = 650f),
        label = "home_pill_scale"
    )
    val shape = RoundedCornerShape(height / 2f)

    Box(
        modifier = Modifier
            .scale(scale)
            .width(width)
            .height(height)
            .shadow(
                elevation = if (pressed) 4.dp else 10.dp,
                shape = shape,
                ambientColor = Color(0x331B2430),
                spotColor = Color(0x441B2430)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xE8EEF2F7),
                        Color(0xCCD2D8E2),
                        Color(0xBDC0C7D2)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color(0xEEFFFFFF),
                        Color(0x66FFFFFF),
                        Color(0x668C95A3)
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = iconTint.copy(alpha = 0.25f)),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(14.dp))
            Box(
                modifier = Modifier
                    .width(1.2.dp)
                    .height(height * 0.44f)
                    .background(Color(0xFF7D8796).copy(alpha = 0.55f))
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = label,
                color = Color(0xFF1F2630),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                maxLines = 1
            )
        }
    }
}
