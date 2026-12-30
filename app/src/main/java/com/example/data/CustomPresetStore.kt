package com.example.data

import android.content.Context
import com.example.audio.AutoTuneScale
import com.example.audio.DspChainParams
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CustomVocalPreset(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val dsp: DspChainParams
)

/**
 * Lightweight local JSON persistence for user-saved Effects Studio presets.
 * Stores privately in app filesDir with zero Room schema migration risk.
 */
class CustomPresetStore(private val context: Context) {

    private val file: File
        get() = File(context.filesDir, "custom_presets.json")

    fun loadAll(): List<CustomVocalPreset> {
        val f = file
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CustomVocalPreset(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                            dsp = dspFromJson(o.getJSONObject("dsp"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAll(list: List<CustomVocalPreset>) {
        val arr = JSONArray()
        list.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("createdAtMs", preset.createdAtMs)
                    put("dsp", dspToJson(preset.dsp))
                }
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    private fun dspToJson(p: DspChainParams): JSONObject = JSONObject().apply {
        put("presetId", p.presetId)
        put("hpfEnabled", p.hpfEnabled)
        put("hpfCutoffHz", p.hpfCutoffHz)
        put("eqEnabled", p.eqEnabled)
        put("lowShelfGainDb", p.lowShelfGainDb)
        put("lowShelfFreqHz", p.lowShelfFreqHz)
        put("lowMidGainDb", p.lowMidGainDb)
        put("lowMidFreqHz", p.lowMidFreqHz)
        put("lowMidQ", p.lowMidQ)
        put("presenceGainDb", p.presenceGainDb)
        put("presenceFreqHz", p.presenceFreqHz)
        put("presenceQ", p.presenceQ)
        put("highShelfGainDb", p.highShelfGainDb)
        put("highShelfFreqHz", p.highShelfFreqHz)
        put("noiseReductionEnabled", p.noiseReductionEnabled)
        put("noiseReductionAmount", p.noiseReductionAmount)
        put("deEsserEnabled", p.deEsserEnabled)
        put("deEsserFreqHz", p.deEsserFreqHz)
        put("deEsserThresholdDb", p.deEsserThresholdDb)
        put("deEsserAmount", p.deEsserAmount)
        put("compressorEnabled", p.compressorEnabled)
        put("compThresholdDb", p.compThresholdDb)
        put("compRatio", p.compRatio)
        put("compAttackMs", p.compAttackMs)
        put("compReleaseMs", p.compReleaseMs)
        put("compMakeupDb", p.compMakeupDb)
        put("saturationEnabled", p.saturationEnabled)
        put("saturationDrive", p.saturationDrive)
        put("saturationMix", p.saturationMix)
        put("exciterEnabled", p.exciterEnabled)
        put("exciterAmount", p.exciterAmount)
        put("exciterFreqHz", p.exciterFreqHz)
        put("autoTuneEnabled", p.autoTuneEnabled)
        put("autoTuneKey", p.autoTuneKey)
        put("autoTuneScale", p.autoTuneScale.name)
        put("autoTuneSpeedMs", p.autoTuneSpeedMs)
        put("autoTuneMix", p.autoTuneMix)
        put("doublerEnabled", p.doublerEnabled)
        put("doublerRateHz", p.doublerRateHz)
        put("doublerDepthMs", p.doublerDepthMs)
        put("doublerWidth", p.doublerWidth)
        put("doublerMix", p.doublerMix)
        put("reverbEnabled", p.reverbEnabled)
        put("reverbRoomSize", p.reverbRoomSize)
        put("reverbDamping", p.reverbDamping)
        put("reverbMix", p.reverbMix)
        put("delayEnabled", p.delayEnabled)
        put("delayTimeMs", p.delayTimeMs)
        put("delayFeedback", p.delayFeedback)
        put("delayMix", p.delayMix)
        put("delayBpm", p.delayBpm)
        put("delayDivision", p.delayDivision)
        put("limiterEnabled", p.limiterEnabled)
        put("limiterCeilingDb", p.limiterCeilingDb)
        put("normalizeEnabled", p.normalizeEnabled)
        put("normalizeTargetDb", p.normalizeTargetDb)
    }

    private fun dspFromJson(o: JSONObject): DspChainParams {
        val d = DspChainParams()
        val scaleName = o.optString("autoTuneScale", d.autoTuneScale.name)
        val scale = runCatching { AutoTuneScale.valueOf(scaleName) }.getOrDefault(d.autoTuneScale)
        return d.copy(
            presetId = o.optString("presetId", "custom"),
            hpfEnabled = o.optBoolean("hpfEnabled", d.hpfEnabled),
            hpfCutoffHz = o.optDouble("hpfCutoffHz", d.hpfCutoffHz.toDouble()).toFloat(),
            eqEnabled = o.optBoolean("eqEnabled", d.eqEnabled),
            lowShelfGainDb = o.optDouble("lowShelfGainDb", d.lowShelfGainDb.toDouble()).toFloat(),
            lowShelfFreqHz = o.optDouble("lowShelfFreqHz", d.lowShelfFreqHz.toDouble()).toFloat(),
            lowMidGainDb = o.optDouble("lowMidGainDb", d.lowMidGainDb.toDouble()).toFloat(),
            lowMidFreqHz = o.optDouble("lowMidFreqHz", d.lowMidFreqHz.toDouble()).toFloat(),
            lowMidQ = o.optDouble("lowMidQ", d.lowMidQ.toDouble()).toFloat(),
            presenceGainDb = o.optDouble("presenceGainDb", d.presenceGainDb.toDouble()).toFloat(),
            presenceFreqHz = o.optDouble("presenceFreqHz", d.presenceFreqHz.toDouble()).toFloat(),
            presenceQ = o.optDouble("presenceQ", d.presenceQ.toDouble()).toFloat(),
            highShelfGainDb = o.optDouble("highShelfGainDb", d.highShelfGainDb.toDouble()).toFloat(),
            highShelfFreqHz = o.optDouble("highShelfFreqHz", d.highShelfFreqHz.toDouble()).toFloat(),
            noiseReductionEnabled = o.optBoolean("noiseReductionEnabled", d.noiseReductionEnabled),
            noiseReductionAmount = o.optDouble("noiseReductionAmount", d.noiseReductionAmount.toDouble()).toFloat(),
            deEsserEnabled = o.optBoolean("deEsserEnabled", d.deEsserEnabled),
            deEsserFreqHz = o.optDouble("deEsserFreqHz", d.deEsserFreqHz.toDouble()).toFloat(),
            deEsserThresholdDb = o.optDouble("deEsserThresholdDb", d.deEsserThresholdDb.toDouble()).toFloat(),
            deEsserAmount = o.optDouble("deEsserAmount", d.deEsserAmount.toDouble()).toFloat(),
            compressorEnabled = o.optBoolean("compressorEnabled", d.compressorEnabled),
            compThresholdDb = o.optDouble("compThresholdDb", d.compThresholdDb.toDouble()).toFloat(),
            compRatio = o.optDouble("compRatio", d.compRatio.toDouble()).toFloat(),
            compAttackMs = o.optDouble("compAttackMs", d.compAttackMs.toDouble()).toFloat(),
            compReleaseMs = o.optDouble("compReleaseMs", d.compReleaseMs.toDouble()).toFloat(),
            compMakeupDb = o.optDouble("compMakeupDb", d.compMakeupDb.toDouble()).toFloat(),
            saturationEnabled = o.optBoolean("saturationEnabled", d.saturationEnabled),
            saturationDrive = o.optDouble("saturationDrive", d.saturationDrive.toDouble()).toFloat(),
            saturationMix = o.optDouble("saturationMix", d.saturationMix.toDouble()).toFloat(),
            exciterEnabled = o.optBoolean("exciterEnabled", d.exciterEnabled),
            exciterAmount = o.optDouble("exciterAmount", d.exciterAmount.toDouble()).toFloat(),
            exciterFreqHz = o.optDouble("exciterFreqHz", d.exciterFreqHz.toDouble()).toFloat(),
            autoTuneEnabled = o.optBoolean("autoTuneEnabled", d.autoTuneEnabled),
            autoTuneKey = o.optInt("autoTuneKey", d.autoTuneKey),
            autoTuneScale = scale,
            autoTuneSpeedMs = o.optDouble("autoTuneSpeedMs", d.autoTuneSpeedMs.toDouble()).toFloat(),
            autoTuneMix = o.optDouble("autoTuneMix", d.autoTuneMix.toDouble()).toFloat(),
            doublerEnabled = o.optBoolean("doublerEnabled", d.doublerEnabled),
            doublerRateHz = o.optDouble("doublerRateHz", d.doublerRateHz.toDouble()).toFloat(),
            doublerDepthMs = o.optDouble("doublerDepthMs", d.doublerDepthMs.toDouble()).toFloat(),
            doublerWidth = o.optDouble("doublerWidth", d.doublerWidth.toDouble()).toFloat(),
            doublerMix = o.optDouble("doublerMix", d.doublerMix.toDouble()).toFloat(),
            reverbEnabled = o.optBoolean("reverbEnabled", d.reverbEnabled),
            reverbRoomSize = o.optDouble("reverbRoomSize", d.reverbRoomSize.toDouble()).toFloat(),
            reverbDamping = o.optDouble("reverbDamping", d.reverbDamping.toDouble()).toFloat(),
            reverbMix = o.optDouble("reverbMix", d.reverbMix.toDouble()).toFloat(),
            delayEnabled = o.optBoolean("delayEnabled", d.delayEnabled),
            delayTimeMs = o.optDouble("delayTimeMs", d.delayTimeMs.toDouble()).toFloat(),
            delayFeedback = o.optDouble("delayFeedback", d.delayFeedback.toDouble()).toFloat(),
            delayMix = o.optDouble("delayMix", d.delayMix.toDouble()).toFloat(),
            delayBpm = o.optDouble("delayBpm", d.delayBpm.toDouble()).toFloat(),
            delayDivision = o.optString("delayDivision", d.delayDivision),
            limiterEnabled = o.optBoolean("limiterEnabled", d.limiterEnabled),
            limiterCeilingDb = o.optDouble("limiterCeilingDb", d.limiterCeilingDb.toDouble()).toFloat(),
            normalizeEnabled = o.optBoolean("normalizeEnabled", d.normalizeEnabled),
            normalizeTargetDb = o.optDouble("normalizeTargetDb", d.normalizeTargetDb.toDouble()).toFloat()
        )
    }
}
