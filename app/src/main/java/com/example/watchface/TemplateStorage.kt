package com.example.watchface

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.studioDataStore by preferencesDataStore(name = "es2_studio_prefs")

data class StoredTemplate(
    val layoutPreset: DialLayoutPreset,
    val fileName: String,
    val bytes: ByteArray,
    val inspection: TemplateInspection
)

data class ImportedCustomFont(
    val id: String,
    val displayName: String,
    val filePath: String
)

/**
 * Persists imported official OSW-810 template .bin files, custom .ttf/.otf fonts,
 * and lightweight BLE preferences in app-private storage + DataStore.
 */
class TemplateStorage(private val context: Context) {

    private val templatesDir: File = File(context.filesDir, "osw810_templates").apply { mkdirs() }
    private val fontsDir: File = File(context.filesDir, "custom_fonts").apply { mkdirs() }

    private val keyInterPacketDelay = longPreferencesKey("inter_packet_delay_ms")
    private val keyTopRightName = stringPreferencesKey("template_top_right_name")
    private val keyBottomLeftName = stringPreferencesKey("template_bottom_left_name")

    val interPacketDelayMs: Flow<Long> = context.studioDataStore.data.map { prefs ->
        prefs[keyInterPacketDelay] ?: 0L
    }

    suspend fun saveInterPacketDelayMs(delayMs: Long) {
        context.studioDataStore.edit { prefs ->
            prefs[keyInterPacketDelay] = delayMs.coerceIn(0L, 15L)
        }
    }

    suspend fun importCustomFontFromUri(uri: Uri): ImportedCustomFont = withContext(Dispatchers.IO) {
        val rawName = queryDisplayName(uri) ?: "custom_font_${System.currentTimeMillis()}.ttf"
        val cleanBase = rawName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .ifBlank { "Custom Font" }
        val ext = rawName.substringAfterLast('.', "ttf").lowercase().let {
            if (it == "otf" || it == "ttf") it else "ttf"
        }
        val safeFileName = "${cleanBase.lowercase().replace(' ', '_')}_${System.currentTimeMillis()}.$ext"
        val targetFile = File(fontsDir, safeFileName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            targetFile.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Could not open selected font file")

        // Validate Android can parse this TTF/OTF file before keeping it
        val parsed = runCatching { Typeface.createFromFile(targetFile) }.getOrNull()
        if (parsed == null) {
            targetFile.delete()
            throw IllegalArgumentException("Selected file is not a valid .ttf or .otf font")
        }

        ImportedCustomFont(
            id = targetFile.name,
            displayName = cleanBase,
            filePath = targetFile.absolutePath
        )
    }

    suspend fun loadImportedFonts(): List<ImportedCustomFont> = withContext(Dispatchers.IO) {
        fontsDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true)) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val pretty = file.nameWithoutExtension
                    .substringBeforeLast('_')
                    .replace('_', ' ')
                    .ifBlank { file.nameWithoutExtension }
                ImportedCustomFont(
                    id = file.name,
                    displayName = pretty,
                    filePath = file.absolutePath
                )
            }
            ?: emptyList()
    }

    suspend fun deleteImportedFont(fontId: String) = withContext(Dispatchers.IO) {
        val f = File(fontsDir, fontId)
        if (f.exists()) f.delete()
    }

    suspend fun importTemplateFromUri(
        uri: Uri,
        layoutPreset: DialLayoutPreset
    ): StoredTemplate = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not open selected template file")
        val displayName = queryDisplayName(uri) ?: "template_${layoutPreset.id}.bin"
        val targetFile = templateFileFor(layoutPreset)
        targetFile.writeBytes(bytes)

        context.studioDataStore.edit { prefs ->
            when (layoutPreset) {
                DialLayoutPreset.BOTTOM_LEFT, DialLayoutPreset.BOTTOM_CENTER ->
                    prefs[keyBottomLeftName] = displayName
                else ->
                    prefs[keyTopRightName] = displayName
            }
        }

        StoredTemplate(
            layoutPreset = layoutPreset,
            fileName = displayName,
            bytes = bytes,
            inspection = WatchFaceCompiler.inspectBinary(bytes)
        )
    }

    suspend fun loadSavedTemplates(): Map<DialLayoutPreset, StoredTemplate> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<DialLayoutPreset, StoredTemplate>()
        for (preset in listOf(DialLayoutPreset.TOP_RIGHT, DialLayoutPreset.BOTTOM_LEFT)) {
            val file = templateFileFor(preset)
            if (file.exists() && file.length() > 0L) {
                val bytes = file.readBytes()
                result[preset] = StoredTemplate(
                    layoutPreset = preset,
                    fileName = file.name,
                    bytes = bytes,
                    inspection = WatchFaceCompiler.inspectBinary(bytes)
                )
            }
        }
        result
    }

    suspend fun clearTemplate(layoutPreset: DialLayoutPreset) = withContext(Dispatchers.IO) {
        val file = templateFileFor(layoutPreset)
        if (file.exists()) file.delete()
    }

    suspend fun readRawBinFromUri(uri: Uri): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected .bin file")
        val name = queryDisplayName(uri) ?: "custom_watchface.bin"
        name to bytes
    }

    suspend fun writeBinToUri(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("Could not write to export destination")
    }

    private fun templateFileFor(layoutPreset: DialLayoutPreset): File {
        val key = when (layoutPreset) {
            DialLayoutPreset.BOTTOM_LEFT, DialLayoutPreset.BOTTOM_CENTER -> "custom_dial_o810_left_down_source.bin"
            else -> "custom_dial_o810_right_up_source.bin"
        }
        return File(templatesDir, key)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
