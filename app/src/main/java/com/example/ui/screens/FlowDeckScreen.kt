package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DictationPhase
import com.example.model.EphemeralDraft
import com.example.model.FlowSettings
import com.example.model.TonePreset
import com.example.service.LiveWaveformStrip
import com.example.ui.PermissionReadiness
import com.example.ui.theme.LocalFlowSemanticColors

@Composable
fun FlowDeckScreen(
    settings: FlowSettings,
    phase: DictationPhase,
    draft: EphemeralDraft,
    waveformBars: List<Float>,
    isPillRunning: Boolean,
    isSpeaking: Boolean,
    permissions: PermissionReadiness,
    onToggleFloatingPill: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectTone: (TonePreset) -> Unit,
    onStartSandboxDictation: () -> Unit,
    onStopSandboxDictation: () -> Unit,
    onCancelDictation: () -> Unit,
    onUpdateDraftText: (String) -> Unit,
    onCopyDraft: () -> Unit,
    onReadAloud: () -> Unit,
    onStopSpeaking: () -> Unit,
    onFactCheck: () -> Unit,
    onDeepRefine: () -> Unit,
    onWipeDraft: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = LocalFlowSemanticColors.current
    var showRawComparison by remember { mutableStateOf(false) }

    val isListening = phase is DictationPhase.Listening
    val isBusy = phase is DictationPhase.Transcribing ||
        phase is DictationPhase.Polishing ||
        phase is DictationPhase.FactChecking ||
        phase is DictationPhase.DeepRefining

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
            // 1. Floating Pill Control Hero Card
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPillRunning) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPillRunning) semantic.verifiedBadge.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = if (isPillRunning) "ACTIVE OVER GBOARD" else "BACKGROUND READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPillRunning) semantic.verifiedBadge
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isPillRunning) "Floating Pill is Live" else "Launch Floating Pill",
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (isPillRunning) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (isPillRunning) {
                                    "Minimize FlowMic and open any app—drag the pill anywhere above Gboard and tap to speak."
                                } else {
                                    "Runs ultra-lightweight in the background even when this screen is closed."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPillRunning) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onToggleFloatingPill,
                            colors = if (isPillRunning) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("toggle_floating_pill_button"),
                        ) {
                            Icon(
                                imageVector = if (isPillRunning) Icons.Rounded.Stop else Icons.Rounded.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPillRunning) "Stop Floating Pill" else "Turn On Floating Pill",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    // Active Model Quick Readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("Whisper STT", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = settings.selectedSttModel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("Polish LLM", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (settings.smartPolishEnabled) settings.selectedPolishModel else "Off (Raw)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // 2. System Readiness Checklist (Microphone, Draw Over Apps, Auto-Insert Accessibility)
            if (!permissions.hasMicrophone || !permissions.hasOverlay || !permissions.hasAccessibility || !permissions.hasNotifications) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Background Readiness",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        PermissionRow(
                            icon = Icons.Rounded.Mic,
                            title = "Microphone Capture",
                            subtitle = "Required for live voice dictation",
                            granted = permissions.hasMicrophone,
                            actionLabel = "Allow",
                            testTag = "grant_mic_button",
                            onClick = onRequestMicPermission,
                        )
                        PermissionRow(
                            icon = Icons.Rounded.Layers,
                            title = "Draw Over Other Apps",
                            subtitle = "Lets the pill float smoothly above Gboard",
                            granted = permissions.hasOverlay,
                            actionLabel = "Enable",
                            testTag = "grant_overlay_button",
                            onClick = onRequestOverlayPermission,
                        )
                        PermissionRow(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Auto-Insert Bridge (Optional)",
                            subtitle = "Types straight into Gboard fields (clipboard fallback if off)",
                            granted = permissions.hasAccessibility,
                            actionLabel = "Setup",
                            testTag = "grant_accessibility_button",
                            onClick = onOpenAccessibilitySettings,
                        )
                        if (!permissions.hasNotifications) {
                            PermissionRow(
                                icon = Icons.Rounded.NotificationsActive,
                                title = "Background Status Notification",
                                subtitle = "Shows quick Stop/Open controls while pill runs",
                                granted = false,
                                actionLabel = "Allow",
                                testTag = "grant_notifications_button",
                                onClick = onRequestNotificationPermission,
                            )
                        }
                    }
                }
            }

            // 3. Context-Aware Tone Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Active Dictation Tone",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TonePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.tonePreset == preset,
                            onClick = { onSelectTone(preset) },
                            label = { Text(preset.displayName) },
                            modifier = Modifier.testTag("tone_chip_${preset.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = settings.tonePreset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 4. Live Ephemeral Dictation Sandbox
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Ephemeral Voice Sandbox",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "RAM-only active draft • never saved to disk",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (draft.hasContent) {
                            TextButton(
                                onClick = onWipeDraft,
                                modifier = Modifier.testTag("sandbox_wipe_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "Wipe ephemeral draft",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Wipe")
                            }
                        }
                    }

                    // Live Listening / Processing Bar
                    AnimatedVisibility(visible = isListening || isBusy) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isListening) semantic.liveRecording.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (isListening) {
                                    LiveWaveformStrip(
                                        bars = waveformBars,
                                        barColor = semantic.liveRecording,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp),
                                    )
                                    val elapsedSec = (phase as DictationPhase.Listening).elapsedMs / 1000L
                                    Text(
                                        text = String.format("%d:%02d", elapsedSec / 60, elapsedSec % 60),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.liveRecording,
                                    )
                                    TextButton(onClick = onCancelDictation) {
                                        Text("Cancel")
                                    }
                                } else {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    val statusText = when (phase) {
                                        is DictationPhase.Transcribing -> "Transcribing via Groq Whisper…"
                                        is DictationPhase.Polishing -> "Removing fillers & applying ${settings.tonePreset.displayName} tone…"
                                        is DictationPhase.FactChecking -> "Running Fact-Check…"
                                        is DictationPhase.DeepRefining -> "Running Deep Thinking Refine…"
                                        else -> "Processing…"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    // Error Banner
                    if (phase is DictationPhase.Error) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onClearError() },
                        ) {
                            Text(
                                text = phase.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    // Editable Ephemeral Output Box (also lets user test Gboard + AI actions directly)
                    OutlinedTextField(
                        value = draft.activeText,
                        onValueChange = onUpdateDraftText,
                        placeholder = {
                            Text("Tap Dictate below to speak with Groq, or type here to test Polish, Read-Aloud, Fact-Check, and Deep Refine…")
                        },
                        minLines = 3,
                        maxLines = 7,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sandbox_draft_input"),
                    )

                    // Latency / Metadata Pill Row
                    if (draft.latencyMs > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = buildString {
                                    append("${draft.latencyMs}ms • ${draft.appliedTone.displayName}")
                                    if (draft.snippetsExpanded > 0) {
                                        append(" • ${draft.snippetsExpanded} snippet")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (draft.rawTranscript.isNotBlank() && draft.rawTranscript != draft.polishedText) {
                                TextButton(onClick = { showRawComparison = !showRawComparison }) {
                                    Text(if (showRawComparison) "Hide Raw" else "Compare Raw")
                                }
                            }
                        }
                        AnimatedVisibility(visible = showRawComparison) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "RAW WHISPER TRANSCRIPT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = draft.rawTranscript,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Primary Mic & Read-Aloud Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (isListening) onStopSandboxDictation() else onStartSandboxDictation()
                            },
                            enabled = !isBusy,
                            colors = if (isListening) {
                                ButtonDefaults.buttonColors(
                                    containerColor = semantic.liveRecording,
                                    contentColor = Color.White,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("sandbox_mic_button"),
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isListening) "Stop & Polish" else "Dictate Now")
                        }

                        FilledTonalButton(
                            onClick = {
                                if (isSpeaking) onStopSpeaking() else onReadAloud()
                            },
                            enabled = draft.hasContent && !isListening,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sandbox_read_aloud_button"),
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSpeaking) "Stop Voice" else "Read Aloud")
                        }
                    }

                    // Secondary Power Actions: Copy, Fact-Check (Search), Deep Refine (High Thinking)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCopyDraft,
                            enabled = draft.hasContent,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(48.dp)
                                .testTag("sandbox_copy_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onFactCheck,
                            enabled = draft.hasContent && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("sandbox_fact_check_button"),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Fact-Check", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onDeepRefine,
                            enabled = draft.hasContent && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("sandbox_deep_refine_button"),
                        ) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Deep Refine", maxLines = 1)
                        }
                    }
                }
            }

            // 5. Fact-Check Result Card (with Firebase AI Logic Notice when placeholder)
            draft.factCheckResult?.let { report ->
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "Fact-Check • ${report.verdict}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        report.notice?.let { notice ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            ) {
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        if (report.sources.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                report.sources.forEach { source ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.uri)))
                                                }
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = source.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInNew,
                                                contentDescription = "Open source",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Deep Thinking Refine Card (with Firebase AI Logic Notice when placeholder)
            draft.deepRefineResult?.let { refine ->
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Deep Thinking Refine",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        refine.notice?.let { notice ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            ) {
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                        refine.highlights.forEach { bullet ->
                            Text(
                                text = "• $bullet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val semantic = LocalFlowSemanticColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (granted) semantic.verifiedBadge.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) semantic.verifiedBadge else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "$title granted",
                tint = semantic.verifiedBadge,
                modifier = Modifier.size(22.dp),
            )
        } else {
            FilledTonalButton(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag(testTag),
            ) {
                Text(actionLabel)
            }
        }
    }
}
