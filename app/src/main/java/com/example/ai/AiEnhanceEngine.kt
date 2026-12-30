package com.example.ai

import android.util.Log
import com.example.audio.AudioStats
import com.example.audio.BitDepth
import com.example.audio.DspChainParams
import com.example.audio.WavCodec
import com.example.audio.WavData
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiEnhanceEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_WAV_BYTES = 12 * 1024 * 1024 // well below 20MB limit

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AiEnhanceMode(val label: String, val subtitle: String) {
    NOISE_REMOVAL("AI Noise Removal", "Analyzes steady hiss/hum & strips noise spectrum"),
    VOICE_CLARITY("Voice Clarity", "Sharpens vocal articulation & removes muddiness"),
    BACKGROUND_SUPPRESSION("Background Suppression", "Attenuates ambient room & crowd bleed"),
    VOCAL_ENHANCEMENT("Vocal Enhancement", "Full mastering chain tuned to your voice timbre")
}

data class AiAnalysisReport(
    val mode: AiEnhanceMode,
    val clarityScore: Int,
    val noiseSeverity: String,
    val sibilanceLevel: String,
    val roomEchoLevel: String,
    val diagnosisSummary: String,
    val recommendedActions: List<String>,
    val dspParams: DspChainParams,
    val modelUsed: String
)

/**
 * Real multimodal audio enhancement analyzer powered by Firebase AI Logic (Gemini).
 * Uploads a compact mono 16kHz WAV excerpt of the actual recording so Gemini hears
 * the real audio characteristics and prescribes precision spectral/DSP parameters.
 */
