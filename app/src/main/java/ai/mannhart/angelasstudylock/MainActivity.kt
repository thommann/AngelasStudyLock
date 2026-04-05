package ai.mannhart.angelasstudylock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ai.mannhart.angelasstudylock.ui.albums.AlbumViewModel
import ai.mannhart.angelasstudylock.ui.albums.AlbumsScreen
import ai.mannhart.angelasstudylock.ui.onboarding.OnboardingViewModel
import ai.mannhart.angelasstudylock.ui.onboarding.PermissionOnboardingScreen
import ai.mannhart.angelasstudylock.ui.settings.SettingsScreen
import ai.mannhart.angelasstudylock.ui.settings.SettingsViewModel
import ai.mannhart.angelasstudylock.ui.study.StudyScreen
import ai.mannhart.angelasstudylock.ui.study.StudyViewModel
import ai.mannhart.angelasstudylock.ui.theme.AngelasStudyLockTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AngelasStudyLockTheme {
                StudyLockApp()
            }
        }
    }
}

enum class AppDestination(
    val label: String,
    val icon: ImageVector,
) {
    STUDY("Study", Icons.AutoMirrored.Default.MenuBook),
    ALBUMS("Albums", Icons.Default.FolderOpen),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun StudyLockApp() {
    val onboardingViewModel: OnboardingViewModel = hiltViewModel()
    val onboardingState by onboardingViewModel.state.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onboardingViewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!onboardingState.allGranted || !onboardingState.onboardingComplete) {
        if (!onboardingState.allGranted) {
            PermissionOnboardingScreen(viewModel = onboardingViewModel)
        } else {
            onboardingViewModel.onAllPermissionsGranted()
        }
    } else {
        MainNavigation()
    }
}

@Composable
fun MainNavigation() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.STUDY) }

    val studyViewModel: StudyViewModel = hiltViewModel()
    val albumViewModel: AlbumViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestination.entries.forEach { destination ->
                item(
                    icon = {
                        Icon(
                            destination.icon,
                            contentDescription = destination.label
                        )
                    },
                    label = { Text(destination.label) },
                    selected = destination == currentDestination,
                    onClick = {
                        if (destination == currentDestination) {
                            when (destination) {
                                AppDestination.SETTINGS -> settingsViewModel.resetToHome()
                                AppDestination.ALBUMS -> albumViewModel.clearSelection()
                                else -> {}
                            }
                        }
                        currentDestination = destination
                    }
                )
            }
        }
    ) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            when (currentDestination) {
                AppDestination.STUDY -> StudyScreen(
                    viewModel = studyViewModel,
                    modifier = Modifier.padding(innerPadding)
                )
                AppDestination.ALBUMS -> AlbumsScreen(
                    viewModel = albumViewModel,
                    modifier = Modifier.padding(innerPadding)
                )
                AppDestination.SETTINGS -> SettingsScreen(
                    viewModel = settingsViewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

