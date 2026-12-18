package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ble.BleUiState
import com.example.ble.Osw810BleManager
import com.example.ble.ProtocolLogEntry
import com.example.ble.ScannedBleDevice
import com.example.watchface.BackgroundSourceType
import com.example.watchface.CompiledWatchFace
import com.example.watchface.DialLayoutPreset
import com.example.watchface.EditableElement
import com.example.watchface.ElementTransform
import com.example.watchface.ImportedCustomFont
import com.example.watchface.StoredTemplate
import com.example.watchface.TemplateInspection
import com.example.watchface.TemplateStorage
import com.example.watchface.UploadSafetyLevel
import com.example.watchface.WatchFaceCompiler
import com.example.watchface.WatchFaceEditorConfig
import com.example.watchface.WatchFaceRenderer
import com.example.watchface.WatchFontStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FontImportTarget {
    NUMBERS,
    TEXT
}

data class StudioUiState(
    val config: WatchFaceEditorConfig = WatchFaceEditorConfig(),
    val selectedElement: EditableElement = EditableElement.HOURS,
    val importedFonts: List<ImportedCustomFont> = emptyList(),
    val previewBitmap: Bitmap? = null,
    val savedTemplates: Map<DialLayoutPreset, StoredTemplate> = emptyMap(),
    val lastCompiled: CompiledWatchFace? = null,
    val isCompiling: Boolean = false,
    val importedRawBinName: String? = null,
    val importedRawBinBytes: ByteArray? = null,
    val importedRawBinInspection: TemplateInspection? = null,
    val snackbarMessage: String? = null
) {
    val activeTemplate: StoredTemplate?
        get() = when (config.layoutPreset) {
            DialLayoutPreset.BOTTOM_LEFT, DialLayoutPreset.BOTTOM_CENTER ->
                savedTemplates[DialLayoutPreset.BOTTOM_LEFT]
            else -> savedTemplates[DialLayoutPreset.TOP_RIGHT]
        }

    val isTemplateVerifiedForFlash: Boolean
        get() = activeTemplate?.inspection?.isValidOsw810Template == true
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val bleManager = Osw810BleManager(appContext)
    private val templateStorage = TemplateStorage(appContext)

    val bleState: StateFlow<BleUiState> = bleManager.state
    val protocolLogs: StateFlow<List<ProtocolLogEntry>> = bleManager.logs

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private var cachedSourceBitmap: Bitmap? = null
    private var cachedSourceKey: String = ""
    private var renderJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = templateStorage.loadSavedTemplates()
            val fonts = templateStorage.loadImportedFonts()
            _studioState.update { it.copy(savedTemplates = saved, importedFonts = fonts) }
            if (saved.isNotEmpty()) {
                bleManager.logSystem("TPL", "Loaded ${saved.size} saved OSW-810 template(s)")
            }
            if (fonts.isNotEmpty()) {
                bleManager.logSystem("FONT", "Loaded ${fonts.size} custom imported font(s)")
            }
            refreshPreview()
        }
        viewModelScope.launch {
            templateStorage.interPacketDelayMs.collect { delayMs ->
                bleManager.setInterPacketDelayMs(delayMs)
            }
        }
    }

    fun consumeSnackbar() {
        _studioState.update { it.copy(snackbarMessage = null) }
    }

    private fun postSnackbar(msg: String) {
        _studioState.update { it.copy(snackbarMessage = msg) }
    }

    fun selectElement(element: EditableElement) {
        _studioState.update { it.copy(selectedElement = element) }
        refreshPreview()
    }

    fun updateConfig(transform: (WatchFaceEditorConfig) -> WatchFaceEditorConfig) {
        _studioState.update { current ->
            current.copy(config = transform(current.config))
        }
        refreshPreview()
    }

    fun selectBundledWallpaper(wallpaperId: String) {
        updateConfig {
            it.copy(
                sourceType = BackgroundSourceType.BUNDLED_WALLPAPER,
                bundledWallpaperId = wallpaperId,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f
            )
        }
    }

    fun selectStudioGradient(gradientId: String) {
        updateConfig {
            it.copy(
                sourceType = BackgroundSourceType.STUDIO_GRADIENT,
                gradientPresetId = gradientId,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f
            )
        }
    }

    fun selectPhotoUri(uri: Uri) {
        updateConfig {
            it.copy(
                sourceType = BackgroundSourceType.USER_PHOTO,
                photoUri = uri,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f
            )
        }
        bleManager.logSystem("ART", "Loaded user photo from Android Photo Picker")
    }

    fun selectLayoutPreset(preset: DialLayoutPreset) {
        updateConfig {
            it.copy(
                layoutPreset = preset,
                customDialId = preset.dialId,
                hoursElement = preset.hours,
                minutesElement = preset.minutes,
                dateElement = preset.date,
                metricsElement = preset.metrics,
                showColon = preset.showColon
            )
        }
    }

    fun selectBuiltInNumberFont(font: WatchFontStyle) {
        updateConfig { cfg ->
            if (cfg.syncFontToAll) {
                cfg.copy(
                    numberFontStyle = font,
                    customNumberFontPath = null,
                    customNumberFontName = null,
                    textFontStyle = font,
                    customTextFontPath = null,
                    customTextFontName = null
                )
            } else {
                cfg.copy(
                    numberFontStyle = font,
                    customNumberFontPath = null,
                    customNumberFontName = null
                )
            }
        }
    }

    fun selectBuiltInTextFont(font: WatchFontStyle) {
        updateConfig { cfg ->
            if (cfg.syncFontToAll) {
                cfg.copy(
                    numberFontStyle = font,
                    customNumberFontPath = null,
                    customNumberFontName = null,
                    textFontStyle = font,
                    customTextFontPath = null,
                    customTextFontName = null
                )
            } else {
                cfg.copy(
                    textFontStyle = font,
                    customTextFontPath = null,
                    customTextFontName = null
                )
            }
        }
    }

    fun applyImportedFont(font: ImportedCustomFont, target: FontImportTarget) {
        updateConfig { cfg ->
            if (cfg.syncFontToAll) {
                cfg.copy(
                    customNumberFontPath = font.filePath,
                    customNumberFontName = font.displayName,
                    customTextFontPath = font.filePath,
                    customTextFontName = font.displayName
                )
            } else {
                when (target) {
                    FontImportTarget.NUMBERS -> cfg.copy(
                        customNumberFontPath = font.filePath,
                        customNumberFontName = font.displayName
                    )
                    FontImportTarget.TEXT -> cfg.copy(
                        customTextFontPath = font.filePath,
                        customTextFontName = font.displayName
                    )
                }
            }
        }
    }

    fun importCustomFontUri(uri: Uri, target: FontImportTarget) {
        viewModelScope.launch {
            try {
                val imported = templateStorage.importCustomFontFromUri(uri)
                val updatedList = templateStorage.loadImportedFonts()
                _studioState.update { it.copy(importedFonts = updatedList) }
                applyImportedFont(imported, target)
                val scopeLabel = if (_studioState.value.config.syncFontToAll) "all numbers & text" else target.name.lowercase()
                bleManager.logSystem("FONT", "Imported custom font '${imported.displayName}' for $scopeLabel")
                postSnackbar("Applied custom font \"${imported.displayName}\" to $scopeLabel")
            } catch (t: Throwable) {
                postSnackbar("Font import failed: ${t.message}")
            }
        }
    }

    fun deleteImportedFont(font: ImportedCustomFont) {
        viewModelScope.launch {
            templateStorage.deleteImportedFont(font.id)
            val updatedList = templateStorage.loadImportedFonts()
            _studioState.update { state ->
                val cfg = state.config
                val nextCfg = cfg.copy(
                    customNumberFontPath = if (cfg.customNumberFontPath == font.filePath) null else cfg.customNumberFontPath,
                    customNumberFontName = if (cfg.customNumberFontPath == font.filePath) null else cfg.customNumberFontName,
                    customTextFontPath = if (cfg.customTextFontPath == font.filePath) null else cfg.customTextFontPath,
                    customTextFontName = if (cfg.customTextFontPath == font.filePath) null else cfg.customTextFontName
                )
                state.copy(importedFonts = updatedList, config = nextCfg)
            }
            refreshPreview()
            postSnackbar("Removed font ${font.displayName}")
        }
    }

    fun updateSelectedElementTransform(
        element: EditableElement,
        updater: (ElementTransform) -> ElementTransform
    ) {
        updateConfig { cfg ->
            when (element) {
                EditableElement.HOURS -> cfg.copy(hoursElement = updater(cfg.hoursElement))
                EditableElement.MINUTES -> cfg.copy(minutesElement = updater(cfg.minutesElement))
                EditableElement.DATE -> cfg.copy(dateElement = updater(cfg.dateElement))
                EditableElement.METRICS -> cfg.copy(metricsElement = updater(cfg.metricsElement))
                EditableElement.CUSTOM_TEXT -> cfg.copy(customTextElement = updater(cfg.customTextElement))
                else -> cfg
            }
        }
    }

    fun nudgeSelectedElement(dxNorm: Float, dyNorm: Float) {
        val target = _studioState.value.selectedElement
        updateConfig { cfg ->
            when (target) {
                EditableElement.PHOTO -> cfg.copy(
                    offsetX = (cfg.offsetX + dxNorm * WatchFaceCompiler.OSW_WIDTH).coerceIn(-360f, 360f),
                    offsetY = (cfg.offsetY + dyNorm * WatchFaceCompiler.OSW_HEIGHT).coerceIn(-440f, 440f)
                )
                EditableElement.HOURS -> cfg.copy(
                    hoursElement = cfg.hoursElement.copy(
                        x = (cfg.hoursElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.hoursElement.y + dyNorm).coerceIn(0.02f, 0.98f)
                    )
                )
                EditableElement.MINUTES -> cfg.copy(
                    minutesElement = cfg.minutesElement.copy(
                        x = (cfg.minutesElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.minutesElement.y + dyNorm).coerceIn(0.02f, 0.98f)
                    )
                )
                EditableElement.DATE -> cfg.copy(
                    dateElement = cfg.dateElement.copy(
                        x = (cfg.dateElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.dateElement.y + dyNorm).coerceIn(0.02f, 0.98f)
                    )
                )
                EditableElement.METRICS -> cfg.copy(
                    metricsElement = cfg.metricsElement.copy(
                        x = (cfg.metricsElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.metricsElement.y + dyNorm).coerceIn(0.02f, 0.98f)
                    )
                )
                EditableElement.CUSTOM_TEXT -> cfg.copy(
                    customTextElement = cfg.customTextElement.copy(
                        x = (cfg.customTextElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.customTextElement.y + dyNorm).coerceIn(0.02f, 0.98f)
                    )
                )
                EditableElement.ANALOG_DIAL -> cfg.copy(
                    analogCenterX = (cfg.analogCenterX + dxNorm).coerceIn(0.15f, 0.85f),
                    analogCenterY = (cfg.analogCenterY + dyNorm).coerceIn(0.15f, 0.85f)
                )
            }
        }
    }

    fun applyCanvasGesture(zoomChange: Float, panX: Float, panY: Float) {
        val target = _studioState.value.selectedElement
        val dxNorm = panX / WatchFaceCompiler.OSW_WIDTH.toFloat()
        val dyNorm = panY / WatchFaceCompiler.OSW_HEIGHT.toFloat()

        updateConfig { cfg ->
            when (target) {
                EditableElement.PHOTO -> cfg.copy(
                    scale = (cfg.scale * zoomChange).coerceIn(0.75f, 3.5f),
                    offsetX = (cfg.offsetX + panX).coerceIn(-360f, 360f),
                    offsetY = (cfg.offsetY + panY).coerceIn(-440f, 440f)
                )
                EditableElement.HOURS -> cfg.copy(
                    hoursElement = cfg.hoursElement.copy(
                        x = (cfg.hoursElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.hoursElement.y + dyNorm).coerceIn(0.02f, 0.98f),
                        sizePx = (cfg.hoursElement.sizePx * zoomChange).coerceIn(36f, 170f)
                    )
                )
                EditableElement.MINUTES -> cfg.copy(
                    minutesElement = cfg.minutesElement.copy(
                        x = (cfg.minutesElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.minutesElement.y + dyNorm).coerceIn(0.02f, 0.98f),
                        sizePx = (cfg.minutesElement.sizePx * zoomChange).coerceIn(36f, 170f)
                    )
                )
                EditableElement.DATE -> cfg.copy(
                    dateElement = cfg.dateElement.copy(
                        x = (cfg.dateElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.dateElement.y + dyNorm).coerceIn(0.02f, 0.98f),
                        sizePx = (cfg.dateElement.sizePx * zoomChange).coerceIn(13f, 54f)
                    )
                )
                EditableElement.METRICS -> cfg.copy(
                    metricsElement = cfg.metricsElement.copy(
                        x = (cfg.metricsElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.metricsElement.y + dyNorm).coerceIn(0.02f, 0.98f),
                        sizePx = (cfg.metricsElement.sizePx * zoomChange).coerceIn(13f, 54f)
                    )
                )
                EditableElement.CUSTOM_TEXT -> cfg.copy(
                    customTextElement = cfg.customTextElement.copy(
                        x = (cfg.customTextElement.x + dxNorm).coerceIn(0.02f, 0.98f),
                        y = (cfg.customTextElement.y + dyNorm).coerceIn(0.02f, 0.98f),
                        sizePx = (cfg.customTextElement.sizePx * zoomChange).coerceIn(13f, 54f)
                    )
                )
                EditableElement.ANALOG_DIAL -> cfg.copy(
                    analogCenterX = (cfg.analogCenterX + dxNorm).coerceIn(0.15f, 0.85f),
                    analogCenterY = (cfg.analogCenterY + dyNorm).coerceIn(0.15f, 0.85f),
                    handScale = (cfg.handScale * zoomChange).coerceIn(0.55f, 1.08f)
                )
            }
        }
    }

    fun resetTransform() {
        updateConfig { cfg ->
            cfg.copy(
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                hoursElement = cfg.layoutPreset.hours,
                minutesElement = cfg.layoutPreset.minutes,
                dateElement = cfg.layoutPreset.date,
                metricsElement = cfg.layoutPreset.metrics,
                customTextElement = ElementTransform(0.50f, 0.91f, 22f, 0f),
                analogCenterX = 0.50f,
                analogCenterY = 0.50f,
                analogDialWidthRatio = 0.88f,
                analogDialHeightRatio = 0.88f,
                analogDialCornerRadiusPx = 18f,
                analogNumeralSizePx = 28f,
                analogNumeralInsetPx = 26f,
                analogTickLengthScale = 1.0f,
                analogHandThicknessScale = 1.0f,
                handScale = 0.92f
            )
        }
    }

    private fun refreshPreview() {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val state = _studioState.value
            val cfg = state.config
            val guideElement = state.selectedElement.takeIf { it != EditableElement.PHOTO }
            val sourceKey = when (cfg.sourceType) {
                BackgroundSourceType.BUNDLED_WALLPAPER -> "wall:${cfg.bundledWallpaperId}"
                BackgroundSourceType.USER_PHOTO -> "uri:${cfg.photoUri}"
                BackgroundSourceType.STUDIO_GRADIENT -> "grad:${cfg.gradientPresetId}"
            }

            val preview = withContext(Dispatchers.Default) {
                if (sourceKey != cachedSourceKey) {
                    cachedSourceBitmap = WatchFaceRenderer.loadSourceBitmap(appContext, cfg)
                    cachedSourceKey = sourceKey
                }
                val bg = WatchFaceRenderer.renderBackground410x502(appContext, cachedSourceBitmap, cfg)
                val (fullPreview, _) = WatchFaceRenderer.renderCompositedPreviewAndThumb(
                    context = appContext,
                    bg410x502 = bg,
                    config = cfg,
                    activeGuideElement = guideElement
                )
                fullPreview
            }
            _studioState.update { it.copy(previewBitmap = preview) }
        }
    }

    fun importTemplateUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val layout = _studioState.value.config.layoutPreset
                val slot = if (layout == DialLayoutPreset.BOTTOM_LEFT || layout == DialLayoutPreset.BOTTOM_CENTER) {
                    DialLayoutPreset.BOTTOM_LEFT
                } else {
                    DialLayoutPreset.TOP_RIGHT
                }
                val stored = templateStorage.importTemplateFromUri(uri, slot)
                _studioState.update {
                    it.copy(savedTemplates = it.savedTemplates + (slot to stored))
                }
                bleManager.logSystem(
                    "TPL",
                    "Imported ${stored.fileName} (${stored.inspection.format.label}, valid=${stored.inspection.isValidOsw810Template}): ${stored.inspection.details}"
                )
                if (stored.inspection.isValidOsw810Template) {
                    postSnackbar("Verified OSW-810 template: ${stored.fileName}")
                    compileCurrentWatchFace()
                } else {
                    postSnackbar("Rejected by Bootloop Protection: ${stored.inspection.safetyReason}")
                }
            } catch (t: Throwable) {
                postSnackbar("Template import failed: ${t.message}")
            }
        }
    }

    fun clearActiveTemplate() {
        viewModelScope.launch {
            val layout = _studioState.value.config.layoutPreset
            val slot = if (layout == DialLayoutPreset.BOTTOM_LEFT || layout == DialLayoutPreset.BOTTOM_CENTER) {
                DialLayoutPreset.BOTTOM_LEFT
            } else {
                DialLayoutPreset.TOP_RIGHT
            }
            templateStorage.clearTemplate(slot)
            _studioState.update {
                it.copy(savedTemplates = it.savedTemplates - slot, lastCompiled = null)
            }
            postSnackbar("Cleared saved template — Bootloop Protection active")
        }
    }

    fun compileCurrentWatchFace(onCompiled: ((CompiledWatchFace) -> Unit)? = null) {
        viewModelScope.launch {
            _studioState.update { it.copy(isCompiling = true) }
            try {
                val state = _studioState.value
                val cfg = state.config
                val activeTpl = state.activeTemplate

                val compiled = withContext(Dispatchers.Default) {
                    val src = cachedSourceBitmap ?: WatchFaceRenderer.loadSourceBitmap(appContext, cfg)
                    val bg410 = WatchFaceRenderer.renderBackground410x502(appContext, src, cfg)
                    val thumbW = activeTpl?.inspection?.thumbWidth ?: WatchFaceCompiler.DEFAULT_VFF_THUMB_W
                    val thumbH = activeTpl?.inspection?.thumbHeight ?: WatchFaceCompiler.DEFAULT_VFF_THUMB_H
                    // Pass activeGuideElement = null so dashed guides are NEVER baked into exported binary!
                    val (_, thumbBmp) = WatchFaceRenderer.renderCompositedPreviewAndThumb(
                        context = appContext,
                        bg410x502 = bg410,
                        config = cfg,
                        thumbW = thumbW,
                        thumbH = thumbH,
                        activeGuideElement = null
                    )
                    val dialId = cfg.customDialId.ifBlank { cfg.layoutPreset.dialId }

                    WatchFaceCompiler.compile(
                        bgBitmap = bg410,
                        thumbBitmap = thumbBmp,
                        textTintArgb = cfg.textTintArgb,
                        dialId = dialId,
                        templateBytes = activeTpl?.bytes,
                        v2Profile = cfg.v2EncodingProfile,
                        appendV2CrcTrailer = cfg.appendV2CrcTrailer,
                        useAbsoluteV2Offsets = cfg.useAbsoluteV2Offsets
                    )
                }

                _studioState.update {
                    it.copy(lastCompiled = compiled, isCompiling = false)
                }
                bleManager.logSystem(
                    "BIN",
                    "${compiled.summary} · safety=${compiled.safetyLevel} · envelope=${compiled.framedEnvelopeSize}B · CRC32=${compiled.envelopeCrc32Hex}"
                )
                if (compiled.safetyLevel != UploadSafetyLevel.SAFE_VERIFIED_TEMPLATE) {
                    postSnackbar(compiled.safetyNote)
                }
                onCompiled?.invoke(compiled)
            } catch (t: Throwable) {
                _studioState.update { it.copy(isCompiling = false) }
                postSnackbar("Compile error: ${t.message}")
            }
        }
    }

    fun compileAndUploadToWatch(onStartUpload: () -> Unit) {
        compileCurrentWatchFace { compiled ->
            if (compiled.safetyLevel != UploadSafetyLevel.SAFE_VERIFIED_TEMPLATE) {
                postSnackbar("Upload blocked to prevent bootloop: import an official OSW-810 template .bin first.")
                return@compileCurrentWatchFace
            }
            bleManager.uploadWatchFace(compiled.dialId, compiled.rawBin, compiled.targetFileSize)
            onStartUpload()
        }
    }

    fun exportCompiledBinToUri(uri: Uri) {
        compileCurrentWatchFace { compiled ->
            if (compiled.safetyLevel != UploadSafetyLevel.SAFE_VERIFIED_TEMPLATE) {
                postSnackbar("Cannot export unsafe .bin: import a verified OSW-810 template .bin first.")
                return@compileCurrentWatchFace
            }
            viewModelScope.launch {
                try {
                    templateStorage.writeBinToUri(uri, compiled.rawBin)
                    postSnackbar("Exported verified ${compiled.rawBin.size} bytes (.bin)")
                } catch (t: Throwable) {
                    postSnackbar("Export failed: ${t.message}")
                }
            }
        }
    }

    fun importRawBinForUpload(uri: Uri) {
        viewModelScope.launch {
            try {
                val (name, bytes) = templateStorage.readRawBinFromUri(uri)
                val inspection = WatchFaceCompiler.inspectBinary(bytes)
                _studioState.update {
                    it.copy(
                        importedRawBinName = name,
                        importedRawBinBytes = bytes,
                        importedRawBinInspection = inspection
                    )
                }
                bleManager.logSystem("BIN", "Loaded raw watchface $name (${bytes.size}B): ${inspection.details}")
                postSnackbar("Loaded $name (${bytes.size / 1024} KB)")
            } catch (t: Throwable) {
                postSnackbar("Failed to read .bin: ${t.message}")
            }
        }
    }

    fun uploadImportedRawBin(dialId: String) {
        val state = _studioState.value
        val bytes = state.importedRawBinBytes ?: return
        val targetSize = state.importedRawBinInspection?.targetFileSize?.takeIf { it > 0 } ?: bytes.size
        bleManager.uploadWatchFace(
            dialId = dialId.ifBlank { state.config.layoutPreset.dialId },
            rawBin = bytes,
            targetFileSize = targetSize
        )
    }

    // BLE delegation
    fun startBleScan() = bleManager.startScan()
    fun stopBleScan() = bleManager.stopScan()
    fun connectDevice(device: ScannedBleDevice) = bleManager.connect(device)
    fun disconnectDevice() = bleManager.disconnect()
    fun setShowAllBleDevices(showAll: Boolean) = bleManager.setShowAllDevices(showAll)
    fun cancelUpload() = bleManager.cancelUpload()
    fun refreshWatchFaces() = bleManager.refreshWatchFaceList()
    fun applyWatchFace(dialId: String) = bleManager.setActiveWatchFace(dialId)
    fun deleteWatchFace(dialId: String) = bleManager.removeWatchFace(dialId)
    fun startBootloopRecovery() = bleManager.startBootloopRecovery()
    fun stopBootloopRecovery() = bleManager.stopBootloopRecovery()
    fun clearLogs() = bleManager.clearLogs()
    fun exportTraceText(): String = bleManager.exportTraceText()

    fun setInterPacketDelayMs(delayMs: Long) {
        bleManager.setInterPacketDelayMs(delayMs)
        viewModelScope.launch {
            templateStorage.saveInterPacketDelayMs(delayMs)
        }
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.release()
    }
}
