package com.example.audio

import java.util.concurrent.ConcurrentHashMap

object ProC2Store {
    private val states = ConcurrentHashMap<Int, ProC2State>()
    val liveEngines = ConcurrentHashMap<Int, KobirProC2Engine>()

    fun current(pluginId: Int): ProC2State = states[pluginId] ?: ProC2State().also { states[pluginId] = it }

    fun update(pluginId: Int, transform: (ProC2State) -> ProC2State) {
        val cur = current(pluginId)
        states[pluginId] = transform(cur)
    }

    fun meterGr(pluginId: Int): Float = liveEngines[pluginId]?.meterGrDb ?: 0f
    fun meterIn(pluginId: Int): Float = liveEngines[pluginId]?.meterInDb ?: -60f
    fun meterOut(pluginId: Int): Float = liveEngines[pluginId]?.meterOutDb ?: -60f
}
