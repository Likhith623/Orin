package com.orin.app.ui.onboarding

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.orin.app.data.repository.MemoryRepository
import com.orin.app.data.repository.SettingsRepository
import com.orin.app.di.WorkModule
import com.orin.app.notification.ExtractionWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class OnboardingUiState(
    val currentStep: OnboardingStep = OnboardingStep.WELCOME,
    val isComplete: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val userName: String = "",
)

enum class OnboardingStep {
    WELCOME,
    USER_NAME,
    WHAT_ORIN_DOES,
    NOTIFICATION_ACCESS,
    SETTING_UP,
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val workManager: WorkManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    // Compatibility property for existing code
    val isComplete: StateFlow<Boolean> get() = MutableStateFlow(false).also { /* unused */ }

    fun goToNextStep() {
        val current = _uiState.value.currentStep
        val next = when (current) {
            OnboardingStep.WELCOME -> OnboardingStep.USER_NAME
            OnboardingStep.USER_NAME -> OnboardingStep.WHAT_ORIN_DOES
            OnboardingStep.WHAT_ORIN_DOES -> OnboardingStep.NOTIFICATION_ACCESS
            OnboardingStep.NOTIFICATION_ACCESS -> OnboardingStep.SETTING_UP
            OnboardingStep.SETTING_UP -> null
        }
        if (next != null) {
            _uiState.update { it.copy(currentStep = next) }
        }
    }

    fun refreshNotificationAccessState() {
        val hasAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        _uiState.update { it.copy(hasNotificationAccess = hasAccess) }
    }

    fun openNotificationAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun updateUserName(name: String) {
        _uiState.update { it.copy(userName = name) }
    }

    /** Called from SettingUpOrinScreen — finalises onboarding. */
    fun completeOnboarding() {
        viewModelScope.launch {
            // Get or create the self node — never creates a duplicate
            val selfId = memoryRepository.getOrCreateSelf()
            
            val finalName = _uiState.value.userName.trim().ifEmpty { "Me" }
            memoryRepository.updateDisplayName(selfId, finalName)

            settingsRepository.completeOnboarding(selfPersonId = selfId)

            // Schedule the embedding triage worker — runs every 5 hrs regardless of charger state.
            // Lane 1 and Lane 2 extraction is now event-driven via ChargingEventReceiver.
            WorkModule.scheduleTriageWork(workManager)

            _uiState.update { it.copy(isComplete = true) }
        }
    }

    /** Kept for backward compat. */
    fun completeOnboarding(name: String) {
        updateUserName(name)
        completeOnboarding()
    }
}
