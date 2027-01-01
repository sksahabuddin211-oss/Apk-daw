package com.example.data

import android.content.Context
import com.example.audio.AudioEditorEngine
import com.example.audio.AutomationPoint
import com.example.audio.BitDepth
import com.example.audio.Cla2aAnalogMode
import com.example.audio.Cla2aState
import com.example.audio.Cla2aVuMode
import com.example.audio.ClarityAiState
import com.example.audio.ClarityAnalysisMode
import com.example.audio.ClarityModelType
import com.example.audio.DawBus
import com.example.audio.DawClip
import com.example.audio.DawFxPlugin
import com.example.audio.DawMasterFx
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.FreshAirFlavor
import com.example.audio.FreshAirState
import com.example.audio.HDelayNoteDiv
import com.example.audio.HDelayState
import com.example.audio.HDelayStereoMode
import com.example.audio.HDelaySyncMode
import com.example.audio.KobirCla2aStore
import com.example.audio.KobirProQStore
import com.example.audio.KobirProRackStore
import com.example.audio.KobirV2Store
import com.example.audio.MasterDitherMode
import com.example.audio.MasterLevelState
import com.example.audio.MasterLufsStandard
import com.example.audio.MasterQualityMode
import com.example.audio.ProC2DisplayMode
import com.example.audio.ProC2Distortion
import com.example.audio.ProC2State
import com.example.audio.ProC2Store
import com.example.audio.ProDsBandMode
import com.example.audio.ProDsChannelMode
import com.example.audio.ProDsDetectMode
import com.example.audio.ProDsSidechainMode
import com.example.audio.ProDsState
import com.example.audio.ProQAnalyzerMode
import com.example.audio.ProQAnalyzerSpeed
import com.example.audio.ProQBand
import com.example.audio.ProQChannelMode
import com.example.audio.ProQChannelPlacement
import com.example.audio.ProQFftSize
import com.example.audio.ProQFilterType
import com.example.audio.ProQProcessingMode
import com.example.audio.ProQState
import com.example.audio.ProRackState
import com.example.audio.VintageVerbAlgo
import com.example.audio.VintageVerbColor
import com.example.audio.VintageVerbState
import com.example.audio.WavCodec
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DawProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val trackCount: Int,
    val clipCount: Int,
    val bpm: Float
)

data class DawProjectLoaded(
    val id: String,
    val name: String,
    val tracks: List<DawTrack>,
    val buses: List<DawBus>,
    val masterGainDb: Float,
    val masterFx: DawMasterFx,
    val bpm: Float,
    val loopStartMs: Long,
    val loopEndMs: Long,
    val loopEnabled: Boolean,
    val nextIds: IntArray
)

/**
 * Reliable zero-dependency DAW Project Save & Auto-Save Storage using org.json + local WAV clip files.
 * Persists tracks, clips, trims/fades, automation, custom buses, master 10-slot plugins,
 * AUX Verb/Delay states, and all 8 flagship plugin parameter banks.
 */
object DawProjectStore {
    private const val ROOT_DIR = "daw_projects"
    private const val INDEX_FILE = "projects_index.json"
    private const val LAST_PROJECT_KEY = "lastProjectId"
    private const val AUTOSAVE_ID = "autosave_session"

    private fun rootDir(ctx: Context): File = File(ctx.filesDir, ROOT_DIR).apply { mkdirs() }
    private fun projectDir(ctx: Context, id: String): File = File(rootDir(ctx), id).apply { mkdirs() }
    private fun clipsDir(ctx: Context, id: String): File = File(projectDir(ctx, id), "clips").apply { mkdirs() }
    private fun indexFile(ctx: Context): File = File(rootDir(ctx), INDEX_FILE)

    fun getLastProjectId(ctx: Context): String? {
        return runCatching {
            val f = indexFile(ctx)
            if (!f.exists()) return null
            val obj = JSONObject(f.readText())
            obj.optString(LAST_PROJECT_KEY).takeIf { it.isNotBlank() && File(projectDir(ctx, it), "project.json").exists() }
        }.getOrNull()
    }

