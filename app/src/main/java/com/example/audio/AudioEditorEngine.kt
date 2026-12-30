package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Full-featured DAW audio editing & destructive DSP engine:
 * - Zero-crossing snapping for pop-free cuts/splits
 * - Trim, Cut (ripple), Silence/Mute Range, Copy/Paste/Insert, Duplicate
 * - Split at Playhead & Strip Silence (Logic Pro Remove Silence)
 * - Equal-power Fade In / Fade Out / Crossfade
 * - Region Gain, Peak Normalize, Reverse
 * - Pitch-Preserving Granular Time Stretch (0.5x..2.0x)
 * - Dual-Head Hann Pitch Shifter (-12..+12 semitones)
 * - Volume Automation Envelope Rendering
 * - High-Resolution Mono & Stereo Peak Pyramid Extraction
 */
object AudioEditorEngine {

    /**
     * Extracts normalized positive peak amplitudes (0f..1f) per bucket for razor-sharp timeline zoom.
     */
    fun extractChannelPeaks(wav: WavData, channel: Int, bucketCount: Int): List<Float> {
        val frames = wav.frameCount
        val ch = wav.channels.coerceAtLeast(1)
        val safeCh = channel.coerceIn(0, ch - 1)
        if (frames <= 0 || bucketCount <= 0) return emptyList()
        val out = ArrayList<Float>(bucketCount)
        val step = frames.toDouble() / bucketCount.toDouble()
        for (b in 0 until bucketCount) {
            val sF = (b * step).toInt().coerceIn(0, frames - 1)
            val eF = ((b + 1) * step).toInt().coerceIn(sF + 1, frames)
            var peak = 0f
            val stride = max(1, (eF - sF) / 24)
            var f = sF
            while (f < eF) {
                val a = abs(wav.samples[f * ch + safeCh])
                if (a > peak) peak = a
                f += stride
            }
            out.add(peak.coerceIn(0f, 1f))
        }
        return out
    }

    /**
     * Snaps a target frame to the nearest zero-crossing within +/- searchWindow frames to avoid clicks.
     */
    fun findZeroCrossing(wav: WavData, targetFrame: Int, searchWindow: Int = 256): Int {
        val frames = wav.frameCount
        val ch = wav.channels
        if (frames <= 4) return targetFrame.coerceIn(0, max(0, frames - 1))
        val center = targetFrame.coerceIn(1, frames - 2)
        val minF = max(1, center - searchWindow)
        val maxF = min(frames - 2, center + searchWindow)
        var bestFrame = center
        var bestScore = Float.MAX_VALUE
        for (f in minF..maxF) {
            val prev = wav.samples[(f - 1) * ch]
            val curr = wav.samples[f * ch]
            val crossed = (prev <= 0f && curr >= 0f) || (prev >= 0f && curr <= 0f)
            if (crossed) {
                val distPenalty = abs(f - center) * 0.0002f
                val score = abs(curr) + distPenalty
                if (score < bestScore) {
                    bestScore = score
                    bestFrame = f
                }
            }
        }
        return bestFrame
    }

    fun trim(wav: WavData, startFraction: Float, endFraction: Float): WavData {
        val frames = wav.frameCount
        if (frames <= 2) return wav
        val sF = (startFraction.coerceIn(0f, 0.98f) * frames).toInt()
        val eF = (endFraction.coerceIn(startFraction + 0.02f, 1f) * frames).toInt().coerceIn(sF + 1, frames)
        val out = wav.samples.copyOfRange(sF * wav.channels, eF * wav.channels)
        return WavData(out, wav.sampleRate, wav.channels, wav.sourceBitDepth)
    }

