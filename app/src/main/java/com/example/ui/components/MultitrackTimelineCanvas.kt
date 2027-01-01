package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.example.audio.DawClip
import com.example.audio.DawMeterSnapshot
import com.example.audio.DawToolMode
import com.example.audio.DawTrack
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.max
import kotlin.math.roundToInt

private val TrackHeaderWidth = 112.dp
private val TrackLaneHeight = 80.dp
private val RulerHeight = 22.dp

/**
 * Authentic Audio Evolution Mobile Studio Multitrack Arranger:
 * - Fixed left track header column (Name, Menu/Delete, VU bar, M / S / R / FX count badge, +Track button)
 * - Synced vertically & horizontally scrollable multitrack timeline lanes
 * - Empty session canvas with + ADD TRACK, IMPORT AUDIO, and LOAD WORKSPACE when 0 tracks exist
 * - Real drag-to-move clips horizontally & drag-edge-trim handles directly on clips
 * - Split-on-tap, Automation rubber-band overlay, Loop Cycle bar & crisp full-height playhead
 */
@Composable
fun MultitrackTimelineCanvas(
    tracks: List<DawTrack>,
    selectedTrackId: Int?,
    selectedClipId: Int?,
    meters: DawMeterSnapshot = DawMeterSnapshot(),
    metersFlow: StateFlow<DawMeterSnapshot>? = null,
    totalDurationMs: Long,
    positionMs: Long = 0L,
    positionMsFlow: StateFlow<Long>? = null,
    bpm: Float,
    loopEnabled: Boolean,
    loopStartMs: Long,
    loopEndMs: Long,
    zoomPxPerSec: Float,
    toolMode: DawToolMode,
    isPlaying: Boolean,
    sampleRate: Int,
    hasWorkspaceAudio: Boolean,
    onSeekMs: (Long) -> Unit,
    onSelectTrack: (Int) -> Unit,
    onSelectClip: (trackId: Int, clipId: Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onToggleArm: (Int) -> Unit,
    onOpenTrackFx: (Int) -> Unit,
    onOpenTrackMenu: (Int) -> Unit,
    onAddTrack: () -> Unit,
    onImportAudio: () -> Unit,
    onLoadWorkspace: () -> Unit,
    onMoveClip: (trackId: Int, clipId: Int, deltaMs: Long, finalCommit: Boolean) -> Unit,
    onTrimClipLeft: (trackId: Int, clipId: Int, deltaMs: Long) -> Unit,
    onTrimClipRight: (trackId: Int, clipId: Int, deltaMs: Long) -> Unit,
    onSplitAtMs: (trackId: Int, timeMs: Long) -> Unit,
    onCutClip: (trackId: Int, clipId: Int) -> Unit,
    onCopyClip: (trackId: Int, clipId: Int) -> Unit,
    onDuplicateClip: (trackId: Int, clipId: Int) -> Unit,
    onToggleMuteClip: (trackId: Int, clipId: Int) -> Unit,
    onDeleteClip: (trackId: Int, clipId: Int) -> Unit,
    onAddAutomationPoint: (trackId: Int, timeMs: Long, gainDb: Float) -> Unit,
    onZoomChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current
    val currentZoom by rememberUpdatedState(zoomPxPerSec)
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)

    val pxPerSec = zoomPxPerSec.coerceIn(20f, 260f)
    val pxPerMs = pxPerSec / 1000f
    val timelineWidthPx = max(600f, totalDurationMs * pxPerMs)
    val timelineWidthDp = with(density) { timelineWidthPx.toDp() }
    val pxPerMsDp = with(density) { pxPerMs.toDp() }

    val rulerPaint = remember(density) {
        android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(205, 212, 222)
            textSize = with(density) { 8.sp.toPx() }
            isAntiAlias = true
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }
    var viewportWidthPx by remember { mutableStateOf(0) }

    if (tracks.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFFC5CBD4), Color(0xFF9EA6B2))))
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "EMPTY DAW SESSION",
                fontFamily = MonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14181F),
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "No tracks yet. Add a track to record or import audio files.",
                fontFamily = MonoFontFamily,
                fontSize = 10.5.sp,
                color = Color(0xFF333C49)
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmptyActionPill(Icons.Rounded.Add, "ADD TRACK", Color(0xFF0A66C2), onAddTrack)
                EmptyActionPill(Icons.Outlined.FileOpen, "IMPORT", Color(0xFF15803D), onImportAudio)
            }
            if (hasWorkspaceAudio) {
                Spacer(Modifier.height(10.dp))
                EmptyActionPill(Icons.Rounded.LibraryMusic, "LOAD RECORDING / BEAT", Color(0xFFB45309), onLoadWorkspace)
            }
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF8C939F))
    ) {
        // --- LEFT FIXED TRACK HEADER COLUMN (Brushed Silver Hardware) ---
        Column(
            modifier = Modifier
                .width(TrackHeaderWidth)
                .fillMaxHeight()
                .background(Brush.verticalGradient(listOf(Color(0xFF7D8591), Color(0xFF565D68))))
                .border(1.dp, Color(0xFF4B525E))
        ) {
            // Top Corner Header Cell (aligns with timeline ruler)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RulerHeight)
                    .background(Brush.verticalGradient(listOf(Color(0xFFE7EBF0), Color(0xFFBDC3CC))))
                    .border(0.8.dp, Color(0xFF666E7C)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${tracks.size} TRACK${if (tracks.size == 1) "" else "S"}",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A2029),
                    letterSpacing = 0.8.sp
                )
            }

            // Vertically scrollable Track Headers (synced with track lanes)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(vScroll)
            ) {
                tracks.forEach { t ->
                    TrackHeaderStrip(
                        track = t,
                        selected = t.id == selectedTrackId,
                        vuDb = meters.trackVuDb[t.id] ?: -60f,
                        metersFlow = metersFlow,
                        onSelect = { onSelectTrack(t.id) },
                        onMute = { onToggleMute(t.id) },
                        onSolo = { onToggleSolo(t.id) },
                        onArm = { onToggleArm(t.id) },
                        onFx = { onOpenTrackFx(t.id) },
                        onMenu = { onOpenTrackMenu(t.id) }
                    )
                }

                // + TRACK Button (Brushed Silver Card matching mockup)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFB8BFC9))))
                        .border(1.dp, Color(0xFF646C79), RoundedCornerShape(5.dp))
                        .clickable(onClick = onAddTrack)
                        .testTag("aem_add_track_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Track", tint = Color(0xFF0A66C2), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "TRACK",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF14181F)
                    )
                }
            }
        }

        // --- RIGHT SCROLLABLE MULTITRACK TIMELINE (supports 2-finger pinch-to-zoom!) ---
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged { viewportWidthPx = it.width }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomFactor = event.calculateZoom()
                                if (zoomFactor != 1f && zoomFactor.isFinite()) {
                                    val next = (currentZoom * zoomFactor).coerceIn(20f, 260f)
                                    currentOnZoomChange(next)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .horizontalScroll(hScroll)
        ) {
            Column(modifier = Modifier.width(timelineWidthDp)) {
                // 1. Bars & Time Ruler + Yellow Loop Cycle Bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(RulerHeight)
                        .background(Color(0xFF282B31))
                        .pointerInput(pxPerMs) {
                            detectTapGestures { offset ->
                                val ms = (offset.x / pxPerMs).toLong().coerceAtLeast(0L)
                                onSeekMs(ms)
                            }
                        }
                        .pointerInput(pxPerMs) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val ms = (change.position.x / pxPerMs).toLong().coerceAtLeast(0L)
                                onSeekMs(ms)
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    // Yellow Loop Cycle Bar
                    val lsX = loopStartMs * pxPerMs
                    val leX = loopEndMs * pxPerMs
                    drawRect(
                        color = if (loopEnabled) LedAmberWarn.copy(alpha = 0.85f) else LedAmberWarn.copy(alpha = 0.2f),
                        topLeft = Offset(lsX, 0f),
                        size = Size(max(6f, leX - lsX), 6.dp.toPx())
                    )

                    val beatMs = 60000f / bpm.coerceIn(50f, 220f)
                    val barMs = beatMs * 4f
                    var tMs = 0f
                    var barNum = 1
                    while (tMs <= totalDurationMs) {
                        val x = tMs * pxPerMs
                        drawLine(Color(0xFF6B707C), Offset(x, 7.dp.toPx()), Offset(x, h), strokeWidth = 1.2f)
                        drawContext.canvas.nativeCanvas.drawText("$barNum", x + 3f, h - 3.dp.toPx(), rulerPaint)
                        // Sub-beat lines
                        if (pxPerSec >= 40f) {
                            for (b in 1..3) {
                                val bx = (tMs + b * beatMs) * pxPerMs
                                if (bx < w) {
                                    drawLine(Color(0xFF434852), Offset(bx, 14.dp.toPx()), Offset(bx, h), strokeWidth = 0.8f)
                                }
                            }
                        }
                        tMs += barMs
                        barNum++
                    }
                    drawLine(MetallicBorder, Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 1f)
                }

                // 2. Parallel Stacked Track Lanes (synced vertical scroll)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(vScroll)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        tracks.forEach { t ->
                            TrackLaneView(
                                track = t,
                                selectedTrack = t.id == selectedTrackId,
                                selectedClipId = selectedClipId,
                                pxPerMs = pxPerMs,
                                hScroll = hScroll,
                                bpm = bpm,
                                totalDurationMs = totalDurationMs,
                                toolMode = toolMode,
                                sampleRate = sampleRate,
                                onTapSeek = { ms -> onSeekMs(ms) },
                                onSelectClip = { cId -> onSelectClip(t.id, cId) },
                                onMoveClip = { cId, deltaMs, done -> onMoveClip(t.id, cId, deltaMs, done) },
                                onTrimLeft = { cId, deltaMs -> onTrimClipLeft(t.id, cId, deltaMs) },
                                onTrimRight = { cId, deltaMs -> onTrimClipRight(t.id, cId, deltaMs) },
                                onSplitAt = { ms -> onSplitAtMs(t.id, ms) },
                                onCutClip = { cId -> onCutClip(t.id, cId) },
                                onCopyClip = { cId -> onCopyClip(t.id, cId) },
                                onDuplicateClip = { cId -> onDuplicateClip(t.id, cId) },
                                onToggleMuteClip = { cId -> onToggleMuteClip(t.id, cId) },
                                onDeleteClip = { cId -> onDeleteClip(t.id, cId) },
                                onAddAuto = { ms, db -> onAddAutomationPoint(t.id, ms, db) }
                            )
                        }
                        Spacer(Modifier.height(34.dp))
                    }
                }
            }

            // Leaf-isolated Playhead overlay (zero recomposition of lanes/clips during playback!)
            PlayheadOverlay(
                positionMs = positionMs,
                positionMsFlow = positionMsFlow,
                pxPerMs = pxPerMs,
                isPlaying = isPlaying,
                timelineWidthPx = timelineWidthPx,
                viewportWidthPx = viewportWidthPx,
                hScroll = hScroll
            )
        }
    }
}

