package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.FloatingPillService
import com.example.session.FlowSessionCoordinator
import com.example.ui.FlowStudioViewModel
import com.example.ui.StudioTab
import com.example.ui.screens.FlowDeckScreen
import com.example.ui.screens.LexiconScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PillStudioScreen
import com.example.ui.screens.SessionSetupScreen
import com.example.ui.theme.FlowMicTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FlowSessionCoordinator.initialize(applicationContext)

        setContent {
            FlowMicTheme {
                FlowMicApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowMicApp(
    viewModel: FlowStudioViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val groqApiKey by viewModel.groqApiKey.collectAsStateWithLifecycle()
    val isConnectingKey by viewModel.isConnectingKey.collectAsStateWithLifecycle()
    val isKeyVerified by viewModel.isKeyVerified.collectAsStateWithLifecycle()
    val keyError by viewModel.keyError.collectAsStateWithLifecycle()
    val availableModels by viewModel.availableModels.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val waveformBars by viewModel.waveformBars.collectAsStateWithLifecycle()
    val isFloatingPillRunning by viewModel.isFloatingPillRunning.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val a11yLiveConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()

    // Refresh permissions whenever returning from Android System Settings or Accessibility settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(a11yLiveConnected) {
        viewModel.refreshPermissions(context)
    }

    LaunchedEffect(statusToast) {
        val message = statusToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        FlowSessionCoordinator.clearToast()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions(context)
    }

    val openOverlaySettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { context.startActivity(intent) }
    }

    val openAccessibilitySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        runCatching { context.startActivity(intent) }
    }

    val toggleFloatingPill: () -> Unit = {
        if (isFloatingPillRunning) {
            FloatingPillService.stop(context)
        } else {
            viewModel.refreshPermissions(context)
            val currentPerms = viewModel.permissions.value
            when {
                !currentPerms.hasMicrophone -> {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                !currentPerms.hasOverlay -> {
                    openOverlaySettings()
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !currentPerms.hasNotifications) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    FloatingPillService.start(context)
                }
            }
        }
    }

    // Back gesture from secondary tabs returns to Flow Deck
    BackHandler(enabled = isKeyVerified && selectedTab != StudioTab.DECK) {
        viewModel.selectTab(StudioTab.DECK)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (!isKeyVerified) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                SessionSetupScreen(
                    initialKey = groqApiKey,
                    initialRememberKey = settings.rememberKeyOnDevice,
                    isConnecting = isConnectingKey,
                    errorMessage = keyError,
                    onConnect = { key, remember ->
                        FlowSessionCoordinator.verifyAndConnectKey(key, remember)
                    },
                    modifier = Modifier.padding(innerPadding),
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = when (selectedTab) {
                                        StudioTab.DECK -> "FlowMic Studio"
                                        StudioTab.MODELS -> "Groq Models & Voice"
                                        StudioTab.LEXICON -> "Dictionary & Snippets"
                                        StudioTab.PILL_STUDIO -> "Floating Pill Studio"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar {
                                StudioTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavRail) {
                            NavigationRail {
                                StudioTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (selectedTab) {
                                StudioTab.DECK -> FlowDeckScreen(
                                    settings = settings,
                                    phase = phase,
                                    draft = draft,
                                    waveformBars = waveformBars,
                                    isPillRunning = isFloatingPillRunning,
                                    isSpeaking = isSpeaking,
                                    permissions = permissions,
                                    onToggleFloatingPill = toggleFloatingPill,
                                    onRequestMicPermission = {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    onRequestOverlayPermission = openOverlaySettings,
                                    onOpenAccessibilitySettings = openAccessibilitySettings,
                                    onRequestNotificationPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onSelectTone = { FlowSessionCoordinator.setTonePreset(it) },
                                    onStartSandboxDictation = {
                                        if (!permissions.hasMicrophone) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            FlowSessionCoordinator.startListening(insertIntoExternalApp = false)
                                        }
                                    },
                                    onStopSandboxDictation = {
                                        FlowSessionCoordinator.stopListeningAndProcess()
                                    },
                                    onCancelDictation = { FlowSessionCoordinator.cancelListening() },
                                    onUpdateDraftText = { FlowSessionCoordinator.updateSandboxDraftManually(it) },
                                    onCopyDraft = { FlowSessionCoordinator.copyActiveDraftToClipboard() },
                                    onReadAloud = { FlowSessionCoordinator.readAloud() },
                                    onStopSpeaking = { FlowSessionCoordinator.stopSpeaking() },
                                    onFactCheck = { FlowSessionCoordinator.runFactCheckOnActiveDraft() },
                                    onDeepRefine = { FlowSessionCoordinator.runDeepRefineOnActiveDraft() },
                                    onWipeDraft = { FlowSessionCoordinator.wipeEphemeralDraft() },
                                    onClearError = { FlowSessionCoordinator.clearError() },
                                )

                                StudioTab.MODELS -> ModelsScreen(
                                    groqApiKey = groqApiKey,
                                    models = availableModels,
                                    settings = settings,
                                    isRefreshing = isConnectingKey,
                                    onRefreshModels = { FlowSessionCoordinator.refreshModels() },
                                    onDisconnectKey = {
                                        FloatingPillService.stop(context)
                                        FlowSessionCoordinator.disconnectSession()
                                    },
                                    onSelectSttModel = { FlowSessionCoordinator.selectSttModel(it) },
                                    onSelectPolishModel = { FlowSessionCoordinator.selectPolishModel(it) },
                                    onSelectTtsModel = { FlowSessionCoordinator.selectTtsModel(it) },
                                    onToggleSmartPolish = { FlowSessionCoordinator.setSmartPolishEnabled(it) },
                                    onToggleAutoReadAloud = { FlowSessionCoordinator.setAutoReadAloud(it) },
                                    onSelectTtsEngine = { FlowSessionCoordinator.setTtsEngine(it) },
                                )

                                StudioTab.LEXICON -> LexiconScreen(
                                    dictionaryTerms = settings.dictionaryTerms,
                                    voiceSnippets = settings.voiceSnippets,
                                    onAddDictionaryTerm = { FlowSessionCoordinator.addDictionaryTerm(it) },
                                    onRemoveDictionaryTerm = { FlowSessionCoordinator.removeDictionaryTerm(it) },
                                    onAddSnippet = { trigger, expansion ->
                                        FlowSessionCoordinator.addVoiceSnippet(trigger, expansion)
                                    },
                                    onRemoveSnippet = { FlowSessionCoordinator.removeVoiceSnippet(it) },
                                )

                                StudioTab.PILL_STUDIO -> PillStudioScreen(
                                    pillStyle = settings.pillStyle,
                                    activeTone = settings.tonePreset,
                                    onUpdateStyle = { FlowSessionCoordinator.updatePillStyle(it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.DECK -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
    StudioTab.MODELS -> if (selected) Icons.Rounded.Memory else Icons.Outlined.Memory
    StudioTab.LEXICON -> if (selected) Icons.Rounded.Book else Icons.Outlined.Book
    StudioTab.PILL_STUDIO -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
}