    fun listProjects(ctx: Context): List<DawProjectSummary> {
        return runCatching {
            val f = indexFile(ctx)
            if (!f.exists()) return emptyList()
            val arr = JSONObject(f.readText()).optJSONArray("projects") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    if (File(projectDir(ctx, id), "project.json").exists()) {
                        add(
                            DawProjectSummary(
                                id = id,
                                name = o.optString("name", "Untitled"),
                                updatedAtMs = o.optLong("updatedAtMs", 0L),
                                trackCount = o.optInt("trackCount", 0),
                                clipCount = o.optInt("clipCount", 0),
                                bpm = o.optDouble("bpm", 120.0).toFloat()
                            )
                        )
                    }
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    fun deleteProject(ctx: Context, id: String) {
        runCatching {
            File(rootDir(ctx), id).deleteRecursively()
            val list = listProjects(ctx).filterNot { it.id == id }
            val last = getLastProjectId(ctx)?.takeIf { it != id } ?: list.firstOrNull()?.id ?: ""
            writeIndex(ctx, list, last)
        }
    }

    fun saveProject(
        ctx: Context,
        projectId: String?,
        projectName: String,
        tracks: List<DawTrack>,
        buses: List<DawBus>,
        masterGainDb: Float,
        masterFx: DawMasterFx,
        bpm: Float,
        loopStartMs: Long,
        loopEndMs: Long,
        loopEnabled: Boolean,
        nextIds: IntArray,
        isAutoSave: Boolean = false
    ): String {
        val id = projectId?.takeIf { it.isNotBlank() } ?: if (isAutoSave) AUTOSAVE_ID else "proj_${UUID.randomUUID().toString().take(8)}"
        val safeName = projectName.trim().ifBlank { "Untitled Project" }
        val pDir = projectDir(ctx, id)
        val cDir = clipsDir(ctx, id)
        val now = System.currentTimeMillis()

        val root = JSONObject()
        root.put("id", id)
        root.put("name", safeName)
        root.put("updatedAtMs", now)
        root.put("masterGainDb", masterGainDb.toDouble())
        root.put("bpm", bpm.toDouble())
        root.put("loopStartMs", loopStartMs)
        root.put("loopEndMs", loopEndMs)
        root.put("loopEnabled", loopEnabled)
        root.put("nextIds", JSONArray().apply { nextIds.forEach { put(it) } })

        // Track active clip WAV filenames so we only write new/missing WAVs (fast auto-save!)
        val keepFiles = HashSet<String>()
        val tracksArr = JSONArray()
        for (t in tracks) {
            val tObj = JSONObject()
            tObj.put("id", t.id)
            tObj.put("name", t.name)
            tObj.put("colorIndex", t.colorIndex)
            tObj.put("gainDb", t.gainDb.toDouble())
            tObj.put("pan", t.pan.toDouble())
            tObj.put("muted", t.muted)
            tObj.put("solo", t.solo)
            tObj.put("recordArmed", t.recordArmed)
            tObj.put("reverbSend", t.reverbSend.toDouble())
            tObj.put("delaySend", t.delaySend.toDouble())
            tObj.put("sidechainDuckTarget", t.sidechainDuckTarget)
            if (t.outputBusId != null) tObj.put("outputBusId", t.outputBusId)
            tObj.put("busSends", JSONObject().apply { t.busSends.forEach { (k, v) -> put(k.toString(), v.toDouble()) } })
            tObj.put("busPreFader", JSONArray().apply { t.busPreFader.forEach { put(it) } })
            tObj.put("automation", JSONArray().apply {
                t.automationPoints.forEach { pt ->
                    put(JSONObject().put("f", pt.frame).put("g", pt.gainDb.toDouble()))
                }
            })
            tObj.put("fxPlugins", encodePlugins(t.fxPlugins))

            val clipsArr = JSONArray()
            for (c in t.clips) {
                val wavName = "clip_${c.id}_${c.wav.sampleRate}_${c.wav.frameCount}.wav"
                val wavFile = File(cDir, wavName)
                if (!wavFile.exists() || wavFile.length() == 0L) {
                    WavCodec.writeWav(wavFile, c.wav, BitDepth.PCM_16)
                }
                keepFiles.add(wavName)
                clipsArr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("wavFile", wavName)
                        .put("startMs", c.startMs)
                        .put("trimInMs", c.trimInMs)
                        .put("trimOutMs", c.trimOutMs)
                        .put("gainDb", c.gainDb.toDouble())
                        .put("fadeInMs", c.fadeInMs.toDouble())
                        .put("fadeOutMs", c.fadeOutMs.toDouble())
                        .put("muted", c.muted)
                        .put("colorIndex", c.colorIndex)
                )
            }
            tObj.put("clips", clipsArr)
            tracksArr.put(tObj)
        }
        root.put("tracks", tracksArr)

        // Remove orphaned clip WAVs from deleted clips
        cDir.listFiles()?.forEach { f ->
            if (f.name !in keepFiles) f.delete()
        }

        // Custom Buses
        val busesArr = JSONArray()
        for (b in buses) {
            busesArr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("name", b.name)
                    .put("colorIndex", b.colorIndex)
                    .put("gainDb", b.gainDb.toDouble())
                    .put("pan", b.pan.toDouble())
                    .put("muted", b.muted)
                    .put("solo", b.solo)
                    .put("fxPlugins", encodePlugins(b.fxPlugins))
            )
        }
        root.put("buses", busesArr)

        // Master FX
        root.put("masterFx", JSONObject().apply {
            put("masterBypass", masterFx.masterBypass)
            put("reverbReturnGain", masterFx.reverbReturnGain.toDouble())
            put("delayReturnGain", masterFx.delayReturnGain.toDouble())
            put("monoCheck", masterFx.monoCheck)
            put("smoothSidechainEnabled", masterFx.smoothSidechainEnabled)
            put("smoothSidechainDepthDb", masterFx.smoothSidechainDepthDb.toDouble())
            put("smoothSidechainBlend", masterFx.smoothSidechainBlend.toDouble())
            put("smoothSidechainAttackMs", masterFx.smoothSidechainAttackMs.toDouble())
            put("smoothSidechainReleaseMs", masterFx.smoothSidechainReleaseMs.toDouble())
            if (masterFx.smoothSidechainSourceTrackId != null) put("smoothSidechainSourceTrackId", masterFx.smoothSidechainSourceTrackId)
            put("reverbDuckEnabled", masterFx.reverbDuckEnabled)
            put("reverbDuckDepthDb", masterFx.reverbDuckDepthDb.toDouble())
            put("reverbDuckReleaseMs", masterFx.reverbDuckReleaseMs.toDouble())
            put("delayDuckEnabled", masterFx.delayDuckEnabled)
            put("delayDuckDepthDb", masterFx.delayDuckDepthDb.toDouble())
            put("delayDuckReleaseMs", masterFx.delayDuckReleaseMs.toDouble())
            put("vocalBlendEnabled", masterFx.vocalBlendEnabled)
            put("vocalBlendAmount", masterFx.vocalBlendAmount.toDouble())
            put("vocalBlendPreset", masterFx.vocalBlendPreset.name)
            put("vocalBlendDeEss", masterFx.vocalBlendDeEss)
            put("vocalBlend3dPocket", masterFx.vocalBlend3dPocket)
            put("vocalBlendTempoPreDelay", masterFx.vocalBlendTempoPreDelay)
            put("masterPlugins", encodePlugins(masterFx.masterPlugins))
            put("auxReverbPlugins", encodePlugins(masterFx.auxReverbPlugins))
        })

        // Collect all referenced plugin IDs + AUX REV (-101) & AUX DLY (-102)
        val allPlugins = buildList {
            tracks.forEach { addAll(it.fxPlugins) }
            buses.forEach { addAll(it.fxPlugins) }
            addAll(masterFx.masterPlugins)
            addAll(masterFx.auxReverbPlugins)
        }
        val pluginStates = JSONObject()
        val proQSnap = KobirProQStore.snapshotAll()
        for (p in allPlugins) {
            val key = p.id.toString()
            when (p.type) {
                DawPluginType.KOBIR_PRO_Q -> proQSnap[p.id]?.let { pluginStates.put(key, encodeProQ(it)) }
                DawPluginType.KOBIR_PRO_DS -> pluginStates.put(key, encodeProDs(KobirV2Store.proDs.current(p.id)))
                DawPluginType.KOBIR_CLARITY_AI -> pluginStates.put(key, encodeClarity(KobirV2Store.clarityAi.current(p.id)))
                DawPluginType.KOBIR_FRESH_AIR -> pluginStates.put(key, encodeFreshAir(KobirV2Store.freshAir.current(p.id)))
                DawPluginType.KOBIR_VINTAGE_VERB -> pluginStates.put(key, encodeVintageVerb(KobirV2Store.vintageVerb.current(p.id)))
                DawPluginType.KOBIR_H_DELAY -> pluginStates.put(key, encodeHDelay(KobirV2Store.hDelay.current(p.id)))
                DawPluginType.KOBIR_CLA_2A -> pluginStates.put(key, encodeCla2a(KobirCla2aStore.current(p.id)))
                DawPluginType.KOBIR_PRO_C2 -> pluginStates.put(key, encodeProC2(ProC2Store.current(p.id)))
                DawPluginType.KOBIR_MASTER_LEVEL -> pluginStates.put(key, encodeMasterLevel(KobirV2Store.masterLevel.current(p.id)))
                else -> KobirProRackStore.bankFor(p.type)?.let { pluginStates.put(key, encodeProRack(it.current(p.id))) }
            }
        }
        pluginStates.put(
            KobirV2Store.AUX_REVERB_PLUGIN_ID.toString(),
            encodeVintageVerb(KobirV2Store.vintageVerb.current(KobirV2Store.AUX_REVERB_PLUGIN_ID))
        )
        pluginStates.put(
            KobirV2Store.AUX_DELAY_PLUGIN_ID.toString(),
            encodeHDelay(KobirV2Store.hDelay.current(KobirV2Store.AUX_DELAY_PLUGIN_ID))
        )
        root.put("pluginStates", pluginStates)

        File(pDir, "project.json").writeText(root.toString())

        val summary = DawProjectSummary(
            id = id,
            name = safeName,
            updatedAtMs = now,
            trackCount = tracks.size,
            clipCount = tracks.sumOf { it.clips.size },
            bpm = bpm
        )
        val existing = listProjects(ctx).filterNot { it.id == id }
        writeIndex(ctx, listOf(summary) + existing, id)
        return id
    }

