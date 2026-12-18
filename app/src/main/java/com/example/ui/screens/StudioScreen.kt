package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ble.BleConnectionStage
import com.example.ble.BleUiState
import com.example.protocol.ZhApricotTransport
import com.example.ui.FontImportTarget
import com.example.ui.StudioUiState
import com.example.ui.components.WatchHardwarePreview
import com.example.ui.theme.FaultCoral
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.VoltLime
import com.example.ui.theme.VoltLimeContainer
import com.example.watchface.AnalogDialShape
import com.example.watchface.AnalogHandStyle
import com.example.watchface.BackgroundSourceType
import com.example.watchface.DialIndexStyle
import com.example.watchface.DialLayoutPreset
import com.example.watchface.DigitalLookStyle
import com.example.watchface.EditableElement
import com.example.watchface.ElementTransform
import com.example.watchface.ImportedCustomFont
import com.example.watchface.UploadSafetyLevel
import com.example.watchface.V2EncodingProfile
import com.example.watchface.WatchFaceAssets
import com.example.watchface.WatchFaceCompiler
import com.example.watchface.WatchFaceEditorConfig
import com.example.watchface.WatchFaceMode
import com.example.watchface.WatchFontStyle

@Composable
fun StudioScreen(
    studioState: StudioUiState,
    bleState: BleUiState,
    onPickPhoto: () -> Unit,
    onImportTemplate: () -> Unit,
    onClearTemplate: () -> Unit,
    onImportCustomFont: (FontImportTarget) -> Unit,
    onSelectBuiltInNumberFont: (WatchFontStyle) -> Unit,
    onSelectBuiltInTextFont: (WatchFontStyle) -> Unit,
    onApplyImportedFont: (ImportedCustomFont, FontImportTarget) -> Unit,
    onDeleteImportedFont: (ImportedCustomFont) -> Unit,
    onExportBin: () -> Unit,
    onCompileOnly: () -> Unit,
    onUploadToWatch: () -> Unit,
    onSelectWallpaper: (String) -> Unit,
    onSelectGradient: (String) -> Unit,
    onSelectLayout: (DialLayoutPreset) -> Unit,
    onSelectElement: (EditableElement) -> Unit,
    onUpdateElementTransform: (EditableElement, (ElementTransform) -> ElementTransform) -> Unit,
    onNudgeElement: (Float, Float) -> Unit,
    onUpdateConfig: ((WatchFaceEditorConfig) -> WatchFaceEditorConfig) -> Unit,
    onTransform: (Float, Float, Float) -> Unit,
    onResetTransform: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 720.dp

        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WatchHardwarePreview(
                        previewBitmap = studioState.previewBitmap,
                        accentTintArgb = studioState.config.textTintArgb,
                        faceMode = studioState.config.faceMode,
                        hasCustomText = studioState.config.customTextValue.isNotBlank(),
                        selectedElement = studioState.selectedElement,
                        onSelectElement = onSelectElement,
                        onTransform = onTransform,
                        watchHeight = 304.dp
                    )
                    StudioQuickActions(
                        bleReady = bleState.connectionStage == BleConnectionStage.READY,
                        templateVerified = studioState.isTemplateVerifiedForFlash,
                        isCompiling = studioState.isCompiling,
                        onPickPhoto = onPickPhoto,
                        onImportTemplate = onImportTemplate,
                        onExportBin = onExportBin,
                        onUploadToWatch = onUploadToWatch
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InspectorTabBar(selectedTab = selectedTab, onSelectTab = { selectedTab = it })
                    InspectorTabContent(
                        selectedTab = selectedTab,
                        studioState = studioState,
                        bleState = bleState,
                        onPickPhoto = onPickPhoto,
                        onImportTemplate = onImportTemplate,
                        onClearTemplate = onClearTemplate,
                        onImportCustomFont = onImportCustomFont,
                        onSelectBuiltInNumberFont = onSelectBuiltInNumberFont,
                        onSelectBuiltInTextFont = onSelectBuiltInTextFont,
                        onApplyImportedFont = onApplyImportedFont,
                        onDeleteImportedFont = onDeleteImportedFont,
                        onCompileOnly = onCompileOnly,
                        onSelectWallpaper = onSelectWallpaper,
                        onSelectGradient = onSelectGradient,
                        onSelectLayout = onSelectLayout,
                        onSelectElement = onSelectElement,
                        onUpdateElementTransform = onUpdateElementTransform,
                        onNudgeElement = onNudgeElement,
                        onUpdateConfig = onUpdateConfig,
                        onResetTransform = onResetTransform,
                        onCopiedNotice = onCopiedNotice
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                WatchHardwarePreview(
                    previewBitmap = studioState.previewBitmap,
                    accentTintArgb = studioState.config.textTintArgb,
                    faceMode = studioState.config.faceMode,
                    hasCustomText = studioState.config.customTextValue.isNotBlank(),
                    selectedElement = studioState.selectedElement,
                    onSelectElement = onSelectElement,
                    onTransform = onTransform,
                    watchHeight = 246.dp
                )

                StudioQuickActions(
                    bleReady = bleState.connectionStage == BleConnectionStage.READY,
                    templateVerified = studioState.isTemplateVerifiedForFlash,
                    isCompiling = studioState.isCompiling,
                    onPickPhoto = onPickPhoto,
                    onImportTemplate = onImportTemplate,
                    onExportBin = onExportBin,
                    onUploadToWatch = onUploadToWatch
                )

                InspectorTabBar(selectedTab = selectedTab, onSelectTab = { selectedTab = it })

                InspectorTabContent(
                    selectedTab = selectedTab,
                    studioState = studioState,
                    bleState = bleState,
                    onPickPhoto = onPickPhoto,
                    onImportTemplate = onImportTemplate,
                    onClearTemplate = onClearTemplate,
                    onImportCustomFont = onImportCustomFont,
                    onSelectBuiltInNumberFont = onSelectBuiltInNumberFont,
                    onSelectBuiltInTextFont = onSelectBuiltInTextFont,
                    onApplyImportedFont = onApplyImportedFont,
                    onDeleteImportedFont = onDeleteImportedFont,
                    onCompileOnly = onCompileOnly,
                    onSelectWallpaper = onSelectWallpaper,
                    onSelectGradient = onSelectGradient,
                    onSelectLayout = onSelectLayout,
                    onSelectElement = onSelectElement,
                    onUpdateElementTransform = onUpdateElementTransform,
                    onNudgeElement = onNudgeElement,
                    onUpdateConfig = onUpdateConfig,
                    onResetTransform = onResetTransform,
                    onCopiedNotice = onCopiedNotice
                )

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StudioQuickActions(
    bleReady: Boolean,
    templateVerified: Boolean,
    isCompiling: Boolean,
    onPickPhoto: () -> Unit,
    onImportTemplate: () -> Unit,
    onExportBin: () -> Unit,
    onUploadToWatch: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!templateVerified) {
            Surface(
                onClick = onImportTemplate,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, TelemetryAmber.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bootloop_protection_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = TelemetryAmber, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Bootloop Protection Active: Import an official OSW-810 source template .bin to unlock safe flashing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Button(
            onClick = if (templateVerified) onUploadToWatch else onImportTemplate,
            enabled = !isCompiling,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("studio_upload_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (templateVerified) MaterialTheme.colorScheme.primary else SlateSurfaceElevated,
                contentColor = if (templateVerified) MaterialTheme.colorScheme.onPrimary else TelemetryAmber
            )
        ) {
            if (isCompiling) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(10.dp))
                Text("Compiling OSW-810 .bin…", style = MaterialTheme.typography.labelLarge)
            } else if (!templateVerified) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import OSW-810 Template .bin to Flash", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(
                    imageVector = if (bleReady) Icons.Default.Upload else Icons.Default.BluetoothConnected,
                    contentDescription = stringResource(R.string.cd_upload),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (bleReady) stringResource(R.string.action_upload_watch) else "Compile & Connect ES 2",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onPickPhoto,
                modifier = Modifier.weight(1f).height(48.dp).testTag("pick_photo_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = stringResource(R.string.cd_pick_photo), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_pick_photo), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onImportTemplate,
                modifier = Modifier.weight(1f).height(48.dp).testTag("import_template_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (templateVerified) SuccessEmerald else HairlineStroke),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(
                    Icons.Default.FileOpen,
                    contentDescription = stringResource(R.string.cd_import_template),
                    tint = if (templateVerified) SuccessEmerald else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (templateVerified) "Template ✓" else stringResource(R.string.action_import_template), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onExportBin,
                enabled = templateVerified,
                modifier = Modifier.weight(1f).height(48.dp).testTag("export_bin_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineStroke),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = stringResource(R.string.cd_export), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(".bin", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun InspectorTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val tabs = listOf(
        Triple(0, "Face & Hands", Icons.Default.WatchLater),
        Triple(1, stringResource(R.string.tab_artwork), Icons.Default.Tune),
        Triple(2, stringResource(R.string.tab_binary), Icons.Default.Memory)
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth().testTag("studio_inspector_tabs")
    ) {
        tabs.forEachIndexed { idx, (tabIdx, label, icon) ->
            SegmentedButton(
                selected = selectedTab == tabIdx,
                onClick = { onSelectTab(tabIdx) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.primary,
                    inactiveContainerColor = SlateSurface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = VoltLime.copy(alpha = 0.5f),
                    inactiveBorderColor = HairlineStroke
                ),
                icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun InspectorTabContent(
    selectedTab: Int,
    studioState: StudioUiState,
    bleState: BleUiState,
    onPickPhoto: () -> Unit,
    onImportTemplate: () -> Unit,
    onClearTemplate: () -> Unit,
    onImportCustomFont: (FontImportTarget) -> Unit,
    onSelectBuiltInNumberFont: (WatchFontStyle) -> Unit,
    onSelectBuiltInTextFont: (WatchFontStyle) -> Unit,
    onApplyImportedFont: (ImportedCustomFont, FontImportTarget) -> Unit,
    onDeleteImportedFont: (ImportedCustomFont) -> Unit,
    onCompileOnly: () -> Unit,
    onSelectWallpaper: (String) -> Unit,
    onSelectGradient: (String) -> Unit,
    onSelectLayout: (DialLayoutPreset) -> Unit,
    onSelectElement: (EditableElement) -> Unit,
    onUpdateElementTransform: (EditableElement, (ElementTransform) -> ElementTransform) -> Unit,
    onNudgeElement: (Float, Float) -> Unit,
    onUpdateConfig: ((WatchFaceEditorConfig) -> WatchFaceEditorConfig) -> Unit,
    onResetTransform: () -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    when (selectedTab) {
        0 -> FaceAndHandsInspectorSection(
            studioState = studioState,
            onImportCustomFont = onImportCustomFont,
            onSelectBuiltInNumberFont = onSelectBuiltInNumberFont,
            onSelectBuiltInTextFont = onSelectBuiltInTextFont,
            onApplyImportedFont = onApplyImportedFont,
            onDeleteImportedFont = onDeleteImportedFont,
            onSelectLayout = onSelectLayout,
            onSelectElement = onSelectElement,
            onUpdateElementTransform = onUpdateElementTransform,
            onNudgeElement = onNudgeElement,
            onUpdateConfig = onUpdateConfig,
            onResetTransform = onResetTransform
        )
        1 -> ArtworkInspectorSection(
            config = studioState.config,
            onPickPhoto = onPickPhoto,
            onSelectWallpaper = onSelectWallpaper,
            onSelectGradient = onSelectGradient,
            onUpdateConfig = onUpdateConfig,
            onResetTransform = onResetTransform
        )
        2 -> BinaryInspectorSection(
            studioState = studioState,
            bleState = bleState,
            onImportTemplate = onImportTemplate,
            onClearTemplate = onClearTemplate,
            onCompileOnly = onCompileOnly,
            onUpdateConfig = onUpdateConfig,
            onCopiedNotice = onCopiedNotice
        )
    }
}

@Composable
private fun FaceAndHandsInspectorSection(
    studioState: StudioUiState,
    onImportCustomFont: (FontImportTarget) -> Unit,
    onSelectBuiltInNumberFont: (WatchFontStyle) -> Unit,
    onSelectBuiltInTextFont: (WatchFontStyle) -> Unit,
    onApplyImportedFont: (ImportedCustomFont, FontImportTarget) -> Unit,
    onDeleteImportedFont: (ImportedCustomFont) -> Unit,
    onSelectLayout: (DialLayoutPreset) -> Unit,
    onSelectElement: (EditableElement) -> Unit,
    onUpdateElementTransform: (EditableElement, (ElementTransform) -> ElementTransform) -> Unit,
    onNudgeElement: (Float, Float) -> Unit,
    onUpdateConfig: ((WatchFaceEditorConfig) -> WatchFaceEditorConfig) -> Unit,
    onResetTransform: () -> Unit
) {
    val config = studioState.config
    val selected = studioState.selectedElement
    val (r, g, b) = WatchFaceCompiler.clampTintColor(config.textTintArgb)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Face Type: Digital / Analog Hands / Hybrid
        SectionCard(title = "WATCH FACE TYPE") {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().testTag("face_mode_selector")
            ) {
                WatchFaceMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = config.faceMode == mode,
                        onClick = { onUpdateConfig { it.copy(faceMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(idx, WatchFaceMode.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = VoltLimeContainer,
                            activeContentColor = VoltLime,
                            inactiveContainerColor = SlateSurfaceElevated,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeBorderColor = VoltLime,
                            inactiveBorderColor = HairlineStroke
                        )
                    ) {
                        Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 2. Rectangular / Tonneau / Circular Analog Clock Hands Controls
        if (config.faceMode != WatchFaceMode.DIGITAL) {
            SectionCard(title = "RECTANGULAR CLOCK HANDS & DIAL") {
                Text("Dial Frame Shape (OSW-810 = 410×502 Rectangular)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().testTag("analog_dial_shape_selector")
                ) {
                    AnalogDialShape.entries.forEachIndexed { idx, shape ->
                        SegmentedButton(
                            selected = config.analogDialShape == shape,
                            onClick = {
                                onUpdateConfig { cfg ->
                                    when (shape) {
                                        AnalogDialShape.RECTANGULAR -> cfg.copy(
                                            analogDialShape = shape,
                                            analogDialCornerRadiusPx = 18f,
                                            analogDialWidthRatio = 0.88f,
                                            analogDialHeightRatio = 0.88f
                                        )
                                        AnalogDialShape.SQUIRCLE -> cfg.copy(
                                            analogDialShape = shape,
                                            analogDialCornerRadiusPx = 72f
                                        )
                                        AnalogDialShape.CIRCULAR -> cfg.copy(analogDialShape = shape)
                                    }
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, AnalogDialShape.entries.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = VoltLimeContainer,
                                activeContentColor = VoltLime,
                                inactiveContainerColor = SlateSurfaceElevated,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeBorderColor = VoltLime,
                                inactiveBorderColor = HairlineStroke
                            )
                        ) {
                            Text(shape.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                LabeledSlider(
                    label = "Dial Width",
                    valueText = "${(config.analogDialWidthRatio * 100).toInt()}%",
                    value = config.analogDialWidthRatio,
                    range = 0.40f..0.98f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogDialWidthRatio = v) } }
                )
                LabeledSlider(
                    label = "Dial Height",
                    valueText = "${(config.analogDialHeightRatio * 100).toInt()}%",
                    value = config.analogDialHeightRatio,
                    range = 0.40f..0.98f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogDialHeightRatio = v) } }
                )
                if (config.analogDialShape != AnalogDialShape.CIRCULAR) {
                    LabeledSlider(
                        label = "Corner Radius (0 = Sharp Rect)",
                        valueText = if (config.analogDialCornerRadiusPx < 1f) "Sharp 0 px" else "${config.analogDialCornerRadiusPx.toInt()} px",
                        value = config.analogDialCornerRadiusPx,
                        range = 0f..180f,
                        accentColor = SignalCyan,
                        onValueChange = { v -> onUpdateConfig { it.copy(analogDialCornerRadiusPx = v) } }
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text("Hand Shape", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AnalogHandStyle.entries) { style ->
                        OptionPill(
                            label = style.label,
                            selected = config.handStyle == style,
                            onClick = { onUpdateConfig { it.copy(handStyle = style) } },
                            testTag = "hand_style_${style.id}"
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Dial Markers / Bezel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DialIndexStyle.entries) { idxStyle ->
                        OptionPill(
                            label = idxStyle.label,
                            selected = config.dialIndexStyle == idxStyle,
                            onClick = { onUpdateConfig { it.copy(dialIndexStyle = idxStyle) } },
                            testTag = "dial_index_${idxStyle.id}"
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                LabeledSlider(
                    label = "Numeral Size (1–12)",
                    valueText = "${config.analogNumeralSizePx.toInt()} px",
                    value = config.analogNumeralSizePx,
                    range = 14f..48f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogNumeralSizePx = v) } }
                )
                LabeledSlider(
                    label = "Numeral Inset from Edge",
                    valueText = "${config.analogNumeralInsetPx.toInt()} px",
                    value = config.analogNumeralInsetPx,
                    range = 8f..60f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogNumeralInsetPx = v) } }
                )
                LabeledSlider(
                    label = "Tick / Marker Length",
                    valueText = "${(config.analogTickLengthScale * 100).toInt()}%",
                    value = config.analogTickLengthScale,
                    range = 0.40f..1.80f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogTickLengthScale = v) } }
                )
                LabeledSlider(
                    label = "Hand Length Scale",
                    valueText = "${(config.handScale * 100).toInt()}%",
                    value = config.handScale,
                    range = 0.55f..1.08f,
                    onValueChange = { v -> onUpdateConfig { it.copy(handScale = v) } }
                )
                LabeledSlider(
                    label = "Hand Thickness",
                    valueText = "${(config.analogHandThicknessScale * 100).toInt()}%",
                    value = config.analogHandThicknessScale,
                    range = 0.50f..1.80f,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogHandThicknessScale = v) } }
                )
                LabeledSlider(
                    label = "Dial Center X",
                    valueText = "${(config.analogCenterX * 100).toInt()}%",
                    value = config.analogCenterX,
                    range = 0.15f..0.85f,
                    accentColor = SignalCyan,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogCenterX = v) } }
                )
                LabeledSlider(
                    label = "Dial Center Y",
                    valueText = "${(config.analogCenterY * 100).toInt()}%",
                    value = config.analogCenterY,
                    range = 0.15f..0.85f,
                    accentColor = SignalCyan,
                    onValueChange = { v -> onUpdateConfig { it.copy(analogCenterY = v) } }
                )
                ToggleRow(
                    label = "Show Second Hand",
                    checked = config.showSecondHand,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showSecondHand = c) } }
                )
                if (config.showSecondHand) {
                    Text("Second Hand Accent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(WatchFaceAssets.tintSwatches) { (name, argb) ->
                            val sel = (config.secondHandColorArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else HairlineStroke, CircleShape)
                                    .clickable { onUpdateConfig { it.copy(secondHandColorArgb = argb) } }
                                    .testTag("sec_swatch_${name.lowercase().replace(' ', '_')}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sel) {
                                    Icon(Icons.Default.Check, contentDescription = name, tint = Color.Black, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                ToggleRow(
                    label = "Bake Dial Frame/Ticks into 410×502 BG",
                    checked = config.bakeDialIndicesIntoBg,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(bakeDialIndicesIntoBg = c) } }
                )
            }
        }

        // 3. Independent Element Positioning, Rotation, D-Pad & Styling
        SectionCard(
            title = "MOVE EACH NUMBER & TEXT SEPARATELY",
            trailingAction = {
                IconButton(onClick = onResetTransform, modifier = Modifier.testTag("reset_positions_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset positions", tint = SignalCyan, modifier = Modifier.size(20.dp))
                }
            }
        ) {
            Text("Quick Layout Presets", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DialLayoutPreset.entries) { preset ->
                    OptionPill(
                        label = preset.label,
                        selected = config.layoutPreset == preset,
                        onClick = { onSelectLayout(preset) },
                        testTag = "layout_${preset.id}"
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Select Element to Move / Resize / Rotate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val movableElements = listOf(
                EditableElement.HOURS,
                EditableElement.MINUTES,
                EditableElement.DATE,
                EditableElement.METRICS,
                EditableElement.CUSTOM_TEXT
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(movableElements) { elem ->
                    OptionPill(
                        label = elem.label,
                        selected = selected == elem,
                        onClick = { onSelectElement(elem) },
                        testTag = "select_elem_${elem.id}"
                    )
                }
            }

            val currentTransform = when (selected) {
                EditableElement.HOURS -> config.hoursElement
                EditableElement.MINUTES -> config.minutesElement
                EditableElement.DATE -> config.dateElement
                EditableElement.METRICS -> config.metricsElement
                EditableElement.CUSTOM_TEXT -> config.customTextElement
                else -> config.hoursElement
            }
            val activeElemForSliders = if (selected in movableElements) selected else EditableElement.HOURS
            val isNumberElem = activeElemForSliders == EditableElement.HOURS || activeElemForSliders == EditableElement.MINUTES

            LabeledSlider(
                label = "${activeElemForSliders.label} Size",
                valueText = "${currentTransform.sizePx.toInt()} px",
                value = currentTransform.sizePx,
                range = if (isNumberElem) 36f..170f else 13f..54f,
                onValueChange = { v ->
                    onUpdateElementTransform(activeElemForSliders) { it.copy(sizePx = v) }
                }
            )
            LabeledSlider(
                label = "${activeElemForSliders.label} X Position",
                valueText = "${(currentTransform.x * 100).toInt()}%",
                value = currentTransform.x,
                range = 0.02f..0.98f,
                accentColor = SignalCyan,
                onValueChange = { v ->
                    onUpdateElementTransform(activeElemForSliders) { it.copy(x = v) }
                }
            )
            LabeledSlider(
                label = "${activeElemForSliders.label} Y Position",
                valueText = "${(currentTransform.y * 100).toInt()}%",
                value = currentTransform.y,
                range = 0.02f..0.98f,
                accentColor = SignalCyan,
                onValueChange = { v ->
                    onUpdateElementTransform(activeElemForSliders) { it.copy(y = v) }
                }
            )
            LabeledSlider(
                label = "${activeElemForSliders.label} Tilt / Rotation",
                valueText = "${currentTransform.rotationDeg.toInt()}°",
                value = currentTransform.rotationDeg,
                range = -45f..45f,
                accentColor = TelemetryAmber,
                onValueChange = { v ->
                    onUpdateElementTransform(activeElemForSliders) { it.copy(rotationDeg = v) }
                }
            )

            // Fine D-Pad Nudge Bar (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fine Nudge (${selected.label})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onNudgeElement(-0.015f, 0f) },
                        modifier = Modifier.testTag("nudge_left_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Nudge left", tint = SignalCyan)
                    }
                    IconButton(
                        onClick = { onNudgeElement(0f, -0.015f) },
                        modifier = Modifier.testTag("nudge_up_button")
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Nudge up", tint = SignalCyan)
                    }
                    IconButton(
                        onClick = { onNudgeElement(0f, 0.015f) },
                        modifier = Modifier.testTag("nudge_down_button")
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Nudge down", tint = SignalCyan)
                    }
                    IconButton(
                        onClick = { onNudgeElement(0.015f, 0f) },
                        modifier = Modifier.testTag("nudge_right_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Nudge right", tint = SignalCyan)
                    }
                }
            }

            // Styling Sliders (Letter Spacing, Opacity, Shadow)
            LabeledSlider(
                label = if (isNumberElem) "Number Letter Spacing" else "Text Letter Spacing",
                valueText = String.format("%.2f em", if (isNumberElem) config.numberLetterSpacing else config.textLetterSpacing),
                value = if (isNumberElem) config.numberLetterSpacing else config.textLetterSpacing,
                range = if (isNumberElem) -0.08f..0.25f else -0.04f..0.30f,
                onValueChange = { v ->
                    onUpdateConfig {
                        if (isNumberElem) it.copy(numberLetterSpacing = v) else it.copy(textLetterSpacing = v)
                    }
                }
            )
            LabeledSlider(
                label = "Element Opacity",
                valueText = "${(config.elementOpacity * 100).toInt()}%",
                value = config.elementOpacity,
                range = 0.25f..1.0f,
                onValueChange = { v -> onUpdateConfig { it.copy(elementOpacity = v) } }
            )
            LabeledSlider(
                label = "Drop Shadow / Glow",
                valueText = "${(config.elementShadowStrength * 100).toInt()}%",
                value = config.elementShadowStrength,
                range = 0f..1.0f,
                onValueChange = { v -> onUpdateConfig { it.copy(elementShadowStrength = v) } }
            )

            // Digital Look & Colon
            if (config.faceMode != WatchFaceMode.ANALOG) {
                Text("Numbers Look", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DigitalLookStyle.entries) { look ->
                        OptionPill(
                            label = look.label,
                            selected = config.digitalLook == look,
                            onClick = { onUpdateConfig { it.copy(digitalLook = look) } },
                            testTag = "look_${look.id}"
                        )
                    }
                }
                ToggleRow(
                    label = "Show Colon (:) Between Hours & Minutes",
                    checked = config.showColon,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(showColon = c) } }
                )
            }

            // Custom Text input (independently movable & baked into watch BG!)
            OutlinedTextField(
                value = config.customTextValue,
                onValueChange = { txt ->
                    onUpdateConfig { it.copy(customTextValue = txt.take(24)) }
                    if (txt.isNotBlank() && selected != EditableElement.CUSTOM_TEXT) {
                        onSelectElement(EditableElement.CUSTOM_TEXT)
                    }
                },
                label = { Text("Custom Text Label (drag anywhere on watch)") },
                placeholder = { Text("e.g. ORAIMO ES 2 or your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_text_input")
            )
            if (config.customTextValue.isNotBlank()) {
                ToggleRow(
                    label = "Bake Custom Text into 410×502 Watch BG",
                    checked = config.bakeCustomTextIntoBg,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(bakeCustomTextIntoBg = c) } }
                )
            }

            ToggleRow(
                label = stringResource(R.string.label_preview_clock),
                checked = config.useLiveClockPreview,
                onCheckedChange = { c -> onUpdateConfig { it.copy(useLiveClockPreview = c) } }
            )
            ToggleRow(
                label = stringResource(R.string.label_show_date),
                checked = config.showDateRow,
                onCheckedChange = { c -> onUpdateConfig { it.copy(showDateRow = c) } }
            )
            ToggleRow(
                label = stringResource(R.string.label_show_metrics),
                checked = config.showMetricsRow,
                onCheckedChange = { c -> onUpdateConfig { it.copy(showMetricsRow = c) } }
            )
        }

        // 4. Custom & Built-In Fonts (Synced to All by default, or split for Numbers vs Text)
        SectionCard(title = "FONTS FOR NUMBERS, DIAL & TEXT (.TTF / .OTF)") {
            ToggleRow(
                label = "Sync Font to All (Numbers, Dial 1–12 & Text)",
                checked = config.syncFontToAll,
                onCheckedChange = { c ->
                    onUpdateConfig { cfg ->
                        if (c) {
                            cfg.copy(
                                syncFontToAll = true,
                                textFontStyle = cfg.numberFontStyle,
                                customTextFontPath = cfg.customNumberFontPath,
                                customTextFontName = cfg.customNumberFontName
                            )
                        } else {
                            cfg.copy(syncFontToAll = false)
                        }
                    }
                }
            )

            if (config.syncFontToAll) {
                OutlinedButton(
                    onClick = { onImportCustomFont(FontImportTarget.NUMBERS) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_unified_font_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VoltLime.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.FontDownload, contentDescription = null, tint = VoltLime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Custom .TTF / .OTF Font (Applies to All)")
                }

                Text(
                    text = "Active Font: ${config.customNumberFontName ?: config.numberFontStyle.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = VoltLime
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(studioState.importedFonts, key = { "all_${it.id}" }) { custom ->
                        val sel = config.customNumberFontPath == custom.filePath
                        OptionPill(
                            label = "★ ${custom.displayName}",
                            selected = sel,
                            onClick = { onApplyImportedFont(custom, FontImportTarget.NUMBERS) },
                            testTag = "all_custom_font_${custom.id}"
                        )
                    }
                    items(WatchFontStyle.entries, key = { "all_${it.id}" }) { font ->
                        val sel = config.customNumberFontPath == null && config.numberFontStyle == font
                        OptionPill(
                            label = font.label,
                            selected = sel,
                            onClick = { onSelectBuiltInNumberFont(font) },
                            testTag = "all_font_${font.id}"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onImportCustomFont(FontImportTarget.NUMBERS) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_number_font_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VoltLime.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.FontDownload, contentDescription = null, tint = VoltLime, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Numbers", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onImportCustomFont(FontImportTarget.TEXT) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_text_font_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.FontDownload, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Text", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Text(
                    text = "Numbers & Dial Font: ${config.customNumberFontName ?: config.numberFontStyle.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = VoltLime
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(studioState.importedFonts, key = { "num_${it.id}" }) { custom ->
                        val sel = config.customNumberFontPath == custom.filePath
                        OptionPill(
                            label = "★ ${custom.displayName}",
                            selected = sel,
                            onClick = { onApplyImportedFont(custom, FontImportTarget.NUMBERS) },
                            testTag = "num_custom_font_${custom.id}"
                        )
                    }
                    items(WatchFontStyle.entries, key = { "num_${it.id}" }) { font ->
                        val sel = config.customNumberFontPath == null && config.numberFontStyle == font
                        OptionPill(
                            label = font.label,
                            selected = sel,
                            onClick = { onSelectBuiltInNumberFont(font) },
                            testTag = "num_font_${font.id}"
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Text / Date Font: ${config.customTextFontName ?: config.textFontStyle.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SignalCyan
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(studioState.importedFonts, key = { "txt_${it.id}" }) { custom ->
                        val sel = config.customTextFontPath == custom.filePath
                        OptionPill(
                            label = "★ ${custom.displayName}",
                            selected = sel,
                            onClick = { onApplyImportedFont(custom, FontImportTarget.TEXT) },
                            testTag = "txt_custom_font_${custom.id}"
                        )
                    }
                    items(WatchFontStyle.entries, key = { "txt_${it.id}" }) { font ->
                        val sel = config.customTextFontPath == null && config.textFontStyle == font
                        OptionPill(
                            label = font.label,
                            selected = sel,
                            onClick = { onSelectBuiltInTextFont(font) },
                            testTag = "txt_font_${font.id}"
                        )
                    }
                }
            }

            if (studioState.importedFonts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("Manage Imported Fonts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(studioState.importedFonts, key = { "del_${it.id}" }) { custom ->
                        Surface(
                            color = SlateSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineStroke)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(custom.displayName, style = MaterialTheme.typography.labelSmall)
                                IconButton(onClick = { onDeleteImportedFont(custom) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Delete ${custom.displayName}", tint = FaultCoral, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Primary Clock / Hand Tint Color + Optional Minutes Accent
        SectionCard(title = stringResource(R.string.label_text_tint).uppercase()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(WatchFaceAssets.tintSwatches) { (name, argb) ->
                    val selected = (config.textTintArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else HairlineStroke, CircleShape)
                            .clickable { onUpdateConfig { it.copy(textTintArgb = argb) } }
                            .testTag("swatch_${name.lowercase().replace(' ', '_')}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = name, tint = Color.Black, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (config.faceMode != WatchFaceMode.ANALOG) {
                Text("Separate Minutes Accent Color (optional)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OptionPill(
                            label = "Match",
                            selected = config.minutesTintArgb == null,
                            onClick = { onUpdateConfig { it.copy(minutesTintArgb = null) } },
                            testTag = "minutes_tint_match"
                        )
                    }
                    items(WatchFaceAssets.tintSwatches) { (name, argb) ->
                        val sel = config.minutesTintArgb != null && (config.minutesTintArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else HairlineStroke, CircleShape)
                                .clickable { onUpdateConfig { it.copy(minutesTintArgb = argb) } }
                                .testTag("min_swatch_${name.lowercase().replace(' ', '_')}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (sel) {
                                Icon(Icons.Default.Check, contentDescription = name, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            LabeledSlider(
                label = "Red (min 8)",
                valueText = r.toString(),
                value = r.toFloat(),
                range = 8f..255f,
                accentColor = FaultCoral,
                onValueChange = { nr ->
                    onUpdateConfig { it.copy(textTintArgb = AndroidColor.rgb(nr.toInt().coerceIn(8, 255), g, b)) }
                }
            )
            LabeledSlider(
                label = "Green (min 8)",
                valueText = g.toString(),
                value = g.toFloat(),
                range = 8f..255f,
                accentColor = VoltLime,
                onValueChange = { ng ->
                    onUpdateConfig { it.copy(textTintArgb = AndroidColor.rgb(r, ng.toInt().coerceIn(8, 255), b)) }
                }
            )
            LabeledSlider(
                label = "Blue (min 8)",
                valueText = b.toString(),
                value = b.toFloat(),
                range = 8f..255f,
                accentColor = SignalCyan,
                onValueChange = { nb ->
                    onUpdateConfig { it.copy(textTintArgb = AndroidColor.rgb(r, g, nb.toInt().coerceIn(8, 255))) }
                }
            )
        }
    }
}

@Composable
private fun OptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) VoltLimeContainer else SlateSurfaceElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) VoltLime else HairlineStroke)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) VoltLime else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ArtworkInspectorSection(
    config: WatchFaceEditorConfig,
    onPickPhoto: () -> Unit,
    onSelectWallpaper: (String) -> Unit,
    onSelectGradient: (String) -> Unit,
    onUpdateConfig: ((WatchFaceEditorConfig) -> WatchFaceEditorConfig) -> Unit,
    onResetTransform: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(title = "AMOLED BACKDROPS") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                item {
                    val isPhotoSelected = config.sourceType == BackgroundSourceType.USER_PHOTO
                    Surface(
                        onClick = onPickPhoto,
                        modifier = Modifier.width(78.dp).height(104.dp).testTag("artwork_gallery_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SlateSurfaceElevated,
                        border = BorderStroke(if (isPhotoSelected) 2.dp else 1.dp, if (isPhotoSelected) VoltLime else HairlineStroke)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = stringResource(R.string.cd_pick_photo), tint = VoltLime, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("Gallery", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                items(WatchFaceAssets.bundledWallpapers, key = { it.id }) { wp ->
                    val selected = config.sourceType == BackgroundSourceType.BUNDLED_WALLPAPER && config.bundledWallpaperId == wp.id
                    Box(
                        modifier = Modifier
                            .width(78.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(if (selected) 2.dp else 1.dp, if (selected) VoltLime else HairlineStroke, RoundedCornerShape(14.dp))
                            .clickable { onSelectWallpaper(wp.id) }
                            .testTag("wallpaper_${wp.id}")
                    ) {
                        Image(painter = painterResource(wp.drawableRes), contentDescription = wp.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(vertical = 3.dp, horizontal = 4.dp)
                        ) {
                            Text(wp.name, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                items(WatchFaceAssets.gradientPresets, key = { it.id }) { grad ->
                    val selected = config.sourceType == BackgroundSourceType.STUDIO_GRADIENT && config.gradientPresetId == grad.id
                    Box(
                        modifier = Modifier
                            .width(78.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(grad.topColor), Color(grad.bottomColor))))
                            .border(if (selected) 2.dp else 1.dp, if (selected) VoltLime else HairlineStroke, RoundedCornerShape(14.dp))
                            .clickable { onSelectGradient(grad.id) }
                            .testTag("gradient_${grad.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(28.dp)
                                .border(1.5.dp, Color(grad.accentColor).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        )
                        Text(
                            text = grad.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp)
                        )
                    }
                }
            }
        }

        SectionCard(
            title = "IMAGE GRADING & FRAMING",
            trailingAction = {
                IconButton(onClick = onResetTransform, modifier = Modifier.testTag("reset_transform_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_reset_transform), tint = SignalCyan, modifier = Modifier.size(20.dp))
                }
            }
        ) {
            LabeledSlider(
                label = stringResource(R.string.label_scrim),
                valueText = "${(config.scrimStrength * 100).toInt()}%",
                value = config.scrimStrength,
                range = 0f..0.8f,
                onValueChange = { v -> onUpdateConfig { it.copy(scrimStrength = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_brightness),
                valueText = String.format("%+.0f%%", config.brightness * 100),
                value = config.brightness,
                range = -0.35f..0.35f,
                onValueChange = { v -> onUpdateConfig { it.copy(brightness = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_contrast),
                valueText = String.format("%.2fx", config.contrast),
                value = config.contrast,
                range = 0.6f..1.6f,
                onValueChange = { v -> onUpdateConfig { it.copy(contrast = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_saturation),
                valueText = String.format("%.0f%%", config.saturation * 100),
                value = config.saturation,
                range = 0f..1.8f,
                onValueChange = { v -> onUpdateConfig { it.copy(saturation = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.label_corner_radius),
                valueText = "${config.cornerRadiusPx.toInt()} px",
                value = config.cornerRadiusPx,
                range = 0f..64f,
                onValueChange = { v -> onUpdateConfig { it.copy(cornerRadiusPx = v) } }
            )
        }
    }
}

@Composable
private fun BinaryInspectorSection(
    studioState: StudioUiState,
    bleState: BleUiState,
    onImportTemplate: () -> Unit,
    onClearTemplate: () -> Unit,
    onCompileOnly: () -> Unit,
    onUpdateConfig: ((WatchFaceEditorConfig) -> WatchFaceEditorConfig) -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    val activeTpl = studioState.activeTemplate
    val compiled = studioState.lastCompiled
    val clipboard = LocalClipboardManager.current
    val geom = compiled?.takeIf { it.framedEnvelopeSize > 0 }?.let {
        ZhApricotTransport.TransferGeometry.calculate(bleState.effectiveMtu, it.framedEnvelopeSize)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(title = "BOOTLOOP PROTECTION · OSW-810 TEMPLATE") {
            if (activeTpl != null) {
                val ok = activeTpl.inspection.isValidOsw810Template
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(activeTpl.fileName, style = MaterialTheme.typography.titleSmall, color = if (ok) SuccessEmerald else FaultCoral)
                        Text(activeTpl.inspection.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(activeTpl.inspection.safetyReason, style = MaterialTheme.typography.bodySmall, color = if (ok) SuccessEmerald else FaultCoral)
                    }
                    IconButton(onClick = onClearTemplate, modifier = Modifier.testTag("clear_template_button")) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Clear imported template", tint = FaultCoral)
                    }
                }
            } else {
                Text(
                    text = "OSW-810 firmware checks only the BLE transport CRC before activating a dial. " +
                        "Import the official 181,635-byte template (custom_dial_o810_right_up_source.bin or custom_dial_o810_left_down_source.bin) to unlock safe flashing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onImportTemplate,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import custom_dial_o810_*_source.bin")
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("V2 Pixel / Container Profile (Fix Glitchy Watch Display)", style = MaterialTheme.typography.labelMedium, color = VoltLime)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(V2EncodingProfile.entries, key = { it.id }) { profile ->
                    OptionPill(
                        label = profile.label,
                        selected = studioState.config.v2EncodingProfile == profile,
                        onClick = { onUpdateConfig { it.copy(v2EncodingProfile = profile) } },
                        testTag = "v2_profile_${profile.id}"
                    )
                }
            }
            Text(
                text = studioState.config.v2EncodingProfile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ToggleRow(
                label = "Append 4-byte V2 CRC32 Trailer",
                checked = studioState.config.appendV2CrcTrailer,
                onCheckedChange = { c -> onUpdateConfig { it.copy(appendV2CrcTrailer = c) } }
            )
            ToggleRow(
                label = "Use Absolute Descriptor Offsets (+bArr3)",
                checked = studioState.config.useAbsoluteV2Offsets,
                onCheckedChange = { c -> onUpdateConfig { it.copy(useAbsoluteV2Offsets = c) } }
            )

            OutlinedTextField(
                value = studioState.config.customDialId,
                onValueChange = { id -> onUpdateConfig { it.copy(customDialId = id.trim()) } },
                label = { Text("Target Watchface Dial ID (SEWear id=83)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier.fillMaxWidth().testTag("dial_id_input")
            )
        }

        SectionCard(
            title = "COMPILED BINARY TELEMETRY",
            trailingAction = if (compiled?.diagnosticReport?.isNotEmpty() == true) {
                {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(compiled.diagnosticReport))
                            onCopiedNotice("Binary diagnostic report copied")
                        },
                        modifier = Modifier.testTag("copy_binary_diag_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy binary diagnostics", tint = SignalCyan, modifier = Modifier.size(18.dp))
                    }
                }
            } else null
        ) {
            if (compiled != null) {
                val safe = compiled.safetyLevel == UploadSafetyLevel.SAFE_VERIFIED_TEMPLATE
                TelemetryRow("Safety Check", if (safe) "VERIFIED SAFE" else "BLOCKED")
                if (safe && geom != null) {
                    TelemetryRow("Format", compiled.format.label)
                    TelemetryRow("Transfer Payload", "${compiled.rawBin.size} B (${compiled.rawBin.size / 1024} KB)")
                    if (compiled.targetFileSize != compiled.rawBin.size) {
                        TelemetryRow("Target Uncompressed", "${compiled.targetFileSize} B")
                    }
                    TelemetryRow("Thumb / BG Encoded", "${compiled.thumbEncodedBytes} B / ${compiled.bgEncodedBytes} B")
                    TelemetryRow("6f04 Framed Envelope", "${compiled.framedEnvelopeSize} B (+26B)")
                    TelemetryRow("Envelope IEEE CRC-32", compiled.envelopeCrc32Hex)
                    TelemetryRow("Transfer Plan @ MTU ${geom.mtu}", "${geom.totalPieces} pieces (${geom.bytesPerPiece}B each)")
                    if (compiled.diagnosticReport.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            color = SlateSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineStroke),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = compiled.diagnosticReport,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    Text(compiled.safetyNote, style = MaterialTheme.typography.bodySmall, color = TelemetryAmber)
                }
            } else {
                Text(
                    text = "Import an official template and tap Compile to inspect exact header hex, endianness, payload size, piece count, and CRC-32.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onCompileOnly,
                enabled = !studioState.isCompiling,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("compile_preview_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compile & Verify .bin")
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, HairlineStroke)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                trailingAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color = VoltLime,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accentColor)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = HairlineStroke
            )
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
