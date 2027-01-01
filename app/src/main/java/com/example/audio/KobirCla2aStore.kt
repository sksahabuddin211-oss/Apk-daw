package com.example.audio

import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

object KobirCla2aStore {
    private val bank = PluginStateBank { Cla2aState() }
    val liveEngines = ConcurrentHashMap<Int, KobirCla2aEngine>()

    fun flow(pluginId: Int): StateFlow<Cla2aState> = bank.flow(pluginId)
    fun current(pluginId: Int): Cla2aState = bank.current(pluginId)
    fun isSlotBFlow(pluginId: Int): StateFlow<Boolean> = bank.isSlotBFlow(pluginId)

    fun update(pluginId: Int, recordUndo: Boolean = false, transform: (Cla2aState) -> Cla2aState) {
        bank.update(pluginId, recordUndo = recordUndo, transform = transform)
    }

    fun applyPreset(pluginId: Int, preset: Cla2aState) = bank.applyPreset(pluginId, preset)
    fun undo(pluginId: Int) = bank.undo(pluginId)
    fun redo(pluginId: Int) = bank.redo(pluginId)
    fun toggleAB(pluginId: Int) = bank.toggleAB(pluginId)
    fun copyToOtherSlot(pluginId: Int) = bank.copyToOtherSlot(pluginId)
    fun reset(pluginId: Int) = bank.reset(pluginId)

    fun meterGr(pluginId: Int): Float = liveEngines[pluginId]?.meterGrDb ?: 0f
    fun meterVuIn(pluginId: Int): Float = liveEngines[pluginId]?.meterVuInDb ?: -20f
    fun meterVuOut(pluginId: Int): Float = liveEngines[pluginId]?.meterVuOutDb ?: -20f
    fun meterIn(pluginId: Int): Float = liveEngines[pluginId]?.meterInDb ?: -60f
    fun meterOut(pluginId: Int): Float = liveEngines[pluginId]?.meterOutDb ?: -60f
}