    fun loadProject(ctx: Context, id: String): DawProjectLoaded? {
        return runCatching {
            val pDir = projectDir(ctx, id)
            val cDir = File(pDir, "clips")
            val file = File(pDir, "project.json")
            if (!file.exists()) return null
            val root = JSONObject(file.readText())
            val name = root.optString("name", "Untitled Project")
            val masterGainDb = root.optDouble("masterGainDb", 0.0).toFloat()
            val bpm = root.optDouble("bpm", 120.0).toFloat()
            val loopStartMs = root.optLong("loopStartMs", 0L)
            val loopEndMs = root.optLong("loopEndMs", 8000L)
            val loopEnabled = root.optBoolean("loopEnabled", false)
            val idsArr = root.optJSONArray("nextIds")
            val nextIds = IntArray(4) { i -> idsArr?.optInt(i, 1) ?: 1 }

            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until tracksArr.length()) {
                    val o = tracksArr.getJSONObject(i)
                    val sendsObj = o.optJSONObject("busSends") ?: JSONObject()
                    val sends = mutableMapOf<Int, Float>()
                    sendsObj.keys().forEach { k ->
                        k.toIntOrNull()?.let { bId -> sends[bId] = sendsObj.optDouble(k, 0.0).toFloat() }
                    }
                    val preArr = o.optJSONArray("busPreFader") ?: JSONArray()
                    val preSet = buildSet {
                        for (j in 0 until preArr.length()) add(preArr.getInt(j))
                    }
                    val autoArr = o.optJSONArray("automation") ?: JSONArray()
                    val autoList = buildList {
                        for (j in 0 until autoArr.length()) {
                            val pt = autoArr.getJSONObject(j)
                            add(AutomationPoint(pt.optInt("f"), pt.optDouble("g").toFloat()))
                        }
                    }
                    val clipsArr = o.optJSONArray("clips") ?: JSONArray()
                    val clips = buildList {
                        for (j in 0 until clipsArr.length()) {
                            val c = clipsArr.getJSONObject(j)
                            val wavFile = File(cDir, c.optString("wavFile"))
                            if (!wavFile.exists()) continue
                            val wav = runCatching { WavCodec.readWav(wavFile) }.getOrNull() ?: continue
                            add(
                                DawClip(
                                    id = c.getInt("id"),
                                    name = c.optString("name", "Clip"),
                                    wav = wav,
                                    peaks = AudioEditorEngine.extractChannelPeaks(wav, 0, 900),
                                    startMs = c.optLong("startMs", 0L),
                                    trimInMs = c.optLong("trimInMs", 0L).coerceIn(0L, wav.durationMs),
                                    trimOutMs = c.optLong("trimOutMs", wav.durationMs).coerceIn(20L, wav.durationMs),
                                    gainDb = c.optDouble("gainDb", 0.0).toFloat(),
                                    fadeInMs = c.optDouble("fadeInMs", 0.0).toFloat(),
                                    fadeOutMs = c.optDouble("fadeOutMs", 0.0).toFloat(),
                                    muted = c.optBoolean("muted", false),
                                    colorIndex = c.optInt("colorIndex", 0)
                                )
                            )
                        }
                    }
                    add(
                        DawTrack(
                            id = o.getInt("id"),
                            name = o.optString("name", "Track"),
                            colorIndex = o.optInt("colorIndex", 0),
                            gainDb = o.optDouble("gainDb", 0.0).toFloat(),
                            pan = o.optDouble("pan", 0.0).toFloat(),
                            muted = o.optBoolean("muted", false),
                            solo = o.optBoolean("solo", false),
                            recordArmed = o.optBoolean("recordArmed", false),
                            fxPlugins = decodePlugins(o.optJSONArray("fxPlugins")),
                            reverbSend = o.optDouble("reverbSend", 0.0).toFloat(),
                            delaySend = o.optDouble("delaySend", 0.0).toFloat(),
                            sidechainDuckTarget = o.optBoolean("sidechainDuckTarget", false),
                            busSends = sends,
                            busPreFader = preSet,
                            outputBusId = if (o.has("outputBusId")) o.optInt("outputBusId") else null,
                            automationPoints = autoList,
                            clips = clips
                        )
                    )
                }
            }

