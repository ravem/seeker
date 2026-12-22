package com.seeker.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.seeker.app.data.settings.ThemeMode
import com.seeker.app.data.settings.UserPreferences

/**
 * Tema dell'app: palette teal/cyan coerente in light e dark,
 * tipografia e forme definite in Type.kt / Shape.kt.
 */
@Composable
fun SeekerTheme(
    userPreferences: UserPreferences? = null,
    content: @Composable () -> Unit
) {
    val isDarkTheme = if (userPreferences != null) {
        val themeMode by userPreferences.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
        when (themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
    } else {
        isSystemInDarkTheme()
    }

    val colorScheme = if (isDarkTheme) DarkColors else LightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDarkTheme
                isAppearanceLightNavigationBars = !isDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SeekerTypography,
        shapes = SeekerShapes,
        content = content
    )
}
