package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ble.BleConnectionStage
import com.example.ui.FontImportTarget
import com.example.ui.StudioViewModel
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.WatchScreen
import com.example.ui.theme.Es2StudioTheme
import com.example.ui.theme.FaultCoral
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.VoltLime
import com.example.ui.theme.VoltLimeContainer
import kotlinx.coroutines.launch

private enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO("studio", R.string.nav_studio, Icons.Filled.Brush, Icons.Outlined.Brush),
    WATCH("watch", R.string.nav_watch, Icons.Filled.Watch, Icons.Outlined.Watch),
    CONSOLE("console", R.string.nav_console, Icons.Filled.Terminal, Icons.Outlined.Terminal)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            Es2StudioTheme {
                Es2FaceStudioApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Es2FaceStudioApp(
    viewModel: StudioViewModel = viewModel()
) {
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val logs by viewModel.protocolLogs.collectAsStateWithLifecycle()

    var currentDest by rememberSaveable { mutableStateOf(AppDestination.STUDIO) }
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    // Return to Studio tab when pressing system back on secondary tabs
    BackHandler(enabled = currentDest != AppDestination.STUDIO) {
        currentDest = AppDestination.STUDIO
    }

    LaunchedEffect(studioState.snackbarMessage) {
        studioState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.selectPhotoUri(uri)
    }

    // SAF OpenDocument for importing official OSW-810 template .bin
    val importTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importTemplateUri(uri)
    }

    // SAF OpenDocument for importing ready-made watchface .bin for direct upload
    val importRawBinLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importRawBinForUpload(uri)
    }

    // SAF CreateDocument for exporting compiled .bin
    val exportBinLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) viewModel.exportCompiledBinToUri(uri)
    }

    // SAF OpenDocument for importing custom .ttf / .otf font files (separate for Numbers or Text)
    var pendingFontTarget by remember { mutableStateOf(FontImportTarget.NUMBERS) }
    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCustomFontUri(uri, pendingFontTarget)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBase,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Surface(
                                color = SlateSurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, HairlineStroke)
                            ) {
                                Text(
                                    text = "OSW-810 · v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VoltLime,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        val isReady = bleState.connectionStage == BleConnectionStage.READY
                        val pillColor = when (bleState.connectionStage) {
                            BleConnectionStage.READY -> SuccessEmerald
                            BleConnectionStage.ERROR -> FaultCoral
                            BleConnectionStage.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> SignalCyan
                        }
                        Surface(
                            onClick = { currentDest = AppDestination.WATCH },
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("top_ble_status_pill"),
                            shape = RoundedCornerShape(999.dp),
                            color = SlateSurfaceElevated,
                            border = BorderStroke(1.dp, pillColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(pillColor)
                                )
                                Icon(
                                    imageVector = if (isReady) Icons.Default.BluetoothConnected else Icons.Default.Bluetooth,
                                    contentDescription = stringResource(R.string.cd_bluetooth),
                                    tint = pillColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isReady) "MTU ${bleState.effectiveMtu}" else "Connect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pillColor
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianBase,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = VoltLime,
                                    selectedTextColor = VoltLime,
                                    indicatorColor = VoltLimeContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = SlateSurface
                    ) {
                        Spacer(Modifier.size(12.dp))
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = VoltLime,
                                    selectedTextColor = VoltLime,
                                    indicatorColor = VoltLimeContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentDest) {
                        AppDestination.STUDIO -> StudioScreen(
                            studioState = studioState,
                            bleState = bleState,
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onImportTemplate = {
                                importTemplateLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                            },
                            onClearTemplate = viewModel::clearActiveTemplate,
                            onImportCustomFont = { target ->
                                pendingFontTarget = target
                                importFontLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
                            },
                            onSelectBuiltInNumberFont = viewModel::selectBuiltInNumberFont,
                            onSelectBuiltInTextFont = viewModel::selectBuiltInTextFont,
                            onApplyImportedFont = viewModel::applyImportedFont,
                            onDeleteImportedFont = viewModel::deleteImportedFont,
                            onExportBin = {
                                val fileName = "osw810_${studioState.config.layoutPreset.id}.bin"
                                exportBinLauncher.launch(fileName)
                            },
                            onCompileOnly = { viewModel.compileCurrentWatchFace() },
                            onUploadToWatch = {
                                if (bleState.connectionStage == BleConnectionStage.READY) {
                                    viewModel.compileAndUploadToWatch {
                                        currentDest = AppDestination.WATCH
                                    }
                                } else {
                                    viewModel.compileCurrentWatchFace()
                                    currentDest = AppDestination.WATCH
                                }
                            },
                            onSelectWallpaper = viewModel::selectBundledWallpaper,
                            onSelectGradient = viewModel::selectStudioGradient,
                            onSelectLayout = viewModel::selectLayoutPreset,
                            onSelectElement = viewModel::selectElement,
                            onUpdateElementTransform = viewModel::updateSelectedElementTransform,
                            onNudgeElement = viewModel::nudgeSelectedElement,
                            onUpdateConfig = viewModel::updateConfig,
                            onTransform = viewModel::applyCanvasGesture,
                            onResetTransform = viewModel::resetTransform,
                            onCopiedNotice = { msg ->
                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )

                        AppDestination.WATCH -> WatchScreen(
                            bleState = bleState,
                            studioState = studioState,
                            onStartScan = viewModel::startBleScan,
                            onStopScan = viewModel::stopBleScan,
                            onConnect = viewModel::connectDevice,
                            onDisconnect = viewModel::disconnectDevice,
                            onShowAllChanged = viewModel::setShowAllBleDevices,
                            onCancelUpload = viewModel::cancelUpload,
                            onImportRawBin = {
                                importRawBinLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                            },
                            onUploadRawBin = viewModel::uploadImportedRawBin,
                            onRefreshWatchFaces = viewModel::refreshWatchFaces,
                            onApplyWatchFace = viewModel::applyWatchFace,
                            onDeleteWatchFace = viewModel::deleteWatchFace,
                            onStartRecovery = viewModel::startBootloopRecovery,
                            onStopRecovery = viewModel::stopBootloopRecovery
                        )

                        AppDestination.CONSOLE -> ConsoleScreen(
                            bleState = bleState,
                            logs = logs,
                            onInterPacketDelayChanged = viewModel::setInterPacketDelayMs,
                            onClearLogs = viewModel::clearLogs,
                            onExportTraceText = viewModel::exportTraceText,
                            onCopiedNotice = { msg ->
                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }
}