            val busesArr = root.optJSONArray("buses") ?: JSONArray()
            val buses = buildList {
                for (i in 0 until busesArr.length()) {
                    val o = busesArr.getJSONObject(i)
                    add(
                        DawBus(
                            id = o.getInt("id"),
                            name = o.optString("name", "Bus"),
                            colorIndex = o.optInt("colorIndex", 2),
                            gainDb = o.optDouble("gainDb", 0.0).toFloat(),
                            pan = o.optDouble("pan", 0.0).toFloat(),
                            muted = o.optBoolean("muted", false),
                            solo = o.optBoolean("solo", false),
                            fxPlugins = decodePlugins(o.optJSONArray("fxPlugins"))
                        )
                    )
                }
            }

            val mfObj = root.optJSONObject("masterFx") ?: JSONObject()
            val masterFx = DawMasterFx(
                masterBypass = mfObj.optBoolean("masterBypass", false),
                reverbReturnGain = mfObj.optDouble("reverbReturnGain", 0.45).toFloat(),
                delayReturnGain = mfObj.optDouble("delayReturnGain", 0.35).toFloat(),
                monoCheck = mfObj.optBoolean("monoCheck", false),
                smoothSidechainEnabled = mfObj.optBoolean("smoothSidechainEnabled", false),
                smoothSidechainDepthDb = mfObj.optDouble("smoothSidechainDepthDb", 2.8).toFloat(),
                smoothSidechainBlend = mfObj.optDouble("smoothSidechainBlend", 0.72).toFloat(),
                smoothSidechainAttackMs = mfObj.optDouble("smoothSidechainAttackMs", 28.0).toFloat(),
                smoothSidechainReleaseMs = mfObj.optDouble("smoothSidechainReleaseMs", 240.0).toFloat(),
                smoothSidechainSourceTrackId = if (mfObj.has("smoothSidechainSourceTrackId")) mfObj.optInt("smoothSidechainSourceTrackId") else null,
                reverbDuckEnabled = mfObj.optBoolean("reverbDuckEnabled", true),
                reverbDuckDepthDb = mfObj.optDouble("reverbDuckDepthDb", 3.5).toFloat(),
                reverbDuckReleaseMs = mfObj.optDouble("reverbDuckReleaseMs", 260.0).toFloat(),
                delayDuckEnabled = mfObj.optBoolean("delayDuckEnabled", true),
                delayDuckDepthDb = mfObj.optDouble("delayDuckDepthDb", 4.0).toFloat(),
                delayDuckReleaseMs = mfObj.optDouble("delayDuckReleaseMs", 300.0).toFloat(),
                vocalBlendEnabled = mfObj.optBoolean("vocalBlendEnabled", true),
                vocalBlendAmount = mfObj.optDouble("vocalBlendAmount", 0.65).toFloat(),
                vocalBlendPreset = runCatching {
                    com.example.audio.VocalBlendPreset.valueOf(mfObj.optString("vocalBlendPreset", "SILKY_BALLAD"))
                }.getOrDefault(com.example.audio.VocalBlendPreset.SILKY_BALLAD),
                vocalBlendDeEss = mfObj.optBoolean("vocalBlendDeEss", true),
                vocalBlend3dPocket = mfObj.optBoolean("vocalBlend3dPocket", true),
                vocalBlendTempoPreDelay = mfObj.optBoolean("vocalBlendTempoPreDelay", true),
                masterPlugins = decodePlugins(mfObj.optJSONArray("masterPlugins")),
                auxReverbPlugins = decodePlugins(mfObj.optJSONArray("auxReverbPlugins"))
            )

