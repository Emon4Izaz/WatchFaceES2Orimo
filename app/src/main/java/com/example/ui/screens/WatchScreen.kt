package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ble.BleConnectionStage
import com.example.ble.BleUiState
import com.example.ble.ScannedBleDevice
import com.example.ble.UploadPhase
import com.example.ble.UploadProgressState
import com.example.protocol.ZhApricotTransport
import com.example.ui.StudioUiState
import com.example.ui.theme.FaultCoral
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.VoltLime
import java.util.Locale

@Composable
fun WatchScreen(
    bleState: BleUiState,
    studioState: StudioUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (ScannedBleDevice) -> Unit,
    onDisconnect: () -> Unit,
    onShowAllChanged: (Boolean) -> Unit,
    onCancelUpload: () -> Unit,
    onImportRawBin: () -> Unit,
    onUploadRawBin: (String) -> Unit,
    onRefreshWatchFaces: () -> Unit,
    onApplyWatchFace: (String) -> Unit,
    onDeleteWatchFace: (String) -> Unit,
    onStartRecovery: () -> Unit,
    onStopRecovery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    var permissionsGranted by remember {
        mutableStateOf(
            requiredPermissions.all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = requiredPermissions.all { result[it] == true }
        if (permissionsGranted) onStartScan()
    }

    var rawDialId by rememberSaveable { mutableStateOf(ZhApricotTransport.DIAL_ID_TOP_RIGHT) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Runtime BLE permission card if not yet granted
            if (!permissionsGranted) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, TelemetryAmber.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Bluetooth Access Needed",
                            style = MaterialTheme.typography.titleMedium,
                            color = TelemetryAmber
                        )
                        Text(
                            text = stringResource(R.string.ble_permission_rationale),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = { permissionLauncher.launch(requiredPermissions) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_ble_permissions_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_grant_ble_permissions))
                        }
                    }
                }
            }

            // Connection & Handshake Pipeline Hero Card
            ConnectionHeroCard(
                bleState = bleState,
                onDisconnect = onDisconnect
            )

            // Emergency Bootloop Recovery Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (bleState.recoveryModeActive) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        SlateSurface
                    }
                ),
                border = BorderStroke(1.dp, FaultCoral.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Healing,
                            contentDescription = null,
                            tint = FaultCoral,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "EMERGENCY BOOTLOOP RECOVERY",
                            style = MaterialTheme.typography.labelMedium,
                            color = FaultCoral
                        )
                    }
                    Text(
                        text = bleState.recoveryStatus
                            ?: "Stuck in a bootloop? Arm recovery, place the OSW-810 on its charger or hold the crown 12–15s. The instant BLE advertises, this switches the watch back to a stock dial (id=81) and deletes the bad custom dial (id=82).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            if (!permissionsGranted) {
                                permissionLauncher.launch(requiredPermissions)
                            } else if (bleState.recoveryModeActive) {
                                onStopRecovery()
                            } else {
                                onStartRecovery()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("bootloop_recovery_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bleState.recoveryModeActive) SlateSurfaceElevated else FaultCoral,
                            contentColor = if (bleState.recoveryModeActive) FaultCoral else Color.Black
                        )
                    ) {
                        if (bleState.recoveryModeActive) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = FaultCoral
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Stop Bootloop Recovery Scan")
                        } else {
                            Icon(Icons.Default.Healing, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Auto-Recover Bootlooping ES 2")
                        }
                    }
                }
            }

            // Active Upload Progress Card
            AnimatedVisibility(visible = bleState.uploadProgress.phase != UploadPhase.IDLE) {
                UploadProgressCard(
                    progress = bleState.uploadProgress,
                    effectiveMtu = bleState.effectiveMtu,
                    onCancel = onCancelUpload
                )
            }

            // Scanner Section (shown when not yet ready, or collapsed/accessible)
            if (bleState.connectionStage != BleConnectionStage.READY) {
                SectionCard(
                    title = "BLE SCANNER · 16186f00",
                    trailingAction = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "All",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = bleState.showAllDevices,
                                onCheckedChange = onShowAllChanged,
                                modifier = Modifier.testTag("show_all_ble_switch")
                            )
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!permissionsGranted) {
                                    permissionLauncher.launch(requiredPermissions)
                                } else if (bleState.isScanning) {
                                    onStopScan()
                                } else {
                                    onStartScan()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("scan_ble_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (bleState.isScanning) MaterialTheme.colorScheme.secondaryContainer else VoltLime,
                                contentColor = if (bleState.isScanning) SignalCyan else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (bleState.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = SignalCyan
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_stop_scan))
                            } else {
                                Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_scan_ble))
                            }
                        }
                    }

                    if (bleState.scannedDevices.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ble_no_devices_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bleState.scannedDevices.forEach { dev ->
                                DeviceResultRow(
                                    device = dev,
                                    onConnect = { onConnect(dev) }
                                )
                            }
                        }
                    }
                }
            }

            // Installed Watch Faces Manager (GET_WATCH_FACE_LIST 80 / SET 81 / REMOVE 82)
            if (bleState.connectionStage == BleConnectionStage.READY) {
                SectionCard(
                    title = "INSTALLED ON OSW-810 (${bleState.installedWatchFaces.size})",
                    trailingAction = {
                        IconButton(
                            onClick = onRefreshWatchFaces,
                            modifier = Modifier.testTag("refresh_watch_faces_button")
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_refresh_faces),
                                tint = SignalCyan
                            )
                        }
                    }
                ) {
                    if (bleState.isLoadingWatchFaces) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Querying SEWear id=80…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (bleState.installedWatchFaces.isEmpty()) {
                        Text(
                            text = "Tap refresh to query watch faces stored on your oraimo Watch ES 2.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            bleState.installedWatchFaces.forEach { item ->
                                Surface(
                                    color = SlateSurfaceElevated,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (item.isCurrent) VoltLime.copy(alpha = 0.6f) else HairlineStroke
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.id,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (item.isCurrent) VoltLime else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append(if (item.isCurrent) "Active on watch" else "Stored")
                                                    if (item.isRemove == true) append(" · Removable")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (!item.isCurrent) {
                                                IconButton(
                                                    onClick = { onApplyWatchFace(item.id) },
                                                    modifier = Modifier.testTag("apply_face_${item.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.PlayArrow,
                                                        contentDescription = stringResource(R.string.cd_apply_face),
                                                        tint = VoltLime
                                                    )
                                                }
                                            }
                                            if (item.isRemove == true) {
                                                IconButton(
                                                    onClick = { onDeleteWatchFace(item.id) },
                                                    modifier = Modifier.testTag("delete_face_${item.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = stringResource(R.string.cd_delete_face),
                                                        tint = FaultCoral
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Direct Raw .bin Uploader Card
            SectionCard(title = "DIRECT .BIN FILE UPLOADER (6f04)") {
                Text(
                    text = "Already have a compiled OSW-810 .bin watch face? Import it here to inspect its header and stream directly over 6f04.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onImportRawBin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("import_raw_bin_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(studioState.importedRawBinName ?: stringResource(R.string.action_import_raw_bin))
                }

                studioState.importedRawBinInspection?.let { insp ->
                    Surface(
                        color = SlateSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineStroke)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(insp.format.label, style = MaterialTheme.typography.titleSmall, color = SignalCyan)
                            Text(insp.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    OutlinedTextField(
                        value = rawDialId,
                        onValueChange = { rawDialId = it.trim() },
                        label = { Text("Dial ID for SEWear PREPARE (id=83)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FilledTonalButton(
                        onClick = { onUploadRawBin(rawDialId) },
                        enabled = bleState.connectionStage == BleConnectionStage.READY &&
                            bleState.uploadProgress.phase != UploadPhase.UPLOADING,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("upload_raw_bin_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_upload_raw_bin))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConnectionHeroCard(
    bleState: BleUiState,
    onDisconnect: () -> Unit
) {
    val stageColor = when (bleState.connectionStage) {
        BleConnectionStage.READY -> SuccessEmerald
        BleConnectionStage.ERROR -> FaultCoral
        BleConnectionStage.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> SignalCyan
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, stageColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(stageColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (bleState.connectionStage == BleConnectionStage.READY) {
                                Icons.Default.BluetoothConnected
                            } else {
                                Icons.Default.Watch
                            },
                            contentDescription = stringResource(R.string.cd_bluetooth),
                            tint = stageColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            text = bleState.connectedName ?: "oraimo Watch ES 2 (OSW-810)",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = bleState.connectedAddress ?: "ZH Apricot · Service 16186f00",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (bleState.connectionStage != BleConnectionStage.DISCONNECTED) {
                    IconButton(
                        onClick = onDisconnect,
                        modifier = Modifier.testTag("disconnect_ble_button")
                    ) {
                        Icon(
                            Icons.Default.LinkOff,
                            contentDescription = stringResource(R.string.action_disconnect),
                            tint = FaultCoral
                        )
                    }
                }
            }

            // 5-Step ZH Apricot Handshake Stepper
            val steps = listOf(
                "GATT" to (bleState.connectionStage.ordinal >= BleConnectionStage.DISCOVERING_SERVICES.ordinal && bleState.connectionStage != BleConnectionStage.ERROR),
                "6f00" to (bleState.connectionStage.ordinal >= BleConnectionStage.SUBSCRIBING_NOTIFICATIONS.ordinal && bleState.connectionStage != BleConnectionStage.ERROR),
                "6f01–05 (${bleState.subscribedCount}/5)" to (bleState.subscribedCount >= 5),
                "MTU ${bleState.effectiveMtu}" to (bleState.connectionStage == BleConnectionStage.READY)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                steps.forEach { (label, done) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = if (done) SuccessEmerald.copy(alpha = 0.14f) else SlateSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (done) SuccessEmerald.copy(alpha = 0.5f) else HairlineStroke
                        )
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (done) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            bleState.lastError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = FaultCoral, modifier = Modifier.size(18.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = FaultCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadProgressCard(
    progress: UploadProgressState,
    effectiveMtu: Int,
    onCancel: () -> Unit
) {
    val accent = when (progress.phase) {
        UploadPhase.INSTALLED_SUCCESS -> SuccessEmerald
        UploadPhase.FAILED -> FaultCoral
        UploadPhase.VERIFYING_ON_WATCH -> SignalCyan
        else -> VoltLime
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("upload_progress_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceElevated),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (progress.phase) {
                            UploadPhase.INSTALLED_SUCCESS -> Icons.Default.CheckCircle
                            UploadPhase.FAILED -> Icons.Default.ErrorOutline
                            else -> Icons.Default.Upload
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = when (progress.phase) {
                            UploadPhase.PREPARING -> "Preparing (SEWear id=83)…"
                            UploadPhase.UPLOADING -> "Uploading on 6f04 (${(progress.fraction * 100).toInt()}%)"
                            UploadPhase.VERIFYING_ON_WATCH -> "Verifying CRC on Watch…"
                            UploadPhase.INSTALLED_SUCCESS -> "Installed & Applied!"
                            UploadPhase.FAILED -> "Upload Failed"
                            UploadPhase.IDLE -> ""
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = accent
                    )
                }

                if (progress.phase == UploadPhase.UPLOADING || progress.phase == UploadPhase.PREPARING) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_upload_button")
                    ) {
                        Icon(
                            Icons.Default.Cancel,
                            contentDescription = stringResource(R.string.action_cancel_upload),
                            tint = FaultCoral
                        )
                    }
                }
            }

            if (progress.phase == UploadPhase.UPLOADING) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = VoltLime,
                    trackColor = HairlineStroke
                )
            } else if (progress.phase == UploadPhase.PREPARING || progress.phase == UploadPhase.VERIFYING_ON_WATCH) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = SignalCyan,
                    trackColor = HairlineStroke
                )
            }

            Text(
                text = progress.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Piece ${progress.currentPiece}/${progress.totalPieces}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "MTU $effectiveMtu · NACKs: ${progress.retransmits}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (progress.speedKbps > 0f) {
                    Text(
                        text = String.format(Locale.US, "%.1f KB/s", progress.speedKbps),
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceResultRow(
    device: ScannedBleDevice,
    onConnect: () -> Unit
) {
    Surface(
        onClick = onConnect,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_device_${device.address}"),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (device.isLikelyOsw810) VoltLime.copy(alpha = 0.55f) else HairlineStroke
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (device.isLikelyOsw810) VoltLime else SignalCyan)
                    )
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = buildString {
                        append(device.address)
                        if (device.advertisesZhApricot) append(" · 16186f00")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${device.rssi} dBm",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (device.rssi > -70) SuccessEmerald else TelemetryAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
