package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.PillScale
import com.example.model.PillStyleConfig
import com.example.model.TonePreset
import com.example.model.TriggerMode
import kotlin.math.roundToInt

@Composable
fun PillStudioScreen(
    pillStyle: PillStyleConfig,
    activeTone: TonePreset,
    onUpdateStyle: ((PillStyleConfig) -> PillStyleConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Interactive Gboard + Floating Pill Live Preview
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Live Above-Gboard Preview",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(22.dp),
                            ),
                    ) {
                        val canvasW = constraints.maxWidth
                        val canvasH = constraints.maxHeight

                        // Simulated Message Composer Line
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(14.dp)
                                .fillMaxWidth(),
                        ) {
                            Text(
                                text = "Message input field (Gboard active below)…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }

                        // Stylized Gboard Silhouette Dock at bottom
                        Surface(
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(72.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Gboard Keyboard Area",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                )
                            }
                        }

                        // Live Styled Floating Pill Preview
                        val approxPillPxW = (176 * pillStyle.scale.scaleFactor * 2.5f).roundToInt()
                        val maxX = (canvasW - approxPillPxW).coerceAtLeast(16)
                        val offsetX = (maxX * pillStyle.normalizedX).roundToInt().coerceIn(8, maxX)
                        val offsetY = ((canvasH - 130).coerceAtLeast(24) * pillStyle.normalizedY).roundToInt().coerceIn(12, canvasH - 96)

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 8.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .offset { IntOffset(offsetX, offsetY) }
                                .alpha(pillStyle.restingOpacity)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                    RoundedCornerShape(999.dp),
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height((44 * pillStyle.scale.scaleFactor).dp)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size((32 * pillStyle.scale.scaleFactor).dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (pillStyle.showToneChipOnPill) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            text = activeTone.shortBadge,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pill Controls Card
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Pill Size
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pill Size", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillScale.entries.forEach { scale ->
                                FilterChip(
                                    selected = pillStyle.scale == scale,
                                    onClick = { onUpdateStyle { it.copy(scale = scale) } },
                                    label = { Text(scale.label) },
                                    modifier = Modifier.testTag("pill_scale_${scale.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    // Trigger Mode (Tap vs Hold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Recording Trigger", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TriggerMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = pillStyle.triggerMode == mode,
                                    onClick = { onUpdateStyle { it.copy(triggerMode = mode) } },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("pill_trigger_${mode.name.lowercase()}"),
                                )
                            }
                        }
                        Text(
                            text = pillStyle.triggerMode.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Resting Opacity Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Idle Opacity", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${(pillStyle.restingOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = pillStyle.restingOpacity,
                            onValueChange = { value -> onUpdateStyle { it.copy(restingOpacity = value) } },
                            valueRange = 0.45f..1.0f,
                            modifier = Modifier.testTag("pill_opacity_slider"),
                        )
                    }

                    // Default Vertical Dock Above Gboard
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Vertical Position Above Gboard", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${(pillStyle.normalizedY * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = pillStyle.normalizedY,
                            onValueChange = { value -> onUpdateStyle { it.copy(normalizedY = value) } },
                            valueRange = 0.12f..0.85f,
                            modifier = Modifier.testTag("pill_vertical_slider"),
                        )
                    }

                    // Switches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Snap to Screen Edges", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Magnetically tucks pill to left or right edge after dragging",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = pillStyle.snapToEdge,
                            onCheckedChange = { checked -> onUpdateStyle { it.copy(snapToEdge = checked) } },
                            modifier = Modifier.testTag("pill_snap_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Show Tone Badge on Pill", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Tap the badge right above Gboard to cycle Casual/Work/Code",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = pillStyle.showToneChipOnPill,
                            onCheckedChange = { checked -> onUpdateStyle { it.copy(showToneChipOnPill = checked) } },
                            modifier = Modifier.testTag("pill_tone_visibility_switch"),
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateStyle { PillStyleConfig() }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reset_pill_position_button"),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset Default Gboard Position")
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