            // Restore plugin parameter states
            val pStates = root.optJSONObject("pluginStates") ?: JSONObject()
            val allPlugins = buildList {
                tracks.forEach { addAll(it.fxPlugins) }
                buses.forEach { addAll(it.fxPlugins) }
                addAll(masterFx.masterPlugins)
                addAll(masterFx.auxReverbPlugins)
            }
            for (p in allPlugins) {
                val obj = pStates.optJSONObject(p.id.toString()) ?: continue
                when (p.type) {
                    DawPluginType.KOBIR_PRO_Q -> KobirProQStore.restoreState(p.id, decodeProQ(obj))
                    DawPluginType.KOBIR_PRO_DS -> KobirV2Store.proDs.update(p.id) { decodeProDs(obj) }
                    DawPluginType.KOBIR_CLARITY_AI -> KobirV2Store.clarityAi.update(p.id) { decodeClarity(obj) }
                    DawPluginType.KOBIR_FRESH_AIR -> KobirV2Store.freshAir.update(p.id) { decodeFreshAir(obj) }
                    DawPluginType.KOBIR_VINTAGE_VERB -> KobirV2Store.vintageVerb.update(p.id) { decodeVintageVerb(obj) }
                    DawPluginType.KOBIR_H_DELAY -> KobirV2Store.hDelay.update(p.id) { decodeHDelay(obj) }
                    DawPluginType.KOBIR_CLA_2A -> KobirCla2aStore.update(p.id) { decodeCla2a(obj) }
                    DawPluginType.KOBIR_PRO_C2 -> ProC2Store.update(p.id) { decodeProC2(obj) }
                    DawPluginType.KOBIR_MASTER_LEVEL -> KobirV2Store.masterLevel.update(p.id) { decodeMasterLevel(obj) }
                    else -> KobirProRackStore.bankFor(p.type)?.update(p.id) { decodeProRack(obj, it) }
                }
            }
            pStates.optJSONObject(KobirV2Store.AUX_REVERB_PLUGIN_ID.toString())?.let { obj ->
                KobirV2Store.vintageVerb.update(KobirV2Store.AUX_REVERB_PLUGIN_ID) { decodeVintageVerb(obj) }
            }
            pStates.optJSONObject(KobirV2Store.AUX_DELAY_PLUGIN_ID.toString())?.let { obj ->
                KobirV2Store.hDelay.update(KobirV2Store.AUX_DELAY_PLUGIN_ID) { decodeHDelay(obj) }
            }

            // Update last opened project
            writeIndex(ctx, listProjects(ctx), id)

