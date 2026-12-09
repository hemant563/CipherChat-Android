package com.example.cipherchat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CipherLightColorScheme = lightColorScheme(
    primary = PrimaryNavy,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = PrimaryFixed,
    onPrimaryContainer = OnPrimaryFixed,
    secondary = SecondaryIndigo,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = SecondaryFixed,
    background = Color(0xFFF7F9FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    outline = Color(0xFFE2E8F0),
    error = DangerErrorRed
)

private val CipherDarkColorScheme = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0B132B),
    primaryContainer = Color(0xFF1E293B),
    onPrimaryContainer = Color(0xFFE2E8F0),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF312E81),
    background = Color(0xFF0B0F19),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF151D2A),
    onSurface = Color(0xFFF8FAFC),
    outline = Color(0xFF334155),
    error = DangerErrorRed
)

@Composable
fun CipherChatTheme(
    themeMode: String = "system",
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> darkTheme
    }

    val colorScheme = if (isDark) CipherDarkColorScheme else CipherLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