@Composable
private fun PlayheadOverlay(
    positionMs: Long,
    positionMsFlow: StateFlow<Long>?,
    pxPerMs: Float,
    isPlaying: Boolean,
    timelineWidthPx: Float,
    viewportWidthPx: Int,
    hScroll: ScrollState
) {
    val livePos = if (positionMsFlow != null) {
        val v by positionMsFlow.collectAsStateWithLifecycle()
        v
    } else {
        positionMs
    }
    val density = LocalDensity.current
    val capOffsetPx = remember(density) { with(density) { 4.dp.toPx() }.roundToInt() }
    val capTopPx = remember(density) { with(density) { 6.dp.toPx() }.roundToInt() }
    val playheadX = (livePos * pxPerMs).roundToInt()

    // Gentle page-turn auto-scroll only when playhead reaches 82% of viewport width (zero frame jitter!)
    LaunchedEffect(livePos, isPlaying, pxPerMs, viewportWidthPx) {
        if (isPlaying && viewportWidthPx > 100) {
            val viewLeft = hScroll.value
            val viewRight = viewLeft + viewportWidthPx
            val triggerRight = viewLeft + (viewportWidthPx * 0.82f).toInt()
            if (playheadX > triggerRight || playheadX < viewLeft) {
                val target = (playheadX - (viewportWidthPx * 0.15f).toInt())
                    .coerceIn(0, max(0, (timelineWidthPx - viewportWidthPx).toInt()))
                if (playheadX > viewRight || playheadX < viewLeft || target != viewLeft) {
                    hScroll.scrollTo(target)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(playheadX, 0) }
            .width(2.dp)
            .fillMaxHeight()
            .background(Color.White)
    )
    Box(
        modifier = Modifier
            .offset { IntOffset(playheadX - capOffsetPx, capTopPx) }
            .size(9.dp)
            .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
            .background(Color.White)
    )
}

@Composable
private fun EmptyActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1E232A))
            .border(1.2.dp, accent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun TrackHeaderStrip(
    track: DawTrack,
    selected: Boolean,
    vuDb: Float,
    metersFlow: StateFlow<DawMeterSnapshot>?,
    onSelect: () -> Unit,
    onMute: () -> Unit,
    onSolo: () -> Unit,
    onArm: () -> Unit,
    onFx: () -> Unit,
    onMenu: () -> Unit
) {
    val accent = regionColor(track.colorIndex)
    val fxCount = track.activePluginCount

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TrackLaneHeight)
            .padding(vertical = 1.dp)
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0xFFECEFF4), Color(0xFFC9CFD8), Color(0xFFB5BCC7)))
                else Brush.verticalGradient(listOf(Color(0xFFE1E5EB), Color(0xFFBDC3CC), Color(0xFFA9B1BC)))
            )
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) Color(0xFF0A74DA) else Color(0xFF6B7280)
            )
            .clickable(onClick = onSelect)
    ) {
        // Track Color Bar (Electric Blue for Vocal 1!)
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(if (track.colorIndex == 0) Color(0xFF0A74DA) else accent)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = track.name,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF14181F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track Options",
                    tint = Color(0xFF333C49),
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onMenu)
                        .padding(1.dp)
                        .testTag("track_menu_${track.id}")
                )
            }

            // Crisp Dark Charcoal M / S / R / FX buttons on brushed silver strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MiniLedBtn("M", track.muted, Color(0xFFF59E0B), Modifier.weight(1f), onMute)
                MiniLedBtn("S", track.solo, Color(0xFF26C948), Modifier.weight(1f), onSolo)
                MiniLedBtn("R", track.recordArmed, Color(0xFFE53935), Modifier.weight(1f), onArm)
                MiniLedBtn(
                    text = if (fxCount > 0) "F$fxCount" else "FX",
                    active = fxCount > 0,
                    color = Color(0xFF0A74DA),
                    modifier = Modifier.weight(1.15f),
                    onClick = onFx
                )
            }

            // Gain readout + recessed VU bar meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${if (track.gainDb > 0) "+" else ""}${track.gainDb.roundToInt()}dB",
                    fontFamily = MonoFontFamily,
                    fontSize = 7.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2630)
                )
                TrackHeaderVuBar(
                    trackId = track.id,
                    fallbackVuDb = vuDb,
                    metersFlow = metersFlow,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TrackHeaderVuBar(
    trackId: Int,
    fallbackVuDb: Float,
    metersFlow: StateFlow<DawMeterSnapshot>?,
    modifier: Modifier = Modifier
) {
    val vuDb = if (metersFlow != null) {
        val v by metersFlow.collectAsStateWithLifecycle()
        v.trackVuDb[trackId] ?: -60f
    } else {
        fallbackVuDb
    }
    val vuNorm = ((vuDb + 48f) / 48f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(5.dp)
            .clip(RoundedCornerShape(2.5.dp))
            .background(Color(0xFF1D2229))
            .border(0.5.dp, Color(0xFF4B5563), RoundedCornerShape(2.5.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(vuNorm)
                .background(if (vuDb > -1f) Color(0xFFE53935) else Color(0xFF0A74DA))
        )
    }
}

@Composable
private fun MiniLedBtn(
    text: String,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(20.dp)
            .clip(RoundedCornerShape(3.5.dp))
            .background(if (active) color else Color(0xFF282D36))
            .border(0.8.dp, if (active) Color.White.copy(alpha = 0.78f) else Color(0xFF14181F), RoundedCornerShape(3.5.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active && color != Color(0xFF0A74DA)) Color(0xFF101318) else Color.White
        )
    }
}

@Composable
private fun TrackLaneView(
    track: DawTrack,
    selectedTrack: Boolean,
    selectedClipId: Int?,
    pxPerMs: Float,
    hScroll: ScrollState,
    bpm: Float,
    totalDurationMs: Long,
    toolMode: DawToolMode,
    sampleRate: Int,
    onTapSeek: (Long) -> Unit,
    onSelectClip: (Int) -> Unit,
    onMoveClip: (clipId: Int, deltaMs: Long, finalCommit: Boolean) -> Unit,
    onTrimLeft: (clipId: Int, deltaMs: Long) -> Unit,
    onTrimRight: (clipId: Int, deltaMs: Long) -> Unit,
    onSplitAt: (Long) -> Unit,
    onCutClip: (Int) -> Unit,
    onCopyClip: (Int) -> Unit,
    onDuplicateClip: (Int) -> Unit,
    onToggleMuteClip: (Int) -> Unit,
    onDeleteClip: (Int) -> Unit,
    onAddAuto: (timeMs: Long, gainDb: Float) -> Unit
) {
    val laneBrush = if (selectedTrack) {
        Brush.verticalGradient(listOf(Color(0xFFC2C8D0), Color(0xFFB4BAC4)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFB8BEC7), Color(0xFFA9B0BA)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(TrackLaneHeight)
            .background(laneBrush)
            .border(0.7.dp, Color(0xFF7D8591))
            .pointerInput(toolMode, pxPerMs, track.id) {
                detectTapGestures { offset ->
                    val ms = (offset.x / pxPerMs).toLong().coerceAtLeast(0L)
                    when (toolMode) {
                        DawToolMode.SPLIT -> onSplitAt(ms)
                        DawToolMode.AUTO -> {
                            val gainDb = (6f - (offset.y / size.height.coerceAtLeast(1)) * 30f).coerceIn(-24f, 6f)
                            onAddAuto(ms, gainDb)
                        }
                        else -> onTapSeek(ms)
                    }
                }
            }
    ) {
        // Crisp darker metallic bar gridlines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barMs = (60000f / bpm.coerceIn(50f, 220f)) * 4f
            var t = 0f
            while (t <= totalDurationMs) {
                val x = t * pxPerMs
                drawLine(Color(0xFF8B93A0), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                t += barMs
            }
        }

        // Render every positioned audio clip on this lane
        track.clips.forEach { clip ->
            DraggableDawClipView(
                clip = clip,
                selected = clip.id == selectedClipId,
                pxPerMs = pxPerMs,
                hScroll = hScroll,
                toolMode = toolMode,
                onSelect = { onSelectClip(clip.id) },
                onMove = { dMs, commit -> onMoveClip(clip.id, dMs, commit) },
                onTrimLeft = { dMs -> onTrimLeft(clip.id, dMs) },
                onTrimRight = { dMs -> onTrimRight(clip.id, dMs) },
                onSplitAtOffset = { localMs -> onSplitAt(clip.startMs + localMs) },
                onCut = { onCutClip(clip.id) },
                onCopy = { onCopyClip(clip.id) },
                onDuplicate = { onDuplicateClip(clip.id) },
                onToggleMute = { onToggleMuteClip(clip.id) },
                onDelete = { onDeleteClip(clip.id) }
            )
        }

        // Yellow Volume Automation Overlay Curve
        if (track.automationPoints.isNotEmpty() || toolMode == DawToolMode.AUTO) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pts = track.automationPoints.sortedBy { it.frame }
                if (pts.isNotEmpty()) {
                    val path = Path()
                    pts.forEachIndexed { idx, p ->
                        val ms = (p.frame * 1000f) / sampleRate.coerceAtLeast(1)
                        val x = ms * pxPerMs
                        val y = ((6f - p.gainDb.coerceIn(-24f, 6f)) / 30f) * size.height
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, LedAmberWarn, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                    pts.forEach { p ->
                        val ms = (p.frame * 1000f) / sampleRate.coerceAtLeast(1)
                        val x = ms * pxPerMs
                        val y = ((6f - p.gainDb.coerceIn(-24f, 6f)) / 30f) * size.height
                        drawCircle(Color(0xFF14171C), 5.dp.toPx(), Offset(x, y))
                        drawCircle(LedAmberWarn, 3.5.dp.toPx(), Offset(x, y))
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableDawClipView(
    clip: DawClip,
    selected: Boolean,
    pxPerMs: Float,
    hScroll: ScrollState,
    toolMode: DawToolMode,
    onSelect: () -> Unit,
    onMove: (deltaMs: Long, finalCommit: Boolean) -> Unit,
    onTrimLeft: (deltaMs: Long) -> Unit,
    onTrimRight: (deltaMs: Long) -> Unit,
    onSplitAtOffset: (Long) -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleMute: () -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    val baseColor = regionColor(clip.colorIndex)
    val startXPx = (clip.startMs * pxPerMs).roundToInt()
    val minWidthPx = remember(density) { with(density) { 26.dp.toPx() } }
    val widthPx = max(minWidthPx, clip.activeDurationMs * pxPerMs)
    val widthDp = with(density) { widthPx.toDp() }
    val maxStickyPx = remember(widthPx, density) { max(0, (widthPx - with(density) { 80.dp.toPx() }).toInt()) }
    val currentPxPerMs by rememberUpdatedState(pxPerMs)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnTrimL by rememberUpdatedState(onTrimLeft)
    val currentOnTrimR by rememberUpdatedState(onTrimRight)
    var contextMenuOpen by remember { mutableStateOf(false) }
    var lastTapLocalMs by remember { mutableStateOf(0L) }

    Box(
        modifier = Modifier
            .offset { IntOffset(startXPx, with(density) { 3.dp.toPx() }.roundToInt()) }
            .width(widthDp)
            .height(TrackLaneHeight - 6.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                when {
                    clip.muted -> Brush.verticalGradient(listOf(Color(0xFF526071).copy(alpha = 0.85f), Color(0xFF3E4A58).copy(alpha = 0.85f)))
                    clip.colorIndex == 0 -> Brush.verticalGradient(listOf(Color(0xFF0A6ED1), Color(0xFF0456B0)))
                    else -> Brush.verticalGradient(listOf(baseColor.copy(alpha = 0.92f), baseColor.copy(alpha = 0.72f)))
                }
            )
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.7f),
                shape = RoundedCornerShape(5.dp)
            )
            .pointerInput(clip.id, toolMode) {
                detectTapGestures(
                    onTap = { offset ->
                        onSelect()
                        if (toolMode == DawToolMode.SPLIT) {
                            onSplitAtOffset((offset.x / currentPxPerMs).toLong())
                        }
                    },
                    onDoubleTap = { offset ->
                        onSelect()
                        onSplitAtOffset((offset.x / currentPxPerMs).toLong())
                    },
                    onLongPress = { offset ->
                        onSelect()
                        lastTapLocalMs = (offset.x / currentPxPerMs).toLong()
                        contextMenuOpen = true
                    }
                )
            }
            .then(
                if (toolMode == DawToolMode.MOVE) {
                    Modifier.pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { onSelect() },
                            onDragEnd = { currentOnMove(0L, true) },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = (dragAmount / currentPxPerMs).toLong()
                                if (dMs != 0L) currentOnMove(dMs, false)
                            }
                        )
                    }
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clip Title Header Strip (bright electric blue bar matching mockup!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(15.dp)
                    .background(
                        if (clip.muted) Color(0xFF334155)
                        else if (clip.colorIndex == 0) Color(0xFF147CE5)
                        else baseColor.copy(alpha = 0.98f)
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = if (clip.muted) "${clip.name} [M]" else clip.name,
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.offset {
                        // Read scroll state in layout phase only — zero clip recomposition while scrolling!
                        val pad = (hScroll.value - startXPx).coerceIn(0, maxStickyPx)
                        IntOffset(pad, 0)
                    }
                )
            }

            // GPU-Cached Anti-Aliased Waveform (zero per-frame Path or FloatArray allocations!)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val cy = h / 2f
                        val totalDur = clip.wav.durationMs.coerceAtLeast(1L).toFloat()
                        val startFrac = (clip.trimInMs / totalDur).coerceIn(0f, 1f)
                        val endFrac = (clip.trimOutMs / totalDur).coerceIn(startFrac, 1f)
                        val pCount = clip.peaks.size

                        var outerPath: Path? = null
                        var rmsPath: Path? = null
                        var topLine: Path? = null
                        var botLine: Path? = null
                        if (pCount > 0 && w > 2f) {
                            val i0 = (startFrac * pCount).toInt().coerceIn(0, pCount - 1)
                            val i1 = (endFrac * pCount).toInt().coerceIn(i0 + 1, pCount)
                            val sliceCount = max(1, i1 - i0)
                            val pts = (w / 2.5f).toInt().coerceIn(24, 420)
                            val step = w / (pts - 1)

                            val rawAmp = FloatArray(pts)
                            for (b in 0 until pts) {
                                val sIdx = i0 + (b.toLong() * sliceCount / pts).toInt()
                                val eIdx = (i0 + ((b + 1).toLong() * sliceCount / pts).toInt()).coerceIn(sIdx + 1, i1)
                                var pk = 0f
                                for (k in sIdx until eIdx) {
                                    val v = clip.peaks[k]
                                    if (v > pk) pk = v
                                }
                                rawAmp[b] = pk
                            }
                            val smoothAmp = FloatArray(pts)
                            for (b in 0 until pts) {
                                val p = rawAmp[(b - 1).coerceAtLeast(0)]
                                val c = rawAmp[b]
                                val nx = rawAmp[(b + 1).coerceAtMost(pts - 1)]
                                smoothAmp[b] = max(0.8f, (p * 0.22f + c * 0.56f + nx * 0.22f) * h * 0.45f)
                            }
                            outerPath = Path().apply {
                                moveTo(0f, cy - smoothAmp[0])
                                for (b in 1 until pts) lineTo(b * step, cy - smoothAmp[b])
                                for (b in pts - 1 downTo 0) lineTo(b * step, cy + smoothAmp[b])
                                close()
                            }
                            rmsPath = Path().apply {
                                moveTo(0f, cy - smoothAmp[0] * 0.55f)
                                for (b in 1 until pts) lineTo(b * step, cy - smoothAmp[b] * 0.55f)
                                for (b in pts - 1 downTo 0) lineTo(b * step, cy + smoothAmp[b] * 0.55f)
                                close()
                            }
                            topLine = Path().apply {
                                moveTo(0f, cy - smoothAmp[0])
                                for (b in 1 until pts) lineTo(b * step, cy - smoothAmp[b])
                            }
                            botLine = Path().apply {
                                moveTo(0f, cy + smoothAmp[0])
                                for (b in 1 until pts) lineTo(b * step, cy + smoothAmp[b])
                            }
                        }

                        val fadeInX = if (clip.fadeInMs > 0f) (clip.fadeInMs * pxPerMs).coerceAtMost(w * 0.48f) else 0f
                        val fadeInPath = if (fadeInX > 0f) Path().apply { moveTo(0f, 0f); lineTo(fadeInX, 0f); lineTo(0f, h); close() } else null
                        val fadeOutX = if (clip.fadeOutMs > 0f) (clip.fadeOutMs * pxPerMs).coerceAtMost(w * 0.48f) else 0f
                        val fadeOutPath = if (fadeOutX > 0f) Path().apply { moveTo(w, 0f); lineTo(w - fadeOutX, 0f); lineTo(w, h); close() } else null

                        val centerLineColor = Color.White.copy(alpha = 0.22f)
                        val waveColor = Color.White.copy(alpha = if (clip.muted) 0.28f else 0.85f)
                        val coreColor = Color.White.copy(alpha = if (clip.muted) 0.36f else 1.0f)
                        val edgeColor = Color.White.copy(alpha = if (clip.muted) 0.32f else 0.96f)
                        val fadeShade = Color.Black.copy(alpha = 0.42f)
                        val edgeStroke = Stroke(width = 1.0f, cap = StrokeCap.Round)

                        onDrawBehind {
                            drawLine(color = centerLineColor, start = Offset(0f, cy), end = Offset(w, cy), strokeWidth = 0.9f)
                            outerPath?.let { drawPath(it, color = waveColor) }
                            rmsPath?.let { drawPath(it, color = coreColor) }
                            topLine?.let { drawPath(it, color = edgeColor, style = edgeStroke) }
                            botLine?.let { drawPath(it, color = edgeColor, style = edgeStroke) }
                            fadeInPath?.let {
                                drawPath(it, fadeShade)
                                drawLine(Color.White, Offset(0f, h), Offset(fadeInX, 0f), 1.4f)
                            }
                            fadeOutPath?.let {
                                drawPath(it, fadeShade)
                                drawLine(Color.White, Offset(w - fadeOutX, 0f), Offset(w, h), 1.4f)
                            }
                        }
                    }
            )
        }

        // Direct Finger Edge-Trim Handles (wide 24dp grab target around crisp 8dp amber bar!)
        if (selected || toolMode == DawToolMode.TRIM) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val dMs = (dragAmount / currentPxPerMs).toLong()
                            if (dMs != 0L) currentOnTrimL(dMs)
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(modifier = Modifier.width(8.dp).fillMaxHeight().background(LedAmberWarn.copy(alpha = 0.9f)))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val dMs = (dragAmount / currentPxPerMs).toLong()
                            if (dMs != 0L) currentOnTrimR(dMs)
                        }
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(modifier = Modifier.width(8.dp).fillMaxHeight().background(LedAmberWarn.copy(alpha = 0.9f)))
            }
        }

        // Instant Direct-Touch Long-Press Clip Context Menu
        DropdownMenu(
            expanded = contextMenuOpen,
            onDismissRequest = { contextMenuOpen = false },
            containerColor = Color(0xFF23262D)
        ) {
            DropdownMenuItem(
                text = { Text("Split Here", fontFamily = MonoFontFamily, fontSize = 12.sp, color = CyanStudioSoft) },
                onClick = { contextMenuOpen = false; onSplitAtOffset(lastTapLocalMs) }
            )
            DropdownMenuItem(
                text = { Text("Cut Clip", fontFamily = MonoFontFamily, fontSize = 12.sp, color = BrushedSilverBright) },
                onClick = { contextMenuOpen = false; onCut() }
            )
            DropdownMenuItem(
                text = { Text("Copy Clip", fontFamily = MonoFontFamily, fontSize = 12.sp, color = BrushedSilverBright) },
                onClick = { contextMenuOpen = false; onCopy() }
            )
            DropdownMenuItem(
                text = { Text("Duplicate", fontFamily = MonoFontFamily, fontSize = 12.sp, color = BrushedSilverBright) },
                onClick = { contextMenuOpen = false; onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text(if (clip.muted) "Unmute Clip" else "Mute Clip", fontFamily = MonoFontFamily, fontSize = 12.sp, color = LedAmberWarn) },
                onClick = { contextMenuOpen = false; onToggleMute() }
            )
            DropdownMenuItem(
                text = { Text("Delete Clip", fontFamily = MonoFontFamily, fontSize = 12.sp, color = LedRecordRed) },
                onClick = { contextMenuOpen = false; onDelete() }
            )
        }
    }
}
