package com.smlist.app.reminders

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.smlist.app.R
import com.smlist.app.data.prefs.ReminderSettings
import java.io.File

sealed interface AudioImportResult {
    data class Success(val fileName: String, val displayName: String) : AudioImportResult
    data class Failure(val reason: String) : AudioImportResult
}

data class ResolvedSound(
    val uri: Uri,
    val isBuiltIn: Boolean,
    val fallbackMessage: String? = null,
)

/**
 * Security S7: Accept only audio MIME files <= 10 MB, copy into app-private storage,
 * verify actual playback via MediaPlayer before saving, and expose via FileProvider.
 */
object CustomAudioImporter {
    const val MAX_AUDIO_BYTES: Long = 10L * 1024L * 1024L

    fun soundsDir(context: Context): File =
        File(context.applicationContext.filesDir, "sounds").apply { mkdirs() }

    fun builtInSoundUri(context: Context): Uri =
        Uri.parse("android.resource://${context.applicationContext.packageName}/${R.raw.smlist_chime}")

    fun importAndValidate(context: Context, sourceUri: Uri): AudioImportResult {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val mime = resolver.getType(sourceUri)
        if (mime == null || !mime.startsWith("audio/", ignoreCase = true)) {
            return AudioImportResult.Failure(
                "Only audio files are supported. Falling back to the built-in tone.",
            )
        }

        val displayName = queryDisplayName(appContext, sourceUri) ?: "Custom audio"
        val ext = extensionFor(mime, displayName)
        val dir = soundsDir(appContext)
        val tempFile = File(dir, "tmp_${System.currentTimeMillis()}.$ext")

        try {
            val input = resolver.openInputStream(sourceUri)
                ?: return AudioImportResult.Failure(
                    "Could not open the selected file. Falling back to the built-in tone.",
                )

            var totalBytes = 0L
            input.use { stream ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_AUDIO_BYTES) {
                            tempFile.delete()
                            return AudioImportResult.Failure(
                                "Audio file exceeds the 10 MB limit. Falling back to the built-in tone.",
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes == 0L) {
                tempFile.delete()
                return AudioImportResult.Failure(
                    "The selected audio file is empty. Falling back to the built-in tone.",
                )
            }

            if (!validatePlayback(tempFile)) {
                tempFile.delete()
                return AudioImportResult.Failure(
                    "This audio file could not be played. Falling back to the built-in tone.",
                )
            }

            val finalName = "custom_${System.currentTimeMillis()}.$ext"
            val finalFile = File(dir, finalName)
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            // Clean up older custom sound copies so app-private storage stays tidy.
            dir.listFiles()?.forEach { existing ->
                if (existing.name != finalName) {
                    existing.delete()
                }
            }

            return AudioImportResult.Success(fileName = finalName, displayName = displayName)
        } catch (_: Exception) {
            tempFile.delete()
            return AudioImportResult.Failure(
                "Could not read or validate the selected audio file. Falling back to the built-in tone.",
            )
        }
    }

    fun resolveSound(context: Context, settings: ReminderSettings): ResolvedSound {
        val appContext = context.applicationContext
        if (!settings.useCustomSound || settings.customSoundFileName.isNullOrBlank()) {
            return ResolvedSound(uri = builtInSoundUri(appContext), isBuiltIn = true)
        }

        val file = File(soundsDir(appContext), settings.customSoundFileName)
        if (!file.exists() || !file.canRead() || file.length() <= 0L) {
            return ResolvedSound(
                uri = builtInSoundUri(appContext),
                isBuiltIn = true,
                fallbackMessage = "Saved custom sound was unavailable; using the built-in tone instead.",
            )
        }

        val contentUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        // Grant SystemUI and Android framework read access so notification channels can play the file.
        listOf("com.android.systemui", "android").forEach { pkg ->
            runCatching {
                appContext.grantUriPermission(pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return ResolvedSound(uri = contentUri, isBuiltIn = false)
    }

    private fun validatePlayback(file: File): Boolean {
        val player = MediaPlayer()
        return try {
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.duration > 0
        } catch (_: Exception) {
            false
        } finally {
            runCatching { player.reset() }
            runCatching { player.release() }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    private fun extensionFor(mime: String, displayName: String): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName in setOf("mp3", "wav", "ogg", "m4a", "aac", "flac", "opus")) return fromName
        return when (mime.lowercase()) {
            "audio/mpeg" -> "mp3"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/mp4", "audio/aac" -> "m4a"
            "audio/flac" -> "flac"
            else -> "audio"
        }
    }
}
