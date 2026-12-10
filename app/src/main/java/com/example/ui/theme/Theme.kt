package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = HydroTealPrimary,
    onPrimary = HydroTealOnPrimary,
    primaryContainer = HydroTealPrimaryContainer,
    onPrimaryContainer = HydroTealOnPrimaryContainer,
    secondary = HydroAquaSecondary,
    onSecondary = HydroAquaOnSecondary,
    secondaryContainer = HydroAquaSecondaryContainer,
    onSecondaryContainer = HydroAquaOnSecondaryContainer,
    tertiary = HydroCyanTertiary,
    onTertiary = HydroCyanOnTertiary,
    tertiaryContainer = HydroCyanTertiaryContainer,
    onTertiaryContainer = HydroCyanOnTertiaryContainer,
    background = LedgerBackground,
    onBackground = LedgerOnBackground,
    surface = LedgerSurface,
    onSurface = LedgerOnBackground,
    surfaceVariant = LedgerSurfaceVariant,
    onSurfaceVariant = LedgerOnSurfaceVariant,
    outline = LedgerOutline,
    outlineVariant = LedgerOutlineVariant,
    error = AlertCoral,
    onError = Color.White,
    errorContainer = AlertCoralContainer,
    onErrorContainer = AlertCoralOnContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FD8EB),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFF9EEFFD),
    secondary = Color(0xFFB1CBD2),
    onSecondary = Color(0xFF1C343A),
    secondaryContainer = Color(0xFF334A51),
    onSecondaryContainer = Color(0xFFCDE8EF),
    tertiary = Color(0xFF96CCFF),
    onTertiary = Color(0xFF003353),
    tertiaryContainer = Color(0xFF054B72),
    onTertiaryContainer = Color(0xFFCCE5FF),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = Color(0xFF899CA3),
    outlineVariant = Color(0xFF3B4F56),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun BiroMarjukiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
