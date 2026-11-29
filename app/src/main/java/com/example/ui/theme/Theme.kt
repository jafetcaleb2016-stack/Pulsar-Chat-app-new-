package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.DarkModeOption

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldNeon,
    onPrimary = ObsidianBg,
    primaryContainer = OutgoingBubbleDark,
    onPrimaryContainer = TextPrimaryDark,
    secondary = TealAccent,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = ElectricViolet,
    onTertiary = Color.White,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = OutlineDark,
    error = CoralAlert,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = OutgoingBubbleLight,
    onPrimaryContainer = TextPrimaryLight,
    secondary = TealSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = DaylightSurfaceHigh,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = VioletAccentLight,
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = TextPrimaryLight,
    surface = DaylightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerHigh = DaylightSurfaceHigh,
    outline = OutlineLight,
    error = CoralAlert,
    onError = Color.White
)

private val PulsarShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PulsarChatTheme(
    darkModeOption: DarkModeOption = DarkModeOption.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (darkModeOption) {
        DarkModeOption.DARK -> true
        DarkModeOption.LIGHT -> false
        DarkModeOption.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDarkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = PulsarShapes,
        content = content
    )
}
