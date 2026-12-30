package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioVoid
import kotlin.math.abs

/**
 * Authentic Waves-style Metallic Hardware Rack Unit Chassis:
 * - Brushed metallic anodized faceplate gradient (Silver, Gunmetal, Olive LA-2A, Vintage Copper/Orange, Slate Blue)
 * - 4 Corner slotted hex rack-mount screws + rack ear bevel edges
 * - Engraved top Waves-style control strip with Brand plate, IN/BYP jewel LED, and ST indicator
 */
@Composable
fun WavesRackUnitChassis(
    title: String,
    subtitle: String,
    faceplateTop: Color,
    faceplateMid: Color,
    faceplateBottom: Color,
    bezelColor: Color,
    titleColor: Color,
    accentColor: Color,
    enabled: Boolean,
    onToggleEnabled: () -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(faceplateTop, faceplateMid, faceplateBottom))
            )
            .border(2.dp, bezelColor, RoundedCornerShape(10.dp))
    ) {
        // Subtle brushed horizontal grain strip header + top corner rack screws
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.12f))))
                .border(0.8.dp, Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            // Left & right top rack screws
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RackScrew()
                    Column {
                        Text(
                            text = title,
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = subtitle,
                            fontFamily = MonoFontFamily,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleColor.copy(alpha = 0.65f),
                            letterSpacing = 0.7.sp
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    // Stereo badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("ST", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = titleColor.copy(alpha = 0.8f))
                    }
                    // Hardware IN / BYP LED power switch
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF17191D))
                            .border(1.dp, Color(0xFF6B707A), RoundedCornerShape(4.dp))
                            .clickable(onClick = onToggleEnabled)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (enabled) accentColor else Color(0xFF3A3D42))
                                .border(0.8.dp, Color.Black, CircleShape)
                        )
                        Text(
                            text = if (enabled) "IN" else "BYP",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) Color.White else Color(0xFF8A8F99)
                        )
                    }
                    RackScrew()
                }
            }
        }

        // Main Rack Faceplate Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.weight(1f) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            content = content
        )

        // Bottom Rack Strip with matching slotted screws & engraved model stamp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.22f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RackScrew()
            Text(
                text = "KOBIR AUDIO LABS • LOW-LATENCY 64-BIT DSP",
                fontFamily = MonoFontFamily,
                fontSize = 6.5.sp,
                color = titleColor.copy(alpha = 0.45f),
                letterSpacing = 1.sp
            )
            RackScrew()
        }
    }
}

@Composable
private fun RackScrew() {
    Canvas(modifier = Modifier.size(11.dp)) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.48f
        drawCircle(Color(0xFF14161A), r, c)
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFFD5DCE4), Color(0xFF5A616C)), Offset.Zero, Offset(size.width, size.height)),
            radius = r * 0.85f,
            center = c
        )
        drawLine(Color(0xFF23262C), Offset(c.x - r * 0.55f, c.y + r * 0.42f), Offset(c.x + r * 0.55f, c.y - r * 0.42f), strokeWidth = 1.5f)
    }
}

/**
 * Recessed CRT / Glass Digital Analyzer & Screen Bezel used across Waves Q10 / RDeEsser / H-Reverb / Waves Tune.
 */
@Composable
fun WavesLcdBezel(
    modifier: Modifier = Modifier,
    bgColor: Color = Color(0xFF0A0F16),
    borderAccent: Color = Color(0xFF454E5C),
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(2.dp, Color(0xFF181C22), RoundedCornerShape(6.dp))
            .border(1.dp, borderAccent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
    ) {
        content()
    }
}

/**
 * Compact Hardware Vertical Rack Fader with engraved tick scale, metallic bevel cap,
 * and recessed glowing LED LCD value readout underneath (modeled after Waves Q10 / RDeEsser / L2).
 */
