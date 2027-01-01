package com.example.audio

import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

object ProC2Store {
    private val bank = PluginStateBank { ProC2State() }
    val liveEngines = ConcurrentHashMap<Int, KobirProC2Engine>()

    fun flow(pluginId: Int): StateFlow<ProC2State> = bank.flow(pluginId)
    fun current(pluginId: Int): ProC2State = bank.current(pluginId)
    fun isSlotBFlow(pluginId: Int): StateFlow<Boolean> = bank.isSlotBFlow(pluginId)

    fun update(pluginId: Int, recordUndo: Boolean = false, transform: (ProC2State) -> ProC2State) {
        bank.update(pluginId, recordUndo = recordUndo, transform = transform)
    }

    fun applyPreset(pluginId: Int, preset: ProC2State) = bank.applyPreset(pluginId, preset)
    fun undo(pluginId: Int) = bank.undo(pluginId)
    fun redo(pluginId: Int) = bank.redo(pluginId)
    fun toggleAB(pluginId: Int) = bank.toggleAB(pluginId)
    fun copyToOtherSlot(pluginId: Int) = bank.copyToOtherSlot(pluginId)
    fun reset(pluginId: Int) = bank.reset(pluginId)

    fun meterGr(pluginId: Int): Float = liveEngines[pluginId]?.meterGrDb ?: 0f
    fun meterIn(pluginId: Int): Float = liveEngines[pluginId]?.meterInDb ?: -60f
    fun meterOut(pluginId: Int): Float = liveEngines[pluginId]?.meterOutDb ?: -60f
}
