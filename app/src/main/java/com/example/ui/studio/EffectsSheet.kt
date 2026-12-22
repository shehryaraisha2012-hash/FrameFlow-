package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppliedEffect
import com.example.data.EffectType
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectsSheet(
    effects: List<AppliedEffect>,
    frameCount: Int,
    onDismiss: () -> Unit,
    onAddEffect: (EffectType) -> Unit,
    onToggleEffect: (String) -> Unit,
    onUpdateEffect: (AppliedEffect) -> Unit,
    onDeleteEffect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxFrameIdx = (frameCount - 1).coerceAtLeast(0)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Scene & Layer Effects", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Non-destructive procedural effects evaluated live per frame",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text("Add Effect", style = MaterialTheme.typography.labelLarge, color = StudioCyan)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EffectType.entries) { fxType ->
                    FilterChip(
                        selected = false,
                        onClick = { onAddEffect(fxType) },
                        label = { Text("+ ${fxType.label}") },
                        modifier = Modifier.testTag("fx_add_${fxType.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (effects.isEmpty()) {
                    item {
                        Text(
                            "No effects applied yet. Tap any effect chip above to add Fade In, Impact Shake, Motion Trail, Spin, and more.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(effects, key = { it.id }) { fx ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fx.type.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Frames ${fx.startFrame + 1}–${fx.endFrame + 1} • ${fx.type.description}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(checked = fx.enabled, onCheckedChange = { onToggleEffect(fx.id) })
                                    IconButton(onClick = { onDeleteEffect(fx.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove effect", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Intensity", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                                    Slider(
                                        value = fx.intensity,
                                        onValueChange = { onUpdateEffect(fx.copy(intensity = it)) },
                                        valueRange = 0.05f..1f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (fx.type == EffectType.OPACITY || fx.type == EffectType.FADE_IN || fx.type == EffectType.FADE_OUT) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Opacity", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                                        Slider(
                                            value = fx.opacity,
                                            onValueChange = { onUpdateEffect(fx.copy(opacity = it)) },
                                            valueRange = 0.05f..1f,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (maxFrameIdx > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("End F${fx.endFrame + 1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                                        Slider(
                                            value = fx.endFrame.toFloat().coerceIn(0f, maxFrameIdx.toFloat()),
                                            onValueChange = {
                                                val end = it.toInt().coerceIn(fx.startFrame.coerceAtMost(maxFrameIdx), maxFrameIdx)
                                                onUpdateEffect(fx.copy(endFrame = end))
                                            },
                                            valueRange = 0f..maxFrameIdx.toFloat(),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
