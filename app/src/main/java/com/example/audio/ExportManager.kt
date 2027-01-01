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

import kotlin.math.pow

data class ExportResult(
    val internalFile: File,
    val savedLocationLabel: String,
    val shareUri: Uri,
    val sizeBytes: Long,
    val loudnessReport: LoudnessReport = LoudnessReport()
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

        val targetLufs = settings.loudnessTarget.targetLufs
        if (targetLufs != null) {
            val initial = Bs1770LoudnessMeter.measureWav(prepared)
            if (initial.integratedLufs > -60f) {
                val gainDb = (targetLufs - initial.integratedLufs).coerceIn(-24f, 18f)
                val gainLin = 10.0.pow(gainDb / 20.0).toFloat()
                val boosted = prepared.samples.copyOf()
                for (i in boosted.indices) boosted[i] *= gainLin
                prepared = WavData(boosted, prepared.sampleRate, prepared.channels, prepared.sourceBitDepth)
            }
            prepared = Bs1770LoudnessMeter.applyTruePeakGuard(
                wav = prepared,
                ceilingDbtp = settings.loudnessTarget.maxTruePeakDbtp,
                fadeMs = 2.0f
            )
        } else if (settings.normalize) {
            val initial = Bs1770LoudnessMeter.measureWav(prepared)
            val targetTpLin = 10.0.pow(-1.0 / 20.0).toFloat()
            val curTpLin = 10.0.pow(initial.peakHoldDbtp / 20.0).toFloat().coerceAtLeast(1e-5f)
            val gainLin = (targetTpLin / curTpLin).coerceIn(0.05f, 12.0f)
            val normalized = prepared.samples.copyOf()
            for (i in normalized.indices) normalized[i] *= gainLin
            prepared = Bs1770LoudnessMeter.applyTruePeakGuard(
                wav = WavData(normalized, prepared.sampleRate, prepared.channels, prepared.sourceBitDepth),
                ceilingDbtp = -1.0f,
                fadeMs = 2.0f
            )
        } else if (settings.truePeakGuard) {
            prepared = Bs1770LoudnessMeter.applyTruePeakGuard(
                wav = prepared,
                ceilingDbtp = -0.3f,
                fadeMs = 2.0f
            )
        }

        val finalReport = Bs1770LoudnessMeter.measureWav(prepared)

        val safeName = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "kobir_export" }
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val fileName = "${safeName}_${settings.sampleRate / 1000}k_${settings.bitDepth.bits}b.${settings.format.extension}"
        val outFile = File(exportDir, fileName)

        when (settings.format) {
            ExportFormat.WAV -> WavCodec.writeWav(outFile, prepared, settings.bitDepth, dither = settings.dither)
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
            sizeBytes = outFile.length(),
            loudnessReport = finalReport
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
