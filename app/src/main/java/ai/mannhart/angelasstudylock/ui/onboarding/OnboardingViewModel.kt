package ai.mannhart.angelasstudylock.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.util.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingState(
    val loaded: Boolean = false,
    val hasUsageStats: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasBatteryOptimization: Boolean = false,
    val hasNotifications: Boolean = false,
    val hasMediaAccess: Boolean = false,
    val mediaAccessSkipped: Boolean = false
) {
    /** All permissions that blocking can't work without */
    val allGranted: Boolean
        get() = hasUsageStats && hasOverlay && hasBatteryOptimization && hasNotifications

    val onboardingComplete: Boolean
        get() = allGranted && (hasMediaAccess || mediaAccessSkipped)
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val usagePreferences: UsagePreferences
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state

    fun refreshPermissions() {
        viewModelScope.launch {
            val skipped = usagePreferences.mediaAccessSkipped.first()
            _state.update { currentPermissions(skipped) }
        }
    }

    private fun currentPermissions(mediaAccessSkipped: Boolean) = OnboardingState(
        loaded = true,
        hasUsageStats = PermissionHelper.hasUsageStatsPermission(context),
        hasOverlay = PermissionHelper.hasOverlayPermission(context),
        hasBatteryOptimization = PermissionHelper.isIgnoringBatteryOptimizations(context),
        hasNotifications = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED,
        hasMediaAccess = PermissionHelper.hasMediaAccess(context),
        mediaAccessSkipped = mediaAccessSkipped
    )

    fun skipMediaAccess() {
        viewModelScope.launch {
            usagePreferences.setMediaAccessSkipped(true)
            _state.update { it.copy(mediaAccessSkipped = true) }
        }
    }
}
