package ai.mannhart.angelasstudylock.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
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
    val hasNotifications: Boolean = false,
    val onboardingComplete: Boolean = false
) {
    val allGranted: Boolean
        get() = hasUsageStats && hasOverlay && hasBatteryOptimization && hasNotifications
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
                hasBatteryOptimization = PermissionHelper.isIgnoringBatteryOptimizations(context),
                hasNotifications = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            )
        }
    }

    fun onAllPermissionsGranted() {
        _state.update { it.copy(onboardingComplete = true) }
    }
}