            DawProjectLoaded(id, name, tracks, buses, masterGainDb, masterFx, bpm, loopStartMs, loopEndMs, loopEnabled, nextIds)
        }.getOrNull()
    }

    private fun writeIndex(ctx: Context, list: List<DawProjectSummary>, lastId: String) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("updatedAtMs", s.updatedAtMs)
                    .put("trackCount", s.trackCount)
                    .put("clipCount", s.clipCount)
                    .put("bpm", s.bpm.toDouble())
            )
        }
        indexFile(ctx).writeText(JSONObject().put(LAST_PROJECT_KEY, lastId).put("projects", arr).toString())
    }

    private fun encodePlugins(list: List<DawFxPlugin>) = JSONArray().apply {
        list.forEach { p ->
            put(
                JSONObject()
                    .put("id", p.id)
                    .put("type", p.type.name)
                    .put("enabled", p.enabled)
                    .put("slotIndex", p.slotIndex)
                    .put("mix", p.mix.toDouble())
            )
        }
    }

    private fun decodePlugins(arr: JSONArray?): List<DawFxPlugin> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val type = runCatching { DawPluginType.valueOf(o.getString("type")) }.getOrNull() ?: continue
                add(
                    DawFxPlugin(
                        id = o.getInt("id"),
                        type = type,
                        enabled = o.optBoolean("enabled", true),
                        slotIndex = o.optInt("slotIndex", i),
                        mix = o.optDouble("mix", 1.0).toFloat()
                    )
                )
            }
        }
    }

    private fun encodeProQ(s: ProQState) = JSONObject().apply {
        put("presetName", s.presetName)
        put("processingMode", s.processingMode.name)
        put("channelMode", s.channelMode.name)
        put("globalBypass", s.globalBypass)
        put("outputGainDb", s.outputGainDb.toDouble())
        put("displayRangeDb", s.displayRangeDb.toDouble())
        put("analyzerMode", s.analyzerMode.name)
        put("fftSize", s.fftSize.name)
        put("analyzerSpeed", s.analyzerSpeed.name)
        put("autoGain", s.autoGain)
        put("bands", JSONArray().apply {
            s.bands.forEach { b ->
                put(
                    JSONObject()
                        .put("id", b.id).put("enabled", b.enabled).put("solo", b.solo)
                        .put("type", b.type.name).put("freqHz", b.freqHz.toDouble())
                        .put("gainDb", b.gainDb.toDouble()).put("q", b.q.toDouble())
                        .put("slopeDbOct", b.slopeDbOct).put("placement", b.placement.name)
                        .put("dynEnabled", b.dynEnabled).put("dynUpward", b.dynUpward)
                        .put("dynThresholdDb", b.dynThresholdDb.toDouble()).put("dynRangeDb", b.dynRangeDb.toDouble())
                        .put("dynAttackMs", b.dynAttackMs.toDouble()).put("dynReleaseMs", b.dynReleaseMs.toDouble())
                        .put("colorIndex", b.colorIndex)
                )
            }
        })
    }

    private fun decodeProQ(o: JSONObject): ProQState {
        val bArr = o.optJSONArray("bands") ?: JSONArray()
        val bands = buildList {
            for (i in 0 until bArr.length()) {
                val b = bArr.getJSONObject(i)
                add(
                    ProQBand(
                        id = b.getInt("id"),
                        enabled = b.optBoolean("enabled", true),
                        solo = b.optBoolean("solo", false),
                        type = runCatching { ProQFilterType.valueOf(b.optString("type")) }.getOrDefault(ProQFilterType.BELL),
                        freqHz = b.optDouble("freqHz", 1000.0).toFloat(),
                        gainDb = b.optDouble("gainDb", 0.0).toFloat(),
                        q = b.optDouble("q", 1.0).toFloat(),
                        slopeDbOct = b.optInt("slopeDbOct", 12),
                        placement = runCatching { ProQChannelPlacement.valueOf(b.optString("placement")) }.getOrDefault(ProQChannelPlacement.STEREO),
                        dynEnabled = b.optBoolean("dynEnabled", false),
                        dynUpward = b.optBoolean("dynUpward", false),
                        dynThresholdDb = b.optDouble("dynThresholdDb", -22.0).toFloat(),
                        dynRangeDb = b.optDouble("dynRangeDb", -6.0).toFloat(),
                        dynAttackMs = b.optDouble("dynAttackMs", 12.0).toFloat(),
                        dynReleaseMs = b.optDouble("dynReleaseMs", 140.0).toFloat(),
                        colorIndex = b.optInt("colorIndex", i)
                    )
                )
            }
        }
        return ProQState(
            bands = bands,
            processingMode = runCatching { ProQProcessingMode.valueOf(o.optString("processingMode")) }.getOrDefault(ProQProcessingMode.ZERO_LATENCY),
            channelMode = runCatching { ProQChannelMode.valueOf(o.optString("channelMode")) }.getOrDefault(ProQChannelMode.LR),
            globalBypass = o.optBoolean("globalBypass", false),
            outputGainDb = o.optDouble("outputGainDb", 0.0).toFloat(),
            displayRangeDb = o.optDouble("displayRangeDb", 12.0).toFloat(),
            analyzerMode = runCatching { ProQAnalyzerMode.valueOf(o.optString("analyzerMode")) }.getOrDefault(ProQAnalyzerMode.POST_EQ),
            fftSize = runCatching { ProQFftSize.valueOf(o.optString("fftSize")) }.getOrDefault(ProQFftSize.FFT_4096),
            analyzerSpeed = runCatching { ProQAnalyzerSpeed.valueOf(o.optString("analyzerSpeed")) }.getOrDefault(ProQAnalyzerSpeed.MEDIUM),
            autoGain = o.optBoolean("autoGain", false),
            presetName = o.optString("presetName", "Custom")
        )
    }

    private fun encodeProDs(s: ProDsState) = JSONObject().apply {
        put("presetName", s.presetName); put("thresholdDb", s.thresholdDb.toDouble()); put("rangeDb", s.rangeDb.toDouble())
        put("hpFreqHz", s.hpFreqHz.toDouble()); put("lpFreqHz", s.lpFreqHz.toDouble())
        put("detectMode", s.detectMode.name); put("bandMode", s.bandMode.name)
        put("sidechainMode", s.sidechainMode.name); put("channelMode", s.channelMode.name)
        put("stereoLink", s.stereoLink.toDouble()); put("lookaheadMs", s.lookaheadMs.toDouble())
        put("oversampling", s.oversampling); put("inputGainDb", s.inputGainDb.toDouble())
        put("outputGainDb", s.outputGainDb.toDouble()); put("bypass", s.bypass)
    }

    private fun decodeProDs(o: JSONObject) = ProDsState(
        presetName = o.optString("presetName", "Default Setting"),
        thresholdDb = o.optDouble("thresholdDb", -24.0).toFloat(),
        rangeDb = o.optDouble("rangeDb", 10.0).toFloat(),
        hpFreqHz = o.optDouble("hpFreqHz", 5500.0).toFloat(),
        lpFreqHz = o.optDouble("lpFreqHz", 14000.0).toFloat(),
        detectMode = runCatching { ProDsDetectMode.valueOf(o.optString("detectMode")) }.getOrDefault(ProDsDetectMode.SINGLE_VOCAL),
        bandMode = runCatching { ProDsBandMode.valueOf(o.optString("bandMode")) }.getOrDefault(ProDsBandMode.SPLIT_BAND),
        sidechainMode = runCatching { ProDsSidechainMode.valueOf(o.optString("sidechainMode")) }.getOrDefault(ProDsSidechainMode.INTERNAL),
        channelMode = runCatching { ProDsChannelMode.valueOf(o.optString("channelMode")) }.getOrDefault(ProDsChannelMode.STEREO),
        stereoLink = o.optDouble("stereoLink", 1.0).toFloat(),
        lookaheadMs = o.optDouble("lookaheadMs", 4.0).toFloat(),
        oversampling = o.optInt("oversampling", 2),
        inputGainDb = o.optDouble("inputGainDb", 0.0).toFloat(),
        outputGainDb = o.optDouble("outputGainDb", 0.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeClarity(s: ClarityAiState) = JSONObject().apply {
        put("presetName", s.presetName); put("amount", s.amount.toDouble())
        put("model", s.model.name); put("analysisMode", s.analysisMode.name)
        put("width", s.width.toDouble()); put("bypass", s.bypass)
    }

    private fun decodeClarity(o: JSONObject) = ClarityAiState(
        presetName = o.optString("presetName", "Clean Studio Voice"),
        amount = o.optDouble("amount", 0.52).toFloat(),
        model = runCatching { ClarityModelType.valueOf(o.optString("model")) }.getOrDefault(ClarityModelType.BROAD_VOICE),
        analysisMode = runCatching { ClarityAnalysisMode.valueOf(o.optString("analysisMode")) }.getOrDefault(ClarityAnalysisMode.SINGLE),
        width = o.optDouble("width", 1.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeFreshAir(s: FreshAirState) = JSONObject().apply {
        put("presetName", s.presetName); put("midAir", s.midAir.toDouble()); put("highAir", s.highAir.toDouble())
        put("linked", s.linked); put("trimDb", s.trimDb.toDouble()); put("inputGainDb", s.inputGainDb.toDouble())
        put("dryWet", s.dryWet.toDouble()); put("harmonicEnabled", s.harmonicEnabled)
        put("harmonicAmount", s.harmonicAmount.toDouble()); put("oversampling", s.oversampling)
        put("midSideMode", s.midSideMode); put("bypass", s.bypass)
        put("flavor", s.flavor.name); put("sibilanceGuard", s.sibilanceGuard); put("autoTrim", s.autoTrim)
    }

    private fun decodeFreshAir(o: JSONObject) = FreshAirState(
        presetName = o.optString("presetName", "Default"),
        midAir = o.optDouble("midAir", 20.0).toFloat(),
        highAir = o.optDouble("highAir", 30.0).toFloat(),
        linked = o.optBoolean("linked", false),
        trimDb = o.optDouble("trimDb", 0.0).toFloat(),
        inputGainDb = o.optDouble("inputGainDb", 0.0).toFloat(),
        dryWet = o.optDouble("dryWet", 1.0).toFloat(),
        harmonicEnabled = o.optBoolean("harmonicEnabled", false),
        harmonicAmount = o.optDouble("harmonicAmount", 0.25).toFloat(),
        oversampling = o.optInt("oversampling", 2).coerceIn(1, 2),
        midSideMode = o.optBoolean("midSideMode", false),
        bypass = o.optBoolean("bypass", false),
        flavor = runCatching { FreshAirFlavor.valueOf(o.optString("flavor")) }.getOrDefault(FreshAirFlavor.SILKY),
        sibilanceGuard = o.optBoolean("sibilanceGuard", true),
        autoTrim = o.optBoolean("autoTrim", true)
    )

    private fun encodeVintageVerb(s: VintageVerbState) = JSONObject().apply {
        put("presetName", s.presetName); put("algo", s.algo.name); put("color", s.color.name)
        put("mix", s.mix.toDouble()); put("preDelayMs", s.preDelayMs.toDouble()); put("decaySec", s.decaySec.toDouble())
        put("lowCutHz", s.lowCutHz.toDouble()); put("highCutHz", s.highCutHz.toDouble())
        put("sizePct", s.sizePct.toDouble()); put("modRateHz", s.modRateHz.toDouble()); put("modDepthPct", s.modDepthPct.toDouble())
        put("bypass", s.bypass)
    }

    private fun decodeVintageVerb(o: JSONObject) = VintageVerbState(
        presetName = o.optString("presetName", "Default"),
        algo = runCatching { VintageVerbAlgo.valueOf(o.optString("algo")) }.getOrDefault(VintageVerbAlgo.CONCERT_HALL),
        color = runCatching { VintageVerbColor.valueOf(o.optString("color")) }.getOrDefault(VintageVerbColor.COLOR_1980S),
        mix = o.optDouble("mix", 100.0).toFloat(),
        preDelayMs = o.optDouble("preDelayMs", 20.0).toFloat(),
        decaySec = o.optDouble("decaySec", 2.4).toFloat(),
        lowCutHz = o.optDouble("lowCutHz", 160.0).toFloat(),
        highCutHz = o.optDouble("highCutHz", 8000.0).toFloat(),
        sizePct = o.optDouble("sizePct", 85.0).toFloat(),
        modRateHz = o.optDouble("modRateHz", 1.4).toFloat(),
        modDepthPct = o.optDouble("modDepthPct", 32.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeHDelay(s: HDelayState) = JSONObject().apply {
        put("presetName", s.presetName); put("delayMs", s.delayMs.toDouble()); put("noteDiv", s.noteDiv.name)
        put("syncMode", s.syncMode.name); put("stereoMode", s.stereoMode.name); put("feedbackPct", s.feedbackPct.toDouble())
        put("hiPassHz", s.hiPassHz.toDouble()); put("loPassHz", s.loPassHz.toDouble())
        put("analogMode", s.analogMode); put("loFi", s.loFi); put("dryWetPct", s.dryWetPct.toDouble())
        put("outputDb", s.outputDb.toDouble()); put("bypass", s.bypass)
    }

    private fun decodeHDelay(o: JSONObject) = HDelayState(
        presetName = o.optString("presetName", "Studio Vocal Delay"),
        delayMs = o.optDouble("delayMs", 320.0).toFloat(),
        noteDiv = runCatching { HDelayNoteDiv.valueOf(o.optString("noteDiv")) }.getOrDefault(HDelayNoteDiv.N_1_8),
        syncMode = runCatching { HDelaySyncMode.valueOf(o.optString("syncMode")) }.getOrDefault(HDelaySyncMode.MS),
        stereoMode = runCatching { HDelayStereoMode.valueOf(o.optString("stereoMode")) }.getOrDefault(HDelayStereoMode.PING_PONG),
        feedbackPct = o.optDouble("feedbackPct", 38.0).toFloat(),
        hiPassHz = o.optDouble("hiPassHz", 180.0).toFloat(),
        loPassHz = o.optDouble("loPassHz", 5200.0).toFloat(),
        analogMode = o.optInt("analogMode", 2),
        loFi = o.optBoolean("loFi", false),
        dryWetPct = o.optDouble("dryWetPct", 100.0).toFloat(),
        outputDb = o.optDouble("outputDb", 0.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeMasterLevel(s: MasterLevelState) = JSONObject().apply {
        put("presetName", s.presetName); put("inputTrimDb", s.inputTrimDb.toDouble()); put("targetLufs", s.targetLufs.toDouble())
        put("autoGain", s.autoGain); put("edgeRoundingPct", s.edgeRoundingPct.toDouble()); put("ceilingDbtp", s.ceilingDbtp.toDouble())
        put("dither", s.dither.name); put("quality", s.quality.name); put("standard", s.standard.name); put("bypass", s.bypass)
    }

    private fun decodeMasterLevel(o: JSONObject) = MasterLevelState(
        presetName = o.optString("presetName", "Streaming Master"),
        inputTrimDb = o.optDouble("inputTrimDb", 0.0).toFloat(),
        targetLufs = o.optDouble("targetLufs", -14.0).toFloat(),
        autoGain = o.optBoolean("autoGain", false),
        edgeRoundingPct = o.optDouble("edgeRoundingPct", 35.0).toFloat(),
        ceilingDbtp = o.optDouble("ceilingDbtp", -1.0).toFloat(),
        dither = runCatching { MasterDitherMode.valueOf(o.optString("dither")) }.getOrDefault(MasterDitherMode.OFF),
        quality = runCatching { MasterQualityMode.valueOf(o.optString("quality")) }.getOrDefault(MasterQualityMode.HIGH),
        standard = runCatching { MasterLufsStandard.valueOf(o.optString("standard")) }.getOrDefault(MasterLufsStandard.BS_1770_4),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeProRack(s: ProRackState) = JSONObject().apply {
        put("presetName", s.presetName)
        put("p0", s.p0.toDouble()); put("p1", s.p1.toDouble()); put("p2", s.p2.toDouble()); put("p3", s.p3.toDouble())
        put("p4", s.p4.toDouble()); put("p5", s.p5.toDouble()); put("p6", s.p6.toDouble()); put("p7", s.p7.toDouble())
        put("mode", s.mode); put("flag0", s.flag0); put("flag1", s.flag1); put("bypass", s.bypass)
    }

    private fun decodeProRack(o: JSONObject, base: ProRackState) = ProRackState(
        presetName = o.optString("presetName", base.presetName),
        p0 = o.optDouble("p0", base.p0.toDouble()).toFloat(),
        p1 = o.optDouble("p1", base.p1.toDouble()).toFloat(),
        p2 = o.optDouble("p2", base.p2.toDouble()).toFloat(),
        p3 = o.optDouble("p3", base.p3.toDouble()).toFloat(),
        p4 = o.optDouble("p4", base.p4.toDouble()).toFloat(),
        p5 = o.optDouble("p5", base.p5.toDouble()).toFloat(),
        p6 = o.optDouble("p6", base.p6.toDouble()).toFloat(),
        p7 = o.optDouble("p7", base.p7.toDouble()).toFloat(),
        mode = o.optInt("mode", base.mode),
        flag0 = o.optBoolean("flag0", base.flag0),
        flag1 = o.optBoolean("flag1", base.flag1),
        bypass = o.optBoolean("bypass", base.bypass)
    )

    private fun encodeCla2a(s: Cla2aState) = JSONObject().apply {
        put("presetName", s.presetName)
        put("gain", s.gain.toDouble()); put("peakReduction", s.peakReduction.toDouble())
        put("isLimitMode", s.isLimitMode); put("vuMode", s.vuMode.name)
        put("analogMode", s.analogMode.name); put("hiFreq", s.hiFreq.toDouble())
        put("dryWet", s.dryWet.toDouble()); put("bypass", s.bypass)
    }

    private fun decodeCla2a(o: JSONObject) = Cla2aState(
        presetName = o.optString("presetName", "VO Warm Opto"),
        gain = o.optDouble("gain", 40.0).toFloat(),
        peakReduction = o.optDouble("peakReduction", 50.0).toFloat(),
        isLimitMode = o.optBoolean("isLimitMode", false),
        vuMode = runCatching { Cla2aVuMode.valueOf(o.optString("vuMode")) }.getOrDefault(Cla2aVuMode.GR),
        analogMode = runCatching { Cla2aAnalogMode.valueOf(o.optString("analogMode")) }.getOrDefault(Cla2aAnalogMode.HZ_60),
        hiFreq = o.optDouble("hiFreq", 0.0).toFloat(),
        dryWet = o.optDouble("dryWet", 1.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )

    private fun encodeProC2(s: ProC2State) = JSONObject().apply {
        put("presetName", s.presetName)
        put("threshold", s.threshold.toDouble()); put("ratio", s.ratio.toDouble())
        put("makeUp", s.makeUp.toDouble()); put("autoGain", s.autoGain)
        put("limiterOn", s.limiterOn); put("limiterThreshold", s.limiterThreshold.toDouble())
        put("distortion", s.distortion.name); put("displayMode", s.displayMode.name)
        put("dryWet", s.dryWet.toDouble()); put("bypass", s.bypass)
    }

    private fun decodeProC2(o: JSONObject) = ProC2State(
        presetName = o.optString("presetName", "Vocal Tight"),
        threshold = o.optDouble("threshold", -20.0).toFloat(),
        ratio = o.optDouble("ratio", 4.0).toFloat(),
        makeUp = o.optDouble("makeUp", 0.0).toFloat(),
        autoGain = o.optBoolean("autoGain", false),
        limiterOn = o.optBoolean("limiterOn", true),
        limiterThreshold = o.optDouble("limiterThreshold", -2.0).toFloat(),
        distortion = runCatching { ProC2Distortion.valueOf(o.optString("distortion")) }.getOrDefault(ProC2Distortion.OFF),
        displayMode = runCatching { ProC2DisplayMode.valueOf(o.optString("displayMode")) }.getOrDefault(ProC2DisplayMode.METER),
        dryWet = o.optDouble("dryWet", 1.0).toFloat(),
        bypass = o.optBoolean("bypass", false)
    )
}

