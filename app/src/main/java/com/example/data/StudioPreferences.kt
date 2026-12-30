package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "kobir_studio_prefs")

data class StudioSettings(
    val sampleRate: Int = 48000,
    val bitDepth: BitDepth = BitDepth.PCM_24,
    val channels: ChannelMode = ChannelMode.MONO,
    val exportFormat: ExportFormat = ExportFormat.WAV,
    val mp3BitrateKbps: Int = 256,
    val autoNormalizeOnExport: Boolean = true,
    val vuBacklightCyan: Boolean = false
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val BIT_DEPTH = intPreferencesKey("bit_depth")
        val CHANNELS = intPreferencesKey("channels")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
        val MP3_BITRATE = intPreferencesKey("mp3_bitrate")
        val AUTO_NORMALIZE = booleanPreferencesKey("auto_normalize")
        val VU_CYAN = booleanPreferencesKey("vu_cyan")
    }

    val settings: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        StudioSettings(
            sampleRate = prefs[Keys.SAMPLE_RATE] ?: 48000,
            bitDepth = if ((prefs[Keys.BIT_DEPTH] ?: 24) == 16) BitDepth.PCM_16 else BitDepth.PCM_24,
            channels = if ((prefs[Keys.CHANNELS] ?: 1) == 2) ChannelMode.STEREO else ChannelMode.MONO,
            exportFormat = if (prefs[Keys.EXPORT_FORMAT] == "mp3") ExportFormat.MP3 else ExportFormat.WAV,
            mp3BitrateKbps = prefs[Keys.MP3_BITRATE] ?: 256,
            autoNormalizeOnExport = prefs[Keys.AUTO_NORMALIZE] ?: true,
            vuBacklightCyan = prefs[Keys.VU_CYAN] ?: false
        )
    }

    suspend fun update(transform: (StudioSettings) -> StudioSettings) {
        context.studioDataStore.edit { prefs ->
            val current = StudioSettings(
                sampleRate = prefs[Keys.SAMPLE_RATE] ?: 48000,
                bitDepth = if ((prefs[Keys.BIT_DEPTH] ?: 24) == 16) BitDepth.PCM_16 else BitDepth.PCM_24,
                channels = if ((prefs[Keys.CHANNELS] ?: 1) == 2) ChannelMode.STEREO else ChannelMode.MONO,
                exportFormat = if (prefs[Keys.EXPORT_FORMAT] == "mp3") ExportFormat.MP3 else ExportFormat.WAV,
                mp3BitrateKbps = prefs[Keys.MP3_BITRATE] ?: 256,
                autoNormalizeOnExport = prefs[Keys.AUTO_NORMALIZE] ?: true,
                vuBacklightCyan = prefs[Keys.VU_CYAN] ?: false
            )
            val next = transform(current)
            prefs[Keys.SAMPLE_RATE] = next.sampleRate
            prefs[Keys.BIT_DEPTH] = next.bitDepth.bits
            prefs[Keys.CHANNELS] = next.channels.count
            prefs[Keys.EXPORT_FORMAT] = next.exportFormat.extension
            prefs[Keys.MP3_BITRATE] = next.mp3BitrateKbps
            prefs[Keys.AUTO_NORMALIZE] = next.autoNormalizeOnExport
            prefs[Keys.VU_CYAN] = next.vuBacklightCyan
        }
    }
}
