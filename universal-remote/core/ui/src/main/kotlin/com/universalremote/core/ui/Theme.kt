package com.universalremote.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalremote.core.model.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF0B6577),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBCEBF5),
    onPrimaryContainer = Color(0xFF00363F),
    secondary = Color(0xFF4A6268),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E6EB),
    onSecondaryContainer = Color(0xFF1C343A),
    tertiary = Color(0xFF9A4A1C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC8),
    onTertiaryContainer = Color(0xFF5A2503),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF690B07),
    background = Color(0xFFF3F6F7),
    onBackground = Color(0xFF151D1F),
    surface = Color(0xFFF3F6F7),
    onSurface = Color(0xFF151D1F),
    surfaceVariant = Color(0xFFDCE4E6),
    onSurfaceVariant = Color(0xFF445055),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEAEFF1),
    surfaceContainerHigh = Color(0xFFE2E9EB),
    surfaceContainerHighest = Color(0xFFD9E2E5),
    outline = Color(0xFF6F7C81),
    outlineVariant = Color(0xFFC4CED1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF74D3E8),
    onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF0E4D5B),
    onPrimaryContainer = Color(0xFFBCEBF5),
    secondary = Color(0xFFB2CACF),
    onSecondary = Color(0xFF1D3439),
    secondaryContainer = Color(0xFF2B4349),
    onSecondaryContainer = Color(0xFFD3E6EB),
    tertiary = Color(0xFFFFB68D),
    onTertiary = Color(0xFF542102),
    tertiaryContainer = Color(0xFF6F3411),
    onTertiaryContainer = Color(0xFFFFDCC8),
    error = Color(0xFFFFB4AA),
    errorContainer = Color(0xFF7D1D17),
    onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF0D1315),
    onBackground = Color(0xFFDEE5E7),
    surface = Color(0xFF0D1315),
    onSurface = Color(0xFFDEE5E7),
    surfaceVariant = Color(0xFF3B4649),
    onSurfaceVariant = Color(0xFFB9C5C9),
    surfaceContainerLowest = Color(0xFF080D0F),
    surfaceContainerLow = Color(0xFF151C1F),
    surfaceContainer = Color(0xFF1A2225),
    surfaceContainerHigh = Color(0xFF232D30),
    surfaceContainerHighest = Color(0xFF2E393D),
    outline = Color(0xFF869297),
    outlineVariant = Color(0xFF3B4649),
)

private val AppTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun UniversalRemoteTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDark(mode)) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
