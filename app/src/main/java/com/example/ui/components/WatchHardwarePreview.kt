package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.VoltLime
import com.example.ui.theme.VoltLimeContainer
import com.example.watchface.EditableElement
import com.example.watchface.WatchFaceMode

/**
 * Interactive sculpted hardware bezel preview for the oraimo Watch ES 2 (OSW-810, 410x502).
 * Users can pick any layer (Photo, Hours, Minutes, Date, Steps/Bat, Custom Text, Dial Center)
 * and drag or pinch-resize it independently right on the watch screen!
 */
@Composable
fun WatchHardwarePreview(
    previewBitmap: Bitmap?,
    accentTintArgb: Int,
    faceMode: WatchFaceMode,
    hasCustomText: Boolean,
    selectedElement: EditableElement,
    onSelectElement: (EditableElement) -> Unit,
    onTransform: (zoom: Float, panX: Float, panY: Float) -> Unit,
    modifier: Modifier = Modifier,
    watchHeight: Dp = 256.dp
) {
    val accentGlow = remember(accentTintArgb) { Color(accentTintArgb).copy(alpha = 0.22f) }
    val imageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }

    val availableLayers = remember(faceMode, hasCustomText) {
        buildList {
            add(EditableElement.PHOTO)
            if (faceMode != WatchFaceMode.ANALOG) {
                add(EditableElement.HOURS)
                add(EditableElement.MINUTES)
            }
            if (faceMode != WatchFaceMode.DIGITAL) {
                add(EditableElement.ANALOG_DIAL)
            }
            add(EditableElement.DATE)
            add(EditableElement.METRICS)
            if (hasCustomText) {
                add(EditableElement.CUSTOM_TEXT)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                modifier = Modifier
                    .width(watchHeight * 0.96f)
                    .height(watchHeight * 1.06f)
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentGlow, Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.minDimension * 0.62f
                    )
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(watchHeight * 0.44f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFF1F2633), Color(0xFF10141C)))
                            )
                    )

                    Box(
                        modifier = Modifier
                            .height(watchHeight)
                            .aspectRatio(410f / 502f)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(34.dp),
                                ambientColor = Color.Black,
                                spotColor = accentGlow
                            )
                            .clip(RoundedCornerShape(34.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF3A4454),
                                        Color(0xFF1A202C),
                                        Color(0xFF2B3444),
                                        Color(0xFF12161E)
                                    )
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF475569))
                                ),
                                shape = RoundedCornerShape(34.dp)
                            )
                            .padding(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (selectedElement != EditableElement.PHOTO) 1.5.dp else 1.dp,
                                    color = if (selectedElement != EditableElement.PHOTO) VoltLime.copy(alpha = 0.65f) else Color(0xFF0A0D12),
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .testTag("watch_preview_canvas")
                                .pointerInput(selectedElement) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        onTransform(zoom, pan.x * 1.4f, pan.y * 1.4f)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (imageBitmap != null) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = stringResource(R.string.cd_watch_preview),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "410 × 502",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(watchHeight * 0.44f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFF10141C), Color(0xFF1F2633)))
                            )
                    )
                }

                Column(
                    modifier = Modifier.padding(start = 1.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF475569),
                                        Color(0xFF1E293B),
                                        VoltLime.copy(alpha = 0.6f),
                                        Color(0xFF1E293B),
                                        Color(0xFF334155)
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(Color(0xFF283244))
                    )
                }
            }
        }

        // Independent Layer Picker Strip (drag & pinch whichever layer is selected!)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "ACTIVE LAYER: ${selectedElement.label.uppercase()} · DRAG OR PINCH ON WATCH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                items(availableLayers, key = { it.id }) { layer ->
                    val selected = layer == selectedElement
                    Surface(
                        onClick = { onSelectElement(layer) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("layer_${layer.id}"),
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) VoltLimeContainer else SlateSurface,
                        border = BorderStroke(1.dp, if (selected) VoltLime else HairlineStroke)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = layer.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) VoltLime else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
