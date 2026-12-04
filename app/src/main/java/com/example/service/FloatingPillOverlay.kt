package com.example.service

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DictationPhase
import com.example.model.ModelCategory
import com.example.model.TriggerMode
import com.example.session.FlowSessionCoordinator
import com.example.ui.theme.FlowMicTheme
import com.example.ui.theme.LocalFlowSemanticColors

/**
 * Interactive floating pill overlay rendered over Gboard via WindowManager.
 * Supports full-screen dragging, live reactive audio waveform, Tap-or-Hold recording,
 * quick tone cycling, and an expandable mini-drawer for models, Read Aloud, Fact-Check, and Deep Refine.
 */
@Composable
fun FloatingPillOverlayRoot(
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onOpenStudio: () -> Unit,
    onStopService: () -> Unit,
) {
    FlowMicTheme {
        val phase by FlowSessionCoordinator.phase.collectAsState()
        val settings by FlowSessionCoordinator.settings.collectAsState()
        val draft by FlowSessionCoordinator.draft.collectAsState()
        val waveform by FlowSessionCoordinator.waveformBars.collectAsState()
        val models by FlowSessionCoordinator.availableModels.collectAsState()
        val isSpeaking by FlowSessionCoordinator.isSpeaking.collectAsState()

        var drawerExpanded by remember { mutableStateOf(false) }

        val semantic = LocalFlowSemanticColors.current
        val style = settings.pillStyle
        val isListening = phase is DictationPhase.Listening
        val isBusy = phase is DictationPhase.Transcribing ||
            phase is DictationPhase.Polishing ||
            phase is DictationPhase.FactChecking ||
            phase is DictationPhase.DeepRefining

        val activeAlpha = if (isListening || isBusy || drawerExpanded) 1f else style.restingOpacity
        val pillHeight = (48 * style.scale.scaleFactor).dp
        val micSize = (36 * style.scale.scaleFactor).dp

        Column(
            modifier = Modifier
                .alpha(activeAlpha)
                .widthIn(min = 160.dp, max = 310.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Main Floating Pill Capsule
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .border(
                        width = if (isListening) 1.5.dp else 1.dp,
                        color = if (isListening) {
                            semantic.liveRecording.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        },
                        shape = RoundedCornerShape(999.dp),
                    )
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd,
                        ) { change, dragAmount ->
                            change.consume()
                            onDragDelta(dragAmount.x, dragAmount.y)
                        }
                    }
                    .testTag("floating_pill_capsule"),
            ) {
                Row(
                    modifier = Modifier
                        .height(pillHeight)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Drag Grip Indicator
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag floating pill",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp),
                    )

                    when {
                        isListening -> {
                            val elapsedSec = ((phase as DictationPhase.Listening).elapsedMs / 1000L)
                            // Cancel Button
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { FlowSessionCoordinator.cancelListening() }
                                    .testTag("pill_cancel_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel dictation",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            // Live Amplitude Waveform
                            LiveWaveformStrip(
                                bars = waveform,
                                barColor = semantic.liveRecording,
                                modifier = Modifier
                                    .width(86.dp)
                                    .height(24.dp),
                            )

                            Text(
                                text = String.format("%d:%02d", elapsedSec / 60, elapsedSec % 60),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            // Done / Insert Button
                            Box(
                                modifier = Modifier
                                    .size(micSize)
                                    .clip(CircleShape)
                                    .background(semantic.liveRecording)
                                    .clickable { FlowSessionCoordinator.stopListeningAndProcess() }
                                    .testTag("pill_done_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Finish and insert text",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        isBusy -> {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val label = when (phase) {
                                is DictationPhase.Transcribing -> "Whisper…"
                                is DictationPhase.Polishing -> "Polishing…"
                                is DictationPhase.FactChecking -> "Checking…"
                                is DictationPhase.DeepRefining -> "Thinking…"
                                else -> "Working…"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }

                        else -> {
                            // Primary Mic Button (Supports both Tap-to-Toggle & Hold-to-Talk)
                            val micModifier = if (style.triggerMode == TriggerMode.HOLD_TO_TALK) {
                                Modifier.pointerInput(style.triggerMode) {
                                    detectTapGestures(
                                        onPress = {
                                            FlowSessionCoordinator.startListening(insertIntoExternalApp = true)
                                            tryAwaitRelease()
                                            FlowSessionCoordinator.stopListeningAndProcess()
                                        },
                                    )
                                }
                            } else {
                                Modifier.clickable {
                                    FlowSessionCoordinator.startListening(insertIntoExternalApp = true)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(micSize)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .then(micModifier)
                                    .testTag("pill_mic_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "Start voice dictation",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            // Active Tone Quick Cycle Chip
                            if (style.showToneChipOnPill) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { FlowSessionCoordinator.cycleTonePreset() }
                                        .testTag("pill_tone_chip"),
                                ) {
                                    Text(
                                        text = settings.tonePreset.shortBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }

                            // Quick Speak / Stop Button when ephemeral draft exists
                            if (draft.hasContent) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSpeaking) semantic.liveRecording.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            if (isSpeaking) FlowSessionCoordinator.stopSpeaking()
                                            else FlowSessionCoordinator.readAloud()
                                        }
                                        .testTag("pill_read_aloud_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = if (isSpeaking) "Stop playback" else "Read aloud",
                                        tint = if (isSpeaking) semantic.liveRecording else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            // Quick Drawer Toggle
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (drawerExpanded) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .clickable { drawerExpanded = !drawerExpanded }
                                    .testTag("pill_drawer_toggle"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Toggle quick controls",
                                    tint = if (drawerExpanded) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Inline Error Chip on Pill
            if (phase is DictationPhase.Error) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shadowElevation = 4.dp,
                    modifier = Modifier.clickable { FlowSessionCoordinator.clearError() },
                ) {
                    Text(
                        text = (phase as DictationPhase.Error).message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Expandable Mini-Drawer for On-the-Fly Model, Fact-Check, Deep Refine, & Insert Controls
            AnimatedVisibility(
                visible = drawerExpanded && !isListening,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 10.dp,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(22.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "FlowMic Quick Deck",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = settings.selectedSttModel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MiniIconAction(
                                    icon = Icons.Rounded.OpenInNew,
                                    contentDescription = "Open FlowMic Studio",
                                    onClick = {
                                        drawerExpanded = false
                                        onOpenStudio()
                                    },
                                )
                                MiniIconAction(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Close floating pill",
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = onStopService,
                                )
                            }
                        }

                        // Active Ephemeral Transcript Snippet
                        if (draft.hasContent) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = draft.activeText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    draft.factCheckResult?.notice?.let { notice ->
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = notice,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                    draft.deepRefineResult?.notice?.let { notice ->
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = notice,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Whisper Model Switcher (cycle through account STT models)
                        val sttModels = models.filter { it.category == ModelCategory.WHISPER_STT }
                        if (sttModels.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                sttModels.take(2).forEach { model ->
                                    val selected = model.id == settings.selectedSttModel
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { FlowSessionCoordinator.selectSttModel(model.id) },
                                    ) {
                                        Text(
                                            text = model.id.removePrefix("whisper-"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        // Action Row: Insert / Copy / Fact-Check / Deep Refine
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PillDrawerButton(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Insert",
                                enabled = draft.hasContent,
                                modifier = Modifier.weight(1f),
                                onClick = { FlowSessionCoordinator.insertActiveDraftIntoApp() },
                            )
                            PillDrawerButton(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Copy",
                                enabled = draft.hasContent,
                                modifier = Modifier.weight(1f),
                                onClick = { FlowSessionCoordinator.copyActiveDraftToClipboard() },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PillDrawerButton(
                                icon = Icons.Rounded.Search,
                                label = "Fact-Check",
                                enabled = draft.hasContent,
                                modifier = Modifier.weight(1f),
                                onClick = { FlowSessionCoordinator.runFactCheckOnActiveDraft() },
                            )
                            PillDrawerButton(
                                icon = Icons.Rounded.Psychology,
                                label = "Deep Refine",
                                enabled = draft.hasContent,
                                modifier = Modifier.weight(1f),
                                onClick = { FlowSessionCoordinator.runDeepRefineOnActiveDraft() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiveWaveformStrip(
    bars: List<Float>,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (bars.isEmpty()) return@Canvas
        val count = bars.size
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val centerY = size.height / 2f

        bars.forEachIndexed { idx, level ->
            val clamped = level.coerceIn(0.12f, 1.0f)
            val barHeight = (size.height * clamped).coerceAtLeast(4.dp.toPx())
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = barColor.copy(alpha = 0.45f + 0.55f * clamped),
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun MiniIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun PillDrawerButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