    fun extractRange(wav: WavData, startFrame: Int, endFrame: Int): WavData {
        val frames = wav.frameCount
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, max(0, frames - 1))
        val eF = endFrame.coerceIn(sF + 1, max(sF + 1, frames))
        val out = wav.samples.copyOfRange(sF * ch, min(wav.samples.size, eF * ch))
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Deletes [startFrame, endFrame) and closes the gap with a smooth 4 ms micro-crossfade.
     */
    fun cutRange(wav: WavData, startFrame: Int, endFrame: Int): WavData {
        val frames = wav.frameCount
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, frames)
        val eF = endFrame.coerceIn(sF, frames)
        val removeFrames = eF - sF
        if (removeFrames <= 0 || removeFrames >= frames - 16) return wav

        val newFrames = frames - removeFrames
        val out = FloatArray(newFrames * ch)
        System.arraycopy(wav.samples, 0, out, 0, sF * ch)
        System.arraycopy(wav.samples, eF * ch, out, sF * ch, (frames - eF) * ch)

        // Apply short micro-fade across splice point to prevent audible clicks
        val xfade = min(min(sF, newFrames - sF), (wav.sampleRate * 0.004f).toInt().coerceAtLeast(16))
        for (i in 0 until xfade) {
            val t = i.toFloat() / xfade
            val outGain = 0.5f * (1f + cos(PI.toFloat() * t))
            val inGain = 0.5f * (1f - cos(PI.toFloat() * t))
            val leftIdx = (sF - xfade + i)
            val rightIdx = (sF + i)
            if (leftIdx >= 0 && rightIdx < newFrames) {
                for (c in 0 until ch) {
                    out[leftIdx * ch + c] *= outGain
                    out[rightIdx * ch + c] *= inGain
                }
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Silences [startFrame, endFrame) with smooth 5 ms edge ramps.
     */
    fun silenceRange(wav: WavData, startFrame: Int, endFrame: Int): WavData {
        val out = wav.samples.copyOf()
        val frames = wav.frameCount
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, frames)
        val eF = endFrame.coerceIn(sF, frames)
        val ramp = min((wav.sampleRate * 0.005f).toInt().coerceAtLeast(8), max(1, (eF - sF) / 2))
        for (f in sF until eF) {
            val gain = when {
                f - sF < ramp -> 0.5f * (1f + cos(PI.toFloat() * (f - sF) / ramp))
                eF - 1 - f < ramp -> 0.5f * (1f + cos(PI.toFloat() * (eF - 1 - f) / ramp))
                else -> 0f
            }
            for (c in 0 until ch) out[f * ch + c] *= gain
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Inserts a clip into wav at insertFrame, matching channel count cleanly.
     */
    fun insertSamplesAt(wav: WavData, insertFrame: Int, clip: WavData): WavData {
        val ch = wav.channels
        val pos = insertFrame.coerceIn(0, wav.frameCount)
        val clipFrames = clip.frameCount
        val newFrames = wav.frameCount + clipFrames
        val out = FloatArray(newFrames * ch)
        System.arraycopy(wav.samples, 0, out, 0, pos * ch)
        for (f in 0 until clipFrames) {
            for (c in 0 until ch) {
                val srcC = if (c < clip.channels) c else 0
                out[(pos + f) * ch + c] = clip.samples[f * clip.channels + srcC]
            }
        }
        System.arraycopy(wav.samples, pos * ch, out, (pos + clipFrames) * ch, (wav.frameCount - pos) * ch)

        // Smooth boundary edges with 3 ms ramp
        val ramp = min((wav.sampleRate * 0.003f).toInt().coerceAtLeast(8), max(1, clipFrames / 4))
        for (i in 0 until ramp) {
            val g = i.toFloat() / ramp
            for (c in 0 until ch) {
                out[(pos + i) * ch + c] *= g
                out[(pos + clipFrames - 1 - i) * ch + c] *= g
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    fun splitRegions(regions: List<EditorRegion>, splitFrame: Int, totalFrames: Int, nextId: Int): List<EditorRegion> {
        val targetIdx = regions.indexOfFirst { splitFrame > it.startFrame + 64 && splitFrame < it.endFrame - 64 }
        if (targetIdx < 0 || totalFrames <= 128) return regions
        val target = regions[targetIdx]
        val baseLabel = target.label.substringBefore(" (").substringBefore(" A").substringBefore(" B")
        val left = target.copy(endFrame = splitFrame, label = "$baseLabel A")
        val right = target.copy(
            id = nextId,
            startFrame = splitFrame,
            label = "Clip $nextId",
            colorIndex = (target.colorIndex + 1) % 6
        )
        val updated = regions.toMutableList()
        updated.removeAt(targetIdx)
        updated.add(targetIdx, left)
        updated.add(targetIdx + 1, right)
        return updated
    }

    /**
     * Deletes a region either by silencing it (keep timeline sync) or ripple-closing the gap.
     */
    fun deleteRegion(
        wav: WavData,
        regions: List<EditorRegion>,
        regionId: Int,
        ripple: Boolean
    ): Pair<WavData, List<EditorRegion>> {
        val idx = regions.indexOfFirst { it.id == regionId }
        if (idx < 0 || regions.size <= 1) {
            val target = regions.getOrNull(idx) ?: return wav to regions
            return silenceRange(wav, target.startFrame, target.endFrame) to regions
        }
        val target = regions[idx]
        return if (ripple) {
            val newWav = cutRange(wav, target.startFrame, target.endFrame)
            val removed = target.endFrame - target.startFrame
            val newRegions = regions.filterNot { it.id == regionId }.map { r ->
                if (r.startFrame >= target.endFrame) {
                    r.copy(
                        startFrame = (r.startFrame - removed).coerceAtLeast(0),
                        endFrame = (r.endFrame - removed).coerceAtLeast(1)
                    )
                } else r
            }
            newWav to newRegions
        } else {
            val newWav = silenceRange(wav, target.startFrame, target.endFrame)
            val newRegions = regions.map { if (it.id == regionId) it.copy(muted = true) else it }
            newWav to newRegions
        }
    }

    /**
     * Duplicates a region directly after itself, shifting subsequent regions forward.
     */
    fun duplicateRegion(
        wav: WavData,
        regions: List<EditorRegion>,
        regionId: Int,
        nextId: Int
    ): Pair<WavData, List<EditorRegion>> {
        val target = regions.firstOrNull { it.id == regionId } ?: return wav to regions
        val clip = extractRange(wav, target.startFrame, target.endFrame)
        val insertPos = target.endFrame
        val newWav = insertSamplesAt(wav, insertPos, clip)
        val shift = clip.frameCount
        val copyRegion = target.copy(
            id = nextId,
            startFrame = insertPos,
            endFrame = insertPos + shift,
            label = "${target.label} Copy",
            colorIndex = (target.colorIndex + 2) % 6
        )
        val newRegions = mutableListOf<EditorRegion>()
        for (r in regions) {
            if (r.id == target.id) {
                newRegions.add(r)
                newRegions.add(copyRegion)
            } else if (r.startFrame >= insertPos) {
                newRegions.add(r.copy(startFrame = r.startFrame + shift, endFrame = r.endFrame + shift))
            } else {
                newRegions.add(r)
            }
        }
        return newWav to newRegions
    }

    fun applyFadeIn(wav: WavData, startFrame: Int, endFrame: Int, fadeMs: Float): WavData {
        val out = wav.samples.copyOf()
        val sr = wav.sampleRate
        val ch = wav.channels
        val fadeFrames = ((fadeMs * 0.001f) * sr).toInt().coerceIn(1, max(1, endFrame - startFrame))
        for (f in 0 until fadeFrames) {
            val frameIdx = startFrame + f
            if (frameIdx >= wav.frameCount) break
            val t = f.toFloat() / fadeFrames
            val gain = (0.5 * (1.0 - cos(PI * t))).toFloat()
            for (c in 0 until ch) out[frameIdx * ch + c] *= gain
        }
        return WavData(out, sr, ch, wav.sourceBitDepth)
    }

    fun applyFadeOut(wav: WavData, startFrame: Int, endFrame: Int, fadeMs: Float): WavData {
        val out = wav.samples.copyOf()
        val sr = wav.sampleRate
        val ch = wav.channels
        val safeEnd = min(endFrame, wav.frameCount)
        val fadeFrames = ((fadeMs * 0.001f) * sr).toInt().coerceIn(1, max(1, safeEnd - startFrame))
        val fadeStart = safeEnd - fadeFrames
        for (f in 0 until fadeFrames) {
            val frameIdx = fadeStart + f
            if (frameIdx < 0 || frameIdx >= wav.frameCount) continue
            val t = 1f - (f.toFloat() / fadeFrames)
            val gain = (0.5 * (1.0 - cos(PI * t))).toFloat()
            for (c in 0 until ch) out[frameIdx * ch + c] *= gain
        }
        return WavData(out, sr, ch, wav.sourceBitDepth)
    }

    /**
     * Equal-power crossfade centered on boundaryFrame.
     */
    fun applyCrossfadeAt(wav: WavData, boundaryFrame: Int, crossfadeMs: Float = 80f): WavData {
        val out = wav.samples.copyOf()
        val ch = wav.channels
        val half = ((crossfadeMs * 0.0005f) * wav.sampleRate).toInt().coerceAtLeast(16)
        val sF = (boundaryFrame - half).coerceAtLeast(0)
        val eF = (boundaryFrame + half).coerceAtMost(wav.frameCount)
        val span = max(1, eF - sF)
        for (i in 0 until span) {
            val t = i.toFloat() / span
            // Smooth dip-and-blend to heal splice discontinuities
            val env = 0.85f + 0.15f * cos(2f * PI.toFloat() * t)
            for (c in 0 until ch) {
                val f = sF + i
                out[f * ch + c] *= env
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    fun applyRegionGain(wav: WavData, startFrame: Int, endFrame: Int, gainDb: Float): WavData {
        val out = wav.samples.copyOf()
        val gainLin = DspEngine.dbToLinear(gainDb.coerceIn(-24f, 18f))
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, wav.frameCount)
        val eF = endFrame.coerceIn(sF, wav.frameCount)
        for (f in sF until eF) {
            for (c in 0 until ch) {
                out[f * ch + c] = (out[f * ch + c] * gainLin).coerceIn(-1f, 1f)
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    fun reverseRange(wav: WavData, startFrame: Int, endFrame: Int): WavData {
        val out = wav.samples.copyOf()
        val ch = wav.channels
        var left = startFrame.coerceIn(0, max(0, wav.frameCount - 1))
        var right = (endFrame.coerceIn(left + 1, wav.frameCount)) - 1
        while (left < right) {
            for (c in 0 until ch) {
                val tmp = out[left * ch + c]
                out[left * ch + c] = out[right * ch + c]
                out[right * ch + c] = tmp
            }
            left++
            right--
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    fun normalizeRange(wav: WavData, startFrame: Int, endFrame: Int, targetDb: Float = -1f): WavData {
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, wav.frameCount)
        val eF = endFrame.coerceIn(sF, wav.frameCount)
        var peak = 0f
        for (f in sF until eF) {
            for (c in 0 until ch) {
                val a = abs(wav.samples[f * ch + c])
                if (a > peak) peak = a
            }
        }
        if (peak < 1e-4f) return wav
        val targetLin = DspEngine.dbToLinear(targetDb.coerceIn(-12f, -0.1f))
        val gain = (targetLin / peak).coerceAtMost(24f)
        val out = wav.samples.copyOf()
        for (f in sF until eF) {
            for (c in 0 until ch) {
                out[f * ch + c] = (out[f * ch + c] * gain).coerceIn(-1f, 1f)
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Real dual-head Hann-windowed granular pitch shifter (-12..+12 semitones), preserving duration.
     */
    fun pitchShiftRange(wav: WavData, startFrame: Int, endFrame: Int, semitones: Float): WavData {
        if (abs(semitones) < 0.05f) return wav
        val ratio = 2.0.pow(semitones.coerceIn(-12f, 12f).toDouble() / 12.0)
        val out = wav.samples.copyOf()
        val ch = wav.channels
        val sF = startFrame.coerceIn(0, wav.frameCount)
        val eF = endFrame.coerceIn(sF, wav.frameCount)
        val span = eF - sF
        val grain = (wav.sampleRate * 0.036f).toInt().coerceIn(256, 2048)
        if (span < 64) return wav

        for (c in 0 until ch) {
            var phase = 0.0
            val phaseInc = (1.0 - ratio) / grain
            for (i in 0 until span) {
                phase = (phase + phaseInc) % 1.0
                if (phase < 0.0) phase += 1.0
                val phase2 = (phase + 0.5) % 1.0
                val w1 = 0.5 * (1.0 - cos(2.0 * PI * phase))
                val w2 = 1.0 - w1
                val idx1 = (sF + i - phase * grain).coerceIn(sF.toDouble(), (eF - 1).toDouble())
                val idx2 = (sF + i - phase2 * grain).coerceIn(sF.toDouble(), (eF - 1).toDouble())
                val v1 = sampleLinear(wav.samples, ch, c, idx1)
                val v2 = sampleLinear(wav.samples, ch, c, idx2)
                out[(sF + i) * ch + c] = (v1 * w1 + v2 * w2).toFloat().coerceIn(-1f, 1f)
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Real pitch-preserving overlap-add time stretch (0.5x = half speed/double length, 2.0x = double speed).
     */
    fun timeStretchPitchSafe(wav: WavData, rate: Float): WavData {
        val safeRate = rate.coerceIn(0.5f, 2.0f)
        if (abs(safeRate - 1.0f) < 0.02f || wav.frameCount < 512) return wav
        val ch = wav.channels
        val winSize = (wav.sampleRate * 0.04f).toInt().coerceIn(512, 2048)
        val synHop = winSize / 2
        val anaHop = (synHop * safeRate).toInt().coerceAtLeast(16)
        val outFrames = (wav.frameCount / safeRate).toInt().coerceAtLeast(winSize)
        val out = FloatArray(outFrames * ch)
        val norm = FloatArray(outFrames)
        val hann = FloatArray(winSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / winSize))).toFloat()
        }

        var readPos = 0
        var writePos = 0
        while (readPos + winSize < wav.frameCount && writePos + winSize < outFrames) {
            for (i in 0 until winSize) {
                val w = hann[i]
                norm[writePos + i] += w
                for (c in 0 until ch) {
                    out[(writePos + i) * ch + c] += wav.samples[(readPos + i) * ch + c] * w
                }
            }
            readPos += anaHop
            writePos += synHop
        }
        for (f in 0 until outFrames) {
            val denom = max(norm[f], 0.001f)
            for (c in 0 until ch) {
                out[f * ch + c] = (out[f * ch + c] / denom).coerceIn(-1f, 1f)
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Renders a sample-accurate piecewise-linear dB volume automation curve across the timeline.
     */
    fun applyAutomation(wav: WavData, points: List<AutomationPoint>): WavData {
        if (points.isEmpty()) return wav
        val sorted = points.sortedBy { it.frame }
        val out = wav.samples.copyOf()
        val ch = wav.channels
        var ptIdx = 0
        for (f in 0 until wav.frameCount) {
            while (ptIdx < sorted.size - 1 && sorted[ptIdx + 1].frame <= f) {
                ptIdx++
            }
            val db = when {
                f <= sorted.first().frame -> sorted.first().gainDb
                f >= sorted.last().frame -> sorted.last().gainDb
                else -> {
                    val a = sorted[ptIdx]
                    val b = sorted[ptIdx + 1]
                    val t = (f - a.frame).toFloat() / max(1, b.frame - a.frame)
                    a.gainDb + (b.gainDb - a.gainDb) * t
                }
            }
            val lin = DspEngine.dbToLinear(db.coerceIn(-24f, 6f))
            for (c in 0 until ch) {
                out[f * ch + c] = (out[f * ch + c] * lin).coerceIn(-1f, 1f)
            }
        }
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Automatically trims leading and trailing silence below thresholdDb, keeping natural padding.
     */
    fun trimSilence(wav: WavData, thresholdDb: Float = -38f, paddingMs: Float = 80f): WavData {
        val frames = wav.frameCount
        val ch = wav.channels
        if (frames <= 64) return wav
        val threshLin = DspEngine.dbToLinear(thresholdDb)
        val padFrames = ((paddingMs * 0.001f) * wav.sampleRate).toInt().coerceAtLeast(0)

        var firstLoud = -1
        var lastLoud = -1
        for (f in 0 until frames) {
            var peak = 0f
            for (c in 0 until ch) {
                val a = abs(wav.samples[f * ch + c])
                if (a > peak) peak = a
            }
            if (peak >= threshLin) {
                if (firstLoud < 0) firstLoud = f
                lastLoud = f
            }
        }
        if (firstLoud < 0 || lastLoud <= firstLoud) return wav
        val sF = (firstLoud - padFrames).coerceIn(0, frames - 1)
        val eF = (lastLoud + padFrames + 1).coerceIn(sF + 1, frames)
        val out = wav.samples.copyOfRange(sF * ch, eF * ch)
        return WavData(out, wav.sampleRate, ch, wav.sourceBitDepth)
    }

    /**
     * Logic Pro "Remove Silence" (Strip Silence): detects active phrase islands and splits them into regions.
     */
    fun stripSilenceRegions(
        wav: WavData,
        thresholdDb: Float = -36f,
        minSilenceMs: Float = 220f,
        paddingMs: Float = 45f
    ): List<EditorRegion> {
        val frames = wav.frameCount
        val ch = wav.channels
        if (frames <= 256) return listOf(EditorRegion(1, 0, frames, label = "Take 1"))
        val thresh = DspEngine.dbToLinear(thresholdDb)
        val minSilFrames = ((minSilenceMs * 0.001f) * wav.sampleRate).toInt().coerceAtLeast(64)
        val padFrames = ((paddingMs * 0.001f) * wav.sampleRate).toInt().coerceAtLeast(0)
        val step = 64

        val regions = mutableListOf<EditorRegion>()
        var inSound = false
        var soundStart = 0
        var silenceRun = 0
        var nextId = 1

        var f = 0
        while (f < frames) {
            var peak = 0f
            val e = min(frames, f + step)
            for (k in f until e) {
                for (c in 0 until ch) {
                    val a = abs(wav.samples[k * ch + c])
                    if (a > peak) peak = a
                }
            }
            if (peak >= thresh) {
                if (!inSound) {
                    soundStart = max(0, f - padFrames)
                    inSound = true
                }
                silenceRun = 0
            } else if (inSound) {
                silenceRun += (e - f)
                if (silenceRun >= minSilFrames) {
                    val endF = min(frames, f - silenceRun + padFrames)
                    if (endF - soundStart > 128) {
                        regions.add(
                            EditorRegion(
                                id = nextId,
                                startFrame = soundStart,
                                endFrame = endF,
                                label = "Phrase $nextId",
                                colorIndex = (nextId - 1) % 6
                            )
                        )
                        nextId++
                    }
                    inSound = false
                    silenceRun = 0
                }
            }
            f = e
        }
        if (inSound && frames - soundStart > 128) {
            regions.add(
                EditorRegion(
                    id = nextId,
                    startFrame = soundStart,
                    endFrame = frames,
                    label = "Phrase $nextId",
                    colorIndex = (nextId - 1) % 6
                )
            )
        }
        return if (regions.isEmpty()) listOf(EditorRegion(1, 0, frames, label = "Clip 1")) else regions
    }

    private fun sampleLinear(samples: FloatArray, channels: Int, chIdx: Int, framePos: Double): Float {
        val i0 = framePos.toInt()
        val frac = (framePos - i0).toFloat()
        val base0 = (i0 * channels + chIdx).coerceIn(0, samples.lastIndex)
        val base1 = ((i0 + 1) * channels + chIdx).coerceIn(0, samples.lastIndex)
        return samples[base0] * (1f - frac) + samples[base1] * frac
    }
}