class AiEnhanceEngine {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "clarityScore" to Schema.integer(description = "Overall vocal clarity score from 0 to 100"),
            "noiseSeverity" to Schema.enumeration(listOf("Low", "Moderate", "High")),
            "sibilanceLevel" to Schema.enumeration(listOf("Controlled", "Moderate", "Harsh")),
            "roomEchoLevel" to Schema.enumeration(listOf("Dry", "Moderate", "Reverberant")),
            "diagnosisSummary" to Schema.string(description = "Concise 2-sentence studio engineer diagnosis of this actual recording"),
            "recommendedActions" to Schema.array(
                items = Schema.string(),
                description = "3 short bullet actions applied to restore and enhance the audio"
            ),
            "hpfCutoffHz" to Schema.double(description = "Recommended high-pass cutoff between 50 and 160 Hz"),
            "noiseReductionAmount" to Schema.double(description = "Spectral subtraction strength from 0.05 to 0.85"),
            "lowShelfGainDb" to Schema.double(description = "Low shelf EQ gain between -6 and 6 dB"),
            "lowMidGainDb" to Schema.double(description = "Low-mid mud cut/boost around 360 Hz between -6 and 4 dB"),
            "presenceGainDb" to Schema.double(description = "Vocal presence EQ around 3.2 kHz between -3 and 6 dB"),
            "highShelfGainDb" to Schema.double(description = "Air shelf EQ around 9.5 kHz between -4 and 6 dB"),
            "deEsserAmount" to Schema.double(description = "De-esser attenuation strength from 0.0 to 0.85"),
            "compThresholdDb" to Schema.double(description = "Compressor threshold between -30 and -8 dB"),
            "compRatio" to Schema.double(description = "Compressor ratio between 1.5 and 6.0"),
            "compMakeupDb" to Schema.double(description = "Makeup gain between 0 and 6 dB"),
            "exciterAmount" to Schema.double(description = "High-frequency harmonic exciter amount from 0.0 to 0.45"),
            "saturationMix" to Schema.double(description = "Subtle analog warmth mix from 0.0 to 0.40")
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    suspend fun analyzeAndTune(
        wav: WavData,
        stats: AudioStats,
        mode: AiEnhanceMode,
        onStatus: (String) -> Unit = {}
    ): AiAnalysisReport {
        onStatus("Preparing audio excerpt for AI acoustic inspection...")
        // Downsample to 16 kHz mono WAV excerpt (max ~45s) so multimodal upload is fast and < 20MB
        val excerpt = prepareCompactExcerpt(wav)
        val wavBytes = WavCodec.encodeWavBytes(excerpt, BitDepth.PCM_16)
        require(wavBytes.size <= MAX_INLINE_WAV_BYTES) {
            "Audio excerpt exceeds safe upload size. Try trimming the recording first."
        }

        val promptText = buildString {
            appendLine("You are a senior mastering and vocal restoration engineer at KOBIR STUDIO.")
            appendLine("Listen carefully to the attached vocal recording and diagnose its real acoustic quality.")
            appendLine("Requested AI Enhance Mode: ${mode.label} (${mode.subtitle}).")
            appendLine("Measured signal metrics: Peak=${"%.1f".format(stats.peakDb)} dBFS, RMS=${"%.1f".format(stats.rmsDb)} dBFS, Estimated Noise Floor=${"%.1f".format(stats.estimatedNoiseFloorDb)} dBFS, SNR=${"%.1f".format(stats.snrDb)} dB, Dynamic Range=${"%.1f".format(stats.dynamicRangeDb)} dB.")
            appendLine("Return realistic, musically tasteful parameter values specifically tailored to this recording.")
            appendLine("For Noise Removal or Background Suppression, prioritize clean spectral subtraction without harsh robotic artifacts.")
            appendLine("For Voice Clarity, cut low-mid mud and lift vocal articulation cleanly.")
            appendLine("For Vocal Enhancement, balance tone, gentle compression, sibilance control, and subtle air.")
        }

        val multimodalContent = content {
            inlineData(wavBytes, "audio/wav")
            text(promptText)
        }

        var usedModel = "gemini-4-hydrogen"
        val jsonString = try {
            onStatus("Analyzing voice with Gemini Hydrogen...")
            withTimeout(PRIMARY_TIMEOUT_MS) {
                streamToText(primaryModel, multimodalContent)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
            usedModel = "gemini-3.5-flash-lite"
            onStatus("Retrying with fast Gemini Flash-Lite...")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamToText(fallbackModel, multimodalContent)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Non-transient Firebase AI error", e)
                throw e
            }
            Log.w(TAG, "Primary model transient error; failing over", e)
            usedModel = "gemini-3.5-flash-lite"
            onStatus("Retrying with fast Gemini Flash-Lite...")
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamToText(fallbackModel, multimodalContent)
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI model returned an empty analysis response.")
        }

        return parseReport(jsonString, mode, usedModel)
    }

