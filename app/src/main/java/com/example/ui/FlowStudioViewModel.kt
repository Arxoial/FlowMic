package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import com.example.service.FlowMicAccessibilityService
import com.example.session.FlowSessionCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StudioTab(val label: String) {
    DECK("Flow Deck"),
    MODELS("Models"),
    LEXICON("Lexicon"),
    PILL_STUDIO("Pill Studio"),
}

data class PermissionReadiness(
    val hasMicrophone: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasAccessibility: Boolean = false,
    val hasNotifications: Boolean = true,
) {
    val canStartFloatingPill: Boolean
        get() = hasMicrophone && hasOverlay
}

class FlowStudioViewModel : ViewModel() {

    val groqApiKey = FlowSessionCoordinator.groqApiKey
    val isConnectingKey = FlowSessionCoordinator.isConnectingKey
    val isKeyVerified = FlowSessionCoordinator.isKeyVerified
    val keyError = FlowSessionCoordinator.keyError
    val availableModels = FlowSessionCoordinator.availableModels
    val settings = FlowSessionCoordinator.settings
    val phase = FlowSessionCoordinator.phase
    val draft = FlowSessionCoordinator.draft
    val waveformBars = FlowSessionCoordinator.waveformBars
    val isFloatingPillRunning = FlowSessionCoordinator.isFloatingPillRunning
    val isSpeaking = FlowSessionCoordinator.isSpeaking
    val statusToast = FlowSessionCoordinator.statusToast
    val accessibilityConnected = FlowMicAccessibilityService.isConnected

    private val _selectedTab = MutableStateFlow(StudioTab.DECK)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionReadiness())
    val permissions: StateFlow<PermissionReadiness> = _permissions.asStateFlow()

    fun selectTab(tab: StudioTab) {
        _selectedTab.value = tab
    }

    fun refreshPermissions(context: Context) {
        val mic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val overlay = Settings.canDrawOverlays(context)

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val a11y = FlowMicAccessibilityService.isConnected.value || isAccessibilityEnabledInSettings(context)

        _permissions.value = PermissionReadiness(
            hasMicrophone = mic,
            hasOverlay = overlay,
            hasAccessibility = a11y,
            hasNotifications = notifications,
        )
    }

    private fun isAccessibilityEnabledInSettings(context: Context): Boolean {
        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        return enabledServices.contains(context.packageName) &&
            enabledServices.contains(FlowMicAccessibilityService::class.java.simpleName)
    }
}
