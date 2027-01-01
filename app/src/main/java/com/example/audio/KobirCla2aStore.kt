package com.example.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

object KobirCla2aStore {
    private val states = ConcurrentHashMap<Int, Cla2aState>()
    val liveEngines = ConcurrentHashMap<Int, KobirCla2aEngine>()

    fun current(pluginId: Int): Cla2aState = states[pluginId] ?: Cla2aState().also { states[pluginId] = it }

    fun update(pluginId: Int, transform: (Cla2aState) -> Cla2aState) {
        val cur = current(pluginId)
        states[pluginId] = transform(cur)
    }

    fun meterGr(pluginId: Int): Float = liveEngines[pluginId]?.meterGrDb ?: 0f
    fun meterIn(pluginId: Int): Float = liveEngines[pluginId]?.meterInDb ?: -60f
    fun meterOut(pluginId: Int): Float = liveEngines[pluginId]?.meterOutDb ?: -60f
}