    private suspend fun streamToText(
        model: GenerativeModel,
        input: com.google.firebase.ai.type.Content
    ): String {
        val sb = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                sb.append(delta)
            }
        }
        return sb.toString()
    }

    private fun prepareCompactExcerpt(wav: WavData): WavData {
        val mono = if (wav.channels > 1) WavCodec.convertChannels(wav, 1) else wav
        val resampled = if (mono.sampleRate > 16000) WavCodec.resample(mono, 16000) else mono
        val maxFrames = resampled.sampleRate * 45 // first 45 seconds max
        return if (resampled.frameCount > maxFrames) {
            WavData(
                samples = resampled.samples.copyOfRange(0, maxFrames),
                sampleRate = resampled.sampleRate,
                channels = 1,
                sourceBitDepth = 16
            )
        } else {
            resampled
        }
    }

    private fun parseReport(jsonString: String, mode: AiEnhanceMode, modelUsed: String): AiAnalysisReport {
        val json = JSONObject(jsonString)
        val actionsArr = json.optJSONArray("recommendedActions")
        val actions = mutableListOf<String>()
        if (actionsArr != null) {
            for (i in 0 until actionsArr.length()) {
                actions.add(actionsArr.optString(i))
            }
        }

        val hpf = json.optDouble("hpfCutoffHz", 85.0).toFloat().coerceIn(50f, 160f)
        val nr = json.optDouble("noiseReductionAmount", 0.35).toFloat().coerceIn(0.05f, 0.85f)
        val lowShelf = json.optDouble("lowShelfGainDb", 0.0).toFloat().coerceIn(-6f, 6f)
        val lowMid = json.optDouble("lowMidGainDb", -1.5).toFloat().coerceIn(-6f, 4f)
        val presence = json.optDouble("presenceGainDb", 2.0).toFloat().coerceIn(-3f, 6f)
        val highShelf = json.optDouble("highShelfGainDb", 1.5).toFloat().coerceIn(-4f, 6f)
        val deEsser = json.optDouble("deEsserAmount", 0.4).toFloat().coerceIn(0f, 0.85f)
        val compThresh = json.optDouble("compThresholdDb", -20.0).toFloat().coerceIn(-30f, -8f)
        val compRatio = json.optDouble("compRatio", 3.0).toFloat().coerceIn(1.5f, 6f)
        val compMakeup = json.optDouble("compMakeupDb", 2.5).toFloat().coerceIn(0f, 6f)
        val exciter = json.optDouble("exciterAmount", 0.15).toFloat().coerceIn(0f, 0.45f)
        val satMix = json.optDouble("saturationMix", 0.15).toFloat().coerceIn(0f, 0.40f)

        val dsp = DspChainParams(
            presetId = "ai_${mode.name.lowercase()}",
            hpfEnabled = true,
            hpfCutoffHz = hpf,
            eqEnabled = mode != AiEnhanceMode.NOISE_REMOVAL || presence != 0f || lowMid != 0f,
            lowShelfFreqHz = 120f,
            lowShelfGainDb = lowShelf,
            lowMidFreqHz = 360f,
            lowMidGainDb = lowMid,
            presenceFreqHz = 3200f,
            presenceGainDb = presence,
            highShelfFreqHz = 9500f,
            highShelfGainDb = highShelf,
            noiseReductionEnabled = nr > 0.05f,
            noiseReductionAmount = when (mode) {
                AiEnhanceMode.NOISE_REMOVAL, AiEnhanceMode.BACKGROUND_SUPPRESSION -> nr.coerceAtLeast(0.32f)
                else -> nr
            },
            deEsserEnabled = deEsser > 0.08f,
            deEsserFreqHz = 6600f,
            deEsserThresholdDb = -24f,
            deEsserAmount = deEsser,
            compressorEnabled = mode == AiEnhanceMode.VOCAL_ENHANCEMENT || mode == AiEnhanceMode.VOICE_CLARITY || compRatio > 1.6f,
            compThresholdDb = compThresh,
            compRatio = compRatio,
            compAttackMs = 10f,
            compReleaseMs = 115f,
            compMakeupDb = compMakeup,
            saturationEnabled = mode == AiEnhanceMode.VOCAL_ENHANCEMENT && satMix > 0.05f,
            saturationDrive = 0.28f,
            saturationMix = satMix,
            exciterEnabled = exciter > 0.05f && mode != AiEnhanceMode.NOISE_REMOVAL,
            exciterAmount = exciter,
            exciterFreqHz = 4800f,
            reverbEnabled = false,
            delayEnabled = false,
            limiterEnabled = true,
            limiterCeilingDb = -0.5f,
            normalizeEnabled = true,
            normalizeTargetDb = -1.0f
        )

        return AiAnalysisReport(
            mode = mode,
            clarityScore = json.optInt("clarityScore", 72).coerceIn(0, 100),
            noiseSeverity = json.optString("noiseSeverity", "Moderate"),
            sibilanceLevel = json.optString("sibilanceLevel", "Moderate"),
            roomEchoLevel = json.optString("roomEchoLevel", "Dry"),
            diagnosisSummary = json.optString("diagnosisSummary", "Vocal analyzed and tuned for clean balance."),
            recommendedActions = actions.ifEmpty { listOf("Spectral noise reduction", "Vocal presence EQ", "Peak limiting") },
            dspParams = dsp,
            modelUsed = modelUsed
        )
    }
}