@Composable
fun WavesVerticalRackFader(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    accentColor: Color,
    defaultValue: Float,
    onValueChange: (Float) -> Unit,
    labelColor: Color = Color(0xFFE6EAF0),
    height: Dp = 132.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(valueRange)
    val currentVal by rememberUpdatedState(value)
    val norm = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = labelColor, maxLines = 1)
        Canvas(
            modifier = Modifier
                .width(38.dp)
                .height(height)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { currentOnChange(defaultValue) },
                        onTap = { off ->
                            val padY = 12.dp.toPx()
                            val trackH = (size.height - padY * 2f).coerceAtLeast(1f)
                            val t = (1f - (off.y - padY) / trackH).coerceIn(0f, 1f)
                            currentOnChange(currentRange.start + t * (currentRange.endInclusive - currentRange.start))
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, dragY ->
                        change.consume()
                        val padY = 12.dp.toPx()
                        val trackH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val span = currentRange.endInclusive - currentRange.start
                        currentOnChange((currentVal - (dragY / trackH) * span).coerceIn(currentRange.start, currentRange.endInclusive))
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val padY = 12.dp.toPx()
            val trackH = (h - padY * 2f).coerceAtLeast(1f)

            // Recessed slot well
            drawRoundRect(Color(0xFF0A0C0F), Offset(cx - 2.5.dp.toPx(), padY), Size(5.dp.toPx(), trackH), CornerRadius(2.dp.toPx()))

            // Precision ticks on both sides
            for (i in 0..8) {
                val ty = padY + (i / 8f) * trackH
                val major = i == 0 || i == 4 || i == 8
                val tickLen = if (major) 6.dp.toPx() else 3.5.dp.toPx()
                val col = if (i == 4 && valueRange.start < 0f) accentColor.copy(alpha = 0.8f) else labelColor.copy(alpha = 0.4f)
                drawLine(col, Offset(cx - 5.dp.toPx() - tickLen, ty), Offset(cx - 5.dp.toPx(), ty), strokeWidth = 1f)
                drawLine(col, Offset(cx + 5.dp.toPx(), ty), Offset(cx + 5.dp.toPx() + tickLen, ty), strokeWidth = 1f)
            }

            // Fill bar
            val thumbY = padY + (1f - norm) * trackH
            drawRoundRect(
                color = if (enabled) accentColor.copy(alpha = 0.85f) else Color.Gray.copy(alpha = 0.35f),
                topLeft = Offset(cx - 1.5.dp.toPx(), thumbY),
                size = Size(3.dp.toPx(), (padY + trackH - thumbY).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )

            // Metallic machined fader cap
            val cw = 26.dp.toPx()
            val ch = 15.dp.toPx()
            val ct = thumbY - ch * 0.5f
            val cl = cx - cw * 0.5f
            drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(cl + 1f, ct + 2.dp.toPx()), Size(cw, ch), CornerRadius(3.dp.toPx()))
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFE0E6EE), Color(0xFF838B96), Color(0xFF4D545E), Color(0xFFBFC6D0)), ct, ct + ch),
                topLeft = Offset(cl, ct),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(cl, ct), Size(cw, ch), CornerRadius(3.dp.toPx()), style = Stroke(0.8f))
            drawLine(if (enabled) accentColor else Color.DarkGray, Offset(cl + 3.dp.toPx(), thumbY), Offset(cl + cw - 3.dp.toPx(), thumbY), strokeWidth = 2.dp.toPx())
        }
        // Recessed mini LCD digital value pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0A0D12))
                .border(0.7.dp, Color(0xFF464D58), RoundedCornerShape(3.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(valueText, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = if (enabled) accentColor else Color.Gray, maxLines = 1)
        }
    }
}

/**
 * Glowing 7-segment-style dark amber LCD readout box (modeled after Waves H-Delay & H-Comp!).
 */
@Composable
fun WavesAmberLcdDigits(
    valueText: String,
    unitLabel: String,
    glowColor: Color = LedAmberWarn,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0B0A08))
            .border(1.5.dp, Color(0xFF3E352B), RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = valueText,
            fontFamily = MonoFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = glowColor,
            letterSpacing = 2.sp
        )
        Text(
            text = unitLabel,
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = glowColor.copy(alpha = 0.7f),
            letterSpacing = 1.2.sp
        )
    }
}

/**
 * Authentic metallic 2-way rocker switch pill (COMP/LIMIT, GR/OUT, AUDIO/LISTEN, SYNC/FREE).
 */
@Composable
fun WavesRockerSwitch(
    leftLabel: String,
    rightLabel: String,
    isRight: Boolean,
    accent: Color,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF14161A))
            .border(1.2.dp, Color(0xFF6B717C), RoundedCornerShape(4.dp))
    ) {
        Box(
            modifier = Modifier
                .background(if (!isRight) accent else Color.Transparent)
                .clickable { onToggle(false) }
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(leftLabel, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (!isRight) StudioVoid else Color(0xFFAEB4C0))
        }
        Box(
            modifier = Modifier
                .background(if (isRight) accent else Color.Transparent)
                .clickable { onToggle(true) }
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(rightLabel, fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (isRight) StudioVoid else Color(0xFFAEB4C0))
        }
    }
}
