package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AutomationPoint
import com.example.audio.EditorMarker
import com.example.audio.EditorRegion
import com.example.audio.EditorRulerMode
import com.example.audio.EditorTool
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// Authentic Logic Pro region color palette (Blue, Emerald, Teal, Purple, Amber, Coral)
val DawRegionColors = listOf(
    Color(0xFF0A84FF),
    Color(0xFF30D158),
    Color(0xFF40C8E0),
    Color(0xFFBF5AF2),
    Color(0xFFFF9F0A),
    Color(0xFFFF453A)
)

fun regionColor(index: Int): Color = DawRegionColors[index.coerceAtLeast(0) % DawRegionColors.size]

/**
 * Full multi-zoom Logic Pro style DAW Timeline:
 * - Time or Bars|Beats Ruler
 * - Yellow Cycle/Loop Range bar
 * - Marker flags lane
 * - Color-coded Region blocks with header strip, Mute/Reverse indicators & Fade ramps
 * - High-resolution Mono or Stereo L/R waveform rendering
 * - Volume Automation yellow rubber-band curve & editable nodes
 * - Crisp vertical Playhead + Overview Mini-Map Scrubber
 */
@Composable
fun DawTimelineView(
    peaksL: List<Float>,
    peaksR: List<Float>,
    miniBars: List<Float>,
    totalFrames: Int,
    durationMs: Long,
    sampleRate: Int,
    playheadFraction: Float,
    trimStartFraction: Float,
    trimEndFraction: Float,
    cycleEnabled: Boolean,
    regions: List<EditorRegion>,
    selectedRegionId: Int?,
    markers: List<EditorMarker>,
    automationPoints: List<AutomationPoint>,
    automationVisible: Boolean,
    activeTool: EditorTool,
    rulerMode: EditorRulerMode,
    bpm: Float,
    zoom: Float,
    isPlaying: Boolean,
    onSeekFraction: (Float) -> Unit,
    onSelectRegion: (Int) -> Unit,
    onSplitAtFraction: (Float) -> Unit,
    onSetRangePoint: (Float) -> Unit,
    onApplyFadeAtFraction: (Float) -> Unit,
    onAddAutomationPoint: (fraction: Float, gainDb: Float) -> Unit,
    onJumpMarker: (EditorMarker) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF15171B))
            .border(1.dp, MetallicBorder, RoundedCornerShape(10.dp))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
        ) {
            val viewportWidthDp = maxWidth
            val contentWidthDp = viewportWidthDp * zoom.coerceIn(1f, 24f)
            val contentWidthPx = with(density) { contentWidthDp.toPx() }
            val viewportWidthPx = with(density) { viewportWidthDp.toPx() }

            // Auto-follow playhead while playing when zoomed in
            LaunchedEffect(playheadFraction, isPlaying, zoom) {
                if (isPlaying && zoom > 1.05f && contentWidthPx > viewportWidthPx) {
                    val targetX = (playheadFraction * contentWidthPx - viewportWidthPx * 0.35f)
                        .coerceIn(0f, contentWidthPx - viewportWidthPx)
                    scrollState.scrollTo(targetX.toInt())
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(scrollState)
            ) {
                Column(modifier = Modifier.width(contentWidthDp)) {
                    // 1. Time / Bars Ruler + Yellow Logic Pro Cycle Bar
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(Color(0xFF23252A))
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    onSeekFraction(frac)
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        // Bottom hairline
                        drawLine(
                            color = MetallicBorder,
                            start = Offset(0f, h - 1f),
                            end = Offset(w, h - 1f),
                            strokeWidth = 1f
                        )

                        // Cycle / Loop yellow bar along top half of ruler
                        val cStartX = trimStartFraction.coerceIn(0f, 1f) * w
                        val cEndX = trimEndFraction.coerceIn(trimStartFraction, 1f) * w
                        drawRect(
                            color = if (cycleEnabled) LedAmberWarn.copy(alpha = 0.85f) else LedAmberWarn.copy(alpha = 0.25f),
                            topLeft = Offset(cStartX, 0f),
                            size = Size(max(4f, cEndX - cStartX), 11.dp.toPx())
                        )

                        // Tick marks & labels
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.rgb(190, 198, 210)
                            textSize = 9.sp.toPx()
                            isAntiAlias = true
                            typeface = android.graphics.Typeface.MONOSPACE
                        }
                        val durSec = (durationMs / 1000f).coerceAtLeast(0.5f)
                        if (rulerMode == EditorRulerMode.TIME) {
                            val idealTickCount = max(4, (w / 72.dp.toPx()).toInt())
                            val rawStep = durSec / idealTickCount
                            val stepSec = when {
                                rawStep <= 0.1f -> 0.1f
                                rawStep <= 0.25f -> 0.25f
                                rawStep <= 0.5f -> 0.5f
                                rawStep <= 1f -> 1f
                                rawStep <= 2f -> 2f
                                rawStep <= 5f -> 5f
                                rawStep <= 10f -> 10f
                                else -> 15f
                            }
                            var t = 0f
                            while (t <= durSec + 0.001f) {
                                val x = (t / durSec) * w
                                drawLine(Color(0xFF6B707A), Offset(x, 14.dp.toPx()), Offset(x, h), strokeWidth = 1f)
                                val label = if (stepSec < 1f) "${"%.1f".format(t)}s" else formatRulerTime(t)
                                drawContext.canvas.nativeCanvas.drawText(label, x + 3f, h - 5.dp.toPx(), paint)
                                t += stepSec
                            }
                        } else {
                            val beatsPerSec = bpm.coerceIn(50f, 220f) / 60f
                            val totalBeats = durSec * beatsPerSec
                            val totalBars = max(1, ceil(totalBeats / 4f).toInt())
                            val stepBars = if (totalBars > 24 && zoom < 3f) 4 else if (totalBars > 12 && zoom < 2f) 2 else 1
                            var bar = 1
                            while (bar <= totalBars + 1) {
                                val frac = (((bar - 1) * 4f) / max(1f, totalBeats)).coerceIn(0f, 1.01f)
                                val x = frac * w
                                drawLine(Color(0xFF6B707A), Offset(x, 14.dp.toPx()), Offset(x, h), strokeWidth = 1.2f)
                                drawContext.canvas.nativeCanvas.drawText("$bar.1", x + 3f, h - 5.dp.toPx(), paint)
                                // Beat subdivisions
                                if (stepBars == 1) {
                                    for (beat in 1..3) {
                                        val bf = (((bar - 1) * 4f + beat) / max(1f, totalBeats))
                                        if (bf <= 1f) {
                                            val bx = bf * w
                                            drawLine(Color(0xFF42464E), Offset(bx, 22.dp.toPx()), Offset(bx, h), strokeWidth = 0.8f)
                                        }
                                    }
                                }
                                bar += stepBars
                            }
                        }

                        // Playhead inverted triangle cap on ruler
                        val px = playheadFraction.coerceIn(0f, 1f) * w
                        val cap = Path().apply {
                            moveTo(px - 6.dp.toPx(), 11.dp.toPx())
                            lineTo(px + 6.dp.toPx(), 11.dp.toPx())
                            lineTo(px, h)
                            close()
                        }
                        drawPath(cap, Color.White)
                    }

                    // 2. Marker Flags Lane
                    if (markers.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(Color(0xFF1C1F24))
                        ) {
                            markers.forEach { m ->
                                val frac = if (totalFrames > 0) (m.frame.toFloat() / totalFrames).coerceIn(0f, 0.96f) else 0f
                                val xDp = contentWidthDp * frac
                                Box(
                                    modifier = Modifier
                                        .padding(start = xDp, top = 2.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(regionColor(m.colorIndex).copy(alpha = 0.88f))
                                        .clickable { onJumpMarker(m) }
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = m.label,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3. Main Waveform Track Area with Regions, Stereo Peaks, Fades & Automation
                    val isStereo = peaksR.isNotEmpty()
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFF16191F))
                            .pointerInput(activeTool, totalFrames, regions, automationVisible) {
                                detectTapGestures { offset ->
                                    val w = size.width.coerceAtLeast(1)
                                    val h = size.height.coerceAtLeast(1)
                                    val frac = (offset.x / w).coerceIn(0f, 1f)
                                    when (activeTool) {
                                        EditorTool.POINTER -> {
                                            onSeekFraction(frac)
                                            if (totalFrames > 0) {
                                                val frame = (frac * totalFrames).toInt()
                                                regions.firstOrNull { frame in it.startFrame..it.endFrame }?.let {
                                                    onSelectRegion(it.id)
                                                }
                                            }
                                        }
                                        EditorTool.SCISSORS -> onSplitAtFraction(frac)
                                        EditorTool.RANGE -> onSetRangePoint(frac)
                                        EditorTool.FADE -> onApplyFadeAtFraction(frac)
                                        EditorTool.AUTOMATION -> {
                                            val gainDb = (6f - (offset.y / h) * 30f).coerceIn(-24f, 6f)
                                            onAddAutomationPoint(frac, gainDb)
                                        }
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val regionHeaderH = 20.dp.toPx()
                        val bodyTop = regionHeaderH
                        val bodyH = (h - bodyTop).coerceAtLeast(1f)

                        // Subtle horizontal timeline grid lines
                        val gridCount = max(4, (w / 60.dp.toPx()).toInt())
                        for (g in 1 until gridCount) {
                            val gx = (g.toFloat() / gridCount) * w
                            drawLine(Color(0xFF21252D), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                        }

                        // Draw Color-Coded Region Blocks
                        if (totalFrames > 0 && regions.isNotEmpty()) {
                            val labelPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 9.5.sp.toPx()
                                isAntiAlias = true
                                typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
                            }
                            regions.forEach { r ->
                                val x0 = (r.startFrame.toFloat() / totalFrames).coerceIn(0f, 1f) * w
                                val x1 = (r.endFrame.toFloat() / totalFrames).coerceIn(0f, 1f) * w
                                val rw = max(2f, x1 - x0)
                                val baseCol = regionColor(r.colorIndex)
                                val isSel = r.id == selectedRegionId

                                // Region body tint
                                drawRect(
                                    color = if (r.muted) Color(0xFF2B2E35).copy(alpha = 0.6f)
                                    else baseCol.copy(alpha = if (isSel) 0.24f else 0.14f),
                                    topLeft = Offset(x0, bodyTop),
                                    size = Size(rw, bodyH)
                                )
                                // Region header bar (authentic Logic Pro clip title strip)
                                drawRect(
                                    color = if (r.muted) Color(0xFF4B4F58)
                                    else if (isSel) baseCol else baseCol.copy(alpha = 0.72f),
                                    topLeft = Offset(x0, 0f),
                                    size = Size(rw, regionHeaderH)
                                )
                                if (rw > 34f) {
                                    val tag = buildString {
                                        append(r.label)
                                        if (r.muted) append(" [M]")
                                        if (r.reversed) append(" [REV]")
                                    }
                                    drawContext.canvas.nativeCanvas.drawText(tag, x0 + 6f, regionHeaderH - 5.dp.toPx(), labelPaint)
                                }

                                // Fade-In / Fade-Out visual ramp triangles
                                if (r.fadeInMs > 0f && sampleRate > 0) {
                                    val fPx = min(rw * 0.45f, ((r.fadeInMs * 0.001f * sampleRate) / totalFrames) * w)
                                    val p = Path().apply {
                                        moveTo(x0, bodyTop)
                                        lineTo(x0 + fPx, bodyTop)
                                        lineTo(x0, bodyTop + bodyH)
                                        close()
                                    }
                                    drawPath(p, Color.Black.copy(alpha = 0.36f))
                                    drawLine(Color.White.copy(alpha = 0.85f), Offset(x0, bodyTop + bodyH), Offset(x0 + fPx, bodyTop), strokeWidth = 1.6f)
                                }
                                if (r.fadeOutMs > 0f && sampleRate > 0) {
                                    val fPx = min(rw * 0.45f, ((r.fadeOutMs * 0.001f * sampleRate) / totalFrames) * w)
                                    val p = Path().apply {
                                        moveTo(x1, bodyTop)
                                        lineTo(x1 - fPx, bodyTop)
                                        lineTo(x1, bodyTop + bodyH)
                                        close()
                                    }
                                    drawPath(p, Color.Black.copy(alpha = 0.36f))
                                    drawLine(Color.White.copy(alpha = 0.85f), Offset(x1 - fPx, bodyTop), Offset(x1, bodyTop + bodyH), strokeWidth = 1.6f)
                                }

                                // Selected outline
                                if (isSel) {
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.88f),
                                        topLeft = Offset(x0, 0f),
                                        size = Size(rw, h),
                                        style = Stroke(width = 1.6f)
                                    )
                                }
                            }
                        }

                        // Center 0 dB axis lines
                        if (isStereo) {
                            val cyL = bodyTop + bodyH * 0.25f
                            val cyR = bodyTop + bodyH * 0.75f
                            drawLine(Color(0xFF2F343D), Offset(0f, cyL), Offset(w, cyL), strokeWidth = 0.8f)
                            drawLine(Color(0xFF2F343D), Offset(0f, bodyTop + bodyH * 0.5f), Offset(w, bodyTop + bodyH * 0.5f), strokeWidth = 1f)
                            drawLine(Color(0xFF2F343D), Offset(0f, cyR), Offset(w, cyR), strokeWidth = 0.8f)
                            drawHighResWaveform(peaksL, w, cyL, bodyH * 0.22f, Color(0xFFEAF2FF))
                            drawHighResWaveform(peaksR, w, cyR, bodyH * 0.22f, Color(0xFFD2E7FF))
                        } else {
                            val cy = bodyTop + bodyH * 0.5f
                            drawLine(Color(0xFF2F343D), Offset(0f, cy), Offset(w, cy), strokeWidth = 1f)
                            drawHighResWaveform(peaksL, w, cy, bodyH * 0.44f, Color(0xFFEAF2FF))
                        }

                        // Dim outside range selection when Range tool / Cycle is active
                        val cStartX = trimStartFraction.coerceIn(0f, 1f) * w
                        val cEndX = trimEndFraction.coerceIn(trimStartFraction, 1f) * w
                        if (cStartX > 2f) {
                            drawRect(Color.Black.copy(alpha = 0.35f), Offset(0f, bodyTop), Size(cStartX, bodyH))
                        }
                        if (cEndX < w - 2f) {
                            drawRect(Color.Black.copy(alpha = 0.35f), Offset(cEndX, bodyTop), Size(w - cEndX, bodyH))
                        }
                        if (cycleEnabled || activeTool == EditorTool.RANGE) {
                            drawLine(LedAmberWarn, Offset(cStartX, 0f), Offset(cStartX, h), strokeWidth = 2f)
                            drawLine(LedAmberWarn, Offset(cEndX, 0f), Offset(cEndX, h), strokeWidth = 2f)
                        }

                        // Volume Automation Yellow Overlay Lane
                        if (automationVisible && automationPoints.isNotEmpty() && totalFrames > 0) {
                            val sorted = automationPoints.sortedBy { it.frame }
                            val path = Path()
                            sorted.forEachIndexed { idx, pt ->
                                val px = (pt.frame.toFloat() / totalFrames).coerceIn(0f, 1f) * w
                                val py = bodyTop + ((6f - pt.gainDb.coerceIn(-24f, 6f)) / 30f) * bodyH
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, LedAmberWarn, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                            sorted.forEach { pt ->
                                val px = (pt.frame.toFloat() / totalFrames).coerceIn(0f, 1f) * w
                                val py = bodyTop + ((6f - pt.gainDb.coerceIn(-24f, 6f)) / 30f) * bodyH
                                drawCircle(Color(0xFF15171B), radius = 5.5.dp.toPx(), center = Offset(px, py))
                                drawCircle(LedAmberWarn, radius = 4.dp.toPx(), center = Offset(px, py))
                            }
                        }

                        // Marker vertical hairlines
                        markers.forEach { m ->
                            if (totalFrames > 0) {
                                val mx = (m.frame.toFloat() / totalFrames).coerceIn(0f, 1f) * w
                                drawLine(
                                    color = regionColor(m.colorIndex).copy(alpha = 0.65f),
                                    start = Offset(mx, 0f),
                                    end = Offset(mx, h),
                                    strokeWidth = 1.2f
                                )
                            }
                        }

                        // Crisp Playhead Line
                        val playX = playheadFraction.coerceIn(0f, 1f) * w
                        drawLine(Color.White, Offset(playX, 0f), Offset(playX, h), strokeWidth = 2.dp.toPx())
                    }
                }
            }

            // Empty-state overlay prompt
            if (totalFrames <= 0) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Record or IMPORT an audio file to open the DAW timeline",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = BrushedSilverDim
                    )
                }
            }
        }

        // 4. Overview Mini-Map Scrubber (shows full clip + active zoom viewport)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Color(0xFF111317))
                .border(0.8.dp, MetallicBorderSoft)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                }
                .padding(horizontal = 4.dp, vertical = 3.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h / 2f
                val count = miniBars.size
                if (count > 0) {
                    val step = w / count
                    miniBars.forEachIndexed { idx, amp ->
                        val x = idx * step + step * 0.5f
                        val barH = max(1.5f, amp.coerceIn(0f, 1f) * h * 0.85f)
                        drawLine(
                            color = CyanStudio.copy(alpha = 0.55f),
                            start = Offset(x, cy - barH / 2f),
                            end = Offset(x, cy + barH / 2f),
                            strokeWidth = max(1f, step * 0.72f)
                        )
                    }
                }
                // Highlighted viewport window when zoomed in
                if (zoom > 1.01f) {
                    val winW = (w / zoom).coerceAtLeast(16f)
                    val maxScroll = max(1f, w * (1f - 1f / zoom))
                    val startFrac = (scrollState.value.toFloat() / max(1, scrollState.maxValue)).coerceIn(0f, 1f)
                    val winX = startFrac * maxScroll
                    drawRect(
                        color = BrushedSilverBright.copy(alpha = 0.14f),
                        topLeft = Offset(winX, 0f),
                        size = Size(winW, h)
                    )
                    drawRect(
                        color = BrushedSilverBright.copy(alpha = 0.75f),
                        topLeft = Offset(winX, 0f),
                        size = Size(winW, h),
                        style = Stroke(width = 1.2f)
                    )
                }
                // Playhead indicator on overview
                val px = playheadFraction.coerceIn(0f, 1f) * w
                drawLine(Color.White, Offset(px, 0f), Offset(px, h), strokeWidth = 1.5f)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHighResWaveform(
    peaks: List<Float>,
    width: Float,
    centerY: Float,
    halfHeight: Float,
    color: Color
) {
    if (peaks.isEmpty()) return
    val pixelCount = max(1, width.toInt()).coerceAtMost(2400)
    val stepX = width / pixelCount
    val peakSize = peaks.size
    for (i in 0 until pixelCount) {
        val startIdx = (i.toLong() * peakSize / pixelCount).toInt().coerceIn(0, peakSize - 1)
        val endIdx = (((i + 1).toLong() * peakSize) / pixelCount).toInt().coerceIn(startIdx + 1, peakSize)
        var maxA = 0f
        for (k in startIdx until endIdx) {
            if (peaks[k] > maxA) maxA = peaks[k]
        }
        val ampPx = max(1f, maxA * halfHeight)
        val x = i * stepX
        drawLine(
            color = color.copy(alpha = 0.90f),
            start = Offset(x, centerY - ampPx),
            end = Offset(x, centerY + ampPx),
            strokeWidth = max(1f, stepX * 0.85f),
            cap = StrokeCap.Round
        )
    }
}

private fun formatRulerTime(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m > 0) "%d:%02d".format(m, s) else "${s}s"
}
