package ai.mannhart.angelasstudylock.ui.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import ai.mannhart.angelasstudylock.util.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class OnboardingState(
    val hasUsageStats: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasBatteryOptimization: Boolean = false,
    val onboardingComplete: Boolean = false
) {
    val allGranted: Boolean
        get() = hasUsageStats && hasOverlay && hasBatteryOptimization
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state

    fun refreshPermissions() {
        _state.update {
            it.copy(
                hasUsageStats = PermissionHelper.hasUsageStatsPermission(context),
                hasOverlay = PermissionHelper.hasOverlayPermission(context),
                hasBatteryOptimization = PermissionHelper.isIgnoringBatteryOptimizations(context)
            )
        }
    }

    fun onAllPermissionsGranted() {
        _state.update { it.copy(onboardingComplete = true) }
    }
}
