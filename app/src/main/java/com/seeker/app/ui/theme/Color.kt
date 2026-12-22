package com.seeker.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/**
 * Palette di Seeker: teal/cyan come colore di brand, superfici neutre
 * con una leggera tinta fredda per un look moderno e leggibile.
 */

private val TealPrimary = Color(0xFF0E7C86)
private val TealOnPrimary = Color(0xFFFFFFFF)
private val TealPrimaryContainer = Color(0xFFB4EEF4)
private val TealOnPrimaryContainer = Color(0xFF00343A)
private val TealSecondary = Color(0xFF4A6365)
private val TealSecondaryContainer = Color(0xFFD3ECEE)
private val TealOnSecondaryContainer = Color(0xFF0B1F21)

// ── Light Theme ──
val LightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = TealOnPrimary,
    primaryContainer = TealPrimaryContainer,
    onPrimaryContainer = TealOnPrimaryContainer,
    secondary = TealSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = TealSecondaryContainer,
    onSecondaryContainer = TealOnSecondaryContainer,
    tertiary = Color(0xFF8E4A79),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD7EC),
    onTertiaryContainer = Color(0xFF3A0B2A),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7FAFA),
    onBackground = Color(0xFF161D1E),
    surface = Color(0xFFF7FAFA),
    onSurface = Color(0xFF161D1E),
    surfaceVariant = Color(0xFFDCE6E7),
    onSurfaceVariant = Color(0xFF414B4C),
    outline = Color(0xFF717B7C),
    outlineVariant = Color(0xFFC3CDCE),
    inverseOnSurface = Color(0xFFEDF2F2),
    inverseSurface = Color(0xFF2A3132),
    inversePrimary = Color(0xFF4FD8E3),
    surfaceTint = TealPrimary,
    surfaceDim = Color(0xFFD5DEDF),
    surfaceBright = Color(0xFFF7FAFA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F5),
    surfaceContainer = Color(0xFFEAF1F1),
    surfaceContainerHigh = Color(0xFFE3EBEC),
    surfaceContainerHighest = Color(0xFFDDE6E7),
    scrim = Color(0xFF000000)
)

// ── Dark Theme ──
val DarkColors = darkColorScheme(
    primary = Color(0xFF4FD8E3),
    onPrimary = Color(0xFF00363B),
    primaryContainer = Color(0xFF0A4C53),
    onPrimaryContainer = Color(0xFFB4EEF4),
    secondary = Color(0xFFB1CBCE),
    onSecondary = Color(0xFF1B3436),
    secondaryContainer = Color(0xFF29424A),
    onSecondaryContainer = Color(0xFFCDE9EC),
    tertiary = Color(0xFFDCA0C4),
    onTertiary = Color(0xFF4A1D3D),
    tertiaryContainer = Color(0xFF6B3358),
    onTertiaryContainer = Color(0xFFFFD7EC),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0D1415),
    onBackground = Color(0xFFDFE4E5),
    surface = Color(0xFF0D1415),
    onSurface = Color(0xFFDFE4E5),
    surfaceVariant = Color(0xFF2E3A3B),
    onSurfaceVariant = Color(0xFFBCC7C8),
    outline = Color(0xFF879293),
    outlineVariant = Color(0xFF3B4748),
    inverseOnSurface = Color(0xFF171E1F),
    inverseSurface = Color(0xFFDFE4E5),
    inversePrimary = Color(0xFF0E7C86),
    surfaceTint = Color(0xFF4FD8E3),
    surfaceDim = Color(0xFF0D1415),
    surfaceBright = Color(0xFF333B3C),
    surfaceContainerLowest = Color(0xFF081011),
    surfaceContainerLow = Color(0xFF121A1B),
    surfaceContainer = Color(0xFF161F20),
    surfaceContainerHigh = Color(0xFF1B2526),
    surfaceContainerHighest = Color(0xFF212C2D),
    scrim = Color(0xFF000000)
)

// ── Colori per l'indicatore di segnale ──
object SignalColors {
    val excellent = Color(0xFF4CAF50)   // Verde
    val good = Color(0xFF8BC34A)        // Verde chiaro
    val fair = Color(0xFFFFC107)        // Giallo
    val weak = Color(0xFFFF9800)        // Arancione
    val veryWeak = Color(0xFFF44336)    // Rosso
    val disconnected = Color(0xFF9E9E9E) // Grigio
}

// ── Colori per bande (visibili sia su sfondo chiaro che scuro) ──
object BandColors {
    val ghz24 = Color(0xFF42A5F5)      // Azzurro brillante
    val ghz5 = Color(0xFFFF8A65)       // Arancione/corallo
    val ghz6 = Color(0xFF4DD0E1)       // Ciano brillante
}
