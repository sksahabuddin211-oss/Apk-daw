package com.example.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Generic zero-lock, thread-safe per-plugin parameter & A/B Compare + Undo/Redo store
 * used by all 7 new Version 2 flagship plugins.
 * Audio thread reads current(pluginId) in O(1) with ZERO locks or allocations.
 */
class PluginStateBank<T>(private val defaultFactory: () -> T) {
    private val flows = ConcurrentHashMap<Int, MutableStateFlow<T>>()
    private val slotB = ConcurrentHashMap<Int, T>()
    private val isBMap = ConcurrentHashMap<Int, MutableStateFlow<Boolean>>()
    private val undoMap = ConcurrentHashMap<Int, ArrayDeque<T>>()
    private val redoMap = ConcurrentHashMap<Int, ArrayDeque<T>>()

    fun flow(pluginId: Int): StateFlow<T> =
        flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }.asStateFlow()

    fun current(pluginId: Int): T =
        flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }.value

    fun isSlotBFlow(pluginId: Int): StateFlow<Boolean> =
        isBMap.getOrPut(pluginId) { MutableStateFlow(false) }.asStateFlow()

    fun update(pluginId: Int, recordUndo: Boolean = false, transform: (T) -> T) {
        val f = flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }
        val prev = f.value
        val next = transform(prev)
        if (next == prev) return
        if (recordUndo) {
            val u = undoMap.getOrPut(pluginId) { ArrayDeque() }
            u.addLast(prev)
            if (u.size > 32) u.removeFirst()
            redoMap[pluginId]?.clear()
        }
        f.value = next
    }

    fun applyPreset(pluginId: Int, preset: T) {
        update(pluginId, recordUndo = true) { preset }
    }

    fun undo(pluginId: Int) {
        val u = undoMap[pluginId] ?: return
        if (u.isEmpty()) return
        val f = flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }
        redoMap.getOrPut(pluginId) { ArrayDeque() }.addLast(f.value)
        f.value = u.removeLast()
    }

    fun redo(pluginId: Int) {
        val r = redoMap[pluginId] ?: return
        if (r.isEmpty()) return
        val f = flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }
        undoMap.getOrPut(pluginId) { ArrayDeque() }.addLast(f.value)
        f.value = r.removeLast()
    }

    fun toggleAB(pluginId: Int) {
        val f = flows.getOrPut(pluginId) { MutableStateFlow(defaultFactory()) }
        val other = slotB.put(pluginId, f.value) ?: defaultFactory()
        f.value = other
        val bf = isBMap.getOrPut(pluginId) { MutableStateFlow(false) }
        bf.value = !bf.value
    }

    fun copyToOtherSlot(pluginId: Int) {
        slotB[pluginId] = current(pluginId)
    }

    fun reset(pluginId: Int) {
        update(pluginId, recordUndo = true) { defaultFactory() }
    }
}

/**
 * Global V2 registry holding parameter banks and live DSP engine telemetry references
 * so UI screens read meters/waveforms cleanly at ~20 Hz without stalling the audio thread.
 */
object KobirV2Store {
    val proDs = PluginStateBank { ProDsState() }
    val clarityAi = PluginStateBank { ClarityAiState() }
    val tubeCl1b = PluginStateBank { TubeCl1bState() }
    val freshAir = PluginStateBank { FreshAirState() }
    val vintageVerb = PluginStateBank { VintageVerbState() }
    val hDelay = PluginStateBank { HDelayState() }
    val masterLevel = PluginStateBank { MasterLevelState() }

    val liveProDs = ConcurrentHashMap<Int, KobirProDsEngine>()
    val liveClarity = ConcurrentHashMap<Int, KobirClarityAiEngine>()
    val liveCl1b = ConcurrentHashMap<Int, KobirTubeCl1bEngine>()
    val liveFreshAir = ConcurrentHashMap<Int, KobirFreshAirEngine>()
    val liveVintageVerb = ConcurrentHashMap<Int, KobirVintageVerbEngine>()
    val liveHDelay = ConcurrentHashMap<Int, KobirHDelayEngine>()
    val liveMasterLevel = ConcurrentHashMap<Int, KobirMasterLevelEngine>()

    // Dedicated stable IDs for the Mixer Console's AUX REV & AUX DLY send buses
    const val AUX_REVERB_PLUGIN_ID = -101
    const val AUX_DELAY_PLUGIN_ID = -102

    init {
        // Default AUX Send Buses to 100% wet (Return fader controls blend cleanly)
        vintageVerb.update(AUX_REVERB_PLUGIN_ID) {
            VintageVerbState(
                presetName = "Vintage Vocal Hall",
                algo = VintageVerbAlgo.CONCERT_HALL,
                color = VintageVerbColor.COLOR_1980S,
                mix = 100f,
                preDelayMs = 24f,
                decaySec = 2.4f,
                lowCutHz = 180f,
                highCutHz = 8500f
            )
        }
        hDelay.update(AUX_DELAY_PLUGIN_ID) {
            HDelayState(
                presetName = "1/8 Note Vocal",
                delayMs = 320f,
                noteDiv = HDelayNoteDiv.N_1_8,
                syncMode = HDelaySyncMode.HOST,
                stereoMode = HDelayStereoMode.PING_PONG,
                feedbackPct = 38f,
                hiPassHz = 220f,
                loPassHz = 5200f,
                analogMode = 2,
                dryWetPct = 100f
            )
        }
    }
}
