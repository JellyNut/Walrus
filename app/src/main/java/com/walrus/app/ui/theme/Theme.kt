package com.walrus.app.ui.theme

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.walrus.app.R

enum class ThemeMode(@param:StringRes val labelRes: Int) {
    SYSTEM(R.string.theme_mode_system),
    LIGHT(R.string.theme_mode_light),
    DARK(R.string.theme_mode_dark)
}

private val ArcticLightColorScheme = lightColorScheme(
    primary = ArcticPrimaryLight,
    onPrimary = ArcticOnPrimaryLight,
    primaryContainer = ArcticPrimaryContainerLight,
    onPrimaryContainer = ArcticOnPrimaryContainerLight,
    secondary = ArcticSecondaryLight,
    onSecondary = ArcticOnSecondaryLight,
    secondaryContainer = ArcticSecondaryContainerLight,
    onSecondaryContainer = ArcticOnSecondaryContainerLight,
    tertiary = ArcticTertiaryLight,
    onTertiary = ArcticOnTertiaryLight,
    tertiaryContainer = ArcticTertiaryContainerLight,
    onTertiaryContainer = ArcticOnTertiaryContainerLight,
    error = ArcticErrorLight,
    onError = ArcticOnErrorLight,
    errorContainer = ArcticErrorContainerLight,
    onErrorContainer = ArcticOnErrorContainerLight,
    background = ArcticBackgroundLight,
    onBackground = ArcticOnBackgroundLight,
    surface = ArcticSurfaceLight,
    onSurface = ArcticOnSurfaceLight,
    surfaceVariant = ArcticSurfaceVariantLight,
    onSurfaceVariant = ArcticOnSurfaceVariantLight,
    outline = ArcticOutlineLight,
    outlineVariant = ArcticOutlineVariantLight,
    surfaceContainerLowest = ArcticSurfaceContainerLowestLight,
    surfaceContainerLow = ArcticSurfaceContainerLowLight,
    surfaceContainer = ArcticSurfaceContainerLight,
    surfaceContainerHigh = ArcticSurfaceContainerHighLight,
    surfaceContainerHighest = ArcticSurfaceContainerHighestLight
)

private val ArcticDarkColorScheme = darkColorScheme(
    primary = ArcticPrimaryDark,
    onPrimary = ArcticOnPrimaryDark,
    primaryContainer = ArcticPrimaryContainerDark,
    onPrimaryContainer = ArcticOnPrimaryContainerDark,
    secondary = ArcticSecondaryDark,
    onSecondary = ArcticOnSecondaryDark,
    secondaryContainer = ArcticSecondaryContainerDark,
    onSecondaryContainer = ArcticOnSecondaryContainerDark,
    tertiary = ArcticTertiaryDark,
    onTertiary = ArcticOnTertiaryDark,
    tertiaryContainer = ArcticTertiaryContainerDark,
    onTertiaryContainer = ArcticOnTertiaryContainerDark,
    error = ArcticErrorDark,
    onError = ArcticOnErrorDark,
    errorContainer = ArcticErrorContainerDark,
    onErrorContainer = ArcticOnErrorContainerDark,
    background = ArcticBackgroundDark,
    onBackground = ArcticOnBackgroundDark,
    surface = ArcticSurfaceDark,
    onSurface = ArcticOnSurfaceDark,
    surfaceVariant = ArcticSurfaceVariantDark,
    onSurfaceVariant = ArcticOnSurfaceVariantDark,
    outline = ArcticOutlineDark,
    outlineVariant = ArcticOutlineVariantDark,
    surfaceContainerLowest = ArcticSurfaceContainerLowestDark,
    surfaceContainerLow = ArcticSurfaceContainerLowDark,
    surfaceContainer = ArcticSurfaceContainerDark,
    surfaceContainerHigh = ArcticSurfaceContainerHighDark,
    surfaceContainerHighest = ArcticSurfaceContainerHighestDark
)

@Composable
fun shouldUseDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun WalrusTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = shouldUseDarkTheme(themeMode)
    val context = LocalContext.current

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ArcticDarkColorScheme
        else -> ArcticLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WalrusTypography,
        content = content
    )
}
