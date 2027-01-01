package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

data class ExportResult(
    val internalFile: File,
    val savedLocationLabel: String,
    val shareUri: Uri,
    val sizeBytes: Long
)

object ExportManager {

    fun exportAudio(
        context: Context,
        sourceWav: WavData,
        baseName: String,
        settings: ExportSettings
    ): ExportResult {
        require(sourceWav.samples.isNotEmpty()) { "Audio buffer is empty — nothing to export" }
        var prepared = WavCodec.convertFormat(sourceWav, settings.sampleRate, settings.channels.count)
        if (settings.normalize) {
            prepared = DspEngine.process(
                prepared,
                DspChainParams(
                    hpfEnabled = false,
                    eqEnabled = false,
                    noiseReductionEnabled = false,
                    deEsserEnabled = false,
                    compressorEnabled = false,
                    saturationEnabled = false,
                    exciterEnabled = false,
                    reverbEnabled = false,
                    delayEnabled = false,
                    normalizeEnabled = true,
                    normalizeTargetDb = -1.0f,
                    limiterEnabled = true,
                    limiterCeilingDb = -0.3f
                )
            )
        }

        val safeName = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "kobir_export" }
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val fileName = "${safeName}_${settings.sampleRate / 1000}k_${settings.bitDepth.bits}b.${settings.format.extension}"
        val outFile = File(exportDir, fileName)

        when (settings.format) {
            ExportFormat.WAV -> WavCodec.writeWav(outFile, prepared, settings.bitDepth)
            ExportFormat.MP3 -> Mp3Encoder.encodeToFile(prepared, outFile, settings.mp3BitrateKbps)
        }

        val publicLabel = saveToPublicMediaStore(context, outFile, fileName, settings.format.mimeType)
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        return ExportResult(
            internalFile = outFile,
            savedLocationLabel = publicLabel,
            shareUri = shareUri,
            sizeBytes = outFile.length()
        )
    }

    private fun saveToPublicMediaStore(
        context: Context,
        srcFile: File,
        displayName: String,
        mimeType: String
    ): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/KobirStudio")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    try {
                        val os = resolver.openOutputStream(uri)
                            ?: error("Unable to open MediaStore output stream")
                        os.use { out ->
                            FileInputStream(srcFile).use { input ->
                                input.copyTo(out)
                            }
                        }
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        "Music/KobirStudio/$displayName"
                    } catch (e: Exception) {
                        runCatching { resolver.delete(uri, null, null) }
                        "App Storage/exports/$displayName"
                    }
                } else {
                    "App Storage/exports/$displayName"
                }
            } else {
                "App Storage/exports/$displayName"
            }
        } catch (_: Exception) {
            "App Storage/exports/$displayName"
        }
    }

    fun shareExport(context: Context, uri: Uri, mimeType: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $title")
        if (context !is android.app.Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
