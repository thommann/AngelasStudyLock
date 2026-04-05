package ai.mannhart.angelasstudylock.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val StudyLockColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Background,
    primaryContainer = AccentDark,
    onPrimaryContainer = TextPrimary,
    secondary = AccentLight,
    onSecondary = Background,
    secondaryContainer = BackgroundTertiary,
    onSecondaryContainer = TextSecondary,
    tertiary = Warning,
    onTertiary = Background,
    tertiaryContainer = WarningDark,
    onTertiaryContainer = TextPrimary,
    background = Background,
    onBackground = TextPrimary,
    surface = CardBackground,
    onSurface = TextPrimary,
    surfaceVariant = BackgroundSecondary,
    onSurfaceVariant = TextSecondary,
    outline = Border,
    outlineVariant = TextTertiary,
    inverseSurface = TextPrimary,
    inverseOnSurface = Background,
    surfaceTint = Accent,
)

@Composable
fun AngelasStudyLockTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudyLockColorScheme,
        typography = Typography,
        content = content
    )
}
