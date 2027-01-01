package com.example.audio

import java.util.concurrent.ConcurrentHashMap

/**
 * Lock-free parameter bank + live telemetry engine registry for all 20 Pro Rack studio plugins.
 */
object KobirProRackStore {
    private val banks = ConcurrentHashMap<ProRackKind, PluginStateBank<ProRackState>>()
    val liveEngines = ConcurrentHashMap<Int, KobirProRackEngine>()

    fun bankFor(kind: ProRackKind): PluginStateBank<ProRackState> =
        banks.getOrPut(kind) {
            val spec = KobirProRackCatalog.specFor(kind)
            PluginStateBank { spec.defaultState() }
        }

    fun bankFor(type: DawPluginType): PluginStateBank<ProRackState>? =
        KobirProRackCatalog.specFor(type)?.let { bankFor(it.kind) }

    fun current(kind: ProRackKind, pluginId: Int): ProRackState =
        bankFor(kind).current(pluginId)
}
