package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ble.BleUiState
import com.example.ble.LogDirection
import com.example.ble.ProtocolLogEntry
import com.example.ui.theme.FaultCoral
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TelemetryAmber
import com.example.ui.theme.VoltLime

@Composable
fun ConsoleScreen(
    bleState: BleUiState,
    logs: List<ProtocolLogEntry>,
    onInterPacketDelayChanged: (Long) -> Unit,
    onClearLogs: () -> Unit,
    onExportTraceText: () -> String,
    onCopiedNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("ALL") }
    val filters = listOf("ALL", "6f01", "6f02", "6f04", "ERR")

    val filteredLogs = remember(logs, filter) {
        when (filter) {
            "ALL" -> logs
            "ERR" -> logs.filter { it.direction == LogDirection.ERR }
            else -> logs.filter { it.channel.equals(filter, ignoreCase = true) }
        }.asReversed()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Transport Tuning & Protocol Spec Card
            SectionCard(
                title = "ZH APRICOT TRANSPORT · V2.2.2",
                trailingAction = {
                    Row {
                        IconButton(
                            onClick = {
                                val text = onExportTraceText()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("OSW-810 BLE Trace", text))
                                onCopiedNotice("Copied ${logs.size} protocol entries to clipboard")
                            },
                            modifier = Modifier.testTag("copy_trace_button")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_trace),
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_trace_button")
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = stringResource(R.string.cd_clear_trace),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            ) {
                TelemetryRow("Primary Service", "16186f00-…-00807f9b34fb")
                TelemetryRow("Notify Set", "6f01 · 6f02 · 6f03 · 6f04 · 6f05")
                TelemetryRow("Active ATT MTU", "${bleState.effectiveMtu} B (raw ${bleState.rawMtu})")

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.label_inter_packet_delay),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "${bleState.interPacketDelayMs} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = VoltLime
                    )
                }
                Slider(
                    value = bleState.interPacketDelayMs.toFloat(),
                    onValueChange = { onInterPacketDelayChanged(it.toLong()) },
                    valueRange = 0f..15f,
                    steps = 14,
                    colors = SliderDefaults.colors(
                        thumbColor = VoltLime,
                        activeTrackColor = VoltLime,
                        inactiveTrackColor = HairlineStroke
                    ),
                    modifier = Modifier.testTag("inter_packet_delay_slider")
                )
            }

            // Channel Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filters) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("console_filter_$f")
                    )
                }
            }

            // Live Protocol Hex Log Stream
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = SlateSurface,
                border = BorderStroke(1.dp, HairlineStroke)
            ) {
                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.console_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { entry ->
                            LogEntryCard(entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: ProtocolLogEntry) {
    val badgeColor = when (entry.direction) {
        LogDirection.TX -> VoltLime
        LogDirection.RX -> SignalCyan
        LogDirection.SYS -> TelemetryAmber
        LogDirection.ERR -> FaultCoral
    }

    Surface(
        color = SlateSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineStroke)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${entry.direction.name} ${entry.channel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = entry.timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (entry.hex.isNotEmpty()) {
                Text(
                    text = entry.hex,
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalCyan.copy(alpha = 0.9f)
                )
            }
        }
    }
}
