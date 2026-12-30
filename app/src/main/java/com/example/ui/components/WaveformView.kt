package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.audio.EditorRegion
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder

@Composable
fun LiveWaveformStrip(
    bars: List<Float>,
    isRecording: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 76.dp
) {
    RecessedWell(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val midY = size.height / 2f
            // Center baseline
            drawLine(
                color = MetallicBorder.copy(alpha = 0.55f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.5f
            )
            if (bars.isEmpty()) return@Canvas

            val maxSlots = 110
            val slotWidth = size.width / maxSlots
            val barWidth = (slotWidth * 0.62f).coerceAtLeast(2f)
            val startSlot = (maxSlots - bars.size).coerceAtLeast(0)

            bars.forEachIndexed { idx, amp ->
                val x = (startSlot + idx) * slotWidth + slotWidth * 0.5f
                val halfH = (amp.coerceIn(0.03f, 1f) * midY * 0.92f)
                val color = when {
                    amp > 0.90f -> LedRecordRed
                    amp > 0.72f -> LedAmberWarn
                    isRecording -> CyanStudio
                    else -> BrushedSilverDim
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x - barWidth / 2f, midY - halfH),
                    size = Size(barWidth, halfH * 2f),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

@Composable
fun EditorWaveformCanvas(
    bars: List<Float>,
    playheadFraction: Float,
    trimStartFraction: Float,
    trimEndFraction: Float,
    regions: List<EditorRegion>,
    totalFrames: Int,
    selectedRegionId: Int?,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 152.dp
) {
    RecessedWell(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                }
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // Highlight selected region
            if (totalFrames > 0) {
                regions.forEach { region ->
                    val rx1 = (region.startFrame.toFloat() / totalFrames) * w
                    val rx2 = (region.endFrame.toFloat() / totalFrames) * w
                    if (region.id == selectedRegionId) {
                        drawRect(
                            color = CyanStudio.copy(alpha = 0.12f),
                            topLeft = Offset(rx1, 0f),
                            size = Size((rx2 - rx1).coerceAtLeast(1f), h)
                        )
                    }
                    // Region split markers
                    if (region.startFrame > 0) {
                        drawLine(
                            color = LedAmberWarn,
                            start = Offset(rx1, 0f),
                            end = Offset(rx1, h),
                            strokeWidth = 2.5f
                        )
                    }
                }
            }

            // Shade outside trim range
            val tsX = trimStartFraction.coerceIn(0f, 1f) * w
            val teX = trimEndFraction.coerceIn(0f, 1f) * w
            if (tsX > 1f) {
                drawRect(Color.Black.copy(alpha = 0.55f), Offset.Zero, Size(tsX, h))
            }
            if (teX < w - 1f) {
                drawRect(Color.Black.copy(alpha = 0.55f), Offset(teX, 0f), Size(w - teX, h))
            }

            // Center line
            drawLine(MetallicBorder.copy(alpha = 0.5f), Offset(0f, midY), Offset(w, midY), 1f)

            // Waveform bars
            if (bars.isNotEmpty()) {
                val slotW = w / bars.size
                val barW = (slotW * 0.64f).coerceAtLeast(2f)
                bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / bars.size
                    val x = idx * slotW + slotW * 0.5f
                    val halfH = (amp.coerceIn(0.04f, 1f) * midY * 0.90f)
                    val inTrim = frac in trimStartFraction..trimEndFraction
                    val passed = frac <= playheadFraction
                    val color = when {
                        !inTrim -> BrushedSilverDim.copy(alpha = 0.25f)
                        passed -> CyanStudio
                        else -> BrushedSilverBright.copy(alpha = 0.72f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x - barW / 2f, midY - halfH),
                        size = Size(barW, halfH * 2f),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            // Trim edge brackets
            drawLine(LedAmberWarn, Offset(tsX, 0f), Offset(tsX, h), 3.5f)
            drawLine(LedAmberWarn, Offset(teX, 0f), Offset(teX, h), 3.5f)

            // Playhead line + handle dot
            val phX = playheadFraction.coerceIn(0f, 1f) * w
            drawLine(
                brush = Brush.verticalGradient(listOf(BrushedSilverBright, CyanStudio)),
                start = Offset(phX, 0f),
                end = Offset(phX, h),
                strokeWidth = 3f
            )
            drawCircle(
                color = CyanStudio,
                radius = 7f,
                center = Offset(phX, 7f)
            )
        }
    }
}
